package com.davidpe.overdriverally.application;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.ambient.BirdConfig;
import com.davidpe.overdriverally.domain.collision.CollisionSolver;
import com.davidpe.overdriverally.domain.collision.ObstacleMaterial;
import com.davidpe.overdriverally.domain.collision.StaticObstacle;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.AstraSpriteLayout;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.player.DrivingCommandSource;
import com.davidpe.overdriverally.domain.player.SurfaceSampler;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.PracticeTrackPitStalls;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import com.davidpe.overdriverally.domain.track.TrackSurface;
import com.davidpe.overdriverally.domain.track.Spawn;
import com.davidpe.overdriverally.domain.track.ConeState;
import com.davidpe.overdriverally.domain.race.CheckpointLapTracker;
import java.util.SplittableRandom;
import java.util.ArrayList;
import java.util.Map;
import java.lang.reflect.Field;
import org.junit.jupiter.api.Test;

class TrainingRivalCollisionTest {
  private static final float STEP = 1f / 120f;
  private static final TrackDefinition DEFINITION = TrackDefinition.FIRST_CIRCUIT;
  private static final TrackSurface SURFACE = new TrackSurface(DEFINITION.track(),
      DEFINITION.runoff().sand(), DEFINITION.pitLane());

  @Test
  void rivalHitsAndLaunchesTrackConeThroughTheSharedSessionPhysics() {
    var player = new Astra(100_000f, 100_000f);
    TrackSession session = new TrackSession(player, new SurfaceSampler(SURFACE),
        BirdConfig.defaults(), new SplittableRandom(2));
    session.setTrainingRivalEnabled(true);

    long previousImpulses = 0;
    boolean launched = false;
    for (int tick = 0; tick < 24_000 && !launched; tick++) {
      session.step(DrivingActions.neutral(), STEP);
      Astra.Snapshot rival = session.trainingRivalSnapshot();
      if (session.trainingRivalConeImpulseCount() > previousImpulses) {
        ConeState affected = session.cones().stream().map(com.davidpe.overdriverally.domain.track.ConeBody::state)
            .filter(state -> state != ConeState.UPRIGHT).findFirst().orElse(ConeState.UPRIGHT);
        assertNotEquals(ConeState.UPRIGHT, affected,
            "rival impact must use the same launch/roll state change as the player's cone impact");
        assertTrue(session.cones().stream().anyMatch(cone -> cone.state() == ConeState.AIRBORNE
            && cone.height() > 0f && cone.speed() > 100f),
            "the actual cone must receive momentum and launch from the contact");
        assertTrue(session.cones().stream().filter(cone -> cone.state() == ConeState.AIRBORNE)
            .allMatch(cone -> cone.height() < 5f),
            "a cone gets one fixed-step advance after both cars contact the world");
        assertTrue(session.trainingRivalConeCarVelocityChange() > 0f,
            "the same finite-mass impulse must also change the rival velocity");
        assertTrue(Float.isFinite(rival.x()) && Float.isFinite(rival.y())
            && Float.isFinite(rival.velocityX()) && Float.isFinite(rival.velocityY()),
            "rival state remains finite after the shared finite-mass impulse");
        launched = true;
      }
      previousImpulses = session.trainingRivalConeImpulseCount();
    }
    assertTrue(launched, () -> "the seeded rival route should physically contact the centerline cone row; progress="
        + DEFINITION.track().progressAt(session.trainingRivalSnapshot().x(), session.trainingRivalSnapshot().y())
        + " cone contacts=" + session.trainingRivalConeContactCount());
    assertTrue(session.trainingRivalConeContactCount() >= session.trainingRivalConeImpulseCount());
    assertFalse(session.trainingRivalSnapshot().reverseEngaged());
  }

