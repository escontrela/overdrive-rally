package com.davidpe.overdriverally.domain.player;

import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

class AstraHighSpeedRecoveryTest {
  private static final float DT = DrivingTuning.SIMULATION_STEP_SECONDS;

  @Test
  void fastSteeringPulseRecoversWithoutGrowingSideslip() {
    for (float direction : new float[] {-1f, 1f}) {
      Astra car = new Astra(0f, 0f);
      car.setVelocity(0f, 850f);
      for (int i = 0; i < 24; i++) {
        car.advance(new DrivingActions(0.5f, 0f, direction * 0.3f, false), DT);
      }
      float peakSlip = 0f;
      for (int i = 0; i < 180; i++) {
        car.advance(new DrivingActions(0.5f, 0f, 0f, false), DT);
        peakSlip = Math.max(peakSlip, Math.abs(car.slipAngle()));
      }
      System.out.println("fast recovery peak=" + peakSlip + " end=" + car.slipAngle()
          + " yaw=" + car.yawRateRadPerSecond());
      assertTrue(peakSlip < 8f, "small correction must not initiate a drift: " + peakSlip);
      assertTrue(Math.abs(car.slipAngle()) < 2f, "recover straight running");
      assertTrue(Math.abs(car.yawRateRadPerSecond()) < 0.1f, "yaw settles");
    }
  }
  @Test
  void fastHandbrakeCanStillInitiateDrift() {
    Astra car = new Astra(0f, 0f);
    car.setVelocity(0f, 800f);
    float peakSlip = 0f;
    for (int i = 0; i < 120; i++) {
      car.advance(new DrivingActions(1f, 0f, 1f, true), DT);
      peakSlip = Math.max(peakSlip, Math.abs(car.slipAngle()));
    }
    assertTrue(peakSlip > 15f, "handbrake must still break rear grip: " + peakSlip);
  }
}
