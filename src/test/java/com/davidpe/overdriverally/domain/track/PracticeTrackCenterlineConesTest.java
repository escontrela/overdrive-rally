package com.davidpe.overdriverally.domain.track;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.AstraSpriteLayout;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * OVE-165/OVE-166: the centerline row sits on the S08 straight before the S09 U-turn, ends before
 * the braking panels and turn-in, leaves reaction room after the S07 exit, and keeps a
 * full-car-width corridor on both sides. Identity, checkpoints and width stay untouched.
 */
class PracticeTrackCenterlineConesTest {

    private static final PracticeTrack TRACK = PracticeTrack.FIRST_CIRCUIT;
    private static final TrackDefinition DEFINITION = TrackDefinition.FIRST_CIRCUIT;
    private static final float EPS = 1.0e-3f;
    private static final List<ConePlacement> ROW = DEFINITION.cones().stream()
            .filter(cone -> cone.groupId().equals(PracticeTrackCenterlineCones.GROUP_ID))
            .toList();

    @Test
    void rowIsCenteredOnTangentDerivedPoses() {
        assertEquals(PracticeTrackCenterlineCones.CONE_COUNT, ROW.size());
        assertEquals(13, ROW.size());
        for (int index = 0; index < ROW.size(); index++) {
            ConePlacement cone = ROW.get(index);
            assertEquals("CONE-CENTER-" + (index + 1), cone.id(), "stable row cone id");
            assertEquals(0f, cone.lateralOffset(), EPS, "cone " + cone.id() + " on the centerline");
            TrackPoint point = TRACK.pointAt(cone.progress());
            assertEquals(point.x(), cone.centerX(), EPS, "centre derives from progress");
            assertEquals(point.y(), cone.centerY(), EPS, "centre derives from progress");
            TrackPoint tangent = TRACK.tangentAt(cone.progress());
            float expectedHeading = (float) Math.toDegrees(
                    Math.atan2(tangent.x(), tangent.y())) % 360f;
            if (expectedHeading < 0f) {
                expectedHeading += 360f;
            }
            assertEquals(expectedHeading, cone.headingDegrees(), 1.0e-3f,
                    "heading derives from the tangent");
            if (index > 0) {
                assertEquals(PracticeTrackCenterlineCones.CONE_SPACING,
                        cone.progress() - ROW.get(index - 1).progress(), EPS,
                        "stable row spacing");
            }
        }
        // The shoulder groups keep their ids and come first, unchanged (OVE-104 contract).
        assertEquals(22, DEFINITION.cones().size());
        assertEquals(ROW, DEFINITION.cones().subList(9, 22));
    }

    @Test
    void rowLeavesReactionRoomAndEndsBeforeBrakingAndTurnIn() {
        float straightStart = PracticeTrackCenterlineCones.straightStartProgress(TRACK);
        float first = ROW.get(0).progress();
        float last = ROW.get(ROW.size() - 1).progress();
        assertTrue(first - straightStart >= PracticeTrackCenterlineCones
                .MIN_REACTION_FROM_STRAIGHT_START,
                "reaction room after the S07 exit: " + (first - straightStart));

        BrakingZone uTurn = PracticeTrackCenterlineCones.uTurnZone();
        List<BrakingPanel> uTurnPanels = DEFINITION.planBrakingPanels().panels().stream()
                .filter(panel -> panel.zoneId().equals(uTurn.id())).toList();
        assertEquals(3, uTurnPanels.size(), "150/100/50 m boards all placed for S09");
        float firstPanel = (float) uTurnPanels.stream()
                .mapToDouble(BrakingPanel::progress).min().orElseThrow();
        assertEquals(firstPanel - PracticeTrackCenterlineCones
                .END_CLEARANCE_BEFORE_FIRST_PANEL, last, 0.5f,
                "last cone ends before the first braking board");
        float panelSequence = TrackDistanceScale.metresToWorldUnits(150f);
        assertEquals(panelSequence, uTurn.entryProgress() - firstPanel, 0.5f,
                "row anchors to the real 150 m board distance");
        assertTrue(uTurn.entryProgress() - last
                >= panelSequence + PracticeTrackCenterlineCones
                        .END_CLEARANCE_BEFORE_FIRST_PANEL - 0.5f,
                "full braking sequence and turn-in stay after the row");

        // The whole row (sampled) is on the straight: heading stays within tolerance.
        float reference = ROW.get(0).headingDegrees();
        for (float progress = first; progress <= last; progress += 20f) {
            TrackPoint tangent = TRACK.tangentAt(progress);
            float heading = (float) Math.toDegrees(Math.atan2(tangent.x(), tangent.y())) % 360f;
            if (heading < 0f) {
                heading += 360f;
            }
            float deviation = Math.abs(heading - reference) % 360f;
            if (deviation > 180f) {
                deviation = 360f - deviation;
            }
            assertTrue(deviation <= PracticeTrackCenterlineCones
                    .MAX_ROW_HEADING_DEVIATION_DEGREES,
                    "row stays straight at progress " + progress + ": " + deviation);
        }
        // No checkpoint is covered: every gate keeps the shared cone clearance.
        for (TrackGate gate : TRACK.checkpoints()) {
            float gateProgress = TRACK.progressAt(gate.center().x(), gate.center().y());
            for (ConePlacement cone : ROW) {
                float distance = Math.abs(cone.progress() - gateProgress);
                distance = Math.min(distance, TRACK.centerlineLength() - distance);
                assertTrue(distance >= ConeTrackPlanner.MIN_GATE_PROGRESS_DISTANCE,
                        "row cone " + cone.id() + " clears gate " + gate.id());
            }
        }
    }

