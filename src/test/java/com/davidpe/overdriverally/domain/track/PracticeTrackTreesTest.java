package com.davidpe.overdriverally.domain.track;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.application.Stage1Session;
import com.davidpe.overdriverally.domain.collision.Aabb;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/**
 * OVE-138: trees are scarce deterministic clusters whose complete visible footprint (canopy,
 * baked shadow and margin) stays on green grass: never on asphalt/kerb or authoritative OVE-132
 * sand, clear of guard-barrier chunks, never in the reserved finish-straight corridor, and clear
 * of every existing piece of circuit furniture.
 */
class PracticeTrackTreesTest {

    private static final PracticeTrack TRACK = PracticeTrack.FIRST_CIRCUIT;
    private static final TrackDefinition DEFINITION = TrackDefinition.FIRST_CIRCUIT;
    private static final float EPS = 1.0e-3f;

    @Test
    void scarceClustersUseAllVariantsWithoutRepeatingNeighbours() {
        List<TreePlacement> trees = DEFINITION.trees();
        assertEquals(PracticeTrackTrees.TARGET_CLUSTERS * PracticeTrackTrees.TREES_PER_CLUSTER,
                trees.size());

        Map<TreeVariant, Integer> counts = new EnumMap<>(TreeVariant.class);
        for (TreePlacement tree : trees) {
            counts.merge(tree.variant(), 1, Integer::sum);
        }
        for (TreeVariant variant : TreeVariant.values()) {
            assertTrue(counts.getOrDefault(variant, 0) >= 4,
                    "variant " + variant + " is visibly present");
        }
        for (int i = 1; i < trees.size(); i++) {
            assertFalse(trees.get(i).variant() == trees.get(i - 1).variant(),
                    "no two neighbouring trees share a variant at " + i);
        }

        Map<String, List<TreePlacement>> groups = groups(trees);
        assertEquals(PracticeTrackTrees.TARGET_CLUSTERS, groups.size());
        List<float[]> centroids = new ArrayList<>();
        for (List<TreePlacement> group : groups.values()) {
            assertEquals(PracticeTrackTrees.TREES_PER_CLUSTER, group.size());
            float cx = 0f;
            float cy = 0f;
            for (TreePlacement tree : group) {
                cx += tree.centerX();
                cy += tree.centerY();
                assertTrue(tree.drawnSize() >= 0.85f * PracticeTrackTrees.BASE_DRAWN_SIZE
                        && tree.drawnSize() <= 1.18f * PracticeTrackTrees.BASE_DRAWN_SIZE,
                        "gentle per-tree scale variation: " + tree.id());
                assertTrue(Math.abs(tree.rotationDegrees()) <= 32f,
                        "gentle per-tree rotation variation: " + tree.id());
            }
            centroids.add(new float[] {cx / group.size(), cy / group.size()});
        }
        for (int i = 0; i < centroids.size(); i++) {
            for (int j = i + 1; j < centroids.size(); j++) {
                float distance = (float) Math.hypot(
                        centroids.get(i)[0] - centroids.get(j)[0],
                        centroids.get(i)[1] - centroids.get(j)[1]);
                assertTrue(distance >= 3600f,
                        "clusters stay separated across the circuit: " + distance);
            }
        }
        for (int i = 0; i < trees.size(); i++) {
            for (int j = i + 1; j < trees.size(); j++) {
                float distance = (float) Math.hypot(
                        trees.get(i).centerX() - trees.get(j).centerX(),
                        trees.get(i).centerY() - trees.get(j).centerY());
                assertTrue(distance >= PracticeTrackTrees.MIN_TREE_SPACING,
                        "trees keep a natural spacing: " + trees.get(i).id());
            }
        }
    }