  @Test
  void rivalUsesTheSameStaticObstacleSolverAsThePlayer() {
    TrackPoint start = new TrainingRivalStint(DEFINITION.track(), DEFINITION.pitLane(), rivalStall(DEFINITION.pitLane()),
        new SplittableRandom(2)).initialPosition();
    TrackPoint tangent = DEFINITION.track().tangentAt(39_960f);
    float heading = (float) Math.toDegrees(Math.atan2(tangent.x(), tangent.y()));
    float wallX = start.x() + tangent.x() * 260f;
    float wallY = start.y() + tangent.y() * 260f;
    StaticObstacle wall = StaticObstacle.rectangle("test-rival-wall",
        new ObstacleMaterial(0f, 0.1f), wallX, wallY, heading + 90f, 720f, 24f);
    var obstacles = new ArrayList<com.davidpe.overdriverally.domain.collision.TrackObstacle>(
        DEFINITION.obstacles());
    obstacles.add(wall);
    TrackDefinition blockedTrack = new TrackDefinition(DEFINITION.id(), DEFINITION.track(),
        DEFINITION.spawn(), DEFINITION.finishLine(), DEFINITION.brakingZones(), obstacles,
        DEFINITION.cones(), DEFINITION.runoff(), DEFINITION.pitLane());
    TrackSession session = new TrackSession(blockedTrack, BirdConfig.defaults(),
        new SplittableRandom(2));
    session.setTrainingRivalEnabled(true);

    for (int tick = 0; tick < 6_000 && session.trainingRivalStaticContactCount() == 0; tick++) {
      session.step(DrivingActions.neutral(), STEP);
    }
    assertTrue(session.trainingRivalStaticContactCount() > 0,
        "rival must resolve the same finite-step solid contact as Astra");
    Astra.Snapshot rival = session.trainingRivalSnapshot();
    float distancePastWall = (rival.x() - wallX) * tangent.x()
        + (rival.y() - wallY) * tangent.y();
    assertTrue(distancePastWall < -20f,
        "rival cannot tunnel through the wall across the full vehicle footprint");
  }

  @Test
  void sessionPairSolverHandlesHeadOnRearAndSideContactsWithoutTunneling() {
    for (Impact impact : Impact.values()) {
      TrackSession session = sessionAtContactCourse(impact);
      session.setTrainingRivalEnabled(true);
      Astra.Snapshot priorPlayer = session.astra().snapshot();
      Astra.Snapshot priorRival = session.trainingRivalSnapshot();
      boolean contacted = false;
      for (int tick = 0; tick < 1_200; tick++) {
        session.step(DrivingActions.neutral(), STEP);
        var player = session.astra().snapshot();
        var rival = session.trainingRivalSnapshot();
        assertFalse(player.reverseEngaged());
        assertFalse(rival.reverseEngaged());
        if (session.trainingRivalImpulseCount() > 0) {
          assertTrue(velocityDelta(priorPlayer, player) > 20f,
              impact + " contact must change the player's velocity");
          assertTrue(velocityDelta(priorRival, rival) > 20f,
              impact + " contact must change the rival's velocity");
          assertFalse(overlaps(player, rival), impact + " contact must separate both car footprints");
          contacted = true;
          break;
        }
        priorPlayer = player;
        priorRival = rival;
      }
      assertTrue(contacted, impact + " contact should be found by fixed-step TrackSession physics");

      float lastX = session.trainingRivalSnapshot().x();
      float lastY = session.trainingRivalSnapshot().y();
      for (int tick = 0; tick < 360; tick++) {
        session.step(DrivingActions.neutral(), STEP);
        var rival = session.trainingRivalSnapshot();
        assertTrue(Float.isFinite(rival.x()) && Float.isFinite(rival.y()));
        assertFalse(rival.reverseEngaged());
        assertFalse(overlaps(session.astra().snapshot(), rival),
            impact + " contact resolution must prevent footprint overlap during recovery at tick "
                + tick + " player=" + session.astra().snapshot().x() + ","
                + session.astra().snapshot().y() + " rival=" + rival.x() + "," + rival.y());
        assertTrue(Math.hypot(rival.x() - lastX, rival.y() - lastY) < 60f,
            "NPC recovery must remain continuous after impact");
        lastX = rival.x();
        lastY = rival.y();
      }
    }
  }

