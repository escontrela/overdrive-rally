package com.davidpe.overdriverally.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.player.DrivingTuning;
import com.davidpe.overdriverally.domain.player.EngineTransmission;
import com.davidpe.overdriverally.domain.player.SurfaceSampler;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import com.davidpe.overdriverally.domain.track.TrackSurface;
import org.junit.jupiter.api.Test;

/** OVE-21: fixed-step accumulator, bounded hitches, pause/reset and shared interpolation. */
class Stage1SessionTest {

  /** Exact fixed step used by the accumulator and the test timeline. */
  private static final double H = 1.0 / 120.0;

  /** Stage 1 spawn, derived from the authoritative definition (scaled with the route). */
  private static final TrackPoint SPAWN = TrackDefinition.FIRST_CIRCUIT.spawn().position();

  private static final DrivingActions THROTTLE = new DrivingActions(1f, 0f, 0f, false);
  private static final DrivingActions THROTTLE_RIGHT = new DrivingActions(1f, 0f, 1f, false);

  private static Stage1Session newSession() {
    Astra astra = new Astra(SPAWN.x(), SPAWN.y());
    astra.setHeadingDegrees(TrackDefinition.FIRST_CIRCUIT.spawn().orientationDegrees());
    return new Stage1Session(astra, new SurfaceSampler(new TrackSurface(PracticeTrack.FIRST_CIRCUIT)));
  }

  private static Astra runAtFps(DrivingActions actions, int fps, double seconds) {
    Stage1Session session = newSession();
    double dt = 1.0 / fps;
    int frames = (int) Math.round(seconds * fps);
    for (int i = 0; i < frames; i++) {
      session.step(actions, dt);
    }
    return session.astra();
  }

  @Test
  void constantInputIsDeterministicAcrossFrameRates() {
    Astra at30 = runAtFps(THROTTLE_RIGHT, 30, 1.0);
    Astra at60 = runAtFps(THROTTLE_RIGHT, 60, 1.0);
    Astra at120 = runAtFps(THROTTLE_RIGHT, 120, 1.0);

    assertEquals(at30.x(), at60.x(), 1e-3f);
    assertEquals(at30.y(), at60.y(), 1e-3f);
    assertEquals(at30.velocityX(), at60.velocityX(), 1e-3f);
    assertEquals(at30.velocityY(), at60.velocityY(), 1e-3f);
    assertEquals(at30.headingDegrees(), at60.headingDegrees(), 1e-3f);

    assertEquals(at30.x(), at120.x(), 1e-3f);
    assertEquals(at30.y(), at120.y(), 1e-3f);
    assertEquals(at30.velocityX(), at120.velocityX(), 1e-3f);
    assertEquals(at30.velocityY(), at120.velocityY(), 1e-3f);
    assertEquals(at30.headingDegrees(), at120.headingDegrees(), 1e-3f);
  }

  /** OVE-26: coasts from 650 u/s through the real fixed-step path at a given frame rate. */
  private static Astra coastAtFps(int fps, double seconds) {
    Stage1Session session = newSession();
    session.astra().setVelocity(-DrivingTuning.MAX_ENGINE_SPEED, 0f); // along the bottom straight, west
    double dt = 1.0 / fps;
    int frames = (int) Math.round(seconds * fps);
    for (int i = 0; i < frames; i++) {
      session.step(DrivingActions.neutral(), dt);
    }
    return session.astra();
  }

  @Test
  void coastIsDeterministicAcrossFrameRates() {
    // OVE-26: 650 -> 530 after 1 s on asphalt regardless of frame rate (fixed 1/120 steps).
    assertEquals(530f, coastAtFps(30, 1.0).longitudinalSpeed(), 0.5f);
    assertEquals(530f, coastAtFps(60, 1.0).longitudinalSpeed(), 0.5f);
    assertEquals(530f, coastAtFps(120, 1.0).longitudinalSpeed(), 0.5f);

    // The full trajectory (which later leaves the asphalt and blends surfaces) is identical.
    Astra at30 = coastAtFps(30, 5.0);
    Astra at60 = coastAtFps(60, 5.0);
    Astra at120 = coastAtFps(120, 5.0);
    assertEquals(at30.x(), at60.x(), 1e-3f);
    assertEquals(at30.y(), at60.y(), 1e-3f);
    assertEquals(at30.velocityX(), at60.velocityX(), 1e-3f);
    assertEquals(at30.velocityY(), at60.velocityY(), 1e-3f);
    assertEquals(at30.x(), at120.x(), 1e-3f);
    assertEquals(at30.y(), at120.y(), 1e-3f);
    assertEquals(at30.velocityX(), at120.velocityX(), 1e-3f);
    assertEquals(at30.velocityY(), at120.velocityY(), 1e-3f);
  }