    @Test
    void everyFootprintSampleStaysOnGreenGrassBeyondSandAndFenceReserves() {
        TrackSurface surface = new TrackSurface(TRACK, DEFINITION.runoff().sand());
        float minLateral = PracticeTrackTrees.minLateralFromCentreline(TRACK);
        // OVE-145: the uniform 340 reserve becomes metric per-sample margins — a grass floor
        // beyond the kerb (6-10 m band), the interpolated sand edge plus margin, and a fence
        // clearance — each re-checked sample by sample directly below.
        float kerbEdge = TRACK.halfWidth() + TrackSurface.KERB_WIDTH;
        assertEquals(kerbEdge + PracticeTrackTrees.MIN_GRASS_BEYOND_KERB, minLateral, EPS);
        assertTrue(PracticeTrackTrees.MIN_GRASS_BEYOND_KERB >= 98f
                        && PracticeTrackTrees.MIN_GRASS_BEYOND_KERB <= 164f,
                "grass floor stays inside the agreed 6-10 m band beyond the kerb");

        float[] pit = PracticeTrackTrees.metaStraightInterval(TRACK);
        float length = TRACK.centerlineLength();
        for (TreePlacement tree : DEFINITION.trees()) {
            float radius = tree.exclusionRadius();
            assertEquals(tree.canopyRadius() + TreePlacement.CLEAR_MARGIN, radius, EPS);
            for (float fraction : new float[] {0f, 0.45f, 0.75f, 1f}) {
                int steps = fraction == 0f ? 1 : 36;
                for (int step = 0; step < steps; step++) {
                    double angle = 2.0 * Math.PI * step / steps;
                    float x = tree.centerX() + (float) (radius * fraction * Math.cos(angle));
                    float y = tree.centerY() + (float) (radius * fraction * Math.sin(angle));
                    assertFalse(surface.isAsphaltLike(x, y),
                            tree.id() + " footprint invades asphalt/kerb at " + x + "," + y);
                    assertFalse(surface.isSand(x, y),
                            tree.id() + " footprint overlaps authoritative sand at " + x + "," + y);
                    float lateral = TRACK.lateralDistanceAt(x, y);
                    assertTrue(Math.abs(lateral) >= minLateral,
                            tree.id() + " footprint enters the grass floor at "
                                    + x + "," + y + " lateral=" + lateral);
                    float sampleProgress = TRACK.progressAt(x, y);
                    TrackSide sampleSide = lateral >= 0f
                            ? TrackSide.LEFT_OF_TRAVEL : TrackSide.RIGHT_OF_TRAVEL;
                    assertTrue(Math.abs(lateral) >= surface.sand().outerLateralAt(
                                    sampleProgress, sampleSide)
                            + PracticeTrackTrees.SAND_EDGE_MARGIN - 1f,
                            tree.id() + " footprint crosses the sand-edge margin at "
                                    + x + "," + y);
                    assertFalse(DEFINITION.pitLane().isDrivable(x, y),
                            tree.id() + " footprint invades the pit band at " + x + "," + y);
                    if (Math.abs(lateral) < PracticeTrackTrees.PIT_CORRIDOR_LATERAL) {
                        float progress = TRACK.progressAt(x, y);
                        assertTrue(PracticeTrackTrees.pitDistanceOutside(progress, pit, length)
                                >= PracticeTrackTrees.PIT_TRANSITION,
                                tree.id() + " footprint enters the reserved finish corridor");
                    }
                }
            }
            for (var barrier : DEFINITION.runoff().barrier().obstacles()) {
                assertTrue(distanceToAabb(tree.centerX(), tree.centerY(), barrier.bounds())
                                >= radius + PracticeTrackTrees.BARRIER_CLEARANCE - 1f,
                        tree.id() + " clears guard barrier " + barrier.id());
            }
            float finishDistance = distanceToSegment(tree.centerX(), tree.centerY(),
                    DEFINITION.finishLine().start(), DEFINITION.finishLine().end());
            assertTrue(finishDistance >= 1000f,
                    tree.id() + " stays away from the finish straight: " + finishDistance);
        }
    }

    @Test
    void footprintsClearGrandstandsConesPanelsGatesSpawnAndFinish() {
        float panelHalfAcross = BrakingPanelPlanner.PANEL_WIDTH_ACROSS / 2f;
        float panelHalfAlong = BrakingPanelPlanner.PANEL_LENGTH_ALONG / 2f;
        for (TreePlacement tree : DEFINITION.trees()) {
            float radius = tree.exclusionRadius();
            for (Grandstand stand : DEFINITION.grandstands()) {
                assertTrue(distanceToAabb(tree.centerX(), tree.centerY(), stand.bounds())
                        >= radius + PracticeTrackTrees.OBSTACLE_CLEARANCE - 1f,
                        tree.id() + " clears grandstand " + stand.id());
            }
            for (BrakingPanel panel : DEFINITION.planBrakingPanels().panels()) {
                Aabb panelBounds = new Aabb(panel.position().x() - panelHalfAcross,
                        panel.position().y() - panelHalfAlong,
                        panel.position().x() + panelHalfAcross,
                        panel.position().y() + panelHalfAlong);
                assertTrue(distanceToAabb(tree.centerX(), tree.centerY(), panelBounds)
                        >= radius + PracticeTrackTrees.OBSTACLE_CLEARANCE - 1f,
                        tree.id() + " clears braking panel " + panel.zoneId());
            }
            for (ConePlacement cone : DEFINITION.cones()) {
                float distance = (float) Math.hypot(tree.centerX() - cone.centerX(),
                        tree.centerY() - cone.centerY());
                assertTrue(distance >= radius + 60f,
                        tree.id() + " clears cone " + cone.id());
            }
            for (TrackGate gate : TRACK.checkpoints()) {
                assertTrue(distanceToSegment(tree.centerX(), tree.centerY(),
                        gate.start(), gate.end()) >= radius + 170f,
                        tree.id() + " clears gate " + gate.id());
            }
            float spawnDistance = (float) Math.hypot(
                    tree.centerX() - DEFINITION.spawn().position().x(),
                    tree.centerY() - DEFINITION.spawn().position().y());
            assertTrue(spawnDistance >= radius + 170f, tree.id() + " clears the spawn");
        }
    }

