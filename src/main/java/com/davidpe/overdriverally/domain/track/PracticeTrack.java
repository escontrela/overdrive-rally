package com.davidpe.overdriverally.domain.track;

import java.util.ArrayList;
import java.util.List;

/**
 * Closed Practice Track centerline: the asymmetric Monza-like route approved in OVE-64.
 *
 * <p><b>Representation.</b> The centerline is a closed polyline sampled from the approved uniform
 * cubic B-spline control polygon ({@code docs/tracks/practice-track-geometry.json}). Samples are
 * dense enough that the chord error is well below one world unit (the OVE-64 contract), so
 * surface queries, rendering and progress all read the same ordered samples. Arc length starts at
 * the finish line: the sample nearest to the meta is index 0 and progress 0, matching the OVE-64
 * contract. Cumulative distance is strictly increasing and the polyline closes on itself.
 *
 * <p><b>Coordinates.</b> World units, y-up. The approved control points are expressed in the
 * OVE-64 design frame (1000 x 600, {@code u} right, {@code v} down); they are transformed here with
 * {@code x = 6 * (u - 500)}, {@code y = 6 * (300 - v)}. The car, physics and asphalt width keep
 * their scale.
 *
 * <p><b>Queries.</b> {@link #pointAt(float)} and {@link #tangentAt(float)} take an arc-length
 * progress; {@link #progressAt(float, float)} and {@link #lateralDistanceAt(float, float)} project
 * a world point onto the centerline. {@link #lateralDistanceAt} is signed: negative toward the
 * infield (the loop is driven clockwise, interior on the right), positive toward the outside.
 * Nothing here depends on LibGDX or GL.
 */
public final class PracticeTrack {

    /** Asphalt band width in world units (unchanged from the previous circuit). */
    public static final float WIDTH = 160f;

    // OVE-64 design frame -> world frame (docs/tracks/practice-track.md).
    private static final float DESIGN_SCALE = 6f;
    private static final float DESIGN_U_ORIGIN = 500f;
    private static final float DESIGN_V_ORIGIN = 300f;

    /** Samples per B-spline control segment; chord error stays far below 1 world unit. */
    private static final int SAMPLES_PER_SEGMENT = 24;

    /** Finish-line point in world units, the arc-length origin of the OVE-64 contract. */
    private static final float META_X = 1080f;
    private static final float META_Y = -1560f;

    /** Lateral tolerance of each checkpoint gate (asphalt 80 + kerb 12 + 18 of grass). */
    static final float GATE_LATERAL_TOLERANCE = 110f;

    /**
     * Approved control polygon from OVE-64, in design coordinates (rounded to 0.01 as published).
     * Kept in the design frame so it can be compared directly with the contract document.
     */
    private static final float[] CONTROL_POINTS_DESIGN = {
        820.00f, 560.00f, 680.00f, 560.00f, 540.00f, 560.00f, 400.00f, 560.00f, 365.00f, 550.00f, 350.00f, 528.00f,
        312.00f, 528.00f, 282.00f, 550.00f, 240.00f, 578.00f, 170.00f, 575.00f, 115.00f, 540.00f, 95.00f, 490.00f,
        92.00f, 420.00f, 90.00f, 340.00f, 81.00f, 312.00f, 70.00f, 286.00f, 65.00f, 260.00f, 62.00f, 230.00f,
        48.00f, 180.00f, 32.00f, 130.00f, 28.00f, 90.00f, 40.00f, 62.00f, 62.00f, 48.00f, 95.00f, 42.00f,
        128.00f, 40.00f, 158.00f, 55.00f, 180.00f, 85.00f, 200.00f, 140.00f, 260.00f, 240.00f, 350.00f, 330.00f,
        435.00f, 395.00f, 470.00f, 415.00f, 505.00f, 408.00f, 545.00f, 430.00f, 585.00f, 440.00f, 700.00f, 440.00f,
        820.00f, 440.00f, 900.00f, 440.00f, 940.00f, 440.00f, 955.53f, 442.04f, 970.00f, 448.04f, 982.43f, 457.57f,
        991.96f, 470.00f, 997.96f, 484.47f, 1000.00f, 500.00f, 997.96f, 515.53f, 991.96f, 530.00f, 982.43f, 542.43f,
        970.00f, 551.96f, 955.53f, 557.96f, 900.00f, 560.00f,
    };

