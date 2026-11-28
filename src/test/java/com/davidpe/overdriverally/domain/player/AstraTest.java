package com.davidpe.overdriverally.domain.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.davidpe.overdriverally.domain.player.Astra.SteeringPose;
import org.junit.jupiter.api.Test;

/** Pure JUnit tests for Astra state + pose stability (no GL). */
class AstraTest {

  @Test
  void startsStraightAndKeepsPositionOnEntry() {
    Astra astra = new Astra(450f, -80f);
    assertEquals(SteeringPose.STRAIGHT, astra.steeringPose());
    assertEquals(450f, astra.x());
    assertEquals(-80f, astra.y());
  }

  @Test
  void poseChangesDoNotMovePosition() {
    Astra astra = new Astra(10f, 20f);
    astra.steerLeft();
    assertEquals(SteeringPose.LEFT, astra.steeringPose());
    assertEquals(10f, astra.x());
    assertEquals(20f, astra.y());
    astra.steerRight();
    assertEquals(SteeringPose.RIGHT, astra.steeringPose());
    assertEquals(10f, astra.x());
    assertEquals(20f, astra.y());
    astra.straightenWheels();
    assertEquals(SteeringPose.STRAIGHT, astra.steeringPose());
    assertEquals(10f, astra.x());
    assertEquals(20f, astra.y());
  }

  @Test
  void setPositionRequiresFinite() {
    Astra astra = new Astra(0f, 0f);
    assertThrows(IllegalArgumentException.class, () -> astra.setPosition(Float.NaN, 0f));
    assertThrows(IllegalArgumentException.class, () -> astra.setPosition(0f, Float.POSITIVE_INFINITY));
    assertThrows(IllegalArgumentException.class, () -> new Astra(Float.NEGATIVE_INFINITY, 0f));
  }

  @Test
  void orientationUpScreenIsStraightAndUnflipped() {
    assertEquals(0.0f, Astra.ORIENTATION_UP_SCREEN_DEGREES);
  }
}
