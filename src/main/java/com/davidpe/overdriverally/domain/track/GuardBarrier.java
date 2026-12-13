package com.davidpe.overdriverally.domain.track;

import com.davidpe.overdriverally.domain.collision.ObstacleMaterial;
import com.davidpe.overdriverally.domain.collision.TrackObstacle;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Pure guard barrier ("guardarraíl") geometry for OVE-132/OVE-136: continuous runs of barrier
 * centreline points along both sides of the circuit where space allows, plus the static-obstacle
 * chunks the generic {@code CollisionSolver} consumes.
 *
 * <p>Each run point stores the world centre of the rail and the unit normal pointing <b>toward
 * the track</b>. The renderer expands {@code point ± normal * thickness/2} into rail quads and
 * the planner expands the same corners into convex collision pieces, so the drawn rail and the
 * solid rail are the same geometry. Runs end at the reserved pit straight, at grandstands and
 * wherever a neighbouring arm leaves no safe clearance; there is deliberately no barrier across
 * those gaps.
 */
public final class GuardBarrier {

    /** Rail contact: low restitution (the rail absorbs) and moderate tangential scrub. */
    public static final ObstacleMaterial MATERIAL = new ObstacleMaterial(0.12f, 0.42f);

    /** One barrier centreline point with the unit normal pointing toward the track. */
    public record Point(float progress, float x, float y, float normalTowardTrackX,
            float normalTowardTrackY) {

        public Point {
            if (!Float.isFinite(progress) || !Float.isFinite(x) || !Float.isFinite(y)
                    || !Float.isFinite(normalTowardTrackX) || !Float.isFinite(normalTowardTrackY)) {
                throw new IllegalArgumentException("barrier point values must be finite");
            }
            float length = (float) Math.hypot(normalTowardTrackX, normalTowardTrackY);
            if (Math.abs(length - 1f) > 1e-3f) {
                throw new IllegalArgumentException("barrier normal must be unit length: " + length);
            }
        }
    }

    /** A maximal run of consecutive present barrier segments on one side. */
    public record Run(TrackSide side, List<Point> points) {

        public Run {
            Objects.requireNonNull(side, "side");
            points = List.copyOf(Objects.requireNonNull(points, "points"));
            if (points.size() < 2) {
                throw new IllegalArgumentException("a barrier run needs at least two points");
            }
        }

        /** Number of rail segments in this run. */
        public int segmentCount() {
            return points.size() - 1;
        }
    }

    private final List<Run> runs;
    private final List<TrackObstacle> obstacles;
    private final float thickness;
    private final int postSpacingSamples;

    GuardBarrier(List<? extends Run> runs, List<? extends TrackObstacle> obstacles,
            float thickness, int postSpacingSamples) {
        this.runs = List.copyOf(Objects.requireNonNull(runs, "runs"));
        this.obstacles = List.copyOf(Objects.requireNonNull(obstacles, "obstacles"));
        if (!Float.isFinite(thickness) || thickness <= 0f) {
            throw new IllegalArgumentException("barrier thickness must be positive finite");
        }
        if (postSpacingSamples < 1) {
            throw new IllegalArgumentException("postSpacingSamples must be >= 1");
        }
        this.thickness = thickness;
        this.postSpacingSamples = postSpacingSamples;
    }

    /** Barrier with no runs, for circuits and tests that opt out of the obstacle. */
    public static GuardBarrier empty() {
        return new GuardBarrier(List.of(), List.of(), RunoffConfig.DEFAULT.barrierThickness(), 2);
    }

    /** Continuous barrier runs in planner (side, then progress) order. */
    public List<Run> runs() {
        return runs;
    }

    /** Static-obstacle chunks fed to {@code CollisionSolver} alongside the grandstands. */
    public List<TrackObstacle> obstacles() {
        return obstacles;
    }

    /** Rail thickness in world units (the solid quad depth and the drawn rail width). */
    public float thickness() {
        return thickness;
    }

    /** Emit a post every this many run points (and at the last point of each run). */
    public int postSpacingSamples() {
        return postSpacingSamples;
    }

    /** Total rail segments across every run. */
    public int segmentCount() {
        int total = 0;
        for (Run run : runs) {
            total += run.segmentCount();
        }
        return total;
    }

    /** Total barrier centreline points across every run. */
    public int pointCount() {
        int total = 0;
        for (Run run : runs) {
            total += run.points().size();
        }
        return total;
    }

    /** Every post point in drawing order: run points at the configured spacing plus run ends. */
    public List<Point> postPoints() {
        List<Point> posts = new ArrayList<>();
        for (Run run : runs) {
            List<Point> points = run.points();
            for (int i = 0; i < points.size(); i += postSpacingSamples) {
                posts.add(points.get(i));
            }
            if ((points.size() - 1) % postSpacingSamples != 0) {
                posts.add(points.get(points.size() - 1));
            }
        }
        return List.copyOf(posts);
    }
}
