package com.davidpe.overdriverally.application.race;

import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.function.Consumer;

/**
 * Training-only lap coordinator for trainer messages (OVE-171).
 *
 * <p>This application class owns the lap classification rules and the in-memory references they
 * need; it has no rendering or LibGDX dependency. The caller observes the authoritative lap
 * counter (typically once per frame) and this coordinator processes each newly counted valid lap
 * exactly once, however many frames observe the same counter value. A qualifying announcement is
 * delivered as plain text to the supplied sink — in production the generic notification card — so
 * the card itself stays reusable for arbitrary messages and knows nothing about laps.
 *
 * <p>Rules, comparing lap times rounded to whole milliseconds against the previous values:
 *
 * <ul>
 *   <li>the first valid lap of a session only sets the session best/worst reference and is
 *       congratulated only when it strictly beats a track record that already existed;
 *   <li>{@code TRACK RECORD} strictly beats the best persisted record of the active circuit,
 *       captured by the caller before any classification update; when no record exists the first
 *       lap establishes the in-memory reference silently instead of announcing a beaten record;
 *   <li>otherwise {@code BEST} strictly improves the previous session best and {@code WORST}
 *       strictly exceeds the previous session worst; ties and invalid attempts announce nothing;
 *   <li>priority is TRACK RECORD &gt; BEST &gt; WORST, at most one message per lap, and after a
 *       track-record announcement the in-memory reference moves to the new time so a later lap
 *       that only beats the old record is not announced again.
 * </ul>
 *
 * <p>Invalid attempts never increment the completed-lap counter in {@code domain.race.LapTimer},
 * so they can never announce here. Callers observe per frame: if the counter were ever seen to
 * jump by more than one (impossible for a lap-length interval within one clamped frame), only the
 * latest last-lap value — the only one the timer still exposes — is processed, once.
 */
public final class TrainingNotificationCoordinator {

  /** Which rule produced an announcement. */
  public enum Kind {
    TRACK_RECORD,
    SESSION_BEST,
    SESSION_WORST
  }

  /** One delivered announcement: its rule, exact message text and lap time in whole milliseconds. */
  public record Announcement(Kind kind, String message, long durationMillis) {}

  public static final String TRACK_RECORD_MESSAGE = "New track record! Outstanding driving!";
  public static final String SESSION_BEST_MESSAGE = "New session best! Great line. Keep it up!";
  public static final String SESSION_WORST_MESSAGE =
      "That was our slowest lap. Focus on the exits. We need more pace.";

  private final Consumer<String> messageSink;
  private OptionalLong trackRecordMillis;
  private long sessionBestMillis;
  private long sessionWorstMillis;
  private boolean hasSessionReference;
  private int processedCompletedLaps;

  /**
   * @param trackRecordMillis best persisted lap of the active circuit, captured before this
   *     session can update any classification; empty when no record exists yet
   * @param messageSink receives the exact announcement text, once per announced lap
   */
  public TrainingNotificationCoordinator(OptionalLong trackRecordMillis, Consumer<String> messageSink) {
    this.trackRecordMillis = Objects.requireNonNull(trackRecordMillis, "trackRecordMillis");
    this.messageSink = Objects.requireNonNull(messageSink, "messageSink");
  }

  /**
   * Observes the lap timer once. Returns the announcement when this observation is the first one
   * for a newly counted valid lap and a rule fires; repeated frames with the same counter, ties,
   * invalid attempts and unremarkable laps return empty and deliver nothing.
   */
  public Optional<Announcement> observeCompletedLaps(int completedLaps, double lastLapSeconds,
      boolean lastLapInvalid) {
    if (completedLaps <= processedCompletedLaps || completedLaps < 1) {
      return Optional.empty();
    }
    processedCompletedLaps = completedLaps;
    if (lastLapInvalid || !Double.isFinite(lastLapSeconds) || lastLapSeconds <= 0d) {
      return Optional.empty();
    }
    long millis = Math.round(lastLapSeconds * 1000d);
    if (millis <= 0L) {
      return Optional.empty();
    }
    return classify(millis);
  }

  private Optional<Announcement> classify(long millis) {
    boolean beatsTrackRecord = trackRecordMillis.isPresent() && millis < trackRecordMillis.getAsLong();
    Announcement announcement = null;
    if (beatsTrackRecord) {
      announcement = new Announcement(Kind.TRACK_RECORD, TRACK_RECORD_MESSAGE, millis);
    } else if (hasSessionReference && millis < sessionBestMillis) {
      announcement = new Announcement(Kind.SESSION_BEST, SESSION_BEST_MESSAGE, millis);
    } else if (hasSessionReference && millis > sessionWorstMillis) {
      announcement = new Announcement(Kind.SESSION_WORST, SESSION_WORST_MESSAGE, millis);
    }

    if (!hasSessionReference) {
      sessionBestMillis = millis;
      sessionWorstMillis = millis;
      hasSessionReference = true;
    } else {
      sessionBestMillis = Math.min(sessionBestMillis, millis);
      sessionWorstMillis = Math.max(sessionWorstMillis, millis);
    }
    if (beatsTrackRecord || trackRecordMillis.isEmpty()) {
      // After an announcement the reference is the new time, so laps that merely beat the old
      // record are not re-announced. With no prior record the first lap establishes the
      // reference silently (announcement stays null for that establishment alone).
      trackRecordMillis = OptionalLong.of(millis);
    }

    if (announcement != null) {
      messageSink.accept(announcement.message());
    }
    return Optional.ofNullable(announcement);
  }

  /**
   * Restarts session best/worst, the processed-lap deduplication and the track reference — for a
   * session reset or a circuit change, where the caller supplies the new circuit's reference.
   * Records nothing and delivers nothing.
   */
  public void reset(OptionalLong trackRecordMillis) {
    this.trackRecordMillis = Objects.requireNonNull(trackRecordMillis, "trackRecordMillis");
    hasSessionReference = false;
    sessionBestMillis = 0L;
    sessionWorstMillis = 0L;
    processedCompletedLaps = 0;
  }

  /** Current in-memory track reference (persisted value, or the latest announced/established time). */
  public OptionalLong trackRecordMillis() {
    return trackRecordMillis;
  }

  /** Best valid lap of this session so far, in whole milliseconds; empty before the first lap. */
  public OptionalLong sessionBestMillis() {
    return hasSessionReference ? OptionalLong.of(sessionBestMillis) : OptionalLong.empty();
  }

  /** Worst valid lap of this session so far, in whole milliseconds; empty before the first lap. */
  public OptionalLong sessionWorstMillis() {
    return hasSessionReference ? OptionalLong.of(sessionWorstMillis) : OptionalLong.empty();
  }

  /** Number of distinct completed-lap counter values already processed. */
  public int processedCompletedLaps() {
    return processedCompletedLaps;
  }
}
