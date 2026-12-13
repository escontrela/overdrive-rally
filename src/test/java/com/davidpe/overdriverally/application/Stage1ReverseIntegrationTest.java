package com.davidpe.overdriverally.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.AstraSpriteLayout;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.player.DrivingTuning;
import com.davidpe.overdriverally.domain.player.EngineTransmission;
import com.davidpe.overdriverally.domain.track.ConeBody;
import com.davidpe.overdriverally.domain.track.ConePlacement;
import com.davidpe.overdriverally.domain.track.ConeState;
import com.davidpe.overdriverally.domain.track.CurvedGrandstand;
import com.davidpe.overdriverally.domain.track.Grandstand;
import com.davidpe.overdriverally.domain.track.StraightGrandstand;
import com.davidpe.overdriverally.domain.track.RunoffLayout;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import java.util.List;
import org.junit.jupiter.api.Test;

/** OVE-113: reverse escape after real grandstand/cone contacts, session lifecycle and frame rates. */
class Stage1ReverseIntegrationTest {

  private static final float HALF_CAR_LENGTH =
      AstraSpriteLayout.measured().visibleLengthWorld(Astra.SteeringPose.STRAIGHT) / 2f;
  private static final float H = DrivingTuning.SIMULATION_STEP_SECONDS;
  private static final DrivingActions THROTTLE = new DrivingActions(1f, 0f, 0f, false);
  private static final DrivingActions BRAKE = new DrivingActions(0f, 1f, 0f, false);
  private static final DrivingActions BRAKE_STEER = new DrivingActions(0f, 1f, 0.6f, false);

  @Test
  void frontalStraightGrandstandImpactEscapesInReverseThenReturnsForward() {
    StraightGrandstand stand = firstStraight();
    Stage1Session session = new Stage1Session(TrackDefinition.FIRST_CIRCUIT);
    float startDistance = placeStraightApproach(session, stand, 0f, 260f);

    step(session, THROTTLE, 240);
    float contactDistance = distance(session.astra(), stand);
    assertTrue(contactDistance < startDistance - 20f, "the car reached the grandstand");

    step(session, DrivingActions.neutral(), 30);
    assertFalse(session.astra().reverseEngaged(),
        "a collision rebound never infers R without the explicit 0.35 s request");

    step(session, BRAKE, 300);
    assertTrue(session.astra().reverseEngaged(), "sustained S at rest selects R");
    assertTrue(session.astra().longitudinalSpeed() < -10f, "the car is moving away in R");
    assertTrue(distance(session.astra(), stand) > contactDistance + 10f,
        "reverse separates the car from the grandstand contact");

    float headingBefore = session.astra().headingDegrees();
    step(session, BRAKE_STEER, 90);
    assertTrue(shortestArc(headingBefore, session.astra().headingDegrees()) != 0f,
        "the car can steer while reversing");

    boolean forwardRestored = false;
    for (int i = 0; i < 240 && !forwardRestored; i++) {
      session.step(THROTTLE, H);
      forwardRestored = !session.astra().reverseEngaged()
          && session.astra().longitudinalSpeed() > 20f;
    }
    assertTrue(forwardRestored, "W brakes out of R and returns to forward");
  }

  @Test
  void obliqueStraightGrandstandImpactAlsoEscapes() {
    StraightGrandstand stand = firstStraight();
    Stage1Session session = new Stage1Session(TrackDefinition.FIRST_CIRCUIT);
    placeStraightApproach(session, stand, 28f, 240f);

    step(session, THROTTLE, 300);
    float contactDistance = distance(session.astra(), stand);
    step(session, BRAKE, 300);
    assertTrue(session.astra().reverseEngaged());
    assertTrue(distance(session.astra(), stand) > contactDistance + 8f);
  }

  @Test
  void curvedGrandstandImpactEscapesWithoutTunnellingOrTeleporting() {
    CurvedGrandstand stand = firstCurved();
    Stage1Session session = new Stage1Session(TrackDefinition.FIRST_CIRCUIT);
    float startDistance = placeCurvedApproach(session, stand, 250f);

    step(session, THROTTLE, 300);
    float contactDistance = distance(session.astra(), stand);
    assertTrue(contactDistance < startDistance - 20f);

    float beforeReverseX = session.astra().x();
    float beforeReverseY = session.astra().y();
    step(session, BRAKE, 300);
    assertTrue(session.astra().reverseEngaged());
    assertTrue(distance(session.astra(), stand) > contactDistance + 8f);
    assertTrue(Math.hypot(session.astra().x() - beforeReverseX,
        session.astra().y() - beforeReverseY) < 200f, "reverse is continuous, not a teleport");
  }

  @Test
  void coneImpactThenReverseAndForwardRecovery() {
    TrackDefinition base = TrackDefinition.FIRST_CIRCUIT;
    float x = base.spawn().position().x();
    float y = base.spawn().position().y();
    float heading = base.spawn().orientationDegrees();
    float fx = (float) Math.sin(Math.toRadians(heading));
    float fy = (float) Math.cos(Math.toRadians(heading));
    ConePlacement cone = new ConePlacement("test-reverse-cone", "test-reverse-group",
        0f, 0f, x + fx * 82f, y + fy * 82f, heading);
    TrackDefinition definition = new TrackDefinition("test-reverse-cone", base.track(),
        base.spawn(), base.finishLine(), List.of(), List.of(), List.of(cone),
        RunoffLayout.empty(base.track()),
        com.davidpe.overdriverally.domain.track.PitLaneLayout.empty(base.track()));
    Stage1Session session = new Stage1Session(definition);

    step(session, THROTTLE, 90);
    ConeBody body = session.cones().get(0);
    assertNotEquals(ConeState.UPRIGHT, body.state(), "the car hits and launches the cone");

    step(session, BRAKE, 420);
    assertTrue(session.astra().reverseEngaged());
    assertTrue(session.astra().longitudinalSpeed() < -5f);

    step(session, THROTTLE, 480);
    assertFalse(session.astra().reverseEngaged());
    assertTrue(session.astra().longitudinalSpeed() > 5f, "D is restored after the cone contact");
  }

