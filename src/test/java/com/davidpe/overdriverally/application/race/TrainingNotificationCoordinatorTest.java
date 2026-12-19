package com.davidpe.overdriverally.application.race;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.application.race.TrainingNotificationCoordinator.Announcement;
import com.davidpe.overdriverally.application.race.TrainingNotificationCoordinator.Kind;
import com.davidpe.overdriverally.infrastructure.gdx.ui.NotificationCardState;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;

/**
 * OVE-171 Training lap rules: first lap, strict session best/worst, ties, invalid attempts,
 * track-record priority and reference updates, per-frame deduplication, reset, and delivery to
 * the generic notification control (including replacement mid-typing and pause/modal freeze).
 */
class TrainingNotificationCoordinatorTest {

  private static final double LAP = 60.0; // seconds; millis are rounded from these values

  private static TrainingNotificationCoordinator coordinator(OptionalLong trackRecord,
      List<String> delivered) {
    return new TrainingNotificationCoordinator(trackRecord, delivered::add);
  }

  /** Simulates one lap completion observed on a frame, plus many repeated frames of the same counter. */
  private static Optional<Announcement> observe(TrainingNotificationCoordinator coordinator,
      int completed, double seconds) {
    Optional<Announcement> result = coordinator.observeCompletedLaps(completed, seconds, false);
    for (int frame = 0; frame < 119; frame++) {
      assertTrue(coordinator.observeCompletedLaps(completed, seconds, false).isEmpty(),
          "the same counter value observed again must never reprocess the lap");
    }
    return result;
  }

  @Test
  void firstLapOnlySetsTheReferenceWhenNoTrackRecordExists() {
    List<String> delivered = new ArrayList<>();
    TrainingNotificationCoordinator coordinator = coordinator(OptionalLong.empty(), delivered);

    assertTrue(observe(coordinator, 1, LAP).isEmpty(),
        "first lap with no prior record establishes the reference silently");
    assertEquals(List.of(), delivered);
    assertEquals(OptionalLong.of(60_000), coordinator.sessionBestMillis());
    assertEquals(OptionalLong.of(60_000), coordinator.sessionWorstMillis());
    assertEquals(OptionalLong.of(60_000), coordinator.trackRecordMillis(),
        "the first lap establishes the in-memory track reference");

    // With the reference established, a strictly faster lap beats it (priority over BEST);
    // the establishment itself above was the only silent step.
    Optional<Announcement> faster = observe(coordinator, 2, 59.000);
    assertEquals(Kind.TRACK_RECORD, faster.orElseThrow().kind());
    assertEquals(OptionalLong.of(59_000), coordinator.trackRecordMillis());
  }

  @Test
  void firstLapIsCongratulatedOnlyWhenItBeatsAnExistingTrackRecord() {
    List<String> delivered = new ArrayList<>();
    TrainingNotificationCoordinator slower = coordinator(OptionalLong.of(61_000), delivered);
    Optional<Announcement> beaten = observe(slower, 1, LAP);
    assertEquals(Kind.TRACK_RECORD, beaten.orElseThrow().kind());
    assertEquals(TrainingNotificationCoordinator.TRACK_RECORD_MESSAGE, beaten.orElseThrow().message());
    assertEquals(List.of(TrainingNotificationCoordinator.TRACK_RECORD_MESSAGE), delivered);

    List<String> missed = new ArrayList<>();
    TrainingNotificationCoordinator fasterRecord = coordinator(OptionalLong.of(59_000), missed);
    assertTrue(observe(fasterRecord, 1, LAP).isEmpty(),
        "a first lap that does not beat the existing record says nothing");
    assertEquals(List.of(), missed);
  }

  @Test
  void sessionBestAndWorstAreStrictAndMiddleAndTieLapsStaySilent() {
    List<String> delivered = new ArrayList<>();
    // A fast persisted record (55s) keeps the track rule out of these laps, isolating BEST/WORST.
    TrainingNotificationCoordinator coordinator = coordinator(OptionalLong.of(55_000), delivered);
    observe(coordinator, 1, 62.000); // reference: best = worst = 62s

    Optional<Announcement> best = observe(coordinator, 2, 61.000);
    assertEquals(Kind.SESSION_BEST, best.orElseThrow().kind());
    assertEquals("New session best! Great line. Keep it up!", best.orElseThrow().message());

    assertTrue(observe(coordinator, 3, 61.000).isEmpty(), "a tie with the session best is silent");
    assertTrue(observe(coordinator, 4, 61.500).isEmpty(), "a middle lap is silent");

    Optional<Announcement> worst = observe(coordinator, 5, 63.000);
    assertEquals(Kind.SESSION_WORST, worst.orElseThrow().kind());
    assertEquals("That was our slowest lap. Focus on the exits. We need more pace.",
        worst.orElseThrow().message(), "the worst lap stays serious but respectful");
    assertTrue(observe(coordinator, 6, 63.000).isEmpty(), "a tie with the session worst is silent");
    assertEquals(2, delivered.size());
  }

