package com.davidpe.overdriverally.domain.track;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.collision.Aabb;
import com.davidpe.overdriverally.domain.collision.ConvexPolygon;
import com.davidpe.overdriverally.domain.collision.Vec2;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * OVE-98: the configured stands are safe, reusable data derived from the single track geometry.
 * OVE-93 follow-up: the main straight carries three separate groups that fit in one panorama and
 * each module was scaled up modestly without losing its grass clearance.
 */
class PracticeTrackGrandstandsTest {

    private static final PracticeTrack TRACK = PracticeTrack.FIRST_CIRCUIT;
    private static final List<Grandstand> STANDS = PracticeTrackGrandstands.create(TRACK);

    @Test
    void hasFourStraightsAcrossTwoStraightsAndTwoDistinctCurves() {
        assertEquals(6, STANDS.size());
        List<Grandstand> straight = STANDS.stream()
                .filter(stand -> stand.kind() == GrandstandKind.STRAIGHT).toList();
        List<Grandstand> curved = STANDS.stream()
                .filter(stand -> stand.kind() == GrandstandKind.CURVED).toList();
        assertEquals(4, straight.size());
        assertEquals(2, curved.size());

        long mainStraight = straight.stream()
                .filter(stand -> stand.id().startsWith("GS-S00")).count();
        long returnStraight = straight.stream()
                .filter(stand -> stand.id().startsWith("GS-S08")).count();
        assertEquals(PracticeTrackGrandstands.MAIN_STRAIGHT_GROUPS, mainStraight,
                "three separate groups on the main straight");
        assertEquals(1, returnStraight, "the S08 return-straight group is preserved");

        Set<String> curveIds = new HashSet<>();
        for (Grandstand stand : curved) {
            curveIds.add(stand.id());
        }
        assertTrue(curveIds.contains("GS-S04-CURVE"));
        assertTrue(curveIds.contains("GS-S09-CURVE"));
    }

    @Test
    void poFollowUpScalesEveryModuleProportionallyWithoutReducingClearance() {
        assertTrue(PracticeTrackGrandstands.MAIN_STRAIGHT_LENGTH >= 290f
                        && PracticeTrackGrandstands.MAIN_STRAIGHT_LENGTH <= 300f,
                "S00 modules stay in the requested 290–300 range");
        assertTrue(PracticeTrackGrandstands.MAIN_STRAIGHT_GAP >= 80f,
                "the grass gap remains clearly visible");
        assertTrue(PracticeTrackGrandstands.RETURN_STRAIGHT_LENGTH
                        > PracticeTrackGrandstands.MAIN_STRAIGHT_LENGTH,
                "S08 keeps its larger proportional size");
        assertTrue(PracticeTrackGrandstands.DEPTH >= 100f,
                "all modules share the modestly deeper footprint");

        for (Grandstand stand : STANDS) {
            assertEquals(PracticeTrackGrandstands.DEPTH, stand.depth(), 1e-3f,
                    stand.id() + " uses the shared scaled depth");
        }
        List<Grandstand> main = mainStraightStands();
        for (Grandstand stand : main) {
            assertEquals(90f, stand.clearanceFromKerb(), 1e-3f,
                    "S00 keeps the original run-off after scaling");
        }
        Grandstand returnStraight = STANDS.stream()
                .filter(stand -> stand.id().equals("GS-S08-A"))
                .findFirst()
                .orElseThrow();
        assertEquals(PracticeTrackGrandstands.RETURN_STRAIGHT_LENGTH,
                ((StraightGrandstand) returnStraight).length(), 1e-3f);
        assertEquals(90f, returnStraight.clearanceFromKerb(), 1e-3f,
                "S08 keeps the original run-off after scaling");
        for (Grandstand stand : STANDS) {
            if (stand instanceof CurvedGrandstand curve) {
                assertEquals(PracticeTrackGrandstands.CURVE_SWEEP_DEGREES,
                        curve.sweepDegrees(), 1e-3f);
            }
        }
    }

