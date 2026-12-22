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

    var parked = withRival.trainingRivalSnapshot();
    float parkedX = parked.x();
    float parkedY = parked.y();
    float maxParkedDrift = 0f;
    int stoppedTicks = 0;
    for (int tick = 0; tick < 1_200; tick++) {
      baseline.step(DrivingActions.neutral(), STEP);
      withRival.step(DrivingActions.neutral(), STEP);
      var snapshot = withRival.trainingRivalSnapshot();
      float speed = (float) Math.hypot(snapshot.velocityX(), snapshot.velocityY());
      maxParkedDrift = Math.max(maxParkedDrift,
          (float) Math.hypot(snapshot.x() - parkedX, snapshot.y() - parkedY));
      assertFalse(snapshot.reverseEngaged(), "parked rival must never select reverse");
      assertTrue(TrackDefinition.FIRST_CIRCUIT.pitLane().isDrivable(snapshot.x(), snapshot.y()),
          "parked rival must remain inside the pit lane");
      if (speed <= 0.5f) stoppedTicks++;
      assertEquals(baseline.astra().snapshot(), withRival.astra().snapshot(),
          "parked rival must not move the player's car");
      assertEquals(baseline.lapTimer().currentSeconds(), withRival.lapTimer().currentSeconds(),
          "rival parking must not change the player's clock");
    }
    assertTrue(stoppedTicks >= 1_080,
        "rival must stay stopped for at least 9 of the 10 parking seconds");
    // BOXED starts below 18 world units/s; 20 units allows the short handbrake settling roll
    // while staying below one car width, so it cannot hide a reverse drift down the pit lane.
    assertTrue(maxParkedDrift <= 20f,
        "parking may settle residual speed but must not drift more than 20 world units");
    assertNull(baseline.trainingRivalSnapshot());
    assertNull(baseline.trainingRivalLapTelemetry());

    withRival.setTrainingRivalEnabled(false);
    assertNull(withRival.trainingRivalSnapshot());
    assertNull(withRival.trainingRivalLapTelemetry());
    assertFalse(withRival.trainingRivalEnabled());
  }
}
