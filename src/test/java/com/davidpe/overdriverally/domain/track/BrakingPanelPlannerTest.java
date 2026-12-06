package com.davidpe.overdriverally.domain.track;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * OVE-90: pure braking-zone data and deterministic 150/100/50 m panel placement. No LibGDX / GL.
 */
class BrakingPanelPlannerTest {

    private static final PracticeTrack TRACK = PracticeTrack.FIRST_CIRCUIT;
    private static final TrackSurface SURFACE = new TrackSurface(TRACK);
    private static final List<BrakingZone> ZONES = PracticeTrackBrakingZones.ZONES;
    private static final BrakingPlan PLAN = BrakingPanelPlanner.plan(TRACK, ZONES);

    @Test
    void metricConversionIsDerivedFromTheSingleHudCalibration() {
        assertEquals(0.22f, TrackDistanceScale.KMH_PER_WORLD_UNIT_PER_SECOND, 0f);
        assertEquals(3.6f / 0.22f, TrackDistanceScale.WORLD_UNITS_PER_METRE, 1e-6f);
        assertEquals(16.363637f, TrackDistanceScale.WORLD_UNITS_PER_METRE, 1e-4f);
        assertEquals(1636.3636f, TrackDistanceScale.metresToWorldUnits(100f), 1e-3f);
        assertThrows(IllegalArgumentException.class, () -> TrackDistanceScale.metresToWorldUnits(0f));
        assertThrows(IllegalArgumentException.class, () -> TrackDistanceScale.metresToWorldUnits(-1f));
        assertThrows(IllegalArgumentException.class, () -> TrackDistanceScale.metresToWorldUnits(Float.NaN));
    }

    @Test
    void zonesAreStableOrderedAndInsideTheRoute() {
        assertEquals(7, ZONES.size());
        Set<String> ids = ZONES.stream().map(BrakingZone::id).collect(Collectors.toSet());
        assertEquals(ZONES.size(), ids.size(), "unique stable ids");
        float previous = -1f;
        for (BrakingZone zone : ZONES) {
            assertTrue(zone.entryProgress() > previous, "zones ordered by driving direction: " + zone.id());
            assertTrue(zone.entryProgress() < TRACK.centerlineLength(), "entry inside the loop");
            previous = zone.entryProgress();
            assertEquals(List.of(150, 100, 50), zone.distancesMetres(), "default group");
            TrackSide expected = zone.sideOverride() != null
                    ? zone.sideOverride() : TrackSide.outsideOf(zone.turnDirection());
            assertEquals(expected, zone.preferredSide(),
                    "outside of the next turn unless a documented HUD-safe override exists");
            if (zone.sideOverride() != null) {
                assertEquals("S09-u-turn", zone.id(),
                        "only S09 documents a HUD-safe side override today");
            }
        }
    }

    @Test
    void declaredTurnDirectionMatchesTheAuthoritativeTrack() {
        float length = TRACK.centerlineLength();
        for (BrakingZone zone : ZONES) {
            float before = headingDegrees(TRACK.tangentAt(wrap(zone.entryProgress() - 40f, length)));
            float after = headingDegrees(TRACK.tangentAt(wrap(zone.entryProgress() + 40f, length)));
            float turn = shortestArc(after - before);
            TurnDirection actual = turn > 0f ? TurnDirection.RIGHT : TurnDirection.LEFT;
            assertEquals(actual, zone.turnDirection(), zone.id() + " declared turn at its entry");
        }
    }

    @Test
    void straightApproachesPlaceAllThreePanelsInApproachOrder() {
        for (String zoneId : List.of("S01-chicane", "S04-upper-left", "S07-link-chicane", "S09-u-turn")) {
            BrakingZonePlan zone = planFor(zoneId);
            assertEquals(3, zone.panels().size(), zoneId + " places 150/100/50");
            assertTrue(zone.omissions().isEmpty(), zoneId + " has no omission");
            assertEquals(List.of(150, 100, 50),
                    zone.panels().stream().map(BrakingPanel::metres).collect(Collectors.toList()),
                    zoneId + " approach order");
            for (BrakingPanel panel : zone.panels()) {
                assertEquals(zoneId, panel.zoneId());
                assertEquals(panel.metres() * TrackDistanceScale.WORLD_UNITS_PER_METRE,
                        positiveArcDistance(panel.progress(), zone.zone().entryProgress()),
                        1f, zoneId + " " + panel.metres() + " m longitudinal error");
                assertGrassFootprint(panel);
            }
        }
    }

    @Test
    void shortApproachesOmitDistancesWithStableReasonsInsteadOfFakingNumbers() {
        for (String zoneId : List.of("S02-lower-sweep", "S03-arm-chicane", "S05-linked-upper")) {
            BrakingZonePlan zone = planFor(zoneId);
            assertTrue(zone.panels().isEmpty(), zoneId + " has no useful straight approach");
            assertEquals(3, zone.omissions().size(), zoneId + " reports every omitted distance");
            for (BrakingPanelOmission omission : zone.omissions()) {
                assertTrue(omission.reason().contains("aproximación"),
                        zoneId + " omission reason: " + omission.reason());
            }
        }
    }

