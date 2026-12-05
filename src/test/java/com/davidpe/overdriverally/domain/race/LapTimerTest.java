package com.davidpe.overdriverally.domain.race;

import static org.junit.jupiter.api.Assertions.*;
import com.davidpe.overdriverally.domain.track.FinishLine;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import org.junit.jupiter.api.Test;

class LapTimerTest {
  /**
   * OVE-68 replaces the oval lap tracker. Until then, keep exercising its mechanics with the old
   * right-straight finish line on a synthetic definition; the tracker only reads finishLine().
   */
  private static OvalLapTracker legacyOvalTracker() {
    FinishLine finish = new FinishLine(new TrackPoint(370f, 0f), new TrackPoint(530f, 0f),
        new TrackPoint(0f, 1f));
    TrackDefinition definition = new TrackDefinition("legacy-oval", PracticeTrack.FIRST_CIRCUIT,
        TrackDefinition.FIRST_CIRCUIT.spawn(), finish);
    return new OvalLapTracker(definition);
  }

  @Test void startsAtFirstCrossingAndKeepsBestAcrossSlowerLaps() {
    LapTimer timer = new LapTimer();
    timer.advance(10);
    assertEquals(0, timer.currentSeconds());
    timer.crossStartFinish();
    timer.advance(65.123);
    timer.crossStartFinish();
    assertEquals(65.123, timer.lastSeconds(), 1e-9);
    assertEquals(0, timer.currentSeconds());
    timer.advance(70);
    timer.crossStartFinish();
    assertEquals(65.123, timer.bestSeconds(), 1e-9);
    assertEquals(70, timer.lastSeconds());
    assertEquals(2, timer.completedLaps());
  }

  @Test void finishOscillationCannotCreateALapAndCrossingTimeIsSplit() {
    OvalLapTracker tracker = legacyOvalTracker();
    tracker.step(450, -1, 450, 1, 1);
    assertEquals(0.5, tracker.timer().currentSeconds(), 1e-9);
    tracker.step(450, 1, 450, -1, 1);
    tracker.step(450, -1, 450, 1, 1);
    assertEquals(0, tracker.timer().completedLaps());
    tracker.step(1, 1350, -1, 1350, 1);
    tracker.step(-450, 1, -450, -1, 1);
    tracker.step(-1, -1350, 1, -1350, 1);
    tracker.step(450, -1, 450, 1, 1);
    assertEquals(1, tracker.timer().completedLaps());
    assertEquals(6, tracker.timer().lastSeconds(), 1e-9);
    assertEquals(0.5, tracker.timer().currentSeconds(), 1e-9);
  }

  @Test void offTrackCurveExcursionsStillCountOneCompletedCircuit() {
    OvalLapTracker tracker = legacyOvalTracker();
    tracker.step(450, -1, 450, 1, 1); // start timing
    tracker.step(1, 1700, -1, 1700, 1); // outside the top kerb
    tracker.step(-650, 1, -650, -1, 1); // outside the left straight
    tracker.step(-1, -1700, 1, -1700, 1); // outside the bottom kerb
    tracker.step(450, -1, 450, 1, 1);
    assertEquals(1, tracker.timer().completedLaps());
    assertEquals(4, tracker.timer().lastSeconds(), 1e-9);
  }
}