    /**
     * Ordered checkpoint gates from the OVE-64 contract
     * ({@code docs/tracks/practice-track-geometry.json}): stable id, world center of the gate and
     * unit forward (driving direction). The centers are the contractual values, not re-projected
     * onto the spline. Entries sit before the S03 and S07 chicanes and exits after S01, S03, S04,
     * S05, S07, S08 and S09, so skipping a whole sector leaves a gate pending.
     */
    private static final String[] GATE_IDS = {
        "CP-S01-EXIT", "CP-S03-ENTRY", "CP-S03-EXIT", "CP-S04-EXIT", "CP-S05-EXIT",
        "CP-S07-ENTRY", "CP-S07-EXIT", "CP-S08-EXIT", "CP-S09-EXIT",
    };

    private static final float[] GATE_CENTERS_WORLD = {
        -1309.3f, -1498.5f, -2473.0f, -242.6f, -2634.7f, 418.9f,
        -2488.1f, 1535.8f, -1786.1f, 966.7f, -384.5f, -563.5f,
        453.4f, -816.8f, 2639.7f, -843.1f, 2638.8f, -1548.6f,
    };

    private static final float[] GATE_FORWARD = {
        -0.8205f, -0.5716f, -0.1414f, 0.9899f, -0.1939f, 0.9810f,
        0.9867f, 0.1624f, 0.4417f, -0.8971f, 0.8294f, -0.5587f,
        0.9892f, -0.1464f, 0.9984f, -0.0561f, -0.9974f, -0.0724f,
    };

    /** The single active Practice Track used by Stage 1. */
    public static final PracticeTrack FIRST_CIRCUIT = firstCircuit();

    private static PracticeTrack firstCircuit() {
        return new PracticeTrack(CONTROL_POINTS_DESIGN, WIDTH, SAMPLES_PER_SEGMENT);
    }

    private final float width;
    private final float[] xs;
    private final float[] ys;
    private final float[] cumulative; // length n + 1; cumulative[n] == centerlineLength
    private final TrackBounds bounds;
    private final List<TrackGate> checkpoints;

    /**
     * Builds a closed track from a B-spline control polygon expressed in the OVE-64 design frame.
     * Package-private: the product exposes only {@link #FIRST_CIRCUIT}; this seam exists for the
     * domain tests of degenerate data.
     */
    PracticeTrack(float[] controlPointsDesign, float width, int samplesPerSegment) {
        if (controlPointsDesign == null) {
            throw new IllegalArgumentException("control points are required");
        }
        if (controlPointsDesign.length < 8 || controlPointsDesign.length % 2 != 0) {
            throw new IllegalArgumentException("control polygon requires at least 4 points as (u, v) pairs");
        }
        for (float value : controlPointsDesign) {
            if (!Float.isFinite(value)) {
                throw new IllegalArgumentException("control points must be finite");
            }
        }
        if (!Float.isFinite(width) || width <= 0f) {
            throw new IllegalArgumentException("width must be positive finite");
        }
        if (samplesPerSegment < 1) {
            throw new IllegalArgumentException("samplesPerSegment must be >= 1");
        }
        this.width = width;

        int points = controlPointsDesign.length / 2;
        int samples = points * samplesPerSegment;
        float[] rawX = new float[samples];
        float[] rawY = new float[samples];
        int index = 0;
        for (int i = 0; i < points; i++) {
            float c0x = designX(controlPointsDesign, (i - 1 + points) % points);
            float c0y = designY(controlPointsDesign, (i - 1 + points) % points);
            float c1x = designX(controlPointsDesign, i);
            float c1y = designY(controlPointsDesign, i);
            float c2x = designX(controlPointsDesign, (i + 1) % points);
            float c2y = designY(controlPointsDesign, (i + 1) % points);
            float c3x = designX(controlPointsDesign, (i + 2) % points);
            float c3y = designY(controlPointsDesign, (i + 2) % points);
            // Uniform cubic B-spline segment as an equivalent cubic Bezier (see OVE-64 contract).
            float b0x = (c0x + 4f * c1x + c2x) / 6f;
            float b0y = (c0y + 4f * c1y + c2y) / 6f;
            float b1x = (4f * c1x + 2f * c2x) / 6f;
            float b1y = (4f * c1y + 2f * c2y) / 6f;
            float b2x = (2f * c1x + 4f * c2x) / 6f;
            float b2y = (2f * c1y + 4f * c2y) / 6f;
            float b3x = (c1x + 4f * c2x + c3x) / 6f;
            float b3y = (c1y + 4f * c2y + c3y) / 6f;
            for (int k = 0; k < samplesPerSegment; k++) {
                float t = (float) k / samplesPerSegment;
                float mt = 1f - t;
                rawX[index] = mt * mt * mt * b0x + 3f * mt * mt * t * b1x + 3f * mt * t * t * b2x + t * t * t * b3x;
                rawY[index] = mt * mt * mt * b0y + 3f * mt * mt * t * b1y + 3f * mt * t * t * b2y + t * t * t * b3y;
                index++;
            }
        }

        // Rotate so the sample nearest to the finish line becomes index 0 (arc-length origin).
        int start = 0;
        float best = Float.MAX_VALUE;
        for (int i = 0; i < samples; i++) {
            float dx = rawX[i] - META_X;
            float dy = rawY[i] - META_Y;
            float d = dx * dx + dy * dy;
            if (d < best) {
                best = d;
                start = i;
            }
        }
        xs = new float[samples];
        ys = new float[samples];
        for (int i = 0; i < samples; i++) {
            xs[i] = rawX[(start + i) % samples];
            ys[i] = rawY[(start + i) % samples];
        }

        cumulative = new float[samples + 1];
        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (int i = 0; i < samples; i++) {
            int next = (i + 1) % samples;
            float dx = xs[next] - xs[i];
            float dy = ys[next] - ys[i];
            float length = (float) Math.hypot(dx, dy);
            if (!Float.isFinite(length) || length <= 1e-4f) {
                throw new IllegalArgumentException("degenerate centerline segment at sample " + i);
            }
            cumulative[i + 1] = cumulative[i] + length;
            minX = Math.min(minX, xs[i]);
            minY = Math.min(minY, ys[i]);
            maxX = Math.max(maxX, xs[i]);
            maxY = Math.max(maxY, ys[i]);
        }
        if (!(cumulative[samples] > 0f) || !Float.isFinite(cumulative[samples])) {
            throw new IllegalArgumentException("centerline length must be positive finite");
        }
        float half = width / 2f;
        bounds = new TrackBounds(minX - half, minY - half, maxX + half, maxY + half);

        checkpoints = List.copyOf(buildCheckpoints());
    }