  @Test
  void rivalPinnedAgainstWallStaysClearAfterSideImpactAndRecovery() {
    TrackSession session = rivalAgainstSideWall();
    session.setTrainingRivalEnabled(true);
    session.astra().applyCollisionVelocity(0f, 820f);
    assertResolvedPairAgainstWall(session, wallForRival(), "rival pinned");
  }

  @Test
  void playerPinnedAgainstWallStaysClearAfterRivalSideImpactAndRecovery() {
    TrackSession session = playerAgainstSideWall();
    session.setTrainingRivalEnabled(true);
    positionRivalForPlayerWallImpact(session);
    assertResolvedPairAgainstWall(session, wallForRival(), "player pinned");
  }

  @Test
  void resolvedPairEndpointPreventsFalseFinishCrossingInRivalLapTracker() {
    TrackSession control = sessionNearFinishCheckpoint(false);
    control.step(DrivingActions.neutral(), STEP);
    assertTrue(control.trainingRivalLapTelemetry().completedLaps() == 1,
        "the no-contact control crosses the armed finish after all ordered gates");

    TrackSession impact = sessionNearFinishCheckpoint(true);
    impact.step(DrivingActions.neutral(), STEP);
    assertTrue(impact.trainingRivalImpulseCount() > 0,
        "fixture must apply a real finite-mass car impact at the finish");
    assertTrue(impact.trainingRivalLapTelemetry().completedLaps() == 0,
        "a finish crossing on the pre-contact candidate is not valid when the resolved path backs out");
    assertTrue(DEFINITION.track().progressAt(impact.trainingRivalSnapshot().x(),
        impact.trainingRivalSnapshot().y()) > DEFINITION.track().centerlineLength() - 20f,
        "the final resolved rival pose remains before the finish");
  }

  @Test
  void externallyCommandedRivalCannotClaimFinishThroughSharedCollision() {
    var sources = Map.of(TrackSession.TRAINING_RIVAL_ID,
        DrivingCommandSource.held(DrivingActions.neutral()));

    TrackSession control = sessionNearFinishCheckpoint(false);
    control.stepCommands(sources, STEP);
    assertTrue(control.trainingRivalLapTelemetry().completedLaps() == 1,
        "an external command still earns legitimate checkpoint credit");

    TrackSession impact = sessionNearFinishCheckpoint(true);
    impact.stepCommands(sources, STEP);
    assertTrue(impact.trainingRivalImpulseCount() > 0,
        "commands from an external driver still meet the shared physical contact solver");
    assertTrue(impact.trainingRivalLapTelemetry().completedLaps() == 0,
        "an impact that backs out of the finish must not create lap credit");
  }

  private static TrackSession sessionNearFinishCheckpoint(boolean impact) {
    var track = DEFINITION.track();
    float length = track.centerlineLength();
    float progress = length - 2.2f;
    TrackPoint rivalPoint = track.pointAt(progress);
    TrackPoint tangent = track.tangentAt(progress);
    float heading = (float) Math.toDegrees(Math.atan2(tangent.x(), tangent.y()));
    TrackPoint playerPoint = impact ? track.pointAt(progress + 55f)
        : new TrackPoint(100_000f, 100_000f);
    TrackDefinition fixture = new TrackDefinition(DEFINITION.id(), track,
        new Spawn(playerPoint, heading), DEFINITION.finishLine(), DEFINITION.brakingZones(),
        DEFINITION.obstacles(), DEFINITION.cones(), DEFINITION.runoff(), DEFINITION.pitLane());
    TrackSession session = new TrackSession(fixture, BirdConfig.defaults(),
        new SplittableRandom(2));
    session.setTrainingRivalEnabled(true);
    primeRivalLap(session);
    Astra rival = reflectedRivalAstra(session);
    rival.setPosition(rivalPoint.x(), rivalPoint.y());
    rival.setHeadingDegrees(heading);
    rival.applyCollisionVelocity(tangent.x() * 900f, tangent.y() * 900f);
    reflectedRivalSampler(session).update(rival.x(), rival.y(), heading, 0f);
    setRivalStintOnTrack(session);
    if (impact) {
      session.astra().applyCollisionVelocity(-tangent.x() * 900f, -tangent.y() * 900f);
    }
    return session;
  }

