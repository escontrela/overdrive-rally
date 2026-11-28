package com.davidpe.overdriverally.domain.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.davidpe.overdriverally.domain.player.Astra.SteeringPose;
import org.junit.jupiter.api.Test;

/** Pure JUnit tests for Astra's authoritative driving state and snapshot (no GL). */
class AstraStateTest {

  private static final float EPS = 1e-4f;

  @Test
  void startsAtRestFacingNorthWithStraightWheels() {
    Astra astra = new Astra(450f, -80f);
    assertEquals(450f, astra.x(), EPS);
    assertEquals(-80f, astra.y(), EPS);
    assertEquals(0f, astra.headingDegrees(), EPS);
    assertEquals(0f, astra.velocityX(), EPS);
    assertEquals(0f, astra.velocityY(), EPS);
    assertEquals(0f, astra.wheelAngleDegrees(), EPS);
    assertEquals(0f, astra.targetWheelAngleDegrees(), EPS);
    assertEquals(SteeringPose.STRAIGHT, astra.steeringPose());
    assertEquals(0f, astra.forwardX(), EPS);
    assertEquals(1f, astra.forwardY(), EPS);
  }

  @Test
  void headingNormalizesAndWraps() {
    Astra astra = new Astra(0f, 0f);
    astra.setHeadingDegrees(450f);
    assertEquals(90f, astra.headingDegrees(), EPS);
    astra.setHeadingDegrees(-90f);
    assertEquals(270f, astra.headingDegrees(), EPS);
    astra.setHeadingDegrees(360f);
    assertEquals(0f, astra.headingDegrees(), EPS);
  }

  @Test
  void headingRejectsNonFinite() {
    Astra astra = new Astra(0f, 0f);
    assertThrows(IllegalArgumentException.class, () -> astra.setHeadingDegrees(Float.NaN));
    assertThrows(IllegalArgumentException.class, () -> astra.setHeadingDegrees(Float.POSITIVE_INFINITY));
  }

  @Test
  void velocityIsStoredAndRejectsNonFinite() {
    Astra astra = new Astra(0f, 0f);
    astra.setVelocity(12f, -5f);
    assertEquals(12f, astra.velocityX(), EPS);
    assertEquals(-5f, astra.velocityY(), EPS);
    assertThrows(IllegalArgumentException.class, () -> astra.setVelocity(Float.NaN, 0f));
    assertThrows(IllegalArgumentException.class, () -> astra.setVelocity(0f, Float.POSITIVE_INFINITY));
  }

  @Test
  void wheelAnglesAreClampedAndRejectNonFinite() {
    Astra astra = new Astra(0f, 0f);
    astra.setWheelAngles(40f, -40f);
    assertEquals(DrivingTuning.MAX_STEERING_DEGREES, astra.wheelAngleDegrees(), EPS);
    assertEquals(-DrivingTuning.MAX_STEERING_DEGREES, astra.targetWheelAngleDegrees(), EPS);
    astra.setWheelAngles(0f, 0f);
    assertEquals(0f, astra.wheelAngleDegrees(), EPS);
    assertThrows(IllegalArgumentException.class, () -> astra.setWheelAngleDegrees(Float.NaN));
    assertThrows(IllegalArgumentException.class, () -> astra.setTargetWheelAngleDegrees(Float.NaN));
  }

  @Test
  void poseIsDerivedFromWheelAngleWithDeadZone() {
    Astra astra = new Astra(0f, 0f);
    astra.setWheelAngleDegrees(1f); // within ±2° dead zone
    assertEquals(SteeringPose.STRAIGHT, astra.steeringPose());
    astra.setWheelAngleDegrees(-1f);
    assertEquals(SteeringPose.STRAIGHT, astra.steeringPose());
    astra.setWheelAngleDegrees(3f);
    assertEquals(SteeringPose.RIGHT, astra.steeringPose());
    astra.setWheelAngleDegrees(-3f);
    assertEquals(SteeringPose.LEFT, astra.steeringPose());
    astra.setWheelAngleDegrees(25f);
    assertEquals(SteeringPose.RIGHT, astra.steeringPose());
    astra.setWheelAngleDegrees(-25f);
    assertEquals(SteeringPose.LEFT, astra.steeringPose());
  }