    @Test
    void trunksAreSharedObstaclesAndThePlanIsDeterministic() {
        List<TreePlacement> trees = DEFINITION.trees();
        List<String> obstacleIds = DEFINITION.obstacles().stream()
                .map(obstacle -> obstacle.id()).toList();
        for (TreePlacement tree : trees) {
            assertTrue(obstacleIds.contains(tree.id()),
                    "trunk obstacle published for " + tree.id());
            assertEquals(TreePlacement.TRUNK_SIZE, tree.minimumThickness(), EPS);
            assertEquals(1, tree.pieces().size());
            assertTrue(tree.bounds().contains(tree.centerX(), tree.centerY()),
                    "trunk footprint is centred on the canopy: " + tree.id());
            assertTrue(tree.material().restitution() >= 0f && tree.material().restitution() <= 1f);
            assertTrue(tree.material().friction() >= 0f && tree.material().friction() <= 1f);
        }
        List<TreePlacement> again = PracticeTrackTrees.create(TRACK,
                DEFINITION.planBrakingPanels().panels(), DEFINITION.grandstands(),
                DEFINITION.cones(), DEFINITION.spawn(), DEFINITION.finishLine(), DEFINITION.runoff(),
                DEFINITION.pitLane());
        assertEquals(trees, again);
    }

    @Test
    void drivingIntoATrunkStopsAgainstTheSharedFootprint() {
        TreePlacement target = DEFINITION.trees().get(0);
        Stage1Session session = new Stage1Session(DEFINITION);
        Astra astra = session.astra();
        astra.setPosition(target.centerX() - 320f, target.centerY());
        astra.setHeadingDegrees(90f);
        astra.setVelocity(0f, 0f);
        DrivingActions throttle = new DrivingActions(1f, 0f, 0f, false);
        float minimumCentreDistance = Float.MAX_VALUE;
        for (int frame = 0; frame < 600; frame++) {
            session.step(throttle, 1f / 60f);
            float distance = (float) Math.hypot(astra.x() - target.centerX(),
                    astra.y() - target.centerY());
            minimumCentreDistance = Math.min(minimumCentreDistance, distance);
            assertTrue(Float.isFinite(astra.x()) && Float.isFinite(astra.y()),
                    "car stays finite against the trunk at frame " + frame);
        }
        assertTrue(minimumCentreDistance >= 24f,
                "car centre never enters the trunk footprint: " + minimumCentreDistance);
        assertTrue(minimumCentreDistance < 320f, "the car actually reached the trunk");
    }

