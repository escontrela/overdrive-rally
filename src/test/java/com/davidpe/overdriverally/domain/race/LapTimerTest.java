package com.davidpe.overdriverally.domain.race;

import static org.junit.jupiter.api.Assertions.*;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import org.junit.jupiter.api.Test;

class LapTimerTest {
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
    OvalLapTracker tracker = new OvalLapTracker(TrackDefinition.FIRST_CIRCUIT);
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
    OvalLapTracker tracker = new OvalLapTracker(TrackDefinition.FIRST_CIRCUIT);
    tracker.step(450, -1, 450, 1, 1); // start timing
    tracker.step(1, 1700, -1, 1700, 1); // outside the top kerb
    tracker.step(-650, 1, -650, -1, 1); // outside the left straight
    tracker.step(-1, -1700, 1, -1700, 1); // outside the bottom kerb
    tracker.step(450, -1, 450, 1, 1);
    assertEquals(1, tracker.timer().completedLaps());
    assertEquals(4, tracker.timer().lastSeconds(), 1e-9);
  }
}
