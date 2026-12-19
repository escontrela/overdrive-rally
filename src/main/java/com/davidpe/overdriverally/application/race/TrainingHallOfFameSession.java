package com.davidpe.overdriverally.application.race;

import com.davidpe.overdriverally.domain.race.TrainingHallOfFame;
import com.davidpe.overdriverally.domain.race.TrainingLapRecord;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** Application state for the local training ranking and a pending initials entry. */
public final class TrainingHallOfFameSession {
  private final TrainingHallOfFameRepository repository;
  private final String trackId;
  private TrainingHallOfFame ranking;
  private TrainingLapRecord pending;
  private boolean loaded;
  private boolean writable;
  private String message = "";
  private String registeredId;

  public TrainingHallOfFameSession(TrainingHallOfFameRepository repository, String trackId) {
    this.repository = Objects.requireNonNull(repository, "repository");
    if (trackId == null || trackId.isBlank()) throw new IllegalArgumentException("Track id is required");
    this.trackId = trackId;
    this.ranking = TrainingHallOfFame.empty(trackId);
  }

  /** Loads once. A failed/corrupt load is read-only so an empty fallback cannot destroy data. */
  public void load() {
    if (loaded) return;
    try {
      TrainingHallOfFameRepository.LoadResult result = repository.load(trackId);
      if (result == null || result.ranking() == null || !trackId.equals(result.ranking().trackId())) {
        throw new IllegalStateException("Invalid Hall of Fame repository response");
      }
      ranking = result.ranking();
      writable = result.writable();
      message = result.message();
    } catch (RuntimeException failure) {
      writable = false;
      message = "Records unavailable - storage could not be read";
    }
    loaded = true;
  }

  /** Compatibility overload: captures without a known car (unknown-car record). */
  public boolean captureBestCompletedLap(int completedLaps, double bestSeconds) {
    return captureBestCompletedLap(completedLaps, bestSeconds, null);
  }

  /**
   * Captures only completed valid laps; returns true when the player should enter initials. The
   * stable {@code carId} is the car of the actual race session entry (OVE-177), frozen onto the
   * pending candidate here so later garage changes, pauses, restarts and circuit switching
   * cannot rewrite it.
   */
  public boolean captureBestCompletedLap(int completedLaps, double bestSeconds, String carId) {
    requireLoaded();
    if (!writable || completedLaps < 1 || !Double.isFinite(bestSeconds) || bestSeconds <= 0) return false;
    long millis = Math.round(bestSeconds * 1000d);
    if (millis <= 0 || !ranking.qualifies(millis)) return false;
    pending = new TrainingLapRecord(UUID.randomUUID().toString(), trackId, "AAA", millis, carId);
    return true;
  }

  public TrainingHallOfFame ranking() { requireLoaded(); return ranking; }
  public Optional<TrainingLapRecord> pending() { requireLoaded(); return Optional.ofNullable(pending); }
  public String message() { requireLoaded(); return message; }
  public boolean writable() { requireLoaded(); return writable; }
  public String registeredId() { requireLoaded(); return registeredId; }

  /** Saves at most once. A failure keeps candidate and old ranking so the player can retry. */
  public boolean confirm(String initials) {
    requireLoaded();
    if (pending == null || !writable || !TrainingLapRecord.isValidInitials(initials)) return false;
    if (pending.id().equals(registeredId)) return true;
    // withInitials preserves the pending candidate's captured car id unchanged (OVE-177).
    TrainingLapRecord completed = pending.withInitials(initials);
    TrainingHallOfFame updated = ranking.register(completed);
    if (updated == ranking) {
      pending = null;
      return false;
    }
    try {
      repository.save(updated);
    } catch (RuntimeException failure) {
      message = "Could not save record - press Enter to retry";
      return false;
    }
    ranking = updated;
    pending = null;
    registeredId = completed.id();
    message = "NEW RECORD SAVED";
    return true;
  }

  private void requireLoaded() {
    if (!loaded) throw new IllegalStateException("load() must be called first");
  }
}