  @Test
  void snapshotIsConsistentReadView() {
    Astra astra = new Astra(3f, 4f);
    astra.setHeadingDegrees(90f);
    astra.setVelocity(10f, 0f);
    astra.setWheelAngles(-25f, -25f);

    Astra.Snapshot snapshot = astra.snapshot();
    assertEquals(3f, snapshot.x(), EPS);
    assertEquals(4f, snapshot.y(), EPS);
    assertEquals(90f, snapshot.headingDegrees(), EPS);
    assertEquals(10f, snapshot.velocityX(), EPS);
    assertEquals(0f, snapshot.velocityY(), EPS);
    assertEquals(-25f, snapshot.wheelAngleDegrees(), EPS);
    assertEquals(-25f, snapshot.targetWheelAngleDegrees(), EPS);
    assertEquals(SteeringPose.LEFT, snapshot.steeringPose());
    assertEquals(10f, snapshot.speed(), EPS);
    assertEquals(1f, snapshot.forwardX(), EPS);
    assertEquals(0f, snapshot.forwardY(), EPS);
    assertEquals(-90f, snapshot.spriteRotationDegrees(), EPS);
  }

  @Test
  void spriteRotationMatchesHeadingConversion() {
    Astra astra = new Astra(0f, 0f);
    astra.setHeadingDegrees(90f);
    assertEquals(-90f, astra.spriteRotationDegrees(), EPS);
    astra.setHeadingDegrees(270f);
    assertEquals(-270f, astra.spriteRotationDegrees(), EPS);
  }

  @Test
  void compatibilitySteeringMovesWheelsNotPositionOrHeading() {
    Astra astra = new Astra(10f, 20f);
    astra.setHeadingDegrees(45f);
    astra.steerLeft();
    assertEquals(SteeringPose.LEFT, astra.steeringPose());
    assertEquals(-DrivingTuning.MAX_STEERING_DEGREES, astra.wheelAngleDegrees(), EPS);
    assertEquals(10f, astra.x(), EPS);
    assertEquals(20f, astra.y(), EPS);
    assertEquals(45f, astra.headingDegrees(), EPS);
    assertEquals(0f, astra.velocityX(), EPS);
    assertEquals(0f, astra.velocityY(), EPS);

    astra.straightenWheels();
    assertEquals(SteeringPose.STRAIGHT, astra.steeringPose());
    assertEquals(0f, astra.wheelAngleDegrees(), EPS);
  }

  @Test
  void setVelocityIsAtomicOnInvalidInput() {
    Astra astra = new Astra(0f, 0f);
    astra.setVelocity(12f, -5f);
    assertThrows(IllegalArgumentException.class, () -> astra.setVelocity(Float.NaN, 0f));
    assertEquals(12f, astra.velocityX(), EPS);
    assertEquals(-5f, astra.velocityY(), EPS);

    assertThrows(IllegalArgumentException.class,
        () -> astra.setVelocity(99f, Float.POSITIVE_INFINITY));
    assertEquals(12f, astra.velocityX(), EPS);
    assertEquals(-5f, astra.velocityY(), EPS);
  }

  @Test
  void setWheelAnglesIsAtomicOnInvalidInput() {
    Astra astra = new Astra(0f, 0f);
    astra.setWheelAngles(10f, -10f);
    assertThrows(IllegalArgumentException.class, () -> astra.setWheelAngles(Float.NaN, 0f));
    assertEquals(10f, astra.wheelAngleDegrees(), EPS);
    assertEquals(-10f, astra.targetWheelAngleDegrees(), EPS);

    assertThrows(IllegalArgumentException.class,
        () -> astra.setWheelAngles(0f, Float.POSITIVE_INFINITY));
    assertEquals(10f, astra.wheelAngleDegrees(), EPS);
    assertEquals(-10f, astra.targetWheelAngleDegrees(), EPS);
  }

  @Test
  void setPositionIsAtomicOnInvalidInput() {
    Astra astra = new Astra(7f, -3f);
    assertThrows(IllegalArgumentException.class, () -> astra.setPosition(Float.NaN, 0f));
    assertEquals(7f, astra.x(), EPS);
    assertEquals(-3f, astra.y(), EPS);

    assertThrows(IllegalArgumentException.class, () -> astra.setPosition(0f, Float.NEGATIVE_INFINITY));
    assertEquals(7f, astra.x(), EPS);
    assertEquals(-3f, astra.y(), EPS);
  }
}
