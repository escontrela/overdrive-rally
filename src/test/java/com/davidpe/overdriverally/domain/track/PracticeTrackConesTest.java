package com.davidpe.overdriverally.domain.track;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.collision.Aabb;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * OVE-107: shoulder cones are deterministic circuit data on the outer shoulder of real minor
 * curves, validated against every existing world object and never on the driving surface.
 * The OVE-165 centerline row intentionally stands on the asphalt and is covered by
 * {@link PracticeTrackCenterlineConesTest}; shoulder assertions here use the filtered subset.
 */
class PracticeTrackConesTest {

    private static final PracticeTrack TRACK = PracticeTrack.FIRST_CIRCUIT;
    private static final TrackDefinition DEFINITION = TrackDefinition.FIRST_CIRCUIT;
    private static final float EPS = 1.0e-3f;

    @Test
    void threeGroupsOfThreeConesUseSeparatedMinorCurves() {
        List<ConePlacement> placements = shoulderCones();
        assertEquals(9, placements.size());
        Map<String, List<ConePlacement>> groups = groups(placements);
        assertEquals(3, groups.size());
        for (List<ConePlacement> group : groups.values()) {
            assertEquals(3, group.size());
        }

        List<ConeCurveSelector.MinorCurve> candidates = ConeCurveSelector.candidates(TRACK);
        List<Float> groupProgress = new ArrayList<>();
        for (List<ConePlacement> group : groups.values()) {
            float progress = group.get(0).progress()
                    + (group.get(1).progress() - group.get(0).progress());
            ConeCurveSelector.MinorCurve nearest = nearest(candidates, progress);
            assertTrue(nearest.radius() >= ConeCurveSelector.MIN_RADIUS
                            && nearest.radius() <= ConeCurveSelector.MAX_RADIUS,
                    "group is on a minor curve: " + nearest);
            assertEquals(nearest.outsideSign(), Math.signum(group.get(1).lateralOffset()),
                    "cones sit on the exterior of the turn");
            groupProgress.add(nearest.progress());
        }
        for (int first = 0; first < groupProgress.size(); first++) {
            for (int second = first + 1; second < groupProgress.size(); second++) {
                float distance = Math.abs(groupProgress.get(first) - groupProgress.get(second));
                distance = Math.min(distance, TRACK.centerlineLength() - distance);
                assertTrue(distance >= ConeCurveSelector.MIN_GROUP_SEPARATION,
                        "selected minor curves are separated");
            }
        }
    }

    @Test
    void everyFootprintIsOnTheGrassAndClearOfEveryExistingObject() {
        TrackSurface surface = new TrackSurface(TRACK);
        float minimumLateral = TRACK.halfWidth() + TrackSurface.KERB_WIDTH
                + ConeTrackPlanner.MIN_GRASS_CLEARANCE;
        List<Aabb> accepted = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (ConePlacement cone : shoulderCones()) {
            assertTrue(ids.add(cone.id()), "unique cone id");
            Aabb bounds = cone.bounds();
            for (float x : new float[] {bounds.minX(), bounds.maxX(), cone.centerX()}) {
                for (float y : new float[] {bounds.minY(), bounds.maxY(), cone.centerY()}) {
                    assertFalse(surface.isAsphaltLike(x, y),
                            "cone " + cone.id() + " never invades asphalt/kerb");
                    assertTrue(Math.abs(TRACK.lateralDistanceAt(x, y)) >= minimumLateral,
                            "minimum grass clearance at " + cone.id());
                }
            }
            for (BrakingPanel panel : DEFINITION.planBrakingPanels().panels()) {
                Aabb panelBounds = new Aabb(
                        panel.position().x() - BrakingPanelPlanner.PANEL_WIDTH_ACROSS / 2f,
                        panel.position().y() - BrakingPanelPlanner.PANEL_LENGTH_ALONG / 2f,
                        panel.position().x() + BrakingPanelPlanner.PANEL_WIDTH_ACROSS / 2f,
                        panel.position().y() + BrakingPanelPlanner.PANEL_LENGTH_ALONG / 2f);
                assertFalse(bounds.intersects(panelBounds),
                        "cone " + cone.id() + " does not cover a braking panel");
            }
            for (Grandstand grandstand : DEFINITION.grandstands()) {
                assertFalse(bounds.intersects(grandstand.bounds()),
                        "cone " + cone.id() + " does not overlap " + grandstand.id());
            }
            assertTrue(Math.hypot(cone.centerX() - DEFINITION.spawn().position().x(),
                    cone.centerY() - DEFINITION.spawn().position().y()) >= 120f,
                    "spawn stays clear");
            assertTrue(Math.hypot(cone.centerX() - DEFINITION.finishLine().center().x(),
                    cone.centerY() - DEFINITION.finishLine().center().y()) >= 120f,
                    "finish line stays clear");
            for (Aabb other : accepted) {
                assertFalse(bounds.expanded(ConeTrackPlanner.MIN_CONE_GAP).intersects(other),
                        "cones keep a visible grass gap");
            }
            accepted.add(bounds);
        }
    }

