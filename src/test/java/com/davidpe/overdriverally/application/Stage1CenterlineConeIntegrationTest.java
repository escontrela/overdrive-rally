package com.davidpe.overdriverally.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.track.ConeBody;
import com.davidpe.overdriverally.domain.track.ConePlacement;
import com.davidpe.overdriverally.domain.track.ConeState;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.PracticeTrackCenterlineCones;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * OVE-169: the OVE-165 centerline row is passable cleanly in either lane through the real session
 * fixed step, a centre hit knocks a cone with the existing launch behaviour, and session reset
 * restores every row cone. Checkpoints and lap timing are untouched by construction (the row is
 * plain cone circuit data, like the OVE-104 shoulder groups).
 */
class Stage1CenterlineConeIntegrationTest {

    private static final double H = 1.0 / 120.0;
    private static final TrackDefinition DEFINITION = TrackDefinition.FIRST_CIRCUIT;
    private static final PracticeTrack TRACK = PracticeTrack.FIRST_CIRCUIT;
    private static final List<ConePlacement> ROW = DEFINITION.cones().stream()
            .filter(cone -> cone.groupId().equals(PracticeTrackCenterlineCones.GROUP_ID))
            .toList();
    private static final DrivingActions CRUISE = new DrivingActions(0.45f, 0f, 0f, false);

    @Test
    void leftLanePassesTheWholeRowWithoutTouchingAnyCone() {
        passInLane(1f);
    }

    @Test
    void rightLanePassesTheWholeRowWithoutTouchingAnyCone() {
        passInLane(-1f);
    }

    @Test
    void centreHitLaunchesAConeAndResetRestoresTheRow() {
        ConePlacement target = ROW.get(ROW.size() / 2);
        Stage1Session session = new Stage1Session(DEFINITION);
        placeCarOnLaneCentre(session, target.progress() - 80f, 0f, 600f);
        ConeBody cone = rowBody(session, target.id());
        float speedBefore = 0f;
        for (int step = 0; step < 120 && cone.state() == ConeState.UPRIGHT; step++) {
            speedBefore = session.astra().speed();
            session.step(DrivingActions.neutral(), H);
        }
        assertEquals(ConeState.AIRBORNE, cone.state(), "centre hit launches the row cone");
        assertTrue(cone.height() > 0f, "launched cone rises on the existing parabola");
        assertTrue(cone.speed() > 100f, "the cone receives the existing launch impulse");
        assertTrue(session.astra().speed() > speedBefore * 0.95f,
                "the light cone barely slows the car (no permanent wall)");

        session.reset();
        for (ConePlacement placement : ROW) {
            ConeBody body = rowBody(session, placement.id());
            assertEquals(ConeState.UPRIGHT, body.state(), "reset restores " + placement.id());
            assertEquals(placement.centerX(), body.x(), 1.0e-3f);
            assertEquals(placement.centerY(), body.y(), 1.0e-3f);
            assertEquals(0f, body.height(), 0f);
            assertEquals(0f, body.speed(), 1.0e-3f);
        }
    }

    private static void passInLane(float laneSign) {
        Stage1Session session = new Stage1Session(DEFINITION);
        float laneCentre = laneSign * TRACK.halfWidth() / 2f;
        float startProgress = ROW.get(0).progress() - 300f;
        placeCarOnLaneCentre(session, startProgress, laneCentre, 550f);
        float pastRow = ROW.get(ROW.size() - 1).progress() + 300f;
        int steps = 0;
        while (steps < 3_000
                && TRACK.progressAt(session.astra().x(), session.astra().y()) < pastRow) {
            session.step(CRUISE, H);
            steps++;
        }
        assertTrue(TRACK.progressAt(session.astra().x(), session.astra().y()) >= pastRow,
                "car travelled the full row in lane " + laneSign + " in " + steps + " steps");
        for (ConePlacement placement : ROW) {
            ConeBody body = rowBody(session, placement.id());
            assertEquals(ConeState.UPRIGHT, body.state(),
                    "lane " + laneSign + " never touches " + placement.id());
            assertEquals(placement.centerX(), body.x(), 1.0e-3f);
            assertEquals(placement.centerY(), body.y(), 1.0e-3f);
        }
    }

    /** Places the car at a progress/lateral offset on the straight, heading along the tangent. */
    private static void placeCarOnLaneCentre(Stage1Session session, float progress,
            float lateralOffset, float speed) {
        TrackPoint point = TRACK.pointAt(progress);
        TrackPoint tangent = TRACK.tangentAt(progress);
        float leftX = -tangent.y();
        float leftY = tangent.x();
        Astra astra = session.astra();
        astra.setPosition(point.x() + leftX * lateralOffset,
                point.y() + leftY * lateralOffset);
        astra.setHeadingDegrees(headingDegrees(tangent));
        astra.setVelocity(tangent.x() * speed, tangent.y() * speed);
        session.reset();
    }

    private static ConeBody rowBody(Stage1Session session, String coneId) {
        for (ConeBody body : session.cones()) {
            if (body.placement().id().equals(coneId)) {
                return body;
            }
        }
        throw new AssertionError("missing row cone " + coneId);
    }

    private static float headingDegrees(TrackPoint tangent) {
        float degrees = (float) Math.toDegrees(Math.atan2(tangent.x(), tangent.y())) % 360f;
        return degrees < 0f ? degrees + 360f : degrees;
    }
}
