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
  @Test
  void countersteerChangesYawAgainstAnEstablishedSlide() {
    for (float direction : new float[] {-1f, 1f}) {
      Astra counter = drifting(direction);
      Astra held = drifting(direction);
      float initialSlip = Math.abs(counter.slipAngle());
      for (int i = 0; i < 36; i++) {
        counter.advance(new DrivingActions(0.7f, 0f, -direction * 0.6f, false), DT);
        held.advance(new DrivingActions(0.7f, 0f, direction * 0.6f, false), DT);
      }
      assertTrue(initialSlip > 10f, "visible drift on curve entry");
      assertTrue(direction * counter.yawRateRadPerSecond()
          < direction * held.yawRateRadPerSecond(), "countersteer must oppose corner yaw");
      assertTrue(Float.isFinite(counter.slipAngle()), "finite slide state");
    }
  }

  private static Astra drifting(float direction) {
    Astra car = new Astra(0f, 0f);
    car.setVelocity(0f, 300f);
    for (int i = 0; i < 60; i++) {
      car.advance(new DrivingActions(1f, 0f, direction, false), DT);
    }
    for (int i = 0; i < 72; i++) {
      car.advance(new DrivingActions(1f, 0f, direction, true), DT);
    }
    return car;
  }
}