  private static void primeRivalLap(TrackSession session) {
    CheckpointLapTracker tracker = reflectedField(session, "rivalLaps", CheckpointLapTracker.class);
    float length = DEFINITION.track().centerlineLength();
    TrackPoint beforeFinish = DEFINITION.track().pointAt(length - 10f);
    TrackPoint afterFinish = DEFINITION.track().pointAt(10f);
    tracker.step(beforeFinish.x(), beforeFinish.y(), afterFinish.x(), afterFinish.y(), 0.02);
    for (float progress = 10f; progress + 10f < length - 10f; progress += 10f) {
      TrackPoint from = DEFINITION.track().pointAt(progress);
      TrackPoint to = DEFINITION.track().pointAt(progress + 10f);
      tracker.step(from.x(), from.y(), to.x(), to.y(), 0.01);
    }
    assertTrue(tracker.timer().running() && reflectedInt(tracker, "nextGate")
        == DEFINITION.track().checkpoints().size(),
        "fixture primes an armed lap after every ordered checkpoint gate");
  }

  private static Astra reflectedRivalAstra(TrackSession session) {
    Object vehicle = reflectedField(session, "secondaryVehicle", Object.class);
    return reflectedField(vehicle, "astra", Astra.class);
  }

  private static SurfaceSampler reflectedRivalSampler(TrackSession session) {
    Object vehicle = reflectedField(session, "secondaryVehicle", Object.class);
    return reflectedField(vehicle, "sampler", SurfaceSampler.class);
  }

  private static void setRivalStintOnTrack(TrackSession session) {
    Object stint = reflectedField(session, "rivalStint", Object.class);
    try {
      Class<?> stateType = Class.forName(
          "com.davidpe.overdriverally.application.TrainingRivalStint$State");
      @SuppressWarnings({"rawtypes", "unchecked"})
      Object onTrack = Enum.valueOf((Class) stateType, "ON_TRACK");
      reflectedField(stint, "state", Object.class, onTrack);
    } catch (ReflectiveOperationException error) {
      throw new AssertionError("cannot set deterministic stint fixture", error);
    }
  }

  private static int reflectedInt(Object target, String name) {
    try {
      Field field = target.getClass().getDeclaredField(name);
      field.setAccessible(true);
      return field.getInt(target);
    } catch (ReflectiveOperationException error) {
      throw new AssertionError("cannot read deterministic fixture field " + name, error);
    }
  }

  private static <T> T reflectedField(Object target, String name, Class<T> type) {
    return reflectedField(target, name, type, null);
  }

  private static <T> T reflectedField(Object target, String name, Class<T> type, Object value) {
    try {
      Field field = target.getClass().getDeclaredField(name);
      field.setAccessible(true);
      if (value != null) field.set(target, value);
      return type.cast(field.get(target));
    } catch (ReflectiveOperationException error) {
      throw new AssertionError("cannot access deterministic fixture field " + name, error);
    }
  }

