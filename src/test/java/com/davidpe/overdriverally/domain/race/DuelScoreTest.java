package com.davidpe.overdriverally.domain.race;

import static org.junit.jupiter.api.Assertions.*;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import org.junit.jupiter.api.Test;

class DuelScoreTest {
  private static final TrackDefinition DEFINITION = TrackDefinition.FIRST_CIRCUIT;
  private static final PracticeTrack TRACK = DEFINITION.track();
  private static final float LENGTH = TRACK.centerlineLength();

  private CheckpointLapTracker tracker() { return new CheckpointLapTracker(DEFINITION); }
  private void drive(CheckpointLapTracker tracker, float from, float distance, double seconds) {
    var previous = TRACK.pointAt(from);
    float advance = 0;
    while (advance < distance) {
      float next = Math.min(distance, advance + 8f);
      var point = TRACK.pointAt(from + next);
      tracker.step(previous.x(), previous.y(), point.x(), point.y(), seconds * (next - advance) / distance);
      previous = point;
      advance = next;
    }
  }

  private void nearFinish(CheckpointLapTracker tracker) {
    drive(tracker, LENGTH - 100, 100, 0.25);
    drive(tracker, 0, LENGTH - 2f, 60);
  }

  @Test void countdownDoesNotAdvanceTheStopwatches() {
    var score = new DuelScore(1);
    var a = tracker(); var b = tracker();
    assertEquals(3, score.countdownNumber());
    score.waitAtStart(2);
    assertTrue(score.starting()); assertEquals(1, score.countdownNumber());
    score.evaluate(a, b);
    assertNull(score.result());
    score.waitAtStart(1);
    assertFalse(score.starting());
    assertEquals(0, a.elapsedSessionSeconds());
    assertEquals(0, b.elapsedSessionSeconds());
  }

  @Test void sameTickChoosesActualCrossingRatherThanTrackerIterationOrder() {
    for (boolean rivalFirst : new boolean[] {false, true}) {
      var score = new DuelScore(1);
      score.waitAtStart(3);
      var a = tracker(); var b = tracker();
      nearFinish(a); nearFinish(b);
      double tick = 1.0 / 120;
      drive(a, LENGTH - 2f, rivalFirst ? 3f : 5f, tick);
      drive(b, LENGTH - 2f, rivalFirst ? 5f : 3f, tick);
      assertEquals(1, a.timer().completedLaps());
      assertEquals(1, b.timer().completedLaps());
      assertEquals(a.elapsedSessionSeconds(), b.elapsedSessionSeconds(), 1e-10);
      score.evaluate(a, b);
      assertEquals(rivalFirst ? DuelScore.Outcome.RIVAL : DuelScore.Outcome.PLAYER, score.result().outcome());
      assertEquals(Math.min(a.lastCompletionAt(), b.lastCompletionAt()), score.result().elapsedSeconds(), 1e-10);
    }
  }

  @Test void sameCrossingInstantTiesAndCompletionLatches() {
    var score = new DuelScore(1); score.waitAtStart(3);
    var a = tracker(); var b = tracker(); nearFinish(a); nearFinish(b);
    drive(a, LENGTH - 2f, 4, 1.0/120);
    drive(b, LENGTH - 2f, 4, 1.0/120);
    score.evaluate(a, b);
    var result = score.result();
    assertEquals(DuelScore.Outcome.TIE, result.outcome());
    score.evaluate(a,b);
    assertSame(result, score.abandon(a,b));
    score.reset();
    assertTrue(score.starting());
    assertNull(score.result());
  }

  @Test void anInvalidAttemptDoesNotWinOrEraseElapsedDuelTime() {
    var score = new DuelScore(1); score.waitAtStart(3);
    var a = tracker(); var b = tracker();
    drive(a, LENGTH - 100, 110, 0.5);
    assertTrue(a.timer().running());
    assertEquals(0, a.timer().completedLaps());
    // Jump to behind finish, without any ordered gates; then cross in the correct direction.
    drive(a, LENGTH - 100, 110, 0.5);
    assertTrue(a.timer().lastLapInvalid());
    score.evaluate(a,b);
    assertNull(score.result());
    assertEquals(1.0, a.elapsedSessionSeconds(), 1e-10);
    assertEquals(DuelScore.Outcome.ABANDONED, score.abandon(a,b).outcome());
  }

  @Test void firstFinisherDoesNotInventLoserTime() {
    var score = new DuelScore(1); score.waitAtStart(3);
    var a = tracker(); var b = tracker(); nearFinish(a);
    drive(a, LENGTH - 2, 4, 1.0/120);
    score.evaluate(a,b);
    assertEquals(DuelScore.Outcome.PLAYER, score.result().outcome());
    assertTrue(Double.isNaN(score.result().rivalFinishSeconds()));
  }
  @Test void rivalFirstIsLatchedEvenIfItCompletesExtraLapsWhileWaitingForPlayer() {
    var score = new DuelScore(1); score.waitAtStart(3);
    var a = tracker(); var b = tracker(); nearFinish(b);
    drive(b,LENGTH-2,4,1.0/120);
    double first = b.lastCompletionAt();
    score.evaluate(a,b);
    assertNull(score.result());
    assertEquals(first,score.rivalFinishSeconds());
    drive(b,2,LENGTH,65);
    assertEquals(2,b.timer().completedLaps());
    score.evaluate(a,b);
    assertNull(score.result());
    assertEquals(first,score.rivalFinishSeconds());
    a.step(0,0,0,0,90);
    nearFinish(a); drive(a,LENGTH-2,4,1.0/120);
    score.evaluate(a,b);
    assertEquals(DuelScore.Outcome.RIVAL,score.result().outcome());
    assertEquals(1,score.result().rivalLaps());
    assertEquals(first,score.result().rivalFinishSeconds());
    assertEquals(a.lastCompletionAt(),score.result().playerFinishSeconds());
  }

}
