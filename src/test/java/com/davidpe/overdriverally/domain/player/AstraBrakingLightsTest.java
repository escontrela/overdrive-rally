package com.davidpe.overdriverally.domain.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.application.Stage1Session;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import org.junit.jupiter.api.Test;

/** OVE-101/102: brake OR handbrake held drives the visual braking state without touching physics. */
class AstraBrakingLightsTest {

  private static final float DT = 1f / 120f;

  @Test
  void serviceBrakeLightsAstraEvenAtRest() {
    Astra astra = new Astra(0f, 0f);
    astra.advance(new DrivingActions(0f, 1f, 0f, false), DT);
    assertTrue(astra.brakingLights());
    assertTrue(astra.snapshot().brakingLights());
    assertEquals(0f, astra.speed(), 0f);
  }

  @Test
  void handbrakeLightsAstraEvenAtRest() {
    Astra astra = new Astra(0f, 0f);
    astra.advance(new DrivingActions(0f, 0f, 0f, true), DT);
    assertTrue(astra.brakingLights());
    assertEquals(0f, astra.speed(), 0f);
  }

  @Test
  void bothControlsKeepLightsOnUntilBothAreReleased() {
    Astra astra = new Astra(0f, 0f);
    astra.advance(new DrivingActions(0f, 1f, 0f, true), DT);
    assertTrue(astra.brakingLights());

    astra.advance(new DrivingActions(0f, 1f, 0f, false), DT);
    assertTrue(astra.brakingLights(), "handbrake released but service brake still held");

    astra.advance(new DrivingActions(0f, 0f, 0f, true), DT);
    assertTrue(astra.brakingLights(), "service brake released but handbrake still held");

    astra.advance(DrivingActions.neutral(), DT);
    assertFalse(astra.brakingLights(), "both released restores the normal sprite");
  }

  @Test
  void lightsStayOnWhileAcceleratingAndSteering() {
    Astra astra = new Astra(0f, 0f);
    astra.setWheelAngles(DrivingTuning.MAX_STEERING_DEGREES,
        DrivingTuning.MAX_STEERING_DEGREES);
    astra.advance(new DrivingActions(1f, 1f, 1f, false), DT);
    assertTrue(astra.brakingLights());
    assertTrue(astra.snapshot().brakingLights());
    assertEquals(Astra.SteeringPose.RIGHT, astra.snapshot().steeringPose());
  }

  @Test
  void allThreeSteeringPosesCarryTheSameBrakeLightFlag() {
    Astra astra = new Astra(0f, 0f);

    astra.setWheelAngles(0f, 0f);
    astra.advance(new DrivingActions(0f, 1f, 0f, false), DT);
    assertEquals(Astra.SteeringPose.STRAIGHT, astra.snapshot().steeringPose());
    assertTrue(astra.snapshot().brakingLights());

    astra.setWheelAngles(-DrivingTuning.MAX_STEERING_DEGREES,
        -DrivingTuning.MAX_STEERING_DEGREES);
    astra.advance(new DrivingActions(0f, 1f, -1f, false), DT);
    assertEquals(Astra.SteeringPose.LEFT, astra.snapshot().steeringPose());
    assertTrue(astra.snapshot().brakingLights());

    astra.setWheelAngles(DrivingTuning.MAX_STEERING_DEGREES,
        DrivingTuning.MAX_STEERING_DEGREES);
    astra.advance(new DrivingActions(0f, 1f, 1f, false), DT);
    assertEquals(Astra.SteeringPose.RIGHT, astra.snapshot().steeringPose());
    assertTrue(astra.snapshot().brakingLights());
  }

  @Test
  void resetClearsLightsAndSnapshotCompatibilityDefaultsOff() {
    Astra astra = new Astra(0f, 0f);
    astra.advance(new DrivingActions(0f, 1f, 0f, false), DT);
    assertTrue(astra.brakingLights());

    astra.clearBrakingLights();
    assertFalse(astra.brakingLights());
    assertFalse(astra.snapshot().brakingLights());
  }