    @Test
    void variantFractionsCoverTheMeasuredSilhouettes() throws Exception {
        for (TreeVariant variant : TreeVariant.values()) {
            BufferedImage image = load(variant.texturePath());
            assertEquals(512, image.getWidth(), variant.id());
            assertEquals(512, image.getHeight(), variant.id());
            assertTrue(image.getColorModel().hasAlpha(), variant.id() + " carries alpha");
            int minX = Integer.MAX_VALUE;
            int minY = Integer.MAX_VALUE;
            int maxX = -1;
            int maxY = -1;
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    if (((image.getRGB(x, y) >>> 24) & 0xff) > 10) {
                        minX = Math.min(minX, x);
                        maxX = Math.max(maxX, x);
                        minY = Math.min(minY, y);
                        maxY = Math.max(maxY, y);
                    }
                }
            }
            float dx = Math.max(255.5f - minX, maxX - 255.5f);
            float dy = Math.max(255.5f - minY, maxY - 255.5f);
            float required = (float) Math.hypot(dx, dy) / 512f;
            assertTrue(variant.canopyRadiusFraction() >= required - 0.002f,
                    variant.id() + " fraction " + variant.canopyRadiusFraction()
                            + " must cover measured silhouette " + required);
            assertTrue(variant.canopyRadiusFraction() <= required + 0.01f,
                    variant.id() + " fraction stays tight to the measured silhouette");
        }
    }

    @Test
    void nearSubsetEntersTheNormalFollowCameraViewport() {
        // OVE-145 acceptance: with the car on the centreline, the closest canopy edge of the
        // near subset must fall inside the MEDIA gameplay framing (half-height 337.5 world
        // units at zoom 1.125 over the 600-unit logical height) — measured on the drawn canopy
        // ring, not asserted from anchor arithmetic.
        float nearestCanopyEdge = Float.MAX_VALUE;
        int visibleTrees = 0;
        for (TreePlacement tree : DEFINITION.trees()) {
            float canopyRing = tree.canopyRadius();
            float worst = Float.MAX_VALUE;
            for (int step = 0; step < 36; step++) {
                double angle = 2.0 * Math.PI * step / 36.0;
                float x = tree.centerX() + (float) (canopyRing * Math.cos(angle));
                float y = tree.centerY() + (float) (canopyRing * Math.sin(angle));
                worst = Math.min(worst, Math.abs(TRACK.lateralDistanceAt(x, y)));
            }
            nearestCanopyEdge = Math.min(nearestCanopyEdge, worst);
            if (worst <= 380f) {
                visibleTrees++;
            }
            // Same samples must still be green grass outside the pit band (whole-canopy rule).
            assertFalse(surfaceForTrees().isSand(tree.centerX(), tree.centerY()),
                    tree.id() + " centre on sand");
            assertFalse(DEFINITION.pitLane().isDrivable(tree.centerX(), tree.centerY()),
                    tree.id() + " centre in the pit band");
        }
        assertTrue(nearestCanopyEdge <= 350f,
                "nearest canopy edge enters normal framing: " + nearestCanopyEdge);
        assertTrue(visibleTrees >= 3,
                "at least the near subset (3 trees) is visible in normal driving: " + visibleTrees);
    }

    private static TrackSurface surfaceForTrees() {
        return new TrackSurface(TRACK, DEFINITION.runoff().sand(), DEFINITION.pitLane());
    }

    @Test
    void placementRejectsInvalidData() {
        assertThrows(IllegalArgumentException.class, () -> new TreePlacement(" ",
                TreeVariant.OLIVE, "TREE-G1", 0f, 0f, 0f, 260f));
        assertThrows(NullPointerException.class, () -> new TreePlacement("TREE-1", null,
                "TREE-G1", 0f, 0f, 0f, 260f));
        assertThrows(IllegalArgumentException.class, () -> new TreePlacement("TREE-1",
                TreeVariant.OLIVE, "TREE-G1", Float.NaN, 0f, 0f, 260f));
        assertThrows(IllegalArgumentException.class, () -> new TreePlacement("TREE-1",
                TreeVariant.SAGE, "TREE-G1", 0f, 0f, 0f, 0f));
        TreePlacement synthetic = new TreePlacement("TREE-1", TreeVariant.FOREST, "TREE-G1",
                10f, 20f, 15f, 300f);
        assertEquals(300f * TreeVariant.FOREST.canopyRadiusFraction(),
                synthetic.canopyRadius(), EPS);
        assertEquals(synthetic.canopyRadius() + TreePlacement.CLEAR_MARGIN,
                synthetic.exclusionRadius(), EPS);
    }

    private static Map<String, List<TreePlacement>> groups(List<TreePlacement> placements) {
        Map<String, List<TreePlacement>> groups = new LinkedHashMap<>();
        for (TreePlacement placement : placements) {
            groups.computeIfAbsent(placement.groupId(), ignored -> new ArrayList<>())
                    .add(placement);
        }
        return groups;
    }

    private static float distanceToAabb(float x, float y, Aabb bounds) {
        float dx = Math.max(bounds.minX() - x, Math.max(0f, x - bounds.maxX()));
        float dy = Math.max(bounds.minY() - y, Math.max(0f, y - bounds.maxY()));
        return (float) Math.hypot(dx, dy);
    }

    private static float distanceToSegment(float x, float y, TrackPoint a, TrackPoint b) {
        float dx = b.x() - a.x();
        float dy = b.y() - a.y();
        float lengthSquared = dx * dx + dy * dy;
        float t = lengthSquared <= 0f ? 0f
                : ((x - a.x()) * dx + (y - a.y()) * dy) / lengthSquared;
        t = Math.max(0f, Math.min(1f, t));
        return (float) Math.hypot(x - (a.x() + dx * t), y - (a.y() + dy * t));
    }

    private static BufferedImage load(String resource) throws Exception {
        try (InputStream input = PracticeTrackTreesTest.class.getClassLoader()
                .getResourceAsStream(resource)) {
            if (input == null) {
                throw new IllegalStateException("missing resource " + resource);
            }
            return ImageIO.read(input);
        }
    }
}
