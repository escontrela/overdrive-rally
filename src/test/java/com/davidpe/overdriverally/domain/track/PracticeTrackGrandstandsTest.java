package com.davidpe.overdriverally.domain.track;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.collision.Aabb;
import com.davidpe.overdriverally.domain.collision.ConvexPolygon;
import com.davidpe.overdriverally.domain.collision.Vec2;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * OVE-98: the configured stands are safe, reusable data derived from the single track geometry.
 */
class PracticeTrackGrandstandsTest {

    private static final PracticeTrack TRACK = PracticeTrack.FIRST_CIRCUIT;
    private static final List<Grandstand> STANDS = PracticeTrackGrandstands.create(TRACK);

    @Test
    void hasThreeStraightsAcrossTwoStraightsAndTwoDistinctCurves() {
        assertEquals(5, STANDS.size());
        List<Grandstand> straight = STANDS.stream()
                .filter(stand -> stand.kind() == GrandstandKind.STRAIGHT).toList();
        List<Grandstand> curved = STANDS.stream()
                .filter(stand -> stand.kind() == GrandstandKind.CURVED).toList();
        assertEquals(3, straight.size());
        assertEquals(2, curved.size());

        long mainStraight = straight.stream()
                .filter(stand -> stand.id().startsWith("GS-S00")).count();
        long returnStraight = straight.stream()
                .filter(stand -> stand.id().startsWith("GS-S08")).count();
        assertEquals(2, mainStraight, "two modules on the main straight");
        assertEquals(1, returnStraight, "one module on the return straight");

        Set<String> curveIds = new HashSet<>();
        for (Grandstand stand : curved) {
            curveIds.add(stand.id());
        }
        assertTrue(curveIds.contains("GS-S04-CURVE"));
        assertTrue(curveIds.contains("GS-S09-CURVE"));
    }

    @Test
    void idsAreUniqueAndEveryFootprintIsOnGrassWithClearance() {
        Set<String> ids = new HashSet<>();
        TrackSurface surface = new TrackSurface(TRACK);
        float forbidden = TRACK.halfWidth() + TrackSurface.KERB_WIDTH
                + PracticeTrackGrandstands.MIN_TRACK_CLEARANCE;
        for (Grandstand stand : STANDS) {
            assertTrue(ids.add(stand.id()), "duplicate id " + stand.id());
            assertTrue(stand.clearanceFromKerb() >= PracticeTrackGrandstands.MIN_TRACK_CLEARANCE);
            for (ConvexPolygon piece : stand.pieces()) {
                List<Vec2> vertices = piece.vertices();
                for (int i = 0; i < vertices.size(); i++) {
                    Vec2 a = vertices.get(i);
                    Vec2 b = vertices.get((i + 1) % vertices.size());
                    assertClear(surface, stand.id(), a.x(), a.y(), forbidden);
                    assertClear(surface, stand.id(), (a.x() + b.x()) / 2f,
                            (a.y() + b.y()) / 2f, forbidden);
                }
                assertClear(surface, stand.id(), piece.centroid().x(), piece.centroid().y(),
                        forbidden);
            }
        }
    }

    @Test
    void footprintsDoNotOverlapAndKeepAReturnRoute() {
        for (int i = 0; i < STANDS.size(); i++) {
            for (int j = i + 1; j < STANDS.size(); j++) {
                Aabb first = STANDS.get(i).bounds();
                Aabb second = STANDS.get(j).bounds();
                assertFalse(first.expanded(40f).intersects(second),
                        STANDS.get(i).id() + " and " + STANDS.get(j).id() + " are separate modules");
            }
        }
        // The two main-straight modules leave a generous gap, not a continuous barrier.
        Aabb first = STANDS.get(0).bounds();
        Aabb second = STANDS.get(1).bounds();
        float gap = Math.max(first.minX(), second.minX())
                - Math.min(first.maxX(), second.maxX());
        assertTrue(gap > 700f, "grass gap between modules keeps a return route open");
    }

    @Test
    void footprintsStayAwayFromBrakingPanels() {
        List<BrakingPanel> panels = new TrackDefinition("audit", TRACK,
                TrackDefinition.FIRST_CIRCUIT.spawn(), TrackDefinition.FIRST_CIRCUIT.finishLine(),
                TrackDefinition.FIRST_CIRCUIT.brakingZones()).planBrakingPanels().panels();
        for (Grandstand stand : STANDS) {
            for (BrakingPanel panel : panels) {
                for (ConvexPolygon piece : stand.pieces()) {
                    assertFalse(piece.contains(panel.position().x(), panel.position().y()),
                            stand.id() + " does not cover panel " + panel.zoneId());
                    for (Vec2 vertex : piece.vertices()) {
                        float distance = (float) Math.hypot(vertex.x() - panel.position().x(),
                                vertex.y() - panel.position().y());
                        assertTrue(distance > 60f, stand.id() + " clears panel "
                                + panel.zoneId() + "-" + panel.metres());
                    }
                }
            }
        }
    }

    @Test
    void configurationIsDeterministicAndMatchesTrackObstacles() {
        List<Grandstand> again = PracticeTrackGrandstands.create(TRACK);
        assertEquals(STANDS.size(), again.size());
        for (int i = 0; i < STANDS.size(); i++) {
            assertEquals(STANDS.get(i).id(), again.get(i).id());
            assertEquals(STANDS.get(i).bounds(), again.get(i).bounds());
            assertEquals(STANDS.get(i).pieces().size(), again.get(i).pieces().size());
            for (int piece = 0; piece < STANDS.get(i).pieces().size(); piece++) {
                assertEquals(STANDS.get(i).pieces().get(piece).vertices(),
                        again.get(i).pieces().get(piece).vertices());
            }
        }
        TrackDefinition definition = TrackDefinition.FIRST_CIRCUIT;
        assertEquals(STANDS.size(), definition.grandstands().size());
        assertEquals(STANDS.stream().map(Grandstand::id).toList(),
                definition.grandstands().stream().map(Grandstand::id).toList());
        assertEquals("practice-track-monza-v4", definition.id());
        assertEquals(STANDS.stream().map(Grandstand::id).toList(),
                definition.obstacles().stream().map(obstacle -> obstacle.id()).toList());
    }

    @Test
    void aTrackWithoutObstaclesStillHasAnEmptyCompatibleCollection() {
        TrackDefinition plain = new TrackDefinition("plain", TRACK,
                TrackDefinition.FIRST_CIRCUIT.spawn(), TrackDefinition.FIRST_CIRCUIT.finishLine(),
                List.of());
        assertTrue(plain.obstacles().isEmpty());
        assertTrue(plain.grandstands().isEmpty());
    }

    private static void assertClear(TrackSurface surface, String id, float x, float y,
            float forbidden) {
        assertFalse(surface.isAsphaltLike(x, y), id + " is on asphalt/kerb at " + x + "," + y);
        assertTrue(Math.abs(TRACK.lateralDistanceAt(x, y)) >= forbidden,
                id + " keeps the configured clearance at " + x + "," + y);
    }
}
