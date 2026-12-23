package com.davidpe.overdriverally.infrastructure.gdx.screen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;

class TrainingSummaryScreenTest {
  @Test void pagesCoverZeroOneAndManyLaps() {
    assertEquals(1, TrainingSummaryScreen.pageCount(0));
    assertEquals(1, TrainingSummaryScreen.pageCount(1));
    assertEquals(1, TrainingSummaryScreen.pageCount(6));
    assertEquals(2, TrainingSummaryScreen.pageCount(7));
    assertEquals(5, TrainingSummaryScreen.pageCount(30));
  }

  @Test void displayUsesMillisecondTimesAndNoFakeSector() {
    assertEquals("1:05.124", TrainingSummaryScreen.format(65.124));
    assertEquals("1:00.000", TrainingSummaryScreen.format(59.9998));
    assertEquals("--", TrainingSummaryScreen.format(Double.NaN));
  }
}