    @Test
    void bothLaneCentresFitTheFullCarCollisionFootprintWithoutTouchingCones() {
        AstraSpriteLayout layout = AstraSpriteLayout.measured();
        // Same footprint Stage1Session collides with (visible size plus the shared 0.5 margin).
        float carHalfWidth = layout.visibleWidthWorld(Astra.SteeringPose.STRAIGHT) / 2f + 0.5f;
        float carHalfLength = layout.visibleLengthWorld(Astra.SteeringPose.STRAIGHT) / 2f + 0.5f;
        float laneCentre = TRACK.halfWidth() / 2f;
        for (ConePlacement cone : ROW) {
            float extent = bboxLateralExtent(cone);
            assertTrue(TRACK.halfWidth() - extent >= 2f * carHalfWidth,
                    "both sides keep more than a full car width of asphalt beside " + cone.id());
            for (float sign : new float[] {1f, -1f}) {
                TrackPoint point = TRACK.pointAt(cone.progress());
                TrackPoint tangent = TRACK.tangentAt(cone.progress());
                float leftX = -tangent.y();
                float leftY = tangent.x();
                float carX = point.x() + leftX * sign * laneCentre;
                float carY = point.y() + leftY * sign * laneCentre;
                assertFalse(boxesOverlap(carX, carY, cone.headingDegrees(),
                        carHalfLength, carHalfWidth,
                        cone.centerX(), cone.centerY(), cone.headingDegrees(),
                        ConePlacement.HALF_EXTENT, ConePlacement.HALF_EXTENT),
                        "lane-car at sign " + sign + " clears cone " + cone.id());
                // ... and the whole car stays on asphalt in that lane.
                for (float[] corner : corners(carX, carY, cone.headingDegrees(),
                        carHalfLength, carHalfWidth)) {
                    assertTrue(Math.abs(TRACK.lateralDistanceAt(corner[0], corner[1]))
                            <= TRACK.halfWidth() + EPS,
                            "lane-car corner stays on asphalt beside " + cone.id());
                }
            }
        }
    }

