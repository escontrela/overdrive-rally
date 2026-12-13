package com.davidpe.overdriverally.domain.track;

import com.davidpe.overdriverally.domain.collision.Aabb;
import com.davidpe.overdriverally.domain.collision.TrackObstacle;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Deterministic placement of the scarce decorative trees for the active Practice Track (OVE-138).
 *
 * <p><b>Green-grass guarantee.</b> A tree is accepted only when every sampled point of its whole
 * visible footprint disc &mdash; canopy, baked shadow and {@link TreePlacement#CLEAR_MARGIN}, at
 * its drawn rotation &mdash; is on grass and far from the circuit:
 *
 * <ul>
 *   <li>never asphalt-like ({@link TrackSurface#isAsphaltLike}, which includes the kerb/piano
 *       bands), and its signed lateral distance from the centreline is at least
 *       {@link #SAND_RESERVE_BEYOND_KERB} beyond the outer kerb edge;</li>
 *   <li>never inside the reserved finish-straight corridor (see below);</li>
 *   <li>clear of every grandstand footprint, braking panel, cone, checkpoint gate, the spawn and
 *       the finish line, and separated from the other trees.</li>
 * </ul>
 *
 * <p><b>Sand and fence margins (OVE-145).</b> The planner uses the circuit's authoritative
 * {@link RunoffLayout} per sample instead of one uniform reserve: every footprint sample must
 * sit at least {@link #MIN_GRASS_BEYOND_KERB} (≈6,7 m) beyond the outer kerb edge, at least
 * {@link #SAND_EDGE_MARGIN} outside the sand outer edge interpolated at its own progress and
 * side (so foliage can never silently reach yellow sand after a tuning change), and clear of
 * every guard-barrier collision chunk by {@link #BARRIER_CLEARANCE}. Near anchors let a subset
 * of clusters stand close enough to enter the normal follow-camera viewport while the complete
 * disc stays on green grass.
 *
 * <p><b>Reserved finish straight.</b> The whole straight containing the finish line (progress 0),
 * derived by walking the centreline while the heading stays within
 * {@link #PIT_MAX_DEVIATION_DEGREES} of the finish tangent, plus a {@link #PIT_TRANSITION}
 * arc-length taper at both ends, is a no-tree corridor on both sides out to
 * {@link #PIT_CORRIDOR_LATERAL} from the centreline. That keeps the future boxes corridor in
 * front of the main-straight grandstands completely free, exactly as the sand planner reserves it.
 *
 * <p><b>Distribution.</b> Candidate anchors are generated from the authoritative centreline
 * (progress step with fixed lateral offsets on both sides), shuffled with a seeded splitmix64,
 * and accepted greedily in small clusters of {@link #TREES_PER_CLUSTER} separated by at least
 * {@link #MIN_CLUSTER_SEPARATION} world units. Variants cycle through a fixed pattern with no two
 * neighbours equal, scale and rotation vary gently per tree, and no other world element is
 * created. The plan is a pure function of the circuit data passed in: same input, same trees.
 */
public final class PracticeTrackTrees {

    /** Splitmix64 seed of the deterministic shuffle and per-tree variation. */
    public static final long SEED = 20261213L;

    /** Number of separated clusters the active circuit publishes. */
    public static final int TARGET_CLUSTERS = 6;

    /** Trees per cluster; clusters keep the distribution scarce instead of a uniform row. */
    public static final int TREES_PER_CLUSTER = 3;

    /** Anchors at or below this absolute lateral count as "near" for the visible subset (OVE-145). */
    public static final float NEAR_ANCHOR_MAX_LATERAL = 560f;

    /** Near clusters guaranteed ahead of far ones whenever safe near clearings exist (OVE-145). */
    public static final int NEAR_CLUSTER_TARGET = 4;

    /** Minimum world distance between accepted cluster anchors. */
    public static final float MIN_CLUSTER_SEPARATION = 4000f;

    /** Minimum centre distance between any two trees, companions included. */
    public static final float MIN_TREE_SPACING = 130f;

    /** Base drawn square size of a tree sprite before its per-tree scale variation. */
    public static final float BASE_DRAWN_SIZE = 260f;

    /**
     * Minimum grass beyond the outer kerb edge demanded of every footprint sample (≈6,7 m at
     * 16,36 units/m). The sand edge itself is enforced per sample ({@link #SAND_EDGE_MARGIN}).
     */
    public static final float MIN_GRASS_BEYOND_KERB = 110f;

    /** Extra clearance demanded beyond the interpolated sand outer edge at the sample. */
    public static final float SAND_EDGE_MARGIN = 25f;

    /** Clearance demanded between footprint samples and guard-barrier collision chunks (≈2,1 m). */
    public static final float BARRIER_CLEARANCE = 35f;

    /** Clearance demanded between footprint samples and grandstand/panel footprints. */
    public static final float OBSTACLE_CLEARANCE = 90f;

    /** Clearance demanded between footprint samples and cone centres. */
    public static final float CONE_CLEARANCE = 70f;

    /** Clearance demanded between footprint samples and spawn, finish and gate segments. */
    public static final float REFERENCE_CLEARANCE = 180f;

    /** Heading deviation that still counts as the finish straight, degrees. */
    public static final float PIT_MAX_DEVIATION_DEGREES = 6f;

    /** Arc step of the finish-straight walk, world units. */
    public static final float PIT_SCAN_STEP = 20f;

    /** Arc taper beyond both ends of the finish straight that stays tree-free. */
    public static final float PIT_TRANSITION = 700f;

    /** Lateral distance from the centreline inside which the finish-straight corridor applies. */
    public static final float PIT_CORRIDOR_LATERAL = 1100f;

    /** Fixed variant cycle: no two consecutive trees (wrap included) share a variant. */
    private static final TreeVariant[] VARIANT_PATTERN = {
        TreeVariant.OLIVE, TreeVariant.FOREST, TreeVariant.SAGE,
        TreeVariant.OLIVE, TreeVariant.SAGE, TreeVariant.FOREST,
    };

    /** Companion offsets (along tangent, left lateral) of trees 2 and 3 inside a cluster. */
    private static final float[][] COMPANION_OFFSETS = {{165f, 60f}, {-70f, 180f}};

    /** Lateral offsets of the candidate anchors, world units from the centreline (near ones first-class since OVE-145). */
    private static final float[] ANCHOR_LATERALS = {480f, -480f, 560f, -560f, 850f, -850f, 1150f, -1150f};

    /** Arc step between candidate anchor progress values. */
    private static final float ANCHOR_STEP = 450f;

    private PracticeTrackTrees() {
    }

    /** Minimum absolute lateral distance demanded of every footprint sample on this track. */
    public static float minLateralFromCentreline(PracticeTrack track) {
        Objects.requireNonNull(track, "track");
        return track.halfWidth() + TrackSurface.KERB_WIDTH + MIN_GRASS_BEYOND_KERB;
    }

    /**
     * Builds the validated tree placements used by render and collision. Anchors are tried in a
     * deterministic shuffled order; a cluster is published only when all of its trees validate, so
     * a rejected companion never leaves a stray tree behind.
     */
    public static List<TreePlacement> create(PracticeTrack track, List<BrakingPanel> panels,
            List<? extends Grandstand> grandstands, List<ConePlacement> cones, Spawn spawn,
            FinishLine finishLine, RunoffLayout runoff, PitLaneLayout pitLane) {
        Objects.requireNonNull(track, "track");
        List<BrakingPanel> safePanels = List.copyOf(Objects.requireNonNull(panels, "panels"));
        List<Grandstand> safeStands = List.copyOf(Objects.requireNonNull(grandstands, "grandstands"));
        List<ConePlacement> safeCones = List.copyOf(Objects.requireNonNull(cones, "cones"));
        Objects.requireNonNull(spawn, "spawn");
        Objects.requireNonNull(finishLine, "finishLine");
        Objects.requireNonNull(runoff, "runoff");
        Objects.requireNonNull(pitLane, "pitLane");
        if (runoff.sand().track() != track) {
            throw new IllegalArgumentException("runoff belongs to a different track");
        }
        if (pitLane.track() != track) {
            throw new IllegalArgumentException("pit lane belongs to a different track");
        }

        TrackSurface surface = new TrackSurface(track, runoff.sand());
        float minLateral = minLateralFromCentreline(track);
        float[] pit = metaStraightInterval(track);
        List<Aabb> panelBounds = new ArrayList<>(safePanels.size());
        for (BrakingPanel panel : safePanels) {
            panelBounds.add(new Aabb(
                    panel.position().x() - BrakingPanelPlanner.PANEL_WIDTH_ACROSS / 2f,
                    panel.position().y() - BrakingPanelPlanner.PANEL_LENGTH_ALONG / 2f,
                    panel.position().x() + BrakingPanelPlanner.PANEL_WIDTH_ACROSS / 2f,
                    panel.position().y() + BrakingPanelPlanner.PANEL_LENGTH_ALONG / 2f));
        }

        SplitMix64 random = new SplitMix64(SEED);
        List<Anchor> anchors = anchors(track);
        for (int i = anchors.size() - 1; i > 0; i--) {
            int j = (int) (random.nextLong() % (i + 1));
            if (j < 0) {
                j += i + 1;
            }
            Anchor swap = anchors.get(i);
            anchors.set(i, anchors.get(j));
            anchors.set(j, swap);
        }
        // OVE-145: try the near anchors first, closest first (shuffle order kept within each
        // lateral), so a visible subset on the closest safe clearings is guaranteed whenever
        // they exist; far anchors then fill the plan.
        List<Anchor> ordered = new ArrayList<>(anchors.size());
        for (Anchor anchor : anchors) {
            if (Math.abs(anchor.lateral()) <= NEAR_ANCHOR_MAX_LATERAL) {
                ordered.add(anchor);
            }
        }
        ordered.sort(java.util.Comparator.comparingDouble(
                (Anchor anchor) -> Math.abs(anchor.lateral())));
        for (Anchor anchor : anchors) {
            if (Math.abs(anchor.lateral()) > NEAR_ANCHOR_MAX_LATERAL) {
                ordered.add(anchor);
            }
        }
        anchors = ordered;

        List<TreePlacement> accepted = new ArrayList<>();
        List<float[]> clusterCentres = new ArrayList<>();
        int clusters = 0;
        int nearClusters = 0;
        for (Anchor anchor : anchors) {
            if (clusters >= TARGET_CLUSTERS) {
                break;
            }
            boolean near = Math.abs(anchor.lateral()) <= NEAR_ANCHOR_MAX_LATERAL;
            if (near && nearClusters >= NEAR_CLUSTER_TARGET) {
                continue; // the visible subset is complete; remaining slots go to far anchors
            }
            TrackPoint centre = track.pointAt(anchor.progress());
            TrackPoint tangent = track.tangentAt(anchor.progress());
            float leftX = -tangent.y();
            float leftY = tangent.x();
            float anchorX = centre.x() + leftX * anchor.lateral();
            float anchorY = centre.y() + leftY * anchor.lateral();
            boolean tooClose = false;
            for (float[] clusterCentre : clusterCentres) {
                if (Math.hypot(anchorX - clusterCentre[0], anchorY - clusterCentre[1])
                        < MIN_CLUSTER_SEPARATION) {
                    tooClose = true;
                    break;
                }
            }
            if (tooClose) {
                continue;
            }
            List<TreePlacement> tentative = new ArrayList<>(TREES_PER_CLUSTER);
            List<TreePlacement> occupied = new ArrayList<>(accepted);
            boolean valid = true;
            // Companions spread away from the centreline on both sides (OVE-145): on infield
            // anchors the historic always-left offsets would walk companions onto the track side.
            float outwardSign = anchor.lateral() >= 0f ? 1f : -1f;
            for (int k = 0; k < TREES_PER_CLUSTER; k++) {
                float along = k == 0 ? 0f : COMPANION_OFFSETS[k - 1][0];
                float side = k == 0 ? 0f : COMPANION_OFFSETS[k - 1][1] * outwardSign;
                float x = anchorX + tangent.x() * along + leftX * side;
                float y = anchorY + tangent.y() * along + leftY * side;
                TreeVariant variant = VARIANT_PATTERN[(accepted.size() + k) % VARIANT_PATTERN.length];
                float scale = 0.90f + 0.22f * random.nextFloat();
                float rotation = -32f + 64f * random.nextFloat();
                TreePlacement candidate = new TreePlacement(
                        "TREE-G" + (clusters + 1) + "-" + (k + 1), variant,
                        "TREE-G" + (clusters + 1), x, y, rotation, BASE_DRAWN_SIZE * scale);
                if (!footprintClear(candidate, track, surface, minLateral, pit, panelBounds,
                        safeStands, safeCones, spawn, finishLine, runoff, pitLane, occupied)) {
                    valid = false;
                    break;
                }
                tentative.add(candidate);
                occupied.add(candidate);
            }
            if (valid) {
                accepted.addAll(tentative);
                clusterCentres.add(new float[] {anchorX, anchorY});
                clusters++;
                if (near) {
                    nearClusters++;
                }
            }
        }
        if (clusters < 4) {
            throw new IllegalStateException(
                    "No safe tree cluster combination exists on this circuit");
        }
        return List.copyOf(accepted);
    }

    /**
     * The finish straight as a wrap-aware progress interval {@code [start, end]} (start &gt; end
     * wraps across progress zero), derived by walking forward and backward from the finish while
     * the heading stays within {@link #PIT_MAX_DEVIATION_DEGREES} of the finish tangent.
     */
    static float[] metaStraightInterval(PracticeTrack track) {
        float length = track.centerlineLength();
        TrackPoint finishTangent = track.tangentAt(0f);
        float finishHeading = headingDegrees(finishTangent);
        float forward = walkStraight(track, finishHeading, 1f);
        float backward = walkStraight(track, finishHeading, -1f);
        if (forward + backward >= length * 0.9f) {
            throw new IllegalStateException("finish straight spans nearly the whole circuit");
        }
        float start = -backward % length;
        if (start < 0f) {
            start += length;
        }
        return new float[] {start, forward};
    }

    /** Arc distance from {@code progress} to the pit interval; zero inside it. */
    static float pitDistanceOutside(float progress, float[] pit, float length) {
        if (pitContains(progress, pit, length)) {
            return 0f;
        }
        return Math.min(circularDistance(progress, pit[0], length),
                circularDistance(progress, pit[1], length));
    }

    private static boolean pitContains(float progress, float[] pit, float length) {
        float wrapped = wrap(progress, length);
        return pit[0] > pit[1]
                ? wrapped >= pit[0] || wrapped < pit[1]
                : wrapped >= pit[0] && wrapped < pit[1];
    }

    private static float circularDistance(float a, float b, float length) {
        float distance = Math.abs(wrap(a, length) - wrap(b, length));
        return Math.min(distance, length - distance);
    }

    private static float wrap(float progress, float length) {
        float wrapped = progress % length;
        return wrapped < 0f ? wrapped + length : wrapped;
    }

    private static float walkStraight(PracticeTrack track, float finishHeading, float direction) {
        float length = track.centerlineLength();
        float travelled = 0f;
        while (travelled < length * 0.45f) {
            float next = travelled + PIT_SCAN_STEP;
            float heading = headingDegrees(track.tangentAt(wrap(direction * next, length)));
            float deviation = Math.abs(shortestArcDegrees(heading - finishHeading));
            if (deviation > PIT_MAX_DEVIATION_DEGREES) {
                return travelled;
            }
            travelled = next;
        }
        return travelled;
    }

    private static float headingDegrees(TrackPoint tangent) {
        float degrees = (float) Math.toDegrees(Math.atan2(tangent.x(), tangent.y()));
        degrees %= 360f;
        return degrees < 0f ? degrees + 360f : degrees;
    }

    private static float shortestArcDegrees(float degrees) {
        float value = degrees % 360f;
        if (value > 180f) {
            value -= 360f;
        }
        if (value <= -180f) {
            value += 360f;
        }
        return value;
    }

    private static List<Anchor> anchors(PracticeTrack track) {
        List<Anchor> anchors = new ArrayList<>();
        float length = track.centerlineLength();
        for (float progress = 0f; progress < length; progress += ANCHOR_STEP) {
            for (float lateral : ANCHOR_LATERALS) {
                anchors.add(new Anchor(progress, lateral));
            }
        }
        return anchors;
    }

    private static boolean footprintClear(TreePlacement candidate, PracticeTrack track,
            TrackSurface surface, float minLateral, float[] pit, List<Aabb> panelBounds,
            List<Grandstand> grandstands, List<ConePlacement> cones, Spawn spawn,
            FinishLine finishLine, RunoffLayout runoff, PitLaneLayout pitLane,
            List<TreePlacement> occupied) {
        for (TreePlacement other : occupied) {
            if (Math.hypot(candidate.centerX() - other.centerX(),
                    candidate.centerY() - other.centerY()) < MIN_TREE_SPACING) {
                return false;
            }
        }
        float radius = candidate.exclusionRadius();
        float length = track.centerlineLength();
        // Centre plus three rings sample the whole disc, shadow and margin included.
        float[] ringFractions = {0.45f, 0.75f, 1f};
        int[] ringSteps = {12, 24, 24};
        if (!sampleClear(candidate.centerX(), candidate.centerY(), track, surface, minLateral,
                pit, length, panelBounds, grandstands, cones, spawn, finishLine, runoff, pitLane)) {
            return false;
        }
        for (int ring = 0; ring < ringFractions.length; ring++) {
            float ringRadius = radius * ringFractions[ring];
            for (int step = 0; step < ringSteps[ring]; step++) {
                double angle = 2.0 * Math.PI * step / ringSteps[ring];
                float x = candidate.centerX() + (float) (ringRadius * Math.cos(angle));
                float y = candidate.centerY() + (float) (ringRadius * Math.sin(angle));
                if (!sampleClear(x, y, track, surface, minLateral, pit, length, panelBounds,
                        grandstands, cones, spawn, finishLine, runoff, pitLane)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean sampleClear(float x, float y, PracticeTrack track, TrackSurface surface,
            float minLateral, float[] pit, float length, List<Aabb> panelBounds,
            List<Grandstand> grandstands, List<ConePlacement> cones, Spawn spawn,
            FinishLine finishLine, RunoffLayout runoff, PitLaneLayout pitLane) {
        if (surface.isAsphaltLike(x, y) || surface.isSand(x, y)) {
            return false;
        }
        for (TrackObstacle barrier : runoff.barrier().obstacles()) {
            if (barrier.bounds().expanded(BARRIER_CLEARANCE).contains(x, y)) {
                return false;
            }
        }
        float lateral = track.lateralDistanceAt(x, y);
        if (Math.abs(lateral) < minLateral) {
            return false;
        }
        // OVE-145: keep the whole disc outside the interpolated sand edge at this progress/side,
        // not just off today's sand pixels, so tuning changes cannot grow sand under a canopy.
        float progress = track.progressAt(x, y);
        TrackSide side = lateral >= 0f ? TrackSide.LEFT_OF_TRAVEL : TrackSide.RIGHT_OF_TRAVEL;
        if (Math.abs(lateral) < surface.sand().outerLateralAt(progress, side) + SAND_EDGE_MARGIN) {
            return false;
        }
        // OVE-145: the boxes corridor (band, apron, buildings, blocks) stays tree-free for real,
        // on top of the broader reserved-straight exclusion below.
        if (!pitLane.isEmpty()) {
            if (pitLane.isDrivable(x, y)) {
                return false;
            }
            for (PitBuilding building : pitLane.buildings()) {
                if (building.bounds().expanded(OBSTACLE_CLEARANCE).contains(x, y)) {
                    return false;
                }
            }
            for (PitSeparationBlock block : pitLane.separationBlocks()) {
                if (block.bounds().expanded(BARRIER_CLEARANCE).contains(x, y)) {
                    return false;
                }
            }
        }
        if (Math.abs(lateral) < PIT_CORRIDOR_LATERAL) {
            if (pitDistanceOutside(progress, pit, length) < PIT_TRANSITION) {
                return false;
            }
        }
        for (Grandstand grandstand : grandstands) {
            if (grandstand.bounds().expanded(OBSTACLE_CLEARANCE).contains(x, y)) {
                return false;
            }
        }
        for (Aabb panel : panelBounds) {
            if (panel.expanded(OBSTACLE_CLEARANCE).contains(x, y)) {
                return false;
            }
        }
        for (ConePlacement cone : cones) {
            if (Math.hypot(x - cone.centerX(), y - cone.centerY()) < CONE_CLEARANCE) {
                return false;
            }
        }
        if (Math.hypot(x - spawn.position().x(), y - spawn.position().y())
                < REFERENCE_CLEARANCE) {
            return false;
        }
        if (distanceToSegment(x, y, finishLine.start(), finishLine.end())
                < REFERENCE_CLEARANCE) {
            return false;
        }
        for (TrackGate gate : track.checkpoints()) {
            if (distanceToSegment(x, y, gate.start(), gate.end()) < REFERENCE_CLEARANCE) {
                return false;
            }
        }
        return true;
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

    private record Anchor(float progress, float lateral) {
    }

    /** Deterministic splitmix64 generator; same sequence shape as the ambient bird planner. */
    private static final class SplitMix64 {
        private long state;

        SplitMix64(long seed) {
            this.state = seed;
        }

        long nextLong() {
            long z = (state += 0x9E3779B97F4A7C15L);
            z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
            z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
            return z ^ (z >>> 31);
        }

        float nextFloat() {
            return (float) ((nextLong() >>> 11) * 0x1.0p-53);
        }
    }
}
