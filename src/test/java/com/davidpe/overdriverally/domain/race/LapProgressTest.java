package com.davidpe.overdriverally.domain.race;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class LapProgressTest {
  @Test void trainingHasNoFixedLapTargetAndRaceKeepsItsConfiguredTarget() {
    assertEquals(new LapProgress(0, 0), LapProgress.training(0));
    assertEquals(new LapProgress(1, 1), LapProgress.training(1));
    assertEquals(new LapProgress(3, 3), LapProgress.training(3));
    assertEquals(new LapProgress(42, 42), LapProgress.training(42));
    assertEquals(new LapProgress(0, 5), LapProgress.race(0, 5));
    assertEquals(new LapProgress(3, 5), LapProgress.race(3, 5));
    assertEquals(new LapProgress(5, 5), LapProgress.race(5, 5));
    assertThrows(IllegalArgumentException.class, () -> LapProgress.race(0, 0));
    assertThrows(IllegalArgumentException.class, () -> LapProgress.race(6, 5));
    assertThrows(IllegalArgumentException.class, () -> LapProgress.training(-1));
  }
}