  @Test
  void hitchIsClampedAndBounded() {
    Stage1Session reference = newSession();
    for (int i = 0; i < 12; i++) {
      reference.step(THROTTLE, H);
    }

    Stage1Session hitch = newSession();
    hitch.step(THROTTLE, 0.5); // clamped to 0.10s -> 12 steps, excess discarded

    assertEquals(reference.astra().x(), hitch.astra().x(), 1e-3f);
    assertEquals(reference.astra().y(), hitch.astra().y(), 1e-3f);
    assertEquals(reference.astra().velocityX(), hitch.astra().velocityX(), 1e-3f);
    assertEquals(reference.astra().engineSnapshot().gear(), hitch.astra().engineSnapshot().gear());
    assertEquals(reference.astra().engineSnapshot().rpm(), hitch.astra().engineSnapshot().rpm(), 1e-3f);
  }

  @Test
  void aLongFrameCannotSkipSeveralTransmissionChanges() {
    Stage1Session session = newSession();
    session.astra().setVelocity(-500f, 0f); // along the track, west
    session.reset();
    session.step(THROTTLE, 0.5); // clamped to 0.10 s and exactly twelve fixed steps
    EngineTransmission.Snapshot motor = session.astra().engineSnapshot();
    assertEquals(1, motor.gear());
    assertTrue(motor.shifting());
    assertEquals(2, motor.shiftToGear());
  }

  @Test
  void zeroDeltaDoesNotAdvance() {
    Stage1Session session = newSession();
    session.step(THROTTLE, 0.0);
    assertEquals(0f, session.astra().velocityX(), 0f);
    assertEquals(SPAWN.x(), session.astra().x(), 1e-2f);
    assertEquals(SPAWN.y(), session.astra().y(), 1e-2f);
  }

  @Test
  void nanAndNegativeDeltaDoNotAdvance() {
    Stage1Session session = newSession();
    session.step(THROTTLE, Double.NaN);
    session.step(THROTTLE, Double.POSITIVE_INFINITY);
    session.step(THROTTLE, -1.0);
    assertEquals(0f, session.astra().velocityX(), 0f);
    assertEquals(SPAWN.x(), session.astra().x(), 1e-2f);
    assertEquals(SPAWN.y(), session.astra().y(), 1e-2f);
  }

  @Test
  void pauseEmptiesAccumulator() {
    Stage1Session session = newSession();
    session.step(THROTTLE, H / 2.0); // partial step
    assertTrue(session.alpha() > 0f, "fraction accumulated before pause");

    session.pause();
    assertEquals(0f, session.alpha(), 0f, "accumulator emptied");
    // snapshot re-syncs to the physics state (no interpolation offset)
    assertEquals(session.astra().x(), session.visualSnapshot().x(), 0f);
    assertEquals(session.astra().y(), session.visualSnapshot().y(), 0f);
  }

  @Test
  void resetEmptiesAccumulator() {
    Stage1Session session = newSession();
    session.step(THROTTLE, H / 2.0);
    session.reset();
    assertEquals(0f, session.alpha(), 0f);
    assertEquals(session.astra().x(), session.visualSnapshot().x(), 0f);
  }

  @Test
  void headingInterpolationUsesShortArc() {
    assertEquals(0f, Stage1Session.interpolateHeadingDegrees(359f, 1f, 0.5f), 1e-3f);
    assertEquals(0f, Stage1Session.interpolateHeadingDegrees(1f, 359f, 0.5f), 1e-3f);
    assertEquals(45f, Stage1Session.interpolateHeadingDegrees(0f, 90f, 0.5f), 1e-3f);
    assertEquals(0f, Stage1Session.interpolateHeadingDegrees(10f, 350f, 0.5f), 1e-3f);
    // endpoints
    assertEquals(359f, Stage1Session.interpolateHeadingDegrees(359f, 1f, 0f), 1e-3f);
    assertEquals(1f, Stage1Session.interpolateHeadingDegrees(359f, 1f, 1f), 1e-3f);
  }

