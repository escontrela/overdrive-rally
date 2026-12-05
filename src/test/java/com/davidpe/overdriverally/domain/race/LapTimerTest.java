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
  }

}
