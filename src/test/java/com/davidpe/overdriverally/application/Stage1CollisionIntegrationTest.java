package com.davidpe.overdriverally.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.collision.ObstacleMaterial;
import com.davidpe.overdriverally.domain.collision.StaticObstacle;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.track.Spawn;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import java.util.List;
import org.junit.jupiter.api.Test;

/** OVE-96: fixed-step integration, solid response and lap-safety around an impact. */
class Stage1CollisionIntegrationTest {

    private static final DrivingActions THROTTLE = new DrivingActions(1f, 0f, 0f, false);
    private static final ObstacleMaterial WALL_MATERIAL = new ObstacleMaterial(0.2f, 0.5f);
    private static final float WALL_OFFSET = 180f;
    private static final float WALL_DEPTH = 20f;

    @Test
    void throttleIntoWallStopsOutsideItAndNeverStartsALap() {
        TrackDefinition definition = withWall();
        Stage1Session session = new Stage1Session(definition);
        float wallFace = definition.spawn().position().x() - WALL_OFFSET + WALL_DEPTH / 2f;
        float minimumCentreX = wallFace + 32f + 0.4f; // car half length plus solver skin

        for (int frame = 0; frame < 900; frame++) {
            session.step(THROTTLE, 1f / 60f);
            Astra.Snapshot visual = session.visualSnapshot();
            assertTrue(Float.isFinite(visual.x()) && Float.isFinite(visual.y()));
            assertTrue(visual.x() >= minimumCentreX,
                    "interpolated visual never crosses the wall at frame " + frame);
        }
        assertTrue(session.astra().x() >= minimumCentreX);
        assertFalse(session.lapTimer().running(),
                "the wall is before the finish line, so no lap is armed");
        assertTrue(session.astra().speed() < 500f, "the repeated frontal impact dissipates energy");
    }

    @Test
    void fixedStepCollisionIsDeterministicAcrossFrameRates() {
        Astra at30 = runAtFps(30, 3.0);
        Astra at60 = runAtFps(60, 3.0);
        Astra at144 = runAtFps(144, 3.0);
        assertEquals(at30.x(), at60.x(), 1e-2f);
        assertEquals(at30.y(), at60.y(), 1e-2f);
        assertEquals(at30.velocityX(), at60.velocityX(), 1e-2f);
        assertEquals(at30.velocityY(), at60.velocityY(), 1e-2f);
        assertEquals(at30.x(), at144.x(), 1e-2f);
        assertEquals(at30.y(), at144.y(), 1e-2f);
        assertEquals(at30.velocityX(), at144.velocityX(), 1e-2f);
        assertEquals(at30.velocityY(), at144.velocityY(), 1e-2f);
    }

    @Test
    void anObstacleCollectionThatIsEmptyKeepsThePreviousDrivingBehaviour() {
        Stage1Session plain = new Stage1Session(plainDefinition());
        Stage1Session withFarStands = new Stage1Session(TrackDefinition.FIRST_CIRCUIT);
        for (int frame = 0; frame < 300; frame++) {
            plain.step(THROTTLE, 1f / 60f);
            withFarStands.step(THROTTLE, 1f / 60f);
            assertEquals(plain.astra().x(), withFarStands.astra().x(), 1e-4f);
            assertEquals(plain.astra().y(), withFarStands.astra().y(), 1e-4f);
            assertEquals(plain.astra().velocityX(), withFarStands.astra().velocityX(), 1e-4f);
            assertEquals(plain.astra().velocityY(), withFarStands.astra().velocityY(), 1e-4f);
        }
    }

    @Test
    void pauseAndResetAfterImpactLeaveNoStaleContactOrInterpolation() {
        Stage1Session session = new Stage1Session(withWall());
        for (int frame = 0; frame < 240; frame++) {
            session.step(THROTTLE, 1f / 60f);
        }
        session.pause();
        assertEquals(0f, session.alpha(), 0f);
        assertEquals(session.astra().x(), session.visualSnapshot().x(), 0f);
        assertEquals(session.astra().y(), session.visualSnapshot().y(), 0f);
        session.reset();
        session.step(DrivingActions.neutral(), 1f / 60f);
        assertTrue(Float.isFinite(session.astra().x()));
        assertTrue(Float.isFinite(session.astra().y()));
    }

    private static Astra runAtFps(int fps, double seconds) {
        Stage1Session session = new Stage1Session(withWall());
        double dt = 1.0 / fps;
        int frames = (int) Math.round(seconds * fps);
        for (int frame = 0; frame < frames; frame++) {
            session.step(THROTTLE, dt);
        }
        return session.astra();
    }

    private static TrackDefinition withWall() {
        TrackDefinition base = TrackDefinition.FIRST_CIRCUIT;
        Spawn spawn = base.spawn();
        StaticObstacle wall = StaticObstacle.rectangle("test-wall", WALL_MATERIAL,
                spawn.position().x() - WALL_OFFSET, spawn.position().y(), 0f, 250f, WALL_DEPTH);
        return new TrackDefinition("test-collision", base.track(), spawn, base.finishLine(),
                base.brakingZones(), List.of(wall));
    }

    private static TrackDefinition plainDefinition() {
        TrackDefinition base = TrackDefinition.FIRST_CIRCUIT;
        return new TrackDefinition("test-plain", base.track(), base.spawn(), base.finishLine(),
                base.brakingZones(), List.of());
    }
}