  @Test
  void pauseCancelsAPendingRequestAndResetReturnsToForwardGear() {
    Stage1Session session = new Stage1Session(TrackDefinition.FIRST_CIRCUIT);
    step(session, BRAKE, 20);
    session.pause();
    step(session, BRAKE, 30);
    assertFalse(session.astra().reverseEngaged(), "pause discarded the partial 0.35 s request");
    step(session, BRAKE, 20);
    assertTrue(session.astra().reverseEngaged(), "a fresh full request still works");

    session.reset();
    assertFalse(session.astra().reverseEngaged());
    assertEquals(EngineTransmission.IDLE_RPM, session.engineSnapshot().rpm(), 0.01f);
  }

  @Test
  void reverseTransitionIsDeterministicAcrossFrameRates() {
    Astra at30 = reverseAtFps(30);
    Astra at60 = reverseAtFps(60);
    Astra at120 = reverseAtFps(120);
    assertEquals(at30.x(), at60.x(), 1e-2f);
    assertEquals(at30.y(), at60.y(), 1e-2f);
    assertEquals(at30.longitudinalSpeed(), at60.longitudinalSpeed(), 1e-2f);
    assertEquals(at30.x(), at120.x(), 1e-2f);
    assertEquals(at30.y(), at120.y(), 1e-2f);
    assertEquals(at30.longitudinalSpeed(), at120.longitudinalSpeed(), 1e-2f);
  }

  private static Astra reverseAtFps(int fps) {
    Stage1Session session = new Stage1Session(TrackDefinition.FIRST_CIRCUIT);
    session.astra().setVelocity(0f, 200f);
    double dt = 1.0 / fps;
    int frames = (int) Math.round(2.5 * fps);
    for (int i = 0; i < frames; i++) {
      session.step(BRAKE, dt);
    }
    return session.astra();
  }

  private static void step(Stage1Session session, DrivingActions actions, int steps) {
    for (int i = 0; i < steps; i++) {
      session.step(actions, H);
    }
  }

  private static StraightGrandstand firstStraight() {
    for (Grandstand stand : TrackDefinition.FIRST_CIRCUIT.grandstands()) {
      if (stand instanceof StraightGrandstand straight) {
        return straight;
      }
    }
    throw new IllegalStateException("Practice Track has no straight grandstand");
  }

  private static CurvedGrandstand firstCurved() {
    for (Grandstand stand : TrackDefinition.FIRST_CIRCUIT.grandstands()) {
      if (stand instanceof CurvedGrandstand curved) {
        return curved;
      }
    }
    throw new IllegalStateException("Practice Track has no curved grandstand");
  }

  /** Places the car on a straight approach and returns its initial distance to the stand centre. */
  private static float placeStraightApproach(Stage1Session session, StraightGrandstand stand,
      float angleOffsetDegrees, float speed) {
    float heading = stand.headingDegrees() + 90f + angleOffsetDegrees;
    float fx = (float) Math.sin(Math.toRadians(heading));
    float fy = (float) Math.cos(Math.toRadians(heading));
    float distance = stand.depth() / 2f + HALF_CAR_LENGTH + 24f;
    float x = stand.centerX() - fx * distance;
    float y = stand.centerY() - fy * distance;
    position(session, x, y, heading, speed);
    return distance(session.astra(), stand);
  }

  private static float placeCurvedApproach(Stage1Session session, CurvedGrandstand stand,
      float speed) {
    float angle = stand.startDegrees() + stand.sweepDegrees() * 0.5f;
    float radians = (float) Math.toRadians(angle);
    float radius = stand.outerRadius() + HALF_CAR_LENGTH + 24f;
    float x = stand.centerX() + radius * (float) Math.cos(radians);
    float y = stand.centerY() + radius * (float) Math.sin(radians);
    float dx = -stand.centerX() + x;
    float dy = -stand.centerY() + y;
    float heading = (float) Math.toDegrees(Math.atan2(-dx, -dy));
    position(session, x, y, heading, speed);
    return (float) Math.hypot(x - stand.centerX(), y - stand.centerY());
  }

  private static void position(Stage1Session session, float x, float y, float heading,
      float forwardSpeed) {
    Astra astra = session.astra();
    astra.setPosition(x, y);
    astra.setHeadingDegrees(heading);
    astra.setVelocity((float) Math.sin(Math.toRadians(heading)) * forwardSpeed,
        (float) Math.cos(Math.toRadians(heading)) * forwardSpeed);
    session.pause();
  }

  private static float distance(Astra astra, Grandstand stand) {
    // Both variants expose their module centre through their public geometry; use the closest
    // outer-face reference point so approach and separation share one metric.
    if (stand instanceof StraightGrandstand straight) {
      return (float) Math.hypot(astra.x() - straight.centerX(), astra.y() - straight.centerY());
    }
    CurvedGrandstand curved = (CurvedGrandstand) stand;
    return (float) Math.hypot(astra.x() - curved.centerX(), astra.y() - curved.centerY());
  }

  private static float shortestArc(float from, float to) {
    float delta = (to - from) % 360f;
    if (delta > 180f) delta -= 360f;
    if (delta <= -180f) delta += 360f;
    return delta;
  }
}
