package com.davidpe.overdriverally.domain.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** OVE-112: signed longitudinal reverse dynamics, safe transitions and surface interaction. */
class AstraReverseTest {

  private static final float DT = DrivingTuning.SIMULATION_STEP_SECONDS;
  private static final float EPS = 1e-4f;
  private static final DrivingActions BRAKE = new DrivingActions(0f, 1f, 0f, false);
  private static final DrivingActions THROTTLE = new DrivingActions(1f, 0f, 0f, false);
  private static final DrivingActions HANDBRAKE = new DrivingActions(0f, 0f, 0f, true);

  @Test
  void sustainedBrakeAtRestEngagesReverseThenCapsAt25Kmh() {
    Astra astra = engagedReverse();
    for (int i = 0; i < 20 * 120; i++) {
      astra.advance(BRAKE, DT);
    }
    assertEquals(-DrivingTuning.REVERSE_MAX_SPEED, astra.longitudinalSpeed(), 0.01f);
    assertEquals(25f, Math.abs(astra.longitudinalSpeed()) * 0.22f, 0.01f, "HUD reads 25 km/h");
    assertTrue(astra.reverseEngaged());
    assertTrue(astra.engineSnapshot().reverse(), "transmission reports R to HUD/audio");
    assertEquals(1, astra.engineSnapshot().gear(), "no forward gear walk in reverse");
    assertFalse(astra.engineSnapshot().shifting());
  }

  @Test
  void forwardBrakeNeverFlipsInstantlyIntoReverse() {
    Astra astra = new Astra(0f, 0f);
    astra.setVelocity(0f, 250f);
    float previous = astra.longitudinalSpeed();
    boolean sawRest = false;
    for (int i = 0; i < 3 * 120; i++) {
      astra.advance(BRAKE, DT);
      float current = astra.longitudinalSpeed();
      if (previous > DrivingTuning.REST_EPSILON && current < 0f) {
        throw new AssertionError("velocity flipped from forward to reverse without rest");
      }
      if (current == 0f) {
        sawRest = true;
      }
      previous = current;
    }
    assertTrue(sawRest, "the service brake must pass through a stable rest");
    assertTrue(astra.longitudinalSpeed() < 0f, "R then accelerates backward");
    assertTrue(astra.reverseEngaged());
  }

  @Test
  void throttleBrakesReverseThenRecoversForwardAfterTheTransition() {
    Astra astra = engagedReverse();
    for (int i = 0; i < 240; i++) {
      astra.advance(BRAKE, DT);
    }
    assertTrue(astra.longitudinalSpeed() < -50f);

    float previous = astra.longitudinalSpeed();
    boolean sawRest = false;
    boolean sawForward = false;
    for (int i = 0; i < 5 * 120; i++) {
      astra.advance(THROTTLE, DT);
      float current = astra.longitudinalSpeed();
      if (previous < -DrivingTuning.REST_EPSILON && current > 0f) {
        throw new AssertionError("reverse flipped directly into forward without rest");
      }
      if (current == 0f) {
        sawRest = true;
      }
      if (current > 1f) {
        sawForward = true;
      }
      previous = current;
    }
    assertTrue(sawRest);
    assertTrue(sawForward, "after braking out of R, W resumes forward drive");
    assertFalse(astra.reverseEngaged());
  }

  @Test
  void handbrakeBrakesBothDirectionsAndNeverEngagesReverse() {
    Astra forward = new Astra(0f, 0f);
    forward.setVelocity(0f, 200f);
    for (int i = 0; i < 10 * 120; i++) {
      forward.advance(HANDBRAKE, DT);
    }
    assertEquals(0f, forward.longitudinalSpeed(), 1e-6f);
    assertFalse(forward.reverseEngaged());

    Astra backward = engagedReverse();
    for (int i = 0; i < 240; i++) {
      backward.advance(BRAKE, DT);
    }
    for (int i = 0; i < 10 * 120; i++) {
      backward.advance(HANDBRAKE, DT);
    }
    assertEquals(0f, backward.longitudinalSpeed(), 1e-6f);
    assertTrue(backward.reverseEngaged(), "handbrake stops R but does not select another gear");

    Astra fromRest = new Astra(0f, 0f);
    for (int i = 0; i < 10 * 120; i++) {
      fromRest.advance(new DrivingActions(0f, 1f, 0f, true), DT);
    }
    assertEquals(0f, fromRest.longitudinalSpeed(), 1e-6f);
    assertFalse(fromRest.reverseEngaged(), "handbrake+brake never requests R");
  }

