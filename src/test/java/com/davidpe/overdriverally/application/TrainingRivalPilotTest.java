package com.davidpe.overdriverally.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import org.junit.jupiter.api.Test;

class TrainingRivalPilotTest {
  private static final double STEP = 1.0 / 120.0;

  @Test
  void trackSessionRivalCompletesLapWithoutChangingPlayerOrPlayerClock() {
    var baseline = new TrackSession(TrackDefinition.FIRST_CIRCUIT);
    var withRival = new TrackSession(TrackDefinition.FIRST_CIRCUIT);
    assertFalse(withRival.trainingRivalEnabled());
    assertNull(withRival.trainingRivalSnapshot());
    assertNull(withRival.trainingRivalLapTelemetry());

    withRival.setTrainingRivalEnabled(true);
    var rivalSpawn = withRival.trainingRivalSnapshot();
    var initialRivalTelemetry = withRival.trainingRivalLapTelemetry();
    assertNotNull(rivalSpawn);
    assertNotNull(initialRivalTelemetry);
    assertEquals(0, initialRivalTelemetry.completedLaps());
    assertTrue(withRival.trainingRivalEnabled());

    for (int tick = 0; tick < 60_000
        && withRival.trainingRivalLapTelemetry().completedLaps() == 0; tick++) {
      baseline.step(DrivingActions.neutral(), STEP);
      withRival.step(DrivingActions.neutral(), STEP);
      assertEquals(baseline.astra().snapshot(), withRival.astra().snapshot(),
          "rival must not drive or move the player's car");
      assertEquals(baseline.lapTimer().currentSeconds(), withRival.lapTimer().currentSeconds(),
          "rival timing must not advance the player's clock");
      assertEquals(baseline.lapTimer().completedLaps(), withRival.lapTimer().completedLaps());
    }

    var telemetry = withRival.trainingRivalLapTelemetry();
    assertEquals(1, telemetry.completedLaps(), "rival must pass the ordered gates and finish");
    assertTrue(telemetry.lastSeconds() > 0d);
    assertNull(baseline.trainingRivalSnapshot());
    assertNull(baseline.trainingRivalLapTelemetry());

    withRival.setTrainingRivalEnabled(false);
    assertNull(withRival.trainingRivalSnapshot());
    assertNull(withRival.trainingRivalLapTelemetry());
    assertFalse(withRival.trainingRivalEnabled());
  }
}