    private List<TrackGate> buildCheckpoints() {
        List<TrackGate> gates = new ArrayList<>(GATE_IDS.length);
        float previousProgress = -1f;
        for (int i = 0; i < GATE_IDS.length; i++) {
            float centerX = GATE_CENTERS_WORLD[i * 2];
            float centerY = GATE_CENTERS_WORLD[i * 2 + 1];
            // progress is only used to validate the documented order, never to move the center
            float progress = project(centerX, centerY)[0];
            if (progress <= previousProgress) {
                throw new IllegalArgumentException("checkpoint gates must be ordered along the route");
            }
            previousProgress = progress;
            float forwardX = GATE_FORWARD[i * 2];
            float forwardY = GATE_FORWARD[i * 2 + 1];
            float norm = (float) Math.hypot(forwardX, forwardY);
            forwardX /= norm;
            forwardY /= norm;
            // gate segment perpendicular to forward, extending the lateral tolerance to each side
            float leftX = -forwardY;
            float leftY = forwardX;
            gates.add(new TrackGate(GATE_IDS[i],
                    new TrackPoint(centerX + leftX * GATE_LATERAL_TOLERANCE,
                            centerY + leftY * GATE_LATERAL_TOLERANCE),
                    new TrackPoint(centerX - leftX * GATE_LATERAL_TOLERANCE,
                            centerY - leftY * GATE_LATERAL_TOLERANCE),
                    new TrackPoint(forwardX, forwardY)));
        }
        return gates;
    }

    private static float designX(float[] points, int index) {
        return DESIGN_SCALE * (points[index * 2] - DESIGN_U_ORIGIN);
    }

    private static float designY(float[] points, int index) {
        return DESIGN_SCALE * (DESIGN_V_ORIGIN - points[index * 2 + 1]);
    }

    /** Asphalt band width, world units. */
    public float width() {
        return width;
    }

    /** Half of {@link #width()}: lateral distance from the centerline to each asphalt edge. */
    public float halfWidth() {
        return width / 2f;
    }

    /** Axis-aligned bounds of the asphalt band (centerline extents expanded by the half width). */
    public TrackBounds bounds() {
        return bounds;
    }

    /** Ordered checkpoint gates (immutable), from the finish direction around the loop. */
    public List<TrackGate> checkpoints() {
        return checkpoints;
    }

    /** Total centerline length, world units. */
    public float centerlineLength() {
        return cumulative[cumulative.length - 1];
    }

