package com.davidpe.overdriverally.domain.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * OVE-20: lateral grip, handbrake and drift recovery. Quantitative checks on longitudinal/lateral
 * velocity changes, no GL.
 */
class AstraGripTest {

  private static final float DT = DrivingTuning.SIMULATION_STEP_SECONDS;

  @Test
  void sameManeuverWithAndWithoutHandbrake() {
    // OVE-26: start faster so both cars are still moving after 1 s with the higher coast
    // (120 u/s²); the intent is unchanged — handbrake brakes harder and keeps more lateral.
    Astra normal = new Astra(0f, 0f);
    normal.setVelocity(50f, 300f); // forward + lateral drift at heading 0
    Astra handbrake = new Astra(0f, 0f);
    handbrake.setVelocity(50f, 300f);

    for (int i = 0; i < 120; i++) {
      normal.advance(new DrivingActions(0f, 0f, 0f, false), DT);
      handbrake.advance(new DrivingActions(0f, 0f, 0f, true), DT);
    }

    assertTrue(handbrake.lateralSpeed() > normal.lateralSpeed(),
        "handbrake keeps more lateral velocity (less grip)");
    assertTrue(handbrake.longitudinalSpeed() < normal.longitudinalSpeed(),
        "handbrake brakes harder (extra deceleration)");
  }

  @Test
  void lateralDecaysProgressivelyOnAsphalt() {
    Astra astra = new Astra(0f, 0f);
    astra.setVelocity(100f, 0f); // pure lateral at heading 0
    astra.advance(DrivingActions.neutral(), DT);
    float afterOne = astra.lateralSpeed();
    assertTrue(afterOne < 100f, "decayed");
    assertTrue(afterOne > 0f, "not instantly erased");
    // OVE-149 per-axle saturating tires replace the single exponential damper; one fixed step
    // must still decay progressively (bounded well below the old instant-erasure cases).
    assertTrue(afterOne > 80f && afterOne < 99.5f,
        "progressive per-axle decay in one step, was " + afterOne);

    for (int i = 0; i < 400; i++) {
      astra.advance(DrivingActions.neutral(), DT);
    }
    assertTrue(astra.lateralSpeed() < 1f, "approaches zero on asphalt");
  }

  @Test
  void lateralDecaysSlowerOnGrass() {
    Astra asphalt = new Astra(0f, 0f);
    asphalt.setVelocity(100f, 0f);
    Astra grass = new Astra(0f, 0f);
    grass.setVelocity(100f, 0f);

    for (int i = 0; i < 60; i++) {
      asphalt.advance(DrivingActions.neutral(), DT,
          DrivingTuning.ASPHALT_LATERAL_GRIP, DrivingTuning.COAST_RESISTANCE);
      grass.advance(DrivingActions.neutral(), DT,
          DrivingTuning.GRASS_LATERAL_GRIP, DrivingTuning.GRASS_COAST_RESISTANCE);
    }
    assertTrue(grass.lateralSpeed() > asphalt.lateralSpeed(),
        "grass keeps more lateral velocity (lower grip)");
  }

  @Test
  void handbrakeReleaseRecoversSmoothly() {
    Astra astra = new Astra(0f, 0f);
    for (int i = 0; i < 200; i++) {
      astra.advance(new DrivingActions(0f, 0f, 0f, true), DT);
    }
    assertEquals(DrivingTuning.HANDBRAKE_GRIP_MULTIPLIER, astra.handbrakeGripFactor(), 0.01f);

    astra.advance(DrivingActions.neutral(), DT);
    float afterRelease = astra.handbrakeGripFactor();
    assertTrue(afterRelease > DrivingTuning.HANDBRAKE_GRIP_MULTIPLIER, "factor increases");
    assertTrue(afterRelease < 1f, "not instantly to full grip");

    for (int i = 0; i < 200; i++) {
      astra.advance(DrivingActions.neutral(), DT);
    }
    assertEquals(1f, astra.handbrakeGripFactor(), 0.01f);
  }

  @Test
  void brakeAndHandbrakeStopWithoutReverse() {
    Astra astra = new Astra(0f, 0f);
    astra.setVelocity(0f, 200f); // forward
    DrivingActions brakeHandbrake = new DrivingActions(0f, 1f, 0f, true);
    for (int i = 0; i < 1000; i++) {
      astra.advance(brakeHandbrake, DT);
      assertTrue(astra.longitudinalSpeed() >= 0f, "never reverse");
    }
    assertEquals(0f, astra.longitudinalSpeed(), 1e-6f);
    float y = astra.y();
    astra.advance(brakeHandbrake, DT);
    assertEquals(0f, astra.longitudinalSpeed(), 1e-6f);
    assertEquals(y, astra.y(), 1e-6f, "frozen at rest");
  }

  @Test
  void restEpsilonDoesNotEraseLateralDrift() {
    Astra astra = new Astra(0f, 0f);
    astra.setVelocity(100f, 0f); // pure lateral, zero longitudinal
    astra.advance(DrivingActions.neutral(), DT);
    // OVE-149: asymmetric axle stiffness yaws the chassis microscopically; longitudinal stays
    // at rest within a small tolerance while lateral slide survives.
    assertEquals(0f, astra.longitudinalSpeed(), 0.05f, "longitudinal at rest");
    assertTrue(astra.lateralSpeed() > 0f, "lateral drift survives the rest epsilon");
    assertTrue(astra.lateralSpeed() < 100f, "and is damped by grip");
  }

  @Test
  void prolongedTurnStaysFinite() {
    Astra astra = new Astra(0f, 0f);
    DrivingActions throttleRight = new DrivingActions(1f, 0f, 1f, false);
    for (int i = 0; i < 20000; i++) {
      astra.advance(throttleRight, DT);
    }
    assertTrue(Float.isFinite(astra.x()));
    assertTrue(Float.isFinite(astra.y()));
    assertTrue(Float.isFinite(astra.velocityX()));
    assertTrue(Float.isFinite(astra.velocityY()));
    assertTrue(Float.isFinite(astra.headingDegrees()));
    assertTrue(Float.isFinite(astra.speed()));
    assertTrue(Float.isFinite(astra.slipAngle()));
  }

  @Test
  void slipAngleIsStableAndSigned() {
    Astra astra = new Astra(0f, 0f);
    assertEquals(0f, astra.slipAngle(), 1e-6f); // at rest
    astra.setVelocity(0f, 100f); // forward, heading 0
    assertEquals(0f, astra.slipAngle(), 1e-6f);
    astra.setVelocity(100f, 100f); // forward + right lateral
    assertEquals(45f, astra.slipAngle(), 1e-3f);
    astra.setVelocity(-100f, 100f); // forward + left lateral
    assertEquals(-45f, astra.slipAngle(), 1e-3f);
  }

  @Test
  void speedIsMagnitude() {
    Astra astra = new Astra(0f, 0f);
    astra.setVelocity(3f, 4f);
    assertEquals(5f, astra.speed(), 1e-3f);
    assertEquals(5f, astra.snapshot().speed(), 1e-3f);
  }
}
