package com.davidpe.overdriverally.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import org.junit.jupiter.api.Test;

/**
 * OVE-132/137: sand contact and guard-barrier collisions through the real fixed-step session.
 * The return straight (progress ~30 000) has a straight left barrier run at lateral +190.8, so
 * frontal, oblique, high-speed and rear-first impacts can be asserted against one analytic line.
 */
class Stage1SandBarrierIntegrationTest {

    private static final TrackDefinition DEF = TrackDefinition.FIRST_CIRCUIT;
    private static final float BARRIER_LATERAL = 190.8f;
    private static final float CAR_HALF_LENGTH = 32.5f;

    private static TrackPoint at(float progress, float lateral) {
        TrackPoint center = DEF.track().pointAt(progress);
        TrackPoint tangent = DEF.track().tangentAt(progress);
        return new TrackPoint(center.x() - tangent.y() * lateral,
                center.y() + tangent.x() * lateral);
    }

    private static float headingOf(TrackPoint tangent) {
        float degrees = (float) Math.toDegrees(Math.atan2(tangent.x(), tangent.y()));
        return degrees < 0f ? degrees + 360f : degrees;
    }

    private static TrackSession sessionAt(float progress, float lateral, float headingDegrees,
            float velocityX, float velocityY) {
        TrackSession session = new TrackSession(DEF);
        TrackPoint point = at(progress, lateral);
        session.astra().setPosition(point.x(), point.y());
        session.astra().setHeadingDegrees(headingDegrees);
        session.astra().setVelocity(velocityX, velocityY);
        session.reset(); // re-sync interpolation snapshots to the teleported pose
        return session;
    }

    private static void stepSeconds(TrackSession session, DrivingActions actions, int frames) {
        for (int i = 0; i < frames; i++) {
            session.step(actions, 1d / 60d);
        }
    }

    private static float lateralOf(com.davidpe.overdriverally.domain.player.Astra astra) {
        return DEF.track().lateralDistanceAt(astra.x(), astra.y());
    }

    @Test
    void frontalImpactOnSandStopsAtTheBarrierAndNeverCrossesIt() {
        // Heading north (0 deg) straight at the left rail, starting in the sand band.
        TrackSession session = sessionAt(30_000f, 130f, 0f, 0f, 600f);
        float maxLateral = -Float.MAX_VALUE;
        boolean contactedFromShoulder = false;
        for (int frame = 0; frame < 180; frame++) {
            session.step(DrivingActions.neutral(), 1d / 60d);
            float lateral = lateralOf(session.astra());
            maxLateral = Math.max(maxLateral, lateral);
            if (lateral > BARRIER_LATERAL - CAR_HALF_LENGTH - 3.5f - 2f)
                contactedFromShoulder |= session.sandFraction() > 0f || session.asphaltFraction() < 1f;
            assertTrue(lateral <= BARRIER_LATERAL - 3f,
                    "car centre never passes the rail inner face at frame " + frame);
            assertTrue(Float.isFinite(session.astra().x()) && Float.isFinite(session.astra().y()));
        }
        assertTrue(maxLateral > BARRIER_LATERAL - CAR_HALF_LENGTH - 3.5f - 2f,
                "the car actually reached the barrier: max centre lateral " + maxLateral);
        assertTrue(session.astra().speed() < 120f,
                "frontal impact dissipated the approach speed: " + session.astra().speed());
        assertTrue(contactedFromShoulder, "contact happened from the sand/kerb shoulder");
        assertTrue(Math.abs(Math.IEEEremainder(session.astra().headingDegrees(), 360)) < 1f,
                "a centred flat-face collision must never create a seam-induced spin");
        assertEquals(0, session.lapTimer().completedLaps());
    }

    @Test
    void highSpeedFrontalImpactDoesNotTunnelThroughTheRail() {
        TrackSession session = sessionAt(30_000f, 110f, 0f, 0f, 900f);
        for (int frame = 0; frame < 120; frame++) {
            session.step(DrivingActions.neutral(), 1d / 60d);
            assertTrue(lateralOf(session.astra())
                            <= BARRIER_LATERAL - CAR_HALF_LENGTH + 6f,
                    "900 u/s frontal impact must not tunnel at frame " + frame);
        }
        assertTrue(session.astra().speed() < 200f,
                "rail absorbed the high-speed impact: " + session.astra().speed());
    }

    @Test
    void obliqueImpactSlidesAlongTheRail() {
        // Heading and velocity north-east into the east-west rail: tangent motion must survive.
        TrackSession session = sessionAt(30_000f, 120f, 45f, 480f, 480f);
        float startX = session.astra().x();
        float maxLateral = -Float.MAX_VALUE;
        for (int frame = 0; frame < 180; frame++) {
            session.step(DrivingActions.neutral(), 1d / 60d);
            maxLateral = Math.max(maxLateral, lateralOf(session.astra()));
        }
        assertTrue(maxLateral < BARRIER_LATERAL - 20f,
                "oblique car stayed track-side of the rail: " + maxLateral);
        assertTrue(session.astra().x() - startX > 60f,
                "tangential slide along the rail advanced the car: "
                        + (session.astra().x() - startX));
    }