    @Test
    void planIsDeterministicAndComputedFromTheSingleTrackGeometry() {
        BrakingPlan again = BrakingPanelPlanner.plan(TRACK, ZONES);
        assertEquals(PLAN, again, "same inputs, same plan");
        assertEquals(PLAN.panels().size(), PLAN.zones().stream()
                .mapToInt(zone -> zone.panels().size()).sum());
        for (BrakingPanel panel : PLAN.panels()) {
            TrackPoint centre = TRACK.pointAt(panel.progress());
            TrackPoint tangent = TRACK.tangentAt(panel.progress());
            float leftX = -tangent.y();
            float leftY = tangent.x();
            float expectedLateral = TRACK.halfWidth() + TrackSurface.KERB_WIDTH
                    + BrakingPanelPlanner.GRASS_GAP
                    + BrakingPanelPlanner.PANEL_WIDTH_ACROSS / 2f;
            assertEquals(expectedLateral * panel.side().sign(),
                    (panel.position().x() - centre.x()) * leftX
                            + (panel.position().y() - centre.y()) * leftY,
                    0.5f, "panel offset on its side");
        }
    }

    @Test
    void closureWrapsAcrossTheFinishLine() {
        // 300 m before S01 crosses progress 0: 4514 - 4909.09 = -395.09 -> length - 395.09.
        BrakingZone wrap = new BrakingZone("wrap-test", 4514f, TurnDirection.RIGHT, null,
                List.of(300));
        BrakingPlan plan = BrakingPanelPlanner.plan(TRACK, List.of(wrap));
        assertEquals(1, plan.panels().size(), "a straight approach across the seam still fits");
        BrakingPanel panel = plan.panels().get(0);
        assertTrue(panel.progress() > TRACK.centerlineLength() - 500f,
                "wrapped progress near the end of the loop: " + panel.progress());
        assertEquals(300f * TrackDistanceScale.WORLD_UNITS_PER_METRE,
                positiveArcDistance(panel.progress(), 4514f), 1f);
        assertGrassFootprint(panel);
    }

    @Test
    void invalidZoneDataIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new BrakingZone("", 1f, TurnDirection.LEFT, null, List.of(50)));
        assertThrows(IllegalArgumentException.class,
                () -> new BrakingZone("x", -1f, TurnDirection.LEFT, null, List.of(50)));
        assertThrows(IllegalArgumentException.class,
                () -> new BrakingZone("x", 1f, TurnDirection.LEFT, null, List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new BrakingZone("x", 1f, TurnDirection.LEFT, null, List.of(50, 50)));
        assertThrows(IllegalArgumentException.class,
                () -> new BrakingZone("x", 1f, TurnDirection.LEFT, null, List.of(0)));
        assertThrows(NullPointerException.class,
                () -> new BrakingZone("x", 1f, null, null, List.of(50)));
    }

    @Test
    void trackDefinitionCarriesTheZonesAndRejectsDuplicateIds() {
        assertEquals(ZONES, TrackDefinition.FIRST_CIRCUIT.brakingZones());
        assertNotNull(TrackDefinition.FIRST_CIRCUIT.planBrakingPanels());
        BrakingZone a = new BrakingZone("dup", 10f, TurnDirection.LEFT, null, List.of(50));
        BrakingZone b = new BrakingZone("dup", 20f, TurnDirection.LEFT, null, List.of(50));
        assertThrows(IllegalArgumentException.class, () -> new TrackDefinition("x",
                TRACK, TrackDefinition.FIRST_CIRCUIT.spawn(),
                TrackDefinition.FIRST_CIRCUIT.finishLine(), List.of(a, b)));
    }

    private static BrakingZonePlan planFor(String id) {
        return PLAN.zones().stream()
                .filter(zone -> zone.zone().id().equals(id))
                .findFirst()
                .orElseThrow(() -> new AssertionError("missing zone " + id));
    }

    private static float headingDegrees(TrackPoint tangent) {
        float degrees = (float) Math.toDegrees(Math.atan2(tangent.x(), tangent.y()));
        degrees %= 360f;
        return degrees < 0f ? degrees + 360f : degrees;
    }

    private static float shortestArc(float degrees) {
        float value = degrees % 360f;
        if (value > 180f) value -= 360f;
        if (value <= -180f) value += 360f;
        return value;
    }

    private static float wrap(float progress, float length) {
        float wrapped = progress % length;
        return wrapped < 0f ? wrapped + length : wrapped;
    }

    private static float positiveArcDistance(float from, float to) {
        float length = TRACK.centerlineLength();
        float distance = (to - from) % length;
        return distance < 0f ? distance + length : distance;
    }

    private static void assertGrassFootprint(BrakingPanel panel) {
        for (int i = 0; i <= 4; i++) {
            float x = panel.position().x() - BrakingPanelPlanner.PANEL_WIDTH_ACROSS / 2f
                    + BrakingPanelPlanner.PANEL_WIDTH_ACROSS * i / 4f;
            for (int j = 0; j <= 4; j++) {
                float y = panel.position().y() - BrakingPanelPlanner.PANEL_LENGTH_ALONG / 2f
                        + BrakingPanelPlanner.PANEL_LENGTH_ALONG * j / 4f;
                assertFalse(SURFACE.isAsphaltLike(x, y),
                        panel.zoneId() + " " + panel.metres() + " m panel stays on grass");
            }
        }
    }
}