    @Test
    void mainStraightGroupsAreThreeSeparatedModulesWithVisibleGrassGaps() {
        List<Grandstand> main = mainStraightStands();
        assertEquals(3, main.size());
        for (Grandstand stand : main) {
            assertEquals(PracticeTrackGrandstands.MAIN_STRAIGHT_LENGTH,
                    ((StraightGrandstand) stand).length(), 1e-3f);
            assertEquals(PracticeTrackGrandstands.STRAIGHT_CLEARANCE,
                    stand.clearanceFromKerb(), 1e-3f);
        }
        for (int i = 0; i + 1 < main.size(); i++) {
            float gap = gapX(main.get(i).bounds(), main.get(i + 1).bounds());
            assertTrue(gap >= PracticeTrackGrandstands.MAIN_STRAIGHT_GAP - 1e-3f,
                    "grass gap between " + main.get(i).id() + " and " + main.get(i + 1).id());
        }
        Aabb union = main.get(0).bounds();
        for (int i = 1; i < main.size(); i++) {
            union = union.union(main.get(i).bounds());
        }
        float expected = PracticeTrackGrandstands.MAIN_STRAIGHT_GROUPS
                * PracticeTrackGrandstands.MAIN_STRAIGHT_LENGTH
                + (PracticeTrackGrandstands.MAIN_STRAIGHT_GROUPS - 1)
                * PracticeTrackGrandstands.MAIN_STRAIGHT_GAP;
        assertEquals(expected, union.width(), 0.5f, "compact group pitch");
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
        // Consecutive main-straight modules keep a visible grass escape route between them.
        List<Grandstand> main = mainStraightStands();
        for (int i = 0; i + 1 < main.size(); i++) {
            assertTrue(gapX(main.get(i).bounds(), main.get(i + 1).bounds())
                            >= PracticeTrackGrandstands.MAIN_STRAIGHT_GAP - 1e-3f,
                    "grass gap between main-straight groups keeps a return route open");
        }
    }

    @Test
    void footprintsClearFinishCheckpointsAndSpawn() {
        TrackDefinition definition = TrackDefinition.FIRST_CIRCUIT;
        FinishLine finish = definition.finishLine();
        TrackPoint spawn = definition.spawn().position();
        for (Grandstand stand : STANDS) {
            assertTrue(stand.clearanceFromKerb() >= 80f,
                    stand.id() + " keeps a measurable run-off beside the kerb");
            for (ConvexPolygon piece : stand.pieces()) {
                Vec2 centre = piece.centroid();
                assertTrue(distanceToSegment(centre.x(), centre.y(), finish.start(),
                                finish.end()) > 200f,
                        stand.id() + " clears the finish line");
                assertTrue(Math.hypot(centre.x() - spawn.x(), centre.y() - spawn.y()) > 200f,
                        stand.id() + " clears the spawn");
                for (TrackGate gate : TRACK.checkpoints()) {
                    assertTrue(distanceToSegment(centre.x(), centre.y(), gate.start(), gate.end())
                                    > PracticeTrackGrandstands.MIN_TRACK_CLEARANCE,
                            stand.id() + " clears checkpoint " + gate.id());
                }
            }
        }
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
        assertEquals("practice-track-monza-v9", definition.id());
        // OVE-132: the shared obstacle list now also carries the guard-barrier chunks after
        // the grandstands; the filtered grandstand view above is unchanged.
        List<String> obstacleIds = definition.obstacles().stream().map(obstacle -> obstacle.id()).toList();
        assertEquals(STANDS.stream().map(Grandstand::id).toList(),
                obstacleIds.subList(0, STANDS.size()));
        int treeStart = obstacleIds.size() - definition.trees().size();
        int barrierCount = definition.runoff().barrier().obstacles().size();
        assertTrue(obstacleIds.subList(STANDS.size(), STANDS.size() + barrierCount).stream()
                .allMatch(id -> id.startsWith("BARRIER-")),
                "barrier chunks follow the grandstands in the shared obstacle list");
        int pitCount = definition.pitBuildings().size()
                + definition.pitSeparationBlocks().size();
        assertTrue(obstacleIds.subList(STANDS.size() + barrierCount,
                        STANDS.size() + barrierCount + pitCount).stream()
                .allMatch(id -> id.startsWith("PIT-")),
                "pit structures follow the barrier chunks in the shared obstacle list (OVE-142)");
        // OVE-160–OVE-164: the twin control towers follow the pit structures, before the trees.
        assertEquals(definition.controlTowers().stream().map(ControlTowerPlacement::id).toList(),
                obstacleIds.subList(STANDS.size() + barrierCount + pitCount, treeStart),
                "control towers follow the pit structures in the shared obstacle list");
        assertEquals(definition.trees().stream().map(TreePlacement::id).toList(),
                obstacleIds.subList(treeStart, obstacleIds.size()));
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

    private static List<Grandstand> mainStraightStands() {
        return STANDS.stream()
                .filter(stand -> stand.id().startsWith("GS-S00"))
                .sorted(Comparator.comparingDouble(Grandstand::progress))
                .toList();
    }

    /** Positive horizontal grass gap between two axis-aligned bounds. */
    private static float gapX(Aabb first, Aabb second) {
        return Math.max(first.minX(), second.minX()) - Math.min(first.maxX(), second.maxX());
    }

    private static float distanceToSegment(float x, float y, TrackPoint start, TrackPoint end) {
        float dx = end.x() - start.x();
        float dy = end.y() - start.y();
        float lengthSquared = dx * dx + dy * dy;
        float t = lengthSquared == 0f ? 0f
                : ((x - start.x()) * dx + (y - start.y()) * dy) / lengthSquared;
        t = Math.max(0f, Math.min(1f, t));
        float nearestX = start.x() + dx * t;
        float nearestY = start.y() + dy * t;
        return (float) Math.hypot(x - nearestX, y - nearestY);
    }
}