  private static void assertResolvedPairAgainstWall(TrackSession session,
      StaticObstacle wall, String description) {
    CollisionSolver solver = new CollisionSolver();
    var layout = AstraSpriteLayout.measured();
    var shape = new CollisionSolver.BodyShape(
        layout.visibleLengthWorld(Astra.SteeringPose.STRAIGHT) * 0.5f + 0.5f,
        layout.visibleWidthWorld(Astra.SteeringPose.STRAIGHT) * 0.5f + 0.5f);
    boolean impacted = false;
    long previousImpulseCount = 0;
    for (int tick = 0; tick < 500; tick++) {
      session.step(DrivingActions.neutral(), STEP);
      long impulseCount = session.trainingRivalImpulseCount();
      assertTrue(impulseCount - previousImpulseCount <= 1,
          description + " applies at most one car-pair impulse per fixed step");
      previousImpulseCount = impulseCount;
      impacted |= session.trainingRivalImpulseCount() > 0;
      var player = session.astra().snapshot();
      var rival = session.trainingRivalSnapshot();
      var playerPose = new CollisionSolver.Pose(player.x(), player.y(), player.headingDegrees());
      var rivalPose = new CollisionSolver.Pose(rival.x(), rival.y(), rival.headingDegrees());
      var playerWall = solver.resolve(playerPose, playerPose, 0f, 0f, shape,
          java.util.List.of(wall), STEP);
      var rivalWall = solver.resolve(rivalPose, rivalPose, 0f, 0f, shape,
          java.util.List.of(wall), STEP);
      float playerPenetration = playerWall.contacts().stream()
          .map(CollisionSolver.Contact::penetration).max(Float::compare).orElse(0f);
      float rivalPenetration = rivalWall.contacts().stream()
          .map(CollisionSolver.Contact::penetration).max(Float::compare).orElse(0f);
      assertTrue(playerPenetration <= 0.05f,
          description + " Astra wall penetration at tick " + tick + ": " + playerPenetration);
      assertTrue(rivalPenetration <= 0.05f,
          description + " Impreza wall penetration at tick " + tick + ": " + rivalPenetration);
      assertFalse(solver.overlaps(playerPose, shape, rivalPose, shape),
          description + " cars overlap after tick " + tick);
    }
    assertTrue(impacted, description + " must include a real finite-mass pair impact");
  }

  private static TrackSession rivalAgainstSideWall() {
    TrackPoint start = new TrainingRivalStint(DEFINITION.track(), DEFINITION.pitLane(), rivalStall(DEFINITION.pitLane()),
        new SplittableRandom(2)).initialPosition();
    StaticObstacle wall = wallForRival();
    var obstacles = new ArrayList<com.davidpe.overdriverally.domain.collision.TrackObstacle>(
        DEFINITION.obstacles());
    obstacles.add(wall);
    TrackDefinition fixture = new TrackDefinition(DEFINITION.id(), DEFINITION.track(),
        new Spawn(new TrackPoint(start.x(), start.y() - 80f), 0f), DEFINITION.finishLine(),
        DEFINITION.brakingZones(), obstacles, DEFINITION.cones(), DEFINITION.runoff(),
        DEFINITION.pitLane());
    return new TrackSession(fixture, BirdConfig.defaults(), new SplittableRandom(2));
  }

  private static TrackSession playerAgainstSideWall() {
    TrackPoint start = new TrainingRivalStint(DEFINITION.track(), DEFINITION.pitLane(), rivalStall(DEFINITION.pitLane()),
        new SplittableRandom(2)).initialPosition();
    StaticObstacle wall = wallForRival();
    var obstacles = new ArrayList<com.davidpe.overdriverally.domain.collision.TrackObstacle>(
        DEFINITION.obstacles());
    obstacles.add(wall);
    TrackDefinition fixture = new TrackDefinition(DEFINITION.id(), DEFINITION.track(),
        new Spawn(new TrackPoint(start.x(), start.y() + 46f), 270f), DEFINITION.finishLine(),
        DEFINITION.brakingZones(), obstacles, DEFINITION.cones(), DEFINITION.runoff(),
        DEFINITION.pitLane());
    return new TrackSession(fixture, BirdConfig.defaults(), new SplittableRandom(2));
  }