    @Test
    void validatorRejectsOffCenterAndPanelCoveringPlacements() {
        ConePlacement rowCone = ROW.get(0);
        ConePlacement offCenter = new ConePlacement(rowCone.id(), rowCone.groupId(),
                rowCone.progress(), 20f, rowCone.centerX(), rowCone.centerY() + 20f,
                rowCone.headingDegrees());
        assertThrows(IllegalStateException.class, () -> PracticeTrackCenterlineCones.validate(
                TRACK, List.of(offCenter), DEFINITION.planBrakingPanels().panels(),
                DEFINITION.grandstands(), DEFINITION.spawn(), DEFINITION.finishLine()),
                "an off-centre cone is not a centerline row");

        BrakingPanel panel = DEFINITION.planBrakingPanels().panels().stream()
                .filter(candidate -> candidate.zoneId()
                        .equals(PracticeTrackCenterlineCones.U_TURN_ZONE_ID))
                .findFirst().orElseThrow();
        ConePlacement onPanel = new ConePlacement("CONE-CENTER-X",
                PracticeTrackCenterlineCones.GROUP_ID, panel.progress(), 0f,
                panel.position().x(), panel.position().y(), panel.headingDegrees());
        assertThrows(IllegalStateException.class, () -> PracticeTrackCenterlineCones.validate(
                TRACK, List.of(onPanel), DEFINITION.planBrakingPanels().panels(),
                DEFINITION.grandstands(), DEFINITION.spawn(), DEFINITION.finishLine()),
                "a cone covering a braking panel is rejected");
    }

    @Test
    void recordIdentityWidthAndGatesAreUnchanged() {
        assertEquals("practice-track-monza-v9", DEFINITION.id(),
                "OVE-165 keeps the record identity");
        assertEquals(194f, TRACK.width(), EPS, "track width unchanged");
        assertEquals(9, TRACK.checkpoints().size(), "checkpoint set unchanged");
        assertEquals(List.of("CP-S01-EXIT", "CP-S03-ENTRY", "CP-S03-EXIT", "CP-S04-EXIT",
                "CP-S05-EXIT", "CP-S07-ENTRY", "CP-S07-EXIT", "CP-S08-EXIT", "CP-S09-EXIT"),
                TRACK.checkpoints().stream().map(TrackGate::id).toList());
    }

    // -- SAT helpers for two heading-aligned boxes ---------------------------------------------

    private static float bboxLateralExtent(ConePlacement cone) {
        double radians = Math.toRadians(cone.headingDegrees());
        return ConePlacement.HALF_EXTENT
                * (float) (Math.abs(Math.sin(radians)) + Math.abs(Math.cos(radians)));
    }

    private static List<float[]> corners(float centerX, float centerY, float headingDegrees,
            float halfLength, float halfWidth) {
        double radians = Math.toRadians(headingDegrees);
        float forwardX = (float) Math.sin(radians);
        float forwardY = (float) Math.cos(radians);
        float rightX = (float) Math.cos(radians);
        float rightY = -(float) Math.sin(radians);
        List<float[]> corners = new ArrayList<>(4);
        for (float along : new float[] {-halfLength, halfLength}) {
            for (float across : new float[] {-halfWidth, halfWidth}) {
                corners.add(new float[] {centerX + forwardX * along + rightX * across,
                        centerY + forwardY * along + rightY * across});
            }
        }
        return corners;
    }

    private static boolean boxesOverlap(float x0, float y0, float heading0,
            float halfLength0, float halfWidth0, float x1, float y1, float heading1,
            float halfLength1, float halfWidth1) {
        List<float[]> a = corners(x0, y0, heading0, halfLength0, halfWidth0);
        List<float[]> b = corners(x1, y1, heading1, halfLength1, halfWidth1);
        List<float[]> axes = new ArrayList<>(4);
        for (float heading : new float[] {heading0, heading1}) {
            double radians = Math.toRadians(heading);
            axes.add(new float[] {(float) Math.sin(radians), (float) Math.cos(radians)});
            axes.add(new float[] {(float) Math.cos(radians), -(float) Math.sin(radians)});
        }
        for (float[] axis : axes) {
            float minA = Float.MAX_VALUE;
            float maxA = -Float.MAX_VALUE;
            float minB = Float.MAX_VALUE;
            float maxB = -Float.MAX_VALUE;
            for (float[] corner : a) {
                float projection = corner[0] * axis[0] + corner[1] * axis[1];
                minA = Math.min(minA, projection);
                maxA = Math.max(maxA, projection);
            }
            for (float[] corner : b) {
                float projection = corner[0] * axis[0] + corner[1] * axis[1];
                minB = Math.min(minB, projection);
                maxB = Math.max(maxB, projection);
            }
            if (maxA < minB || maxB < minA) {
                return false;
            }
        }
        return true;
    }
}