    @Test
    void checkpointProgressAndSpacingStayClear() {
        for (ConePlacement cone : DEFINITION.cones()) {
            for (TrackGate gate : TRACK.checkpoints()) {
                float gateProgress = TRACK.progressAt(gate.center().x(), gate.center().y());
                float distance = Math.abs(cone.progress() - gateProgress);
                distance = Math.min(distance, TRACK.centerlineLength() - distance);
                assertTrue(distance >= ConeTrackPlanner.MIN_GATE_PROGRESS_DISTANCE,
                        "cone " + cone.id() + " clears " + gate.id());
            }
        }
        for (List<ConePlacement> group : groups(shoulderCones()).values()) {
            for (int index = 1; index < group.size(); index++) {
                float spacing = Math.abs(group.get(index).progress()
                        - group.get(index - 1).progress());
                assertEquals(26f, spacing, EPS, "stable within-group spacing");
            }
        }
    }

    @Test
    void configurationIsDeterministicAndReusable() {
        List<ConePlacement> first = PracticeTrackCones.create(TRACK,
                DEFINITION.planBrakingPanels().panels(), DEFINITION.grandstands(),
                DEFINITION.spawn(), DEFINITION.finishLine());
        List<ConePlacement> second = PracticeTrackCones.create(TRACK,
                DEFINITION.planBrakingPanels().panels(), DEFINITION.grandstands(),
                DEFINITION.spawn(), DEFINITION.finishLine());
        assertEquals(first, second);
        assertEquals(DEFINITION.cones(), first);
    }

    private static List<ConePlacement> shoulderCones() {
        return DEFINITION.cones().stream()
                .filter(cone -> !cone.groupId().equals(PracticeTrackCenterlineCones.GROUP_ID))
                .toList();
    }

    private static Map<String, List<ConePlacement>> groups(List<ConePlacement> placements) {
        Map<String, List<ConePlacement>> groups = new LinkedHashMap<>();
        for (ConePlacement placement : placements) {
            groups.computeIfAbsent(placement.groupId(), ignored -> new ArrayList<>())
                    .add(placement);
        }
        return groups;
    }

    private static ConeCurveSelector.MinorCurve nearest(
            List<ConeCurveSelector.MinorCurve> candidates, float progress) {
        ConeCurveSelector.MinorCurve best = null;
        float bestDistance = Float.MAX_VALUE;
        for (ConeCurveSelector.MinorCurve candidate : candidates) {
            float distance = Math.abs(candidate.progress() - progress);
            distance = Math.min(distance, TRACK.centerlineLength() - distance);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = candidate;
            }
        }
        if (best == null || bestDistance > 120f) {
            throw new AssertionError("No curve candidate near progress " + progress);
        }
        return best;
    }
}
