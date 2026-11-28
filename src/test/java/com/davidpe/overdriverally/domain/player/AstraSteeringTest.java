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
    // curvature (turn per unit distance) must be lower at high speed for the same wheel angle
    float lowSpeedRate = Astra.yawDeltaDegrees(10f, DrivingTuning.MAX_STEERING_DEGREES, 1f);
    float highSpeedRate = Astra.yawDeltaDegrees(650f, DrivingTuning.MAX_STEERING_DEGREES, 1f);
    assertTrue(lowSpeedRate / 10f > highSpeedRate / 650f,
        "authority must be reduced at high speed");
  }

  @Test
  void turningDoesNotInstantlyRotateVelocity() {
    Astra astra = new Astra(0f, 0f);
    astra.setVelocity(0f, 100f); // world velocity north
    astra.setWheelAngles(DrivingTuning.MAX_STEERING_DEGREES, DrivingTuning.MAX_STEERING_DEGREES);
    astra.advance(steer(1f), DT);

    assertTrue(astra.headingDegrees() > 0f, "chassis turned right");
    assertEquals(0f, astra.velocityX(), EPS, "velocity not rotated with heading");
    assertTrue(astra.velocityY() > 0f && astra.velocityY() < 100f,
        "velocity keeps its world direction");
  }

  @Test
  void headingWrapsClockwiseAndCounterClockwise() {
    // left turn from north wraps near 360
    Astra left = movingWithSteering(0f, 100f, -1f);
    left.advance(steer(-1f), DT);
    assertTrue(left.headingDegrees() > 270f, "left from north wraps near 360");

    // right turn just below north wraps past 360 into a small positive angle
    Astra right = movingWithSteering(359.9f, 100f, 1f);
    right.advance(steer(1f), DT);
    assertTrue(right.headingDegrees() >= 0f && right.headingDegrees() < 10f,
        "right from 359.9 wraps past 360");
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
