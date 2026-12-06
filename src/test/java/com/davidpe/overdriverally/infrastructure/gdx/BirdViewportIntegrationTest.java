package com.davidpe.overdriverally.infrastructure.gdx;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.application.Stage1Session;
import com.davidpe.overdriverally.domain.ambient.BirdSnapshot;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import org.junit.jupiter.api.Test;

/**
 * OVE-110 correction: repeated flights cross the live follow-camera viewport at every zoom while
 * the car is actually driving, rather than being anchored to a stale launch position.
 */
class BirdViewportIntegrationTest {

    private static final float WORLD_WIDTH = 800f;
    private static final float WORLD_HEIGHT = 600f;

    @Test
    void repeatedFlightsCrossTheLiveViewportAtEveryCameraDistance() {
        for (float zoom : new float[] {1.0f, 1.25f, 1.375f}) {
            assertCrossings(zoom);
        }
    }

    private static void assertCrossings(float zoom) {
        Stage1Session session = new Stage1Session(TrackDefinition.FIRST_CIRCUIT);
        Astra astra = session.astra();
        astra.setVelocity(astra.forwardX() * 350f, astra.forwardY() * 350f);
        session.reset();

        float visibleWidth = WORLD_WIDTH * zoom;
        float visibleHeight = WORLD_HEIGHT * zoom;
        FollowCameraState camera = new FollowCameraState(astra.x(), astra.y(), visibleHeight, 32f);
        DrivingActions actions = new DrivingActions(0.6f, 0f, 0f, false);

        int flights = 0;
        int completed = 0;
        int insideSteps = 0;
        int minInsideSteps = Integer.MAX_VALUE;
        boolean wasActive = false;

        for (int frame = 0; frame < 60 * 120; frame++) {
            session.step(actions, 1.0 / 60.0);
            camera.update(session.visualSnapshot(), 1f / 60f, visibleWidth, visibleHeight);
            BirdSnapshot bird = session.birdRenderState();

            if (bird.active() && !wasActive) {
                flights++;
                insideSteps = 0;
            }
            if (bird.active() && inside(camera, bird.x(), bird.y(), visibleWidth, visibleHeight)
                    && inside(camera, bird.x(), bird.y() + bird.height(), visibleWidth,
                            visibleHeight)) {
                insideSteps++;
            }
            if (wasActive && !bird.active()) {
                completed++;
                minInsideSteps = Math.min(minInsideSteps, insideSteps);
            }
            wasActive = bird.active();
        }

        assertTrue(flights >= 4, "several flights occur in a 120 s driving session at zoom " + zoom);
        assertTrue(completed >= 3, "completed flights exist at zoom " + zoom);
        assertTrue(minInsideSteps >= 20,
                "ground shadow and elevated sprite both cross the live viewport at zoom " + zoom);
    }

    private static boolean inside(FollowCameraState camera, float x, float y,
            float visibleWidth, float visibleHeight) {
        return Math.abs(x - camera.x()) <= visibleWidth / 2f
                && Math.abs(y - camera.y()) <= visibleHeight / 2f;
    }
}