    @Test
    void rearFirstMotionIntoTheBarrierAlsoStopsWithoutCrossing() {
        // Car noses south (180 deg) but travels north: the rear meets the rail first. This is
        // the geometry of reversing toward the barrier; an almost central rear impact must not flip heading.
        TrackSession session = sessionAt(30_000f, 120f, 180f, 0f, 380f);
        float maxLateral = lateralOf(session.astra());
        boolean rebounded = false;
        for (int frame = 0; frame < 150; frame++) {
            float heading = session.astra().headingDegrees();
            session.step(DrivingActions.neutral(), 1d / 60d);
            assertTrue(lateralOf(session.astra()) <= BARRIER_LATERAL - 20f,
                    "rear-first contact must not cross the rail");
            maxLateral = Math.max(maxLateral, lateralOf(session.astra()));
            rebounded |= maxLateral - lateralOf(session.astra()) > 10f;
            assertTrue(Math.abs(Math.IEEEremainder(session.astra().headingDegrees() - heading, 360)) < 8,
                    "rotation is integrated continuously, never an instant sprite flip");
            assertFalse(session.astra().reverseEngaged(), "rebounding does not select reverse");
        }
        assertTrue(rebounded, "the rail sends the car back into the runoff, not a dead stop");
        assertTrue(Math.abs(180f - session.astra().headingDegrees()) < 45f,
                "near-central rear contact may yaw at a rail seam but must not reverse orientation");
        assertTrue(session.astra().speed() < 120f);
    }

    @Test
    void sandPullsUnderThrottleAndCoastsSlowerThanAsphalt() {
        DrivingActions throttle = new DrivingActions(1f, 0f, 0f, false);
        float eastHeading = headingOf(DEF.track().tangentAt(29_000f));

        // Under throttle the car pulls away on sand (surface ceiling 620 > achieved speed here).
        TrackSession pulling = sessionAt(29_000f, 140f, eastHeading, 0f, 0f);
        stepSeconds(pulling, throttle, 30);
        assertEquals(1f, pulling.sandFraction(), 1e-6f, "fully on sand under throttle");
        assertTrue(pulling.astra().speed() > 40f,
                "sand still pulls: " + pulling.astra().speed());
        assertTrue(pulling.sandMask() != 0);

        // Coasting at the same entry speed, sand resistance (190) bleeds speed faster than
        // asphalt (120) over one second on the same straight.
        TrackSession sand = sessionAt(29_000f, 140f, eastHeading, 500f, 0f);
        stepSeconds(sand, DrivingActions.neutral(), 60);
        TrackSession asphalt = sessionAt(29_000f, 0f, eastHeading, 500f, 0f);
        stepSeconds(asphalt, DrivingActions.neutral(), 60);
        assertTrue(sand.astra().speed() < asphalt.astra().speed() - 30f,
                "sand coast decel > asphalt: sand=" + sand.astra().speed()
                        + " asphalt=" + asphalt.astra().speed());
        assertEquals(0, sand.lapTimer().completedLaps(),
                "driving on sand never completes a lap");
        assertTrue(Double.isNaN(sand.lapTimer().bestSeconds()),
                "no record can be produced from a sand excursion");
    }

    @Test
    void pauseAndResetAfterSandBarrierContactLeaveCleanState() {
        TrackSession session = sessionAt(30_000f, 130f, 0f, 0f, 600f);
        stepSeconds(session, DrivingActions.neutral(), 60);
        session.pause();
        assertEquals(0f, session.alpha(), 0f);
        assertEquals(session.astra().x(), session.visualSnapshot().x(), 0f);
        assertEquals(session.astra().y(), session.visualSnapshot().y(), 0f);

        session.reset();
        assertFalse(session.astra().snapshot().reverseEngaged());
        assertFalse(session.astra().snapshot().brakingLights());
        for (int i = 0; i < session.cones().size(); i++) {
            assertEquals(DEF.cones().get(i).centerX(), session.cones().get(i).x(), 0f,
                    "cone " + i + " restored by reset");
            assertEquals(DEF.cones().get(i).centerY(), session.cones().get(i).y(), 0f);
        }
        // The sampler still classifies sand correctly after the reset (no stale contact state).
        session.step(DrivingActions.neutral(), 1d / 60d);
        assertTrue(Float.isFinite(session.astra().x()) && Float.isFinite(session.astra().y()));
        assertTrue(session.asphaltFraction() + session.sandFraction() <= 1f + 1e-6f);
    }
}
