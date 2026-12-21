package com.davidpe.overdriverally.domain.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * OVE-17: longitudinal advance (acceleration, ceiling, coast vs brake, stable rest, priorities,
 * lateral preservation) and the documented semi-implicit Euler integration. Pure JUnit, no GL.
 */
class AstraAdvanceTest {

  private static final float EPS = 1e-3f;
  private static final float DT = DrivingTuning.SIMULATION_STEP_SECONDS;

  private static float neutralRearTractionStep() {
    return DrivingTuning.MAX_LATERAL_ACCEL
        * (1f - DrivingTuning.STATIC_FRONT_LOAD_FRACTION)
        * DrivingTuning.DRIVE_TRACTION_BUDGET_RATIO * DT;
  }

  private static DrivingActions throttle() {
    return new DrivingActions(1f, 0f, 0f, false);
  }

  private static DrivingActions brake() {
    return new DrivingActions(0f, 1f, 0f, false);
  }

  @Test
  void acceleratesProgressivelyTowardCeiling() {
    Astra astra = new Astra(0f, 0f); // heading 0: forward = +Y, right = +X
    astra.advance(throttle(), DT);
    // At launch the engine requests more than the neutral rear axle's longitudinal budget.
    // The excess spins the driven wheels instead of accelerating the body.
    float tractionStep = neutralRearTractionStep();
    assertEquals(tractionStep, astra.velocityY(), EPS);
    assertTrue(astra.velocityY() < DrivingTuning.ACCELERATION * DT,
        "launch is traction limited, not timer limited");
    assertTrue(astra.rearSlipRatio() > 0f, "excess demand appears as wheelspin");
    assertEquals(0f, astra.velocityX(), EPS);
    // semi-implicit Euler: position advances with the updated velocity
    assertEquals(astra.velocityY() * DT, astra.y(), EPS);

    for (int i = 0; i < 4_000; i++) {
      astra.advance(throttle(), DT);
    }
    assertEquals(DrivingTuning.MAX_ENGINE_SPEED, astra.longitudinalSpeed(), EPS);
    astra.advance(throttle(), DT);
    assertEquals(DrivingTuning.MAX_ENGINE_SPEED, astra.longitudinalSpeed(), EPS, "stays at ceiling");
  }

  @Test
  void reachesThe200KmhAsphaltCeilingThroughTheAutomaticTransmission() {
    Astra astra = new Astra(0f, 0f);
    for (int step = 0; step < 120 * 60 && astra.longitudinalSpeed() < DrivingTuning.MAX_ENGINE_SPEED;
        step++) {
      astra.advance(throttle(), DT);
    }

    assertEquals(DrivingTuning.MAX_ENGINE_SPEED, astra.longitudinalSpeed(), 0.5f);
    assertEquals(6, astra.engineSnapshot().gear(), "top speed must be reachable in sixth gear");
    assertEquals(EngineTransmission.LIMITER_RPM, astra.engineSnapshot().rpm(), 1f);
  }

  @Test
  void coastDeceleratesAndBrakeDeceleratesFaster() {
    Astra coasting = new Astra(0f, 0f);
    coasting.setVelocity(0f, 100f);
    coasting.advance(DrivingActions.neutral(), DT);
    assertEquals(100f - DrivingTuning.COAST_RESISTANCE * DT, coasting.velocityY(), EPS);

    Astra braking = new Astra(0f, 0f);
    braking.setVelocity(0f, 100f);
    braking.advance(brake(), DT);
    assertEquals(100f - DrivingTuning.SERVICE_BRAKE * DT, braking.velocityY(), EPS);
    assertTrue(braking.velocityY() < coasting.velocityY(), "brake is stronger than coast");
  }

  @Test
  void brakeStopsForwardThenSustainedHoldEngagesReverseAfterTheDelay() {
    Astra astra = new Astra(0f, 0f);
    astra.setVelocity(0f, 100f);
    int safety = 0;
    while (astra.velocityY() > 0f && safety++ < 1_000) {
      astra.advance(brake(), DT);
      assertTrue(astra.velocityY() >= 0f, "forward braking must never invert sign");
    }
    assertEquals(0f, astra.velocityY(), 1e-6f);

    // Just under the 0.35 s request: still at rest and still in forward gear.
    int underRequest = (int) Math.floor((DrivingTuning.REVERSE_ENGAGE_SECONDS - 0.02f) / DT);
    for (int i = 0; i < underRequest; i++) {
      astra.advance(brake(), DT);
    }
    assertEquals(0f, astra.velocityY(), 1e-6f);
    assertFalse(astra.reverseEngaged());

    // A small extra hold crosses 0.35 s: R engages and acceleration is negative from rest.
    for (int i = 0; i < 4; i++) {
      astra.advance(brake(), DT);
    }
    assertTrue(astra.reverseEngaged(), "sustained S at rest selects R");
    assertTrue(astra.velocityY() < 0f, "reverse thrust starts only after the selection delay");
  }

  @Test
  void throttleAndBrakeTogetherPrioritizeBrake() {
    Astra astra = new Astra(0f, 0f);
    astra.setVelocity(0f, 50f);
    astra.advance(new DrivingActions(1f, 1f, 0f, false), DT);
    assertEquals(50f - DrivingTuning.SERVICE_BRAKE * DT, astra.velocityY(), EPS,
        "no engine thrust while braking");
  }

  @Test
  void handbrakeAddsToBrakeDeceleration() {
    Astra both = new Astra(0f, 0f);
    both.setVelocity(0f, 100f);
    both.advance(new DrivingActions(0f, 1f, 0f, true), DT);
    assertEquals(100f - (DrivingTuning.SERVICE_BRAKE + DrivingTuning.HANDBRAKE_EXTRA_BRAKE) * DT,
        both.velocityY(), EPS);

    Astra handbrakeOnly = new Astra(0f, 0f);
    handbrakeOnly.setVelocity(0f, 100f);
    handbrakeOnly.advance(new DrivingActions(0f, 0f, 0f, true), DT);
    assertEquals(100f - DrivingTuning.HANDBRAKE_EXTRA_BRAKE * DT, handbrakeOnly.velocityY(), EPS);
  }