  @Test
  void simultaneousThrottleAndBrakeBrakesAndNeverEngagesReverse() {
    Astra astra = new Astra(0f, 0f);
    astra.setVelocity(0f, 150f);
    DrivingActions both = new DrivingActions(1f, 1f, 0f, false);
    for (int i = 0; i < 10 * 120; i++) {
      astra.advance(both, DT);
    }
    assertEquals(0f, astra.longitudinalSpeed(), 1e-6f);
    assertFalse(astra.reverseEngaged());
  }

  @Test
  void releasingControlsCoastsReverseMotionToRest() {
    Astra astra = engagedReverse();
    for (int i = 0; i < 240; i++) {
      astra.advance(BRAKE, DT);
    }
    float reverseSpeedBefore = astra.longitudinalSpeed();
    assertTrue(reverseSpeedBefore < -50f);
    for (int i = 0; i < 5 * 120; i++) {
      astra.advance(DrivingActions.neutral(), DT);
    }
    assertEquals(0f, astra.longitudinalSpeed(), 1e-6f);
  }

  @Test
  void steeringYawFollowsTheSignedLongitudinalSpeed() {
    Astra forward = new Astra(0f, 0f);
    forward.setVelocity(0f, 150f);
    forward.setWheelAngles(DrivingTuning.MAX_STEERING_DEGREES,
        DrivingTuning.MAX_STEERING_DEGREES);
    forward.advance(new DrivingActions(0f, 0f, 1f, false), DT);

    Astra reverse = engagedReverse();
    for (int i = 0; i < 240; i++) {
      reverse.advance(BRAKE, DT);
    }
    assertTrue(reverse.longitudinalSpeed() < -50f);
    float headingBefore = reverse.headingDegrees();
    reverse.setWheelAngles(DrivingTuning.MAX_STEERING_DEGREES,
        DrivingTuning.MAX_STEERING_DEGREES);
    // OVE-149: yaw is persistent and builds through tire compliance; the signed-steering
    // contract is the sustained reverse heading change, not the first-step transient.
    for (int i = 0; i < 240; i++) {
      reverse.advance(new DrivingActions(0f, 1f, 1f, false), DT);
    }

    assertTrue(forward.headingDegrees() > 0f, "right steering turns right while moving forward");
    assertTrue(shortestArc(headingBefore, reverse.headingDegrees()) < 0f,
        "the same right steering turns the other way while reversing, net arc="
            + shortestArc(headingBefore, reverse.headingDegrees()));
  }

  @Test
  void grassReducesReverseAccelerationWithoutClampingItToZero() {
    Astra asphalt = engagedReverse();
    Astra grass = engagedReverse();
    for (int i = 0; i < 12; i++) {
      asphalt.advance(BRAKE, DT, DrivingTuning.ASPHALT_LATERAL_GRIP,
          DrivingTuning.COAST_RESISTANCE, DrivingTuning.MAX_ENGINE_SPEED);
      grass.advance(BRAKE, DT, DrivingTuning.GRASS_LATERAL_GRIP,
          DrivingTuning.GRASS_COAST_RESISTANCE, DrivingTuning.GRASS_ENGINE_SPEED_LIMIT);
    }
    assertTrue(grass.longitudinalSpeed() < 0f, "grass reverse must still move");
    assertTrue(Math.abs(grass.longitudinalSpeed()) < Math.abs(asphalt.longitudinalSpeed()),
        "grass reduces reverse acceleration");
  }

  @Test
  void fixedStepTransitionSequenceIsDeterministic() {
    Astra first = runReverseSequence();
    Astra second = runReverseSequence();
    assertEquals(first.longitudinalSpeed(), second.longitudinalSpeed(), 0f);
    assertEquals(first.headingDegrees(), second.headingDegrees(), 0f);
    assertEquals(first.x(), second.x(), 0f);
    assertEquals(first.y(), second.y(), 0f);
  }

  private static Astra runReverseSequence() {
    Astra astra = new Astra(0f, 0f);
    astra.setVelocity(0f, 180f);
    for (int i = 0; i < 180; i++) {
      astra.advance(new DrivingActions(0f, 1f, 0.4f, false), DT);
    }
    return astra;
  }

  private static Astra engagedReverse() {
    Astra astra = new Astra(0f, 0f);
    int steps = (int) Math.ceil(DrivingTuning.REVERSE_ENGAGE_SECONDS / DT) + 2;
    for (int i = 0; i < steps; i++) {
      astra.advance(BRAKE, DT);
    }
    assertTrue(astra.reverseEngaged());
    return astra;
  }

  private static float shortestArc(float from, float to) {
    float delta = (to - from) % 360f;
    if (delta > 180f) delta -= 360f;
    if (delta <= -180f) delta += 360f;
    return delta;
  }
}