  private static StaticObstacle wallForRival() {
    TrackPoint start = new TrainingRivalStint(DEFINITION.track(), DEFINITION.pitLane(), rivalStall(DEFINITION.pitLane()),
        new SplittableRandom(2)).initialPosition();
    return StaticObstacle.rectangle("pair-wall", new ObstacleMaterial(0f, 0.1f),
        start.x() - 250f, start.y() + 81f, 90f, 900f, 24f);
  }

  private static void positionRivalForPlayerWallImpact(TrackSession session) {
    try {
      Field vehicleField = TrackSession.class.getDeclaredField("secondaryVehicle");
      vehicleField.setAccessible(true);
      Object vehicle = vehicleField.get(session);
      Field astraField = vehicle.getClass().getDeclaredField("astra");
      astraField.setAccessible(true);
      Astra rival = (Astra) astraField.get(vehicle);
      TrackPoint start = new TrainingRivalStint(DEFINITION.track(), DEFINITION.pitLane(), rivalStall(DEFINITION.pitLane()),
          new SplittableRandom(2)).initialPosition();
      rival.setPosition(start.x(), start.y() - 35f);
      rival.setHeadingDegrees(270f);
      rival.applyCollisionVelocity(0f, 820f);
    } catch (ReflectiveOperationException error) {
      throw new AssertionError("cannot set deterministic pair fixture", error);
    }
  }

  private static TrackSession sessionAtContactCourse(Impact impact) {
    var lane = DEFINITION.pitLane();
    TrackPoint rivalStart = new TrainingRivalStint(DEFINITION.track(), lane, rivalStall(lane),
        new SplittableRandom(2)).initialPosition();
    TrackPoint tangent = DEFINITION.track().tangentAt(39_960f);
    float tx = tangent.x();
    float ty = tangent.y();
    float offsetX;
    float offsetY;
    float velocityX;
    float velocityY;
    switch (impact) {
      case REAR -> {
        offsetX = -tx * 115f; offsetY = -ty * 115f;
        velocityX = tx * 820f; velocityY = ty * 820f;
      }
      case HEAD_ON -> {
        offsetX = tx * 115f; offsetY = ty * 115f;
        velocityX = -tx * 820f; velocityY = -ty * 820f;
      }
      default -> {
        float sideX = ty;
        float sideY = -tx;
        offsetX = sideX * 105f; offsetY = sideY * 105f;
        velocityX = -sideX * 820f; velocityY = -sideY * 820f;
      }
    }
    Astra player = new Astra(rivalStart.x() + offsetX, rivalStart.y() + offsetY);
    player.setHeadingDegrees((float) Math.toDegrees(Math.atan2(velocityX, velocityY)));
    player.applyCollisionVelocity(velocityX, velocityY);
    return new TrackSession(player, new SurfaceSampler(SURFACE), BirdConfig.defaults(),
        new SplittableRandom(2));
  }

  private static float velocityDelta(Astra.Snapshot before, Astra.Snapshot after) {
    return (float) Math.hypot(after.velocityX() - before.velocityX(),
        after.velocityY() - before.velocityY());
  }

  private static com.davidpe.overdriverally.domain.track.PitStall rivalStall(
      com.davidpe.overdriverally.domain.track.PitLaneLayout lane) {
    return PracticeTrackPitStalls.create(DEFINITION.track(), lane).get(0);
  }

  private static boolean overlaps(Astra.Snapshot a, Astra.Snapshot b) {
    var layout = AstraSpriteLayout.measured();
    float halfLength = layout.visibleLengthWorld(Astra.SteeringPose.STRAIGHT) * 0.5f + 0.5f;
    float halfWidth = layout.visibleWidthWorld(Astra.SteeringPose.STRAIGHT) * 0.5f + 0.5f;
    var shape = new CollisionSolver.BodyShape(halfLength, halfWidth);
    return new CollisionSolver().overlaps(
        new CollisionSolver.Pose(a.x(), a.y(), a.headingDegrees()), shape,
        new CollisionSolver.Pose(b.x(), b.y(), b.headingDegrees()), shape);
  }

  private enum Impact { REAR, HEAD_ON, SIDE }
}