  @Test
  void lateralVelocityIsDampedByGripNotCappedByEngineCeiling() {
    Astra astra = new Astra(0f, 0f);
    astra.setVelocity(500f, 0f); // lateral (right = +X at heading 0)
    for (int i = 0; i < 4_000; i++) {
      astra.advance(throttle(), DT);
    }
    assertEquals(DrivingTuning.MAX_ENGINE_SPEED, astra.longitudinalSpeed(), 0.5f,
        "longitudinal ceiling reached (world-axis component varies with heading wander)");
    // Lateral decays by grip: never clamped to a hard ceiling. OVE-149 tire compliance can
    // overshoot zero by a few u/s while settling; a large inversion would be a defect.
    assertTrue(astra.lateralSpeed() >= -5f, "lateral never materially inverts");
    assertTrue(astra.lateralSpeed() < 500f, "lateral damped by grip, not preserved");
  }

  @Test
  void negativeLongitudinalComponentDissipatesWithoutInverseThrust() {
    Astra coasting = new Astra(0f, 0f);
    coasting.setVelocity(0f, -10f); // residual backward component from drift
    coasting.advance(DrivingActions.neutral(), DT);
    assertEquals(-10f + DrivingTuning.COAST_RESISTANCE * DT, coasting.velocityY(), EPS,
        "dissipates toward zero");

    Astra braking = new Astra(0f, 0f);
    braking.setVelocity(0f, -10f);
    braking.advance(brake(), DT);
    assertTrue(braking.velocityY() > -10f, "brake must not push further backward");
  }

  @Test
  void headingIsPreservedAndVelocityDecomposedOnWorldAxes() {
    Astra astra = new Astra(0f, 0f);
    astra.setHeadingDegrees(90f); // forward = +X, right = -Y
    astra.advance(throttle(), DT);
    assertEquals(90f, astra.headingDegrees(), 1e-4f, "heading unchanged");
    // OVE-153 traction-limited launch step (see acceleratesProgressivelyTowardCeiling).
    float tractionStep = neutralRearTractionStep();
    assertEquals(tractionStep, astra.velocityX(), EPS);
    assertEquals(0f, astra.velocityY(), EPS);
    assertEquals(tractionStep * DT, astra.x(), EPS);
  }

  @Test
  void throttleHeldOnGrassDissipatesTowardTheSurfaceSpeedLimit() {
    Astra astra = new Astra(0f, 0f);
    astra.setVelocity(0f, DrivingTuning.MAX_ENGINE_SPEED);
    for (int i = 0; i < 360; i++) {
      astra.advance(throttle(), DT, DrivingTuning.GRASS_LATERAL_GRIP,
          DrivingTuning.GRASS_COAST_RESISTANCE, DrivingTuning.GRASS_ENGINE_SPEED_LIMIT);
    }
    assertEquals(DrivingTuning.GRASS_ENGINE_SPEED_LIMIT, astra.longitudinalSpeed(), 0.5f);
    assertTrue(astra.longitudinalSpeed() < DrivingTuning.MAX_ENGINE_SPEED,
        "grass penalty applies even while W remains held");
  }

  @Test
  void longitudinalAndLateralSpeedDecomposeVelocity() {
    Astra astra = new Astra(0f, 0f);
    astra.setVelocity(3f, 4f);
    assertEquals(4f, astra.longitudinalSpeed(), EPS); // heading 0: forward = +Y
    assertEquals(3f, astra.lateralSpeed(), EPS);

    astra.setHeadingDegrees(90f);
    assertEquals(3f, astra.longitudinalSpeed(), EPS); // forward = +X
    assertEquals(-4f, astra.lateralSpeed(), EPS); // right = -Y
  }

  @Test
  void rejectsNullActionsAndInvalidDt() {
    Astra astra = new Astra(0f, 0f);
    assertThrows(NullPointerException.class, () -> astra.advance(null, DT));
    assertThrows(IllegalArgumentException.class, () -> astra.advance(throttle(), Float.NaN));
    assertThrows(IllegalArgumentException.class,
        () -> astra.advance(throttle(), Float.POSITIVE_INFINITY));
    assertThrows(IllegalArgumentException.class, () -> astra.advance(throttle(), -0.01f));

    astra.advance(throttle(), 0f); // zero dt is a no-op
    assertEquals(0f, astra.x(), EPS);
    assertEquals(0f, astra.y(), EPS);
    assertEquals(0f, astra.velocityX(), EPS);
    assertEquals(0f, astra.velocityY(), EPS);
  }

  @Test
  void overflowInPositionLeavesStateUntouched() {
    Astra astra = new Astra(0f, 0f);
    astra.setVelocity(0f, DrivingTuning.MAX_ENGINE_SPEED); // forward at the motor ceiling
    float originalX = astra.x();
    float originalY = astra.y();
    float originalVx = astra.velocityX();
    float originalVy = astra.velocityY();

    // A large finite dt makes the position integral overflow to +Infinity.
    assertThrows(IllegalArgumentException.class, () -> astra.advance(throttle(), 1.0e36f));

    // The step must be atomic: position and velocity remain exactly as before the failure.
    assertEquals(originalX, astra.x(), 0f);
    assertEquals(originalY, astra.y(), 0f);
    assertEquals(originalVx, astra.velocityX(), 0f);
    assertEquals(originalVy, astra.velocityY(), 0f);
  }
}
