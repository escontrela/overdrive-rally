package com.davidpe.overdriverally.application.race;

import static org.junit.jupiter.api.Assertions.*;

import com.davidpe.overdriverally.domain.race.CompletedLap;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class TrainingSessionSummaryTest {
  @Test void noLapHasNoMetrics() {
    var summary = new TrainingSessionSummary("MONZA", "ASTRA", List.of());
    assertTrue(summary.bestLap().isEmpty());
    assertTrue(summary.averageSeconds().isEmpty());
    assertTrue(summary.improvementSeconds().isEmpty());
  }

  @Test void immutableSnapshotAndMetricsUseOnlyValidLaps() {
    var laps = new ArrayList<>(List.of(new CompletedLap(1, 70, 20, 20, 30),
        new CompletedLap(2, 65, 20, 20, 25), new CompletedLap(3, 69, 20, 20, 29)));
    var summary = new TrainingSessionSummary("MONZA", "ASTRA", laps);
    laps.clear();
    assertEquals(3, summary.laps().size());
    assertEquals(2, summary.bestLap().orElseThrow().number());
    assertEquals(68, summary.averageSeconds().orElseThrow());
    assertEquals(5, summary.improvementSeconds().orElseThrow());
  }
}
