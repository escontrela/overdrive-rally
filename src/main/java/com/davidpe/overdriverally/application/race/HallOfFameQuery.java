package com.davidpe.overdriverally.application.race;

import com.davidpe.overdriverally.application.track.CircuitCatalog;
import com.davidpe.overdriverally.domain.race.TrainingHallOfFame;
import com.davidpe.overdriverally.domain.race.TrainingLapRecord;
import com.davidpe.overdriverally.domain.track.CircuitDescriptor;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * Coordinates read-only Hall of Fame queries per circuit and keeps a pending record bound to the
 * circuit that produced it.
 *
 * <p>Each authoritative track id owns one {@link TrainingHallOfFameSession}. Selecting a circuit
 * only loads/reads that circuit's session; it never writes, creates a candidate or changes another
 * circuit's ranking. After a successful initials confirmation the saved session is invalidated and
 * reloaded on the next screen entry, so the persisted ranking is the source of truth. All file I/O
 * happens on entry/selection confirmation/save, never in a per-frame draw path.
 */
public final class HallOfFameQuery {

  private final CircuitCatalog catalog;
  private final TrainingHallOfFameRepository repository;
  private final Map<String, TrainingHallOfFameSession> sessions = new LinkedHashMap<>();
  private final Map<String, String> registeredIds = new LinkedHashMap<>();
  private CircuitDescriptor selected;
  private boolean savedSessionNeedsReload;

  public HallOfFameQuery(CircuitCatalog catalog, TrainingHallOfFameRepository repository) {
    this.catalog = Objects.requireNonNull(catalog, "catalog");
    this.repository = Objects.requireNonNull(repository, "repository");
    this.selected = catalog.defaultCircuit();
  }

  public CircuitCatalog catalog() { return catalog; }
  public List<CircuitDescriptor> circuits() { return catalog.circuits(); }
  public CircuitDescriptor selected() { return selected; }

  /**
   * Selects and loads a circuit. Unknown ids fall back to the catalog default. Called only on entry
   * or explicit confirmation, never per frame.
   */
  public CircuitDescriptor select(String circuitId) {
    selected = catalog.resolve(circuitId);
    session(selected);
    return selected;
  }

  /** Entry into the Hall of Fame: loads the retained selection or applies a pending save reload. */
  public void enter() {
    if (savedSessionNeedsReload) {
      savedSessionNeedsReload = false;
      sessions.remove(selected.trackId());
    }
    session(selected);
  }

  /**
   * Best persisted lap of one circuit, in whole milliseconds — the reference a Training session
   * captures on entry, before any classification update can change the ranking. Unknown circuits
   * and empty/unreadable tables yield empty (never a fallback circuit's record). After a save,
   * the saved circuit's session is invalidated first so the persisted file stays authoritative.
   */
  public OptionalLong bestDurationMillis(String trackId) {
    Optional<CircuitDescriptor> circuit = catalog.findByTrackId(trackId);
    if (circuit.isEmpty()) return OptionalLong.empty();
    if (savedSessionNeedsReload && trackId.equals(selected.trackId())) {
      savedSessionNeedsReload = false;
      sessions.remove(trackId);
    }
    List<TrainingLapRecord> entries = session(circuit.get()).ranking().entries();
    return entries.isEmpty() ? OptionalLong.empty() : OptionalLong.of(entries.get(0).durationMillis());
  }

  public TrainingHallOfFame ranking() { return session(selected).ranking(); }
  public boolean isEmpty() { return ranking().isEmpty(); }
  public boolean writable() { return session(selected).writable(); }
  public String message() { return session(selected).message(); }

  /** True when the current circuit has a storage/read/write problem rather than an empty table. */
  public boolean hasError() { return !writable() || !message().isBlank(); }

  /** The entry highlighted after the most recent save for the selected circuit, if any. */
  public String registeredId() { return registeredIds.get(selected.trackId()); }

  /** A candidate and the circuit that produced it; independent of the currently selected circuit. */
  public Optional<PendingRecord> pending() {
    for (CircuitDescriptor circuit : catalog.circuits()) {
      TrainingHallOfFameSession session = sessions.get(circuit.trackId());
      if (session == null) continue;
      Optional<TrainingLapRecord> record = session.pending();
      if (record.isPresent()) return Optional.of(new PendingRecord(circuit, record.get()));
    }
    return Optional.empty();
  }

  public boolean editingInitials() { return pending().isPresent(); }

  /**
   * Captures a completed lap only into the circuit that owns {@code trackId}. Unknown tracks are
   * rejected instead of being written into the fallback circuit.
   */
  /** Compatibility overload: captures without a known car (unknown-car record). */
  public boolean captureBestCompletedLap(String trackId, int completedLaps, double bestSeconds) {
    return captureBestCompletedLap(trackId, completedLaps, bestSeconds, null);
  }

  /**
   * Captures a completed lap only into the circuit that owns {@code trackId}, freezing the race
   * entry {@code carId} onto the pending candidate (OVE-177). The candidate (car included) stays
   * bound to its origin circuit across later selection changes and is only confirmed there.
   */
  public boolean captureBestCompletedLap(String trackId, int completedLaps, double bestSeconds,
      String carId) {
    Optional<CircuitDescriptor> circuit = catalog.findByTrackId(trackId);
    if (circuit.isEmpty()) return false;
    CircuitDescriptor origin = circuit.get();
    selected = origin;
    return session(origin).captureBestCompletedLap(completedLaps, bestSeconds, carId);
  }

  /**
   * Confirms the pending record in the circuit that produced it, regardless of later navigation.
   * The invalidated session is reloaded on the next entry, outside the render path.
   */
  public boolean confirmPending(String initials) {
    PendingRecord pending = pending().orElse(null);
    if (pending == null) return false;
    TrainingHallOfFameSession session = sessions.get(pending.circuit().trackId());
    if (session == null || !session.confirm(initials)) return false;
    registeredIds.put(pending.circuit().trackId(), session.registeredId());
    selected = pending.circuit();
    savedSessionNeedsReload = true;
    return true;
  }

  /** Explicit cache invalidation for the saved circuit; called at a screen transition, not render. */
  public void reloadAfterSave() {
    if (!savedSessionNeedsReload) return;
    savedSessionNeedsReload = false;
    sessions.remove(selected.trackId());
  }

  private TrainingHallOfFameSession session(CircuitDescriptor circuit) {
    return sessions.computeIfAbsent(circuit.trackId(), trackId -> {
      TrainingHallOfFameSession session = new TrainingHallOfFameSession(repository, trackId);
      session.load();
      return session;
    });
  }

  public record PendingRecord(CircuitDescriptor circuit, TrainingLapRecord record) {}
}