  @Test
  void visualSnapshotInterpolatesBetweenStates() {
    Stage1Session session = newSession();
    session.step(THROTTLE, H); // one full step
    assertEquals(0f, session.alpha(), 1e-4f);
    float afterStepX = session.astra().x();

    session.step(THROTTLE, H / 2.0); // half step -> alpha 0.5
    assertEquals(0.5f, session.alpha(), 1e-2f);

    float expected = SPAWN.x() + (afterStepX - SPAWN.x()) * 0.5f;
    assertEquals(expected, session.visualSnapshot().x(), 1e-3f);
    // physics state is untouched by interpolation
    assertEquals(afterStepX, session.astra().x(), 1e-3f);
  }

  @Test
  void interpolationHasOneTickLatencyAtAlphaZero() {
    Stage1Session session = newSession();
    float startX = session.astra().x(); // spawn x
    session.step(THROTTLE, H); // one full step
    assertEquals(0f, session.alpha(), 1e-4f);

    // alpha == 0 -> snapshot is the previous state (one tick behind the physics)
    assertEquals(startX, session.visualSnapshot().x(), 1e-3f);
    assertTrue(session.astra().velocityX() < 0f, "physics advanced one step, west");
    assertTrue(session.astra().x() <= startX);

    // reading the snapshot never mutates the physics state
    float beforeX = session.astra().x();
    float beforeY = session.astra().y();
    float beforeV = session.astra().velocityX();
    session.visualSnapshot();
    assertEquals(beforeX, session.astra().x(), 0f);
    assertEquals(beforeY, session.astra().y(), 0f);
    assertEquals(beforeV, session.astra().velocityX(), 0f);
  }

  @Test
  void newSessionStartsInFirstAtIdleAndPauseKeepsTheAuthoritativeGear() {
    Stage1Session session = newSession();
    assertEquals(1, session.engineSnapshot().gear());
    assertEquals(EngineTransmission.IDLE_RPM, session.engineSnapshot().rpm());
    assertEquals(0f, session.engineSnapshot().load());

    for (int i = 0; i < 600; i++) session.step(THROTTLE, H);
    EngineTransmission.Snapshot beforePause = session.astra().engineSnapshot();
    assertTrue(beforePause.gear() > 1, "the actual session fixed step advances transmission");
    session.pause();
    assertEquals(beforePause.gear(), session.engineSnapshot().gear());
    assertEquals(beforePause.rpm(), session.engineSnapshot().rpm(), 0f);
  }

  @Test
  void engineSnapshotIsDeterministicAtThirtySixtyAndOneHundredTwentyFps() {
    EngineTransmission.Snapshot at30 = engineSnapshotAtFps(30, 6.0);
    EngineTransmission.Snapshot at60 = engineSnapshotAtFps(60, 6.0);
    EngineTransmission.Snapshot at120 = engineSnapshotAtFps(120, 6.0);
    assertEquals(at30.gear(), at60.gear());
    assertEquals(at30.gear(), at120.gear());
    assertEquals(at30.rpm(), at60.rpm(), 0.1f);
    assertEquals(at30.rpm(), at120.rpm(), 0.1f);
    assertEquals(at30.shiftToGear(), at60.shiftToGear());
    assertEquals(at30.shiftToGear(), at120.shiftToGear());
    assertEquals(at30.shiftProgress(), at60.shiftProgress(), 1e-4f);
    assertEquals(at30.shiftProgress(), at120.shiftProgress(), 1e-4f);
  }

  private static EngineTransmission.Snapshot engineSnapshotAtFps(int fps, double seconds) {
    Stage1Session session = newSession();
    double dt = 1.0 / fps;
    int frames = (int) Math.round(seconds * fps);
    for (int i = 0; i < frames; i++) session.step(THROTTLE, dt);
    return session.engineSnapshot();
  }
}