  @Test
  void comparisonUsesRoundedMilliseconds() {
    List<String> delivered = new ArrayList<>();
    TrainingNotificationCoordinator coordinator = coordinator(OptionalLong.of(50_000), delivered);
    observe(coordinator, 1, 60.0004); // rounds to 60000 ms
    assertTrue(observe(coordinator, 2, 60.00049).isEmpty(),
        "sub-millisecond differences that round to a tie announce nothing");
    Optional<Announcement> best = observe(coordinator, 3, 59.9996); // rounds to 60000? no: 59999.6 -> 60000
    assertTrue(best.isEmpty(), "59999.6ms rounds to 60000ms, still a tie");
    best = observe(coordinator, 4, 59.9994); // rounds to 59999 ms, strictly faster
    assertEquals(Kind.SESSION_BEST, best.orElseThrow().kind());
    assertEquals(59_999, best.orElseThrow().durationMillis());
  }

  @Test
  void trackRecordHasPriorityAndTheReferenceMovesAfterAnnouncement() {
    List<String> delivered = new ArrayList<>();
    TrainingNotificationCoordinator coordinator = coordinator(OptionalLong.of(62_000), delivered);
    observe(coordinator, 1, 63.000); // slower than the record: reference only

    Optional<Announcement> record = observe(coordinator, 2, 61.000);
    assertEquals(Kind.TRACK_RECORD, record.orElseThrow().kind(),
        "beating the record also beats the session best; the record wins");
    assertEquals(OptionalLong.of(61_000), coordinator.trackRecordMillis());

    // 61.500 beats the OLD record (62s) but not the new one (61s), nor the session best: silent.
    assertTrue(observe(coordinator, 3, 61.500).isEmpty(),
        "no repeated record announcement for times below the old record but above the new one");

    Optional<Announcement> again = observe(coordinator, 4, 60.500);
    assertEquals(Kind.TRACK_RECORD, again.orElseThrow().kind(),
        "a strictly faster lap than the updated reference announces again");
    assertEquals(2, delivered.size());
  }

  @Test
  void invalidAttemptsNeverAnnounceAndDoNotConsumeTheNextValidLap() {
    List<String> delivered = new ArrayList<>();
    TrainingNotificationCoordinator coordinator = coordinator(OptionalLong.of(50_000), delivered);
    // Invalid attempt before any valid lap: counter stays 0, timer flags ERROR.
    assertTrue(coordinator.observeCompletedLaps(0, Double.NaN, true).isEmpty());
    observe(coordinator, 1, 62.000);

    // Invalid attempt: completed laps unchanged, last lap flagged invalid — observed for frames.
    for (int frame = 0; frame < 60; frame++) {
      assertTrue(coordinator.observeCompletedLaps(1, 62.000, true).isEmpty());
    }
    assertEquals(List.of(), delivered);
    assertEquals(OptionalLong.of(62_000), coordinator.sessionBestMillis(),
        "the invalid attempt must not become a session reference");

    Optional<Announcement> best = observe(coordinator, 2, 61.000);
    assertEquals(Kind.SESSION_BEST, best.orElseThrow().kind(),
        "the next valid lap is still processed exactly once");
  }

  @Test
  void resetClearsSessionReferencesDeduplicationAndTrackReference() {
    List<String> delivered = new ArrayList<>();
    TrainingNotificationCoordinator coordinator = coordinator(OptionalLong.of(70_000), delivered);
    observe(coordinator, 1, 62.000); // track record vs 70s
    observe(coordinator, 2, 63.000); // worst

    coordinator.reset(OptionalLong.of(80_000));
    assertEquals(OptionalLong.of(80_000), coordinator.trackRecordMillis());
    assertTrue(coordinator.sessionBestMillis().isEmpty());
    assertTrue(coordinator.sessionWorstMillis().isEmpty());
    assertEquals(0, coordinator.processedCompletedLaps());

    delivered.clear();
    assertTrue(observe(coordinator, 1, 85.000).isEmpty(),
        "after a reset the first lap is a reference again (and does not beat the new record)");
    Optional<Announcement> best = observe(coordinator, 2, 84.000);
    assertEquals(Kind.SESSION_BEST, best.orElseThrow().kind());
  }

  @Test
  void coordinatorDeliversIntoTheGenericControlIncludingMidTypingReplacementAndFreeze() {
    NotificationCardState cardState = new NotificationCardState();
    TrainingNotificationCoordinator coordinator =
        new TrainingNotificationCoordinator(OptionalLong.of(50_000), cardState::show);
    observe(coordinator, 1, 62.000);
    observe(coordinator, 2, 61.000); // BEST delivered to the generic control
    assertTrue(cardState.isVisible());
    assertEquals(TrainingNotificationCoordinator.SESSION_BEST_MESSAGE, cardState.message());

    cardState.update(1f, true); // typing in progress
    assertEquals(30, cardState.visibleCodePoints());

    observe(coordinator, 3, 64.000); // WORST arrives mid-typing: replaces, no queue
    assertEquals(TrainingNotificationCoordinator.SESSION_WORST_MESSAGE, cardState.message());
    assertEquals(0, cardState.visibleCodePoints(), "replacement restarts the typewriter");

    cardState.update(5f, false); // modal/pause freeze: nothing is lost
    assertTrue(cardState.isVisible());
    assertEquals(0, cardState.visibleCodePoints());
    cardState.update(1f, true);
    assertEquals(30, cardState.visibleCodePoints(), "typing resumes after the freeze");
  }
}