  @Test
  void sessionVisualSnapshotCarriesHeldBrakeAndHandbrake() {
    Stage1Session session = new Stage1Session(TrackDefinition.FIRST_CIRCUIT);
    assertFalse(session.visualSnapshot().brakingLights());

    session.step(new DrivingActions(0f, 1f, 0f, false), 1f / 60f);
    assertTrue(session.visualSnapshot().brakingLights());

    session.step(new DrivingActions(0f, 0f, 0f, true), 1f / 60f);
    assertTrue(session.visualSnapshot().brakingLights());

    session.step(DrivingActions.neutral(), 1f / 60f);
    assertFalse(session.visualSnapshot().brakingLights());
  }

  @Test
  void pauseAndReentryNeverLeaveLightsStuckOn() {
    Stage1Session session = new Stage1Session(TrackDefinition.FIRST_CIRCUIT);
    session.step(new DrivingActions(0f, 1f, 0f, false), 1f / 60f);
    assertTrue(session.visualSnapshot().brakingLights());

    session.pause();
    assertFalse(session.visualSnapshot().brakingLights());

    Stage1Session reentry = new Stage1Session(TrackDefinition.FIRST_CIRCUIT);
    assertFalse(reentry.visualSnapshot().brakingLights());
    assertFalse(reentry.astra().brakingLights());
  }

  @Test
  void worldRotationDoesNotChangeBrakeLightState() {
    Astra astra = new Astra(10f, -4f);
    astra.setWheelAngles(-DrivingTuning.MAX_STEERING_DEGREES,
        -DrivingTuning.MAX_STEERING_DEGREES);
    astra.advance(new DrivingActions(0f, 1f, -1f, false), DT);

    for (float heading : new float[] {0f, 45f, 90f, 180f, 270f}) {
      astra.setHeadingDegrees(heading);
      Astra.Snapshot snapshot = astra.snapshot();
      assertEquals(heading, snapshot.headingDegrees(), 1e-4f);
      assertEquals(-heading, snapshot.spriteRotationDegrees(), 1e-4f);
      assertTrue(snapshot.brakingLights());
      assertEquals(Astra.SteeringPose.LEFT, snapshot.steeringPose());
    }
  }

  @Test
  void reverseGearSelectsWhiteLampsEvenWhileTheSameKeyAcceleratesBackward() {
    Astra astra = engagedReverse();
    assertEquals(Astra.LightState.REVERSE, astra.lightState());
    assertEquals(Astra.LightState.REVERSE, astra.snapshot().lightState());

    // S is the reverse accelerator while R is engaged: it must not repaint the red brake sheet.
    astra.advance(new DrivingActions(0f, 1f, 0f, false), DT);
    assertEquals(Astra.LightState.REVERSE, astra.lightState());
    assertTrue(astra.brakingLights(), "compatibility flag still tracks the held service control");
  }

  @Test
  void handbrakeRedHasPriorityOverReverseWhite() {
    Astra astra = engagedReverse();
    astra.advance(new DrivingActions(0f, 0f, 0f, true), DT);
    assertEquals(Astra.LightState.BRAKING, astra.lightState());
    assertEquals(Astra.LightState.BRAKING, astra.snapshot().lightState());
  }

  @Test
  void pauseKeepsReverseButResetReturnsToNormalForwardLights() {
    Astra astra = engagedReverse();
    astra.cancelTransientReverseRequests();
    assertTrue(astra.reverseEngaged());
    assertEquals(Astra.LightState.REVERSE, astra.lightState());

    astra.resetReverseGear();
    astra.clearBrakingLights();
    assertFalse(astra.reverseEngaged());
    assertEquals(Astra.LightState.NORMAL, astra.lightState());
  }

  private static Astra engagedReverse() {
    Astra astra = new Astra(0f, 0f);
    int steps = (int) Math.ceil(DrivingTuning.REVERSE_ENGAGE_SECONDS / DT) + 2;
    for (int i = 0; i < steps; i++) {
      astra.advance(new DrivingActions(0f, 1f, 0f, false), DT);
    }
    assertTrue(astra.reverseEngaged());
    return astra;
  }
}
