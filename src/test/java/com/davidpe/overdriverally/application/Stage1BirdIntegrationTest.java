package com.davidpe.overdriverally.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.ambient.BirdConfig;
import com.davidpe.overdriverally.domain.ambient.BirdSnapshot;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.player.EngineTransmission;
import com.davidpe.overdriverally.domain.track.ConeBody;
import com.davidpe.overdriverally.domain.track.ConePlacement;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import org.junit.jupiter.api.Test;

/** OVE-110: ambient birds freeze on pause, rewind on reset and never alter gameplay. */
class Stage1BirdIntegrationTest {

    private static final double H = 1.0 / 120.0;
    private static final TrackDefinition DEFINITION = TrackDefinition.FIRST_CIRCUIT;
    private static final int CONE_INDEX = 1;

    /** Immediate first bird, long gap, fixed height/speed for deterministic assertions. */
    private static BirdConfig immediateBird() {
        return new BirdConfig(true, 99L, 0f, 0f, 120f, 120f,
                150f, 150f, 200f, 200f, 1_000f, 1.5f, 0f, 0f, 0f);
    }

    @Test
    void pauseFreezesTheBirdAndResumingContinuesTheSameFlight() {
        Stage1Session session = new Stage1Session(DEFINITION, immediateBird());
        session.step(DrivingActions.neutral(), H);
        BirdSnapshot bird = session.birdRenderState();
        assertTrue(bird.active());
        float x = bird.x();
        float y = bird.y();
        float height = bird.height();
        int frame = bird.wingFrame();

        session.pause();
        assertTrue(bird.active(), "pause does not discard the flight");
        assertEquals(x, bird.x(), 0f);
        assertEquals(y, bird.y(), 0f);
        assertEquals(height, bird.height(), 0f);
        assertEquals(frame, bird.wingFrame());

        session.step(DrivingActions.neutral(), H);
        assertTrue(bird.active());
        assertNotEquals(x, bird.x(), "resume continues the same crossing");
    }

    @Test
    void resetDiscardsTheBirdAndRewindsTheSchedule() {
        Stage1Session session = new Stage1Session(DEFINITION, immediateBird());
        session.step(DrivingActions.neutral(), H);
        assertTrue(session.birdRenderState().active());
        assertEquals(1, session.ambientBirds().launches());

        session.reset();
        assertFalse(session.birdRenderState().active());
        assertEquals(0, session.ambientBirds().launches());

        session.step(DrivingActions.neutral(), H);
        assertTrue(session.birdRenderState().active());
        assertEquals(1, session.ambientBirds().launches());
    }

    @Test
    void birdsDoNotChangeTheCarConeTimingOrTransmissionDuringACollision() {
        Stage1Session withBirds = approach(immediateBird(), 600f);
        Stage1Session withoutBirds = approach(BirdConfig.disabled(), 600f);

        for (int step = 0; step < 600; step++) {
            DrivingActions actions = step % 240 < 180
                    ? new DrivingActions(1f, 0f, step % 80 < 40 ? 0.35f : -0.2f, false)
                    : DrivingActions.neutral();
            withBirds.step(actions, H);
            withoutBirds.step(actions, H);
        }
        assertTrue(withBirds.ambientBirds().launches() > 0, "the bird actually flew");
        assertGameplayEquals(withBirds, withoutBirds);
    }

    @Test
    void birdTrajectoryIsDeterministicAtThirtySixtyAndOneHundredTwentyFps() {
        Snapshot at30 = runAtFps(30);
        Snapshot at60 = runAtFps(60);
        Snapshot at120 = runAtFps(120);
        compare(at30, at60);
        compare(at60, at120);
    }

    private static void compare(Snapshot expected, Snapshot actual) {
        assertEquals(expected.active, actual.active);
        assertEquals(expected.x, actual.x, 1e-3f);
        assertEquals(expected.y, actual.y, 1e-3f);
        assertEquals(expected.height, actual.height, 1e-3f);
        assertEquals(expected.wingFrame, actual.wingFrame);
    }

    private static Snapshot runAtFps(int fps) {
        Stage1Session session = new Stage1Session(DEFINITION, immediateBird());
        double dt = 1.0 / fps;
        int frames = (int) Math.round(2.0 * fps);
        for (int frame = 0; frame < frames; frame++) {
            session.step(DrivingActions.neutral(), dt);
        }
        BirdSnapshot bird = session.birdRenderState();
        return new Snapshot(bird.active(), bird.x(), bird.y(), bird.height(), bird.wingFrame());
    }

    private static void assertGameplayEquals(Stage1Session expected, Stage1Session actual) {
        Astra expectedCar = expected.astra();
        Astra actualCar = actual.astra();
        assertEquals(expectedCar.x(), actualCar.x(), 0f);
        assertEquals(expectedCar.y(), actualCar.y(), 0f);
        assertEquals(expectedCar.headingDegrees(), actualCar.headingDegrees(), 0f);
        assertEquals(expectedCar.velocityX(), actualCar.velocityX(), 0f);
        assertEquals(expectedCar.velocityY(), actualCar.velocityY(), 0f);

        for (int index = 0; index < expected.cones().size(); index++) {
            ConeBody left = expected.cones().get(index);
            ConeBody right = actual.cones().get(index);
            assertEquals(left.state(), right.state());
            assertEquals(left.x(), right.x(), 0f);
            assertEquals(left.y(), right.y(), 0f);
            assertEquals(left.height(), right.height(), 0f);
            assertEquals(left.spinDegrees(), right.spinDegrees(), 0f);
        }

        assertEquals(expected.lapTimer().currentSeconds(),
                actual.lapTimer().currentSeconds(), 0.0);
        assertEquals(expected.lapTimer().lastSeconds(), actual.lapTimer().lastSeconds(), 0.0);
        assertEquals(expected.lapTimer().completedLaps(), actual.lapTimer().completedLaps());
        EngineTransmission.Snapshot leftEngine = expected.engineSnapshot();
        EngineTransmission.Snapshot rightEngine = actual.engineSnapshot();
        assertEquals(leftEngine.gear(), rightEngine.gear());
        assertEquals(leftEngine.rpm(), rightEngine.rpm(), 0f);
    }

    private static Stage1Session approach(BirdConfig birdConfig, float speed) {
        Stage1Session session = new Stage1Session(DEFINITION, birdConfig);
        ConePlacement placement = DEFINITION.cones().get(CONE_INDEX);
        float heading = placement.headingDegrees();
        float forwardX = (float) Math.sin(Math.toRadians(heading));
        float forwardY = (float) Math.cos(Math.toRadians(heading));
        Astra astra = session.astra();
        astra.setPosition(placement.centerX() - forwardX * 80f,
                placement.centerY() - forwardY * 80f);
        astra.setHeadingDegrees(heading);
        astra.setVelocity(forwardX * speed, forwardY * speed);
        session.reset();
        return session;
    }

    private record Snapshot(boolean active, float x, float y, float height, int wingFrame) {
    }
}
