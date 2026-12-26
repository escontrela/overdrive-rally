package com.davidpe.overdriverally.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.track.ConeBody;
import com.davidpe.overdriverally.domain.track.ConePlacement;
import com.davidpe.overdriverally.domain.track.ConeState;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import org.junit.jupiter.api.Test;

/** OVE-108: first launch/landing, second-hit rolling, pause/reset and deterministic fixed step. */
class Stage1ConeIntegrationTest {

    private static final double H = 1.0 / 120.0;
    private static final TrackDefinition DEFINITION = TrackDefinition.FIRST_CIRCUIT;
    private static final int CONE_INDEX = 1;

    @Test
    void firstImpactLaunchesTheConeAndTheCarKeepsAlmostAllItsSpeed() {
        TrackSession session = approach(600f);
        ConeBody cone = session.cones().get(CONE_INDEX);
        float speedBeforeImpact = session.astra().speed();
        for (int step = 0; step < 40 && cone.state() == ConeState.UPRIGHT; step++) {
            speedBeforeImpact = session.astra().speed();
            session.step(DrivingActions.neutral(), H);
        }

        assertEquals(ConeState.AIRBORNE, cone.state());
        assertTrue(cone.height() > 0f);
        assertTrue(cone.speed() > 100f, "the cone receives a visible horizontal impulse");
        assertTrue(session.astra().speed() > speedBeforeImpact * 0.98f,
                "the cone barely slows the much heavier car");
        assertTrue(session.coneRenderStates().get(CONE_INDEX).height() >= 0f);
    }

    @Test
    void coneImpactProducesDistinctLightPropCue() {
        TrackSession session=approach(600f);
        boolean heardCone=false;
        for(int tick=0;tick<40;tick++){
            session.step(DrivingActions.neutral(),H);
            heardCone|=session.drainImpactCues().stream().anyMatch(c->c.kind()==ImpactCue.Kind.CONE);
        }
        assertTrue(heardCone);
        assertTrue(session.drainImpactCues().isEmpty());
    }

    @Test
    void firstImpactFallsAndASecondImpactRollsToRest() {
        TrackSession session = approach(600f);
        for (int step = 0; step < 600; step++) {
            session.step(DrivingActions.neutral(), H);
            if (session.cones().get(CONE_INDEX).state() == ConeState.RESTING) {
                break;
            }
        }
        ConeBody cone = session.cones().get(CONE_INDEX);
        assertTrue(cone.state() == ConeState.RESTING || cone.state() == ConeState.TOPPLED,
                "the first launch lands as a toppled/resting cone");
        float landedX = cone.x();
        float landedY = cone.y();

        float heading = (float) Math.toDegrees(Math.atan2(
                landedX - session.astra().x(), landedY - session.astra().y()));
        float forwardX = (float) Math.sin(Math.toRadians(heading));
        float forwardY = (float) Math.cos(Math.toRadians(heading));
        session.astra().setPosition(landedX - forwardX * 70f, landedY - forwardY * 70f);
        session.astra().setHeadingDegrees(heading);
        session.astra().setVelocity(forwardX * 500f, forwardY * 500f);
        session.pause(); // re-sync the car without restoring cone positions

        boolean rolled = false;
        for (int step = 0; step < 120; step++) {
            session.step(DrivingActions.neutral(), H);
            if (session.cones().get(CONE_INDEX).state() == ConeState.ROLLING) {
                rolled = true;
                break;
            }
        }
        assertTrue(rolled, "the second impact starts rolling");
        assertNotEquals(ConeState.UPRIGHT, cone.state());

        for (int step = 0; step < 1_200; step++) {
            session.step(DrivingActions.neutral(), H);
        }
        assertEquals(ConeState.RESTING, cone.state(), "rolling friction reaches rest");
        assertEquals(0f, cone.speed(), 1e-3f);
        assertTrue(Math.hypot(cone.x() - landedX, cone.y() - landedY) > 1f,
                "the cone does not return to its landing position");
    }

    @Test
    void pauseFreezesTheConeAndResetRestoresEveryPlacement() {
        TrackSession session = approach(600f);
        for (int step = 0; step < 120; step++) {
            session.step(DrivingActions.neutral(), H);
        }
        ConeBody cone = session.cones().get(CONE_INDEX);
        ConeState state = cone.state();
        float x = cone.x();
        float y = cone.y();
        float height = cone.height();

        session.pause();
        assertEquals(state, cone.state(), "pause keeps the cone state");
        assertEquals(x, cone.x(), 0f);
        assertEquals(y, cone.y(), 0f);
        assertEquals(height, cone.height(), 0f);
        assertEquals(x, session.coneRenderStates().get(CONE_INDEX).x(), 1e-3f);

        session.reset();
        for (ConeBody body : session.cones()) {
            ConePlacement placement = body.placement();
            assertEquals(ConeState.UPRIGHT, body.state());
            assertEquals(placement.centerX(), body.x(), 1e-3f);
            assertEquals(placement.centerY(), body.y(), 1e-3f);
            assertEquals(0f, body.height(), 0f);
            assertEquals(0f, body.speed(), 1e-3f);
        }
    }

    @Test
    void twoHundredKilometresPerHourStillFindsTheSmallCone() {
        TrackSession session = approach(909f);
        ConeBody cone = session.cones().get(CONE_INDEX);
        for (int step = 0; step < 40 && cone.state() == ConeState.UPRIGHT; step++) {
            session.step(DrivingActions.neutral(), H);
        }
        assertTrue(cone.state() != ConeState.UPRIGHT,
                "the pair broad/narrow phase catches the small body at maximum speed");
    }

    @Test
    void coneTrajectoryIsDeterministicAtThirtySixtyAndOneHundredTwentyFps() {
        ConeState at30 = runAtFps(30);
        ConeState at60 = runAtFps(60);
        ConeState at120 = runAtFps(120);
        assertEquals(at30, at60);
        assertEquals(at60, at120);
    }

    private static ConeState runAtFps(int fps) {
        TrackSession session = approach(600f);
        double dt = 1.0 / fps;
        int frames = (int) Math.round(3.0 * fps);
        for (int frame = 0; frame < frames; frame++) {
            session.step(DrivingActions.neutral(), dt);
        }
        return session.cones().get(CONE_INDEX).state();
    }

    private static TrackSession approach(float speed) {
        TrackSession session = new TrackSession(DEFINITION);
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
}
