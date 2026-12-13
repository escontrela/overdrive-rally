package com.davidpe.overdriverally.domain.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.player.Astra.SteeringPose;
import org.junit.jupiter.api.Test;

/**
 * OVE-18: progressive steering, bicycle heading, high-speed authority reduction, heading wrap and
 * the {@code -heading} LibGDX conversion. Pure JUnit, no GL.
 */
class AstraSteeringTest {

  private static final float EPS = 1e-3f;
  private static final float DT = DrivingTuning.SIMULATION_STEP_SECONDS;

  private static DrivingActions steer(float steering) {
    return new DrivingActions(0f, 0f, steering, false);
  }

  /** Astra moving forward at {@code speed} with the given heading and full steering already set. */
  private static Astra movingWithSteering(float headingDegrees, float speed, float steering) {
    Astra astra = new Astra(0f, 0f);
    astra.setHeadingDegrees(headingDegrees);
    Heading h = astra.heading();
    astra.setVelocity(h.forwardX() * speed, h.forwardY() * speed);
    astra.setWheelAngles(steering * DrivingTuning.MAX_STEERING_DEGREES,
        steering * DrivingTuning.MAX_STEERING_DEGREES);
    return astra;
  }

  private static float wrapSigned(float degrees) {
    float d = degrees % 360f;
    if (d > 180f) {
      d -= 360f;
    }
    if (d <= -180f) {
      d += 360f;
    }
    return d;
  }

  @Test
  void rightTurnsClockwiseAndLeftCounterClockwiseAtAllCardinals() {
    for (float heading : new float[] {0f, 90f, 180f, 270f}) {
      Astra right = movingWithSteering(heading, 100f, 1f);
      right.advance(steer(1f), DT);
      assertTrue(wrapSigned(right.headingDegrees() - heading) > 0f, "right @ " + heading);

      Astra left = movingWithSteering(heading, 100f, -1f);
      left.advance(steer(-1f), DT);
      assertTrue(wrapSigned(left.headingDegrees() - heading) < 0f, "left @ " + heading);
    }
  }

  @Test
  void atRestWheelsAndPoseChangeButHeadingDoesNot() {
    Astra astra = new Astra(0f, 0f); // velocity zero
    for (int i = 0; i < 100; i++) {
      astra.advance(steer(1f), DT);
    }
    assertEquals(DrivingTuning.MAX_STEERING_DEGREES, astra.wheelAngleDegrees(), EPS);
    assertEquals(SteeringPose.RIGHT, astra.steeringPose());
    assertEquals(0f, astra.headingDegrees(), 1e-4f);
    assertEquals(0f, astra.velocityX(), EPS);
    assertEquals(0f, astra.velocityY(), EPS);
  }

  @Test
  void wheelsProgressTowardTargetAndReturn() {
    Astra astra = new Astra(0f, 0f);
    // first step: partial progress, not instant
    astra.advance(steer(1f), DT);
    assertEquals(DrivingTuning.STEERING_RESPONSE_DEGREES_PER_SECOND * DT,
        astra.wheelAngleDegrees(), EPS);

    for (int i = 0; i < 30; i++) {
      astra.advance(steer(1f), DT);
    }
    assertEquals(DrivingTuning.MAX_STEERING_DEGREES, astra.wheelAngleDegrees(), EPS);
    assertEquals(SteeringPose.RIGHT, astra.steeringPose());

    // release: return gradually at the same rate
    astra.advance(DrivingActions.neutral(), DT);
    assertEquals(DrivingTuning.MAX_STEERING_DEGREES
        - DrivingTuning.STEERING_RESPONSE_DEGREES_PER_SECOND * DT, astra.wheelAngleDegrees(), EPS);

    for (int i = 0; i < 30; i++) {
      astra.advance(DrivingActions.neutral(), DT);
    }
    assertEquals(0f, astra.wheelAngleDegrees(), EPS);
    assertEquals(SteeringPose.STRAIGHT, astra.steeringPose());
  }

  @Test
  void authorityIsReducedAtHighSpeed() {
    // OVE-149: curvature (yaw rate per unit speed) after settling must be lower at high speed
    // for the same full wheel angle (integrated dynamic yaw replaces the kinematic estimate).
    float[] low = settleYawRateAndSpeed(80f);
    float[] high = settleYawRateAndSpeed(500f);
    assertTrue(low[0] / low[1] > high[0] / high[1],
        "authority must be reduced at high speed: low=" + low[0] / low[1]
            + " high=" + high[0] / high[1]);
  }

  private static float[] settleYawRateAndSpeed(float initialSpeed) {
    Astra astra = new Astra(0f, 0f);
    astra.setVelocity(0f, initialSpeed);
    astra.setWheelAngles(DrivingTuning.MAX_STEERING_DEGREES,
        DrivingTuning.MAX_STEERING_DEGREES);
    DrivingActions throttleRight = new DrivingActions(1f, 0f, 1f, false);
    for (int i = 0; i < 180; i++) {
      astra.advance(throttleRight, DT);
    }
    return new float[] {Math.abs(astra.yawRateRadPerSecond()), Math.max(astra.speed(), 1f)};
  }

  @Test
  void turningDoesNotInstantlyRotateVelocity() {
    Astra astra = new Astra(0f, 0f);
    astra.setVelocity(0f, 100f); // world velocity north
    astra.setWheelAngles(DrivingTuning.MAX_STEERING_DEGREES, DrivingTuning.MAX_STEERING_DEGREES);
    astra.advance(steer(1f), DT);

    assertTrue(astra.headingDegrees() > 0f, "chassis turned right");
    // OVE-149: front tire force legitimately curves the velocity path in the same step, but the
    // velocity vector is never rotated with the heading (small lateral change, coast on forward).
    assertTrue(astra.velocityX() > 0f && astra.velocityX() < 10f,
        "small tire-force lateral change, not a heading rotation, was " + astra.velocityX());
    assertTrue(astra.velocityY() > 0f && astra.velocityY() < 100f,
        "velocity keeps its world direction");
  }

  @Test
  void headingWrapsClockwiseAndCounterClockwise() {
    // OVE-149 yaw builds with inertia over several steps; sustained steering still wraps.
    Astra left = movingWithSteering(0f, 100f, -1f);
    for (int i = 0; i < 60 && left.headingDegrees() < 270f; i++) {
      left.advance(steer(-1f), DT);
    }
    assertTrue(left.headingDegrees() > 270f && left.headingDegrees() < 360f,
        "left from north wraps near 360, was " + left.headingDegrees());

    Astra right = movingWithSteering(359.9f, 100f, 1f);
    for (int i = 0; i < 60 && right.headingDegrees() > 350f; i++) {
      right.advance(steer(1f), DT);
    }
    assertTrue(right.headingDegrees() >= 0f && right.headingDegrees() < 45f,
        "right from 359.9 wraps past 360, was " + right.headingDegrees());
  }

  @Test
  void libgdxRotationIsNegatedHeading() {
    Astra astra = new Astra(0f, 0f);
    astra.setHeadingDegrees(90f);
    assertEquals(-90f, astra.spriteRotationDegrees(), EPS);
    assertEquals(-90f, astra.snapshot().spriteRotationDegrees(), EPS);
    astra.setHeadingDegrees(270f);
    assertEquals(-270f, astra.spriteRotationDegrees(), EPS);
  }
}
