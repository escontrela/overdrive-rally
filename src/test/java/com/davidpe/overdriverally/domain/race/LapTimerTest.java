package com.davidpe.overdriverally.domain.race;

import static org.junit.jupiter.api.Assertions.*;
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
    assertFalse(timer.lastLapInvalid());
  }

  @Test void invalidLapKeepsValidTimesAndRestartsCurrentUntilAValidLapClearsIt() {
    LapTimer timer = new LapTimer();
    timer.crossStartFinish();
    timer.advance(12.5);
    timer.crossStartFinish();
    double lastValid = timer.lastSeconds();
    double bestValid = timer.bestSeconds();

    timer.advance(4.0);
    timer.invalidateLap();

    assertTrue(timer.running(), "the next lap starts immediately");
    assertEquals(0.0, timer.currentSeconds());
    assertTrue(timer.lastLapInvalid());
    assertEquals(lastValid, timer.lastSeconds(), 0.0, "ERROR does not overwrite the valid LAST");
    assertEquals(bestValid, timer.bestSeconds(), 0.0, "ERROR does not overwrite BEST");
    assertEquals(1, timer.completedLaps(), "invalid attempts do not count as completed laps");

    timer.advance(9.0);
    timer.crossStartFinish();

    assertFalse(timer.lastLapInvalid(), "a later valid lap clears ERROR");
    assertEquals(9.0, timer.lastSeconds(), 1e-9);
    assertEquals(9.0, timer.bestSeconds(), 1e-9);
    assertEquals(2, timer.completedLaps());
  }
}
