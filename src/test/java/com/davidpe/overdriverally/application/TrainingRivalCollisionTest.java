package com.davidpe.overdriverally.application;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.ambient.BirdConfig;
import com.davidpe.overdriverally.domain.collision.CollisionSolver;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.AstraSpriteLayout;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.player.SurfaceSampler;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import com.davidpe.overdriverally.domain.track.TrackSurface;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

class TrainingRivalCollisionTest {
  private static final float STEP = 1f / 120f;
  private static final TrackDefinition DEFINITION = TrackDefinition.FIRST_CIRCUIT;
  private static final TrackSurface SURFACE = new TrackSurface(DEFINITION.track(),
      DEFINITION.runoff().sand(), DEFINITION.pitLane());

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

  private static TrackSession sessionAtContactCourse(Impact impact) {
    var lane = DEFINITION.pitLane();
    TrackPoint rivalStart = new TrainingRivalStint(DEFINITION.track(), lane,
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