    /** Number of centerline samples in the closed polyline. */
    public int sampleCount() {
        return xs.length;
    }

    /** Centerline point at arc-length {@code progress} (wrapped into {@code [0, length)}). */
    public TrackPoint pointAt(float progress) {
        requireFinite(progress, "progress");
        float distance = wrap(progress);
        int segment = segmentAt(distance);
        float fraction = (distance - cumulative[segment]) / (cumulative[segment + 1] - cumulative[segment]);
        int next = (segment + 1) % xs.length;
        return new TrackPoint(xs[segment] + (xs[next] - xs[segment]) * fraction,
                ys[segment] + (ys[next] - ys[segment]) * fraction);
    }

    /** Unit tangent (driving direction) at arc-length {@code progress}. */
    public TrackPoint tangentAt(float progress) {
        requireFinite(progress, "progress");
        int segment = segmentAt(wrap(progress));
        int next = (segment + 1) % xs.length;
        float dx = xs[next] - xs[segment];
        float dy = ys[next] - ys[segment];
        float length = (float) Math.hypot(dx, dy);
        return new TrackPoint(dx / length, dy / length);
    }

    /** Arc-length progress of the centerline point closest to {@code (x, y)}. */
    public float progressAt(float x, float y) {
        return project(x, y)[0];
    }

    /**
     * Signed lateral distance from the centerline at {@code (x, y)}: negative toward the infield,
     * positive toward the outside of the loop.
     */
    public float lateralDistanceAt(float x, float y) {
        return project(x, y)[1];
    }

    /** True if {@code (x, y)} lies on the asphalt band, edges included. */
    public boolean isAsphalt(float x, float y) {
        return Math.abs(lateralDistanceAt(x, y)) <= halfWidth();
    }

    // ------------------------------------------------------------------ internals

    private float wrap(float distance) {
        float length = centerlineLength();
        float wrapped = distance % length;
        return wrapped < 0f ? wrapped + length : wrapped;
    }

    private int segmentAt(float distance) {
        int low = 0;
        int high = xs.length - 1;
        while (low < high) {
            int mid = (low + high + 1) >>> 1;
            if (cumulative[mid] <= distance) {
                low = mid;
            } else {
                high = mid - 1;
            }
        }
        return low;
    }

    /** Returns {progress, signed lateral distance} at the closest centerline point. */
    private float[] project(float x, float y) {
        requireFinite(x, "x");
        requireFinite(y, "y");
        int samples = xs.length;
        // Phase 1: nearest sample with a cheap squared distance (no division).
        int nearest = 0;
        float nearestSquared = Float.MAX_VALUE;
        for (int i = 0; i < samples; i++) {
            float dx = xs[i] - x;
            float dy = ys[i] - y;
            float distanceSquared = dx * dx + dy * dy;
            if (distanceSquared < nearestSquared) {
                nearestSquared = distanceSquared;
                nearest = i;
            }
        }
        // Phase 2: exact point-to-segment projection only around that sample. The polyline is
        // dense (about 12 world units per segment) and the loop never comes closer to itself than
        // one asphalt width, so the closest segment is adjacent to the closest sample; a window of
        // +-4 segments is a safe margin.
        float bestDistanceSquared = Float.MAX_VALUE;
        float bestProgress = 0f;
        float bestLateral = 0f;
        for (int k = -4; k <= 4; k++) {
            int i = Math.floorMod(nearest + k, samples);
            int next = (i + 1) % samples;
            float ax = xs[i];
            float ay = ys[i];
            float dx = xs[next] - ax;
            float dy = ys[next] - ay;
            float segmentLengthSquared = dx * dx + dy * dy;
            float t = ((x - ax) * dx + (y - ay) * dy) / segmentLengthSquared;
            t = Math.max(0f, Math.min(1f, t));
            float ex = x - (ax + dx * t);
            float ey = y - (ay + dy * t);
            float distanceSquared = ex * ex + ey * ey;
            if (distanceSquared < bestDistanceSquared) {
                bestDistanceSquared = distanceSquared;
                bestProgress = cumulative[i] + t * (cumulative[i + 1] - cumulative[i]);
                float inverse = 1f / (float) Math.sqrt(segmentLengthSquared);
                // cross(tangent, point - centerline): positive to the left of travel.
                bestLateral = (dx * ey - dy * ex) * inverse;
            }
        }
        return new float[] {bestProgress, bestLateral};
    }

    private static void requireFinite(float value, String name) {
        if (!Float.isFinite(value)) {
            throw new IllegalArgumentException(name + " must be finite");
        }
    }
}
