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
  void trackSessionRivalLeavesPitCompletesLapAndReturnsWithoutChangingPlayer() {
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

    assertEquals("EXITING_BOXES", withRival.trainingRivalStintState());
    boolean exited = false;
    boolean returned = false;
    for (int tick = 0; tick < 90_000
        && !"BOXED".equals(withRival.trainingRivalStintState()); tick++) {
      baseline.step(DrivingActions.neutral(), STEP);
      withRival.step(DrivingActions.neutral(), STEP);
      String phase = withRival.trainingRivalStintState();
      exited |= "ON_TRACK".equals(phase) || "RETURNING_TO_BOXES".equals(phase)
          || "BOXED".equals(phase);
      returned |= "RETURNING_TO_BOXES".equals(phase) || "BOXED".equals(phase);
      assertEquals(baseline.astra().snapshot(), withRival.astra().snapshot(),
          "rival must not drive or move the player's car");
      assertEquals(baseline.lapTimer().currentSeconds(), withRival.lapTimer().currentSeconds(),
          "rival timing must not advance the player's clock");
      assertEquals(baseline.lapTimer().completedLaps(), withRival.lapTimer().completedLaps());
    }

    var telemetry = withRival.trainingRivalLapTelemetry();
    assertEquals(1, telemetry.completedLaps(), "rival must pass the ordered gates and finish");
    assertTrue(telemetry.lastSeconds() > 0d);
    assertTrue(exited, "rival must leave the pit access");
    assertTrue(returned, "rival must take the pit access back");
    assertEquals("BOXED", withRival.trainingRivalStintState());
    assertNull(baseline.trainingRivalSnapshot());
    assertNull(baseline.trainingRivalLapTelemetry());

    withRival.setTrainingRivalEnabled(false);
    assertNull(withRival.trainingRivalSnapshot());
    assertNull(withRival.trainingRivalLapTelemetry());
    assertFalse(withRival.trainingRivalEnabled());
  }
}
