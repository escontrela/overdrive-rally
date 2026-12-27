package com.davidpe.overdriverally.domain.track;

import java.util.ArrayList;
import java.util.List;

/**
 * Closed Practice Track centerline: the asymmetric Monza-like route approved in OVE-64.
 *
 * <p><b>Representation.</b> The centerline is a closed polyline sampled from the approved uniform
 * cubic B-spline control polygon ({@code docs/tracks/practice-track-geometry.json}). Each cubic
 * Bezier segment is subdivided adaptively and deterministically (de Casteljau) until its flatness
 * is at most {@link #SAMPLING_TOLERANCE} world units, so the chord error stays below one world
 * unit (the OVE-64 contract) without an arbitrary fixed sample count. Surface queries, rendering
 * and progress all read the same ordered samples. Arc length starts at
 * the finish line: the sample nearest to the meta is index 0 and progress 0, matching the OVE-64
 * contract. Cumulative distance is strictly increasing and the polyline closes on itself.
 *
 * <p><b>Coordinates.</b> World units, y-up. The approved control points are expressed in the
 * OVE-64 design frame (1000 x 600, {@code u} right, {@code v} down); they are transformed here with
 * {@code x = 6 * ROUTE_SCALE * (u - 500)}, {@code y = 6 * ROUTE_SCALE * (300 - v)}. OVE-72 applies
 * the single uniform {@link #ROUTE_SCALE} to the whole route so a lap lasts longer, while the car,
 * physics, asphalt width and kerb width keep their scale.
 *
 * <p><b>Queries.</b> {@link #pointAt(float)} and {@link #tangentAt(float)} take an arc-length
 * progress; {@link #progressAt(float, float)} and {@link #lateralDistanceAt(float, float)} project
 * a world point onto the centerline. {@link #lateralDistanceAt} is signed: negative toward the
 * infield (the loop is driven clockwise, interior on the right), positive toward the outside.
 * Nothing here depends on LibGDX or GL.
 */
public final class PracticeTrack {

    /**
     * Asphalt band width in world units. OVE-87 widens the 160-unit band by one visible Astra
     * width (approximately 34 units) in total, split symmetrically: 160 + 34 = 194, half 97. The
     * centerline, control polygon, route scale, car and physics do not change; only the band grows
     * 17 units on each side.
     */
    public static final float WIDTH = 194f;

    /** Visible Astra width used to derive {@link #WIDTH}: one car total, 17 units per side. */
    public static final float EXTRA_CAR_WIDTH = 34f;

    /** Grass margin beyond the kerb that a checkpoint gate still accepts, world units. */
    public static final float GATE_GRASS_MARGIN = 18f;

    /**
     * OVE-72: single uniform scale of the whole route in world space. The OVE-64 design-frame
     * contract (control polygon, sector ids, gate order) is unchanged; every world coordinate is
     * this factor times the original layout. Asphalt/kerb width and the car keep their size.
     */
    static final float ROUTE_SCALE = 2.6f;

    // OVE-64 design frame -> world frame (docs/tracks/practice-track.md).
    private static final float DESIGN_SCALE = 6f;
    private static final float DESIGN_U_ORIGIN = 500f;
    private static final float DESIGN_V_ORIGIN = 300f;

    /**
     * Maximum flatness of an accepted centerline piece, world units. A cubic Bezier piece is
     * accepted when both control points are within this distance of its chord; the actual
     * curve-to-chord error is then at most 3/4 of that, i.e. <= 0.1875 world units, comfortably
     * below the OVE-64 contract limit of 1 world unit.
     */
    static final float SAMPLING_TOLERANCE = 0.25f;

    /** Recursion guard: at most 2^14 pieces per B-spline segment. */
    private static final int MAX_SUBDIVISION_DEPTH = 14;

    /** Hard cap on centerline samples, keeping memory bounded for pathological input. */
    private static final int MAX_CENTERLINE_SAMPLES = 1 << 17;

    /** Finish-line point in the design frame (segment join), the arc-length origin of the contract. */
    private static final float META_DESIGN_U = 680f;
    private static final float META_DESIGN_V = 560f;

    /**
     * Lateral half-span of each checkpoint gate. Derived from the authoritative half width plus the
     * shared kerb width and the recoverable grass margin: 97 + 12 + 18 = 127. No duplicated 80/110
     * literals; widening the asphalt widens the valid crossing band coherently.
     */
    public static final float GATE_LATERAL_TOLERANCE =
            WIDTH / 2f + TrackSurface.KERB_WIDTH + GATE_GRASS_MARGIN;

    /**
     * OVE-64 control polygon with the marked bends tightened in OVE-73. Coordinates remain in the
     * design frame so they can be compared directly with the geometry contract document.
     */
    private static final float[] CONTROL_POINTS_DESIGN = {
        820.00f, 560.00f, 680.00f, 560.00f, 540.00f, 560.00f, 400.00f, 560.00f, 365.00f, 550.00f, 354.00f, 518.00f,
        308.00f, 518.00f, 282.00f, 550.00f, 240.00f, 578.00f, 162.00f, 564.00f, 118.00f, 536.00f, 102.00f, 496.00f,
        92.00f, 404.00f, 90.00f, 340.00f, 82.00f, 318.00f, 74.00f, 298.00f, 65.00f, 260.00f, 62.00f, 230.00f,
        48.00f, 180.00f, 35.96f, 124.84f, 28.00f, 91.72f, 42.58f, 68.54f, 61.14f, 56.94f, 95.00f, 42.00f,
        128.00f, 40.00f, 158.00f, 55.00f, 180.00f, 85.00f, 200.00f, 140.00f, 260.00f, 240.00f, 347.21f, 325.40f,
        435.88f, 390.27f, 470.80f, 415.74f, 508.47f, 404.58f, 545.00f, 430.00f, 585.00f, 440.00f, 700.00f, 440.00f,
        820.00f, 440.00f, 900.00f, 440.00f, 940.00f, 440.00f, 955.53f, 442.04f, 970.00f, 448.04f, 982.43f, 457.57f,
        991.96f, 470.00f, 997.96f, 484.47f, 1000.00f, 500.00f, 997.96f, 515.53f, 991.96f, 530.00f, 982.43f, 542.43f,
        970.00f, 551.96f, 955.53f, 557.96f, 900.00f, 560.00f,
    };

    /**
     * Ordered checkpoint gates from the OVE-64 contract
     * ({@code docs/tracks/practice-track-geometry.json}): stable id, design center of the gate and
     * unit forward (driving direction). The centers are the contractual values transformed by the
     * route scale, not re-projected onto the spline. Entries sit before the S03 and S07 chicanes
     * and exits after S01, S03, S04, S05, S07, S08 and S09, so skipping a whole sector leaves a
     * gate pending.
     */
    private static final String[] GATE_IDS = {
        "CP-S01-EXIT", "CP-S03-ENTRY", "CP-S03-EXIT", "CP-S04-EXIT", "CP-S05-EXIT",
        "CP-S07-ENTRY", "CP-S07-EXIT", "CP-S08-EXIT", "CP-S09-EXIT",
    };

    /** Gate centers in the design frame; world centers derive through the route transform. */
    private static final float[] GATE_CENTERS_DESIGN = {
        281.79f, 549.76f, 87.83f, 340.43f, 60.89f, 230.19f,
        85.31f, 44.04f, 202.32f, 138.88f, 435.92f, 393.91f,
        575.56f, 436.13f, 939.95f, 440.52f, 939.8f, 558.11f,
    };

    private static final float[] GATE_FORWARD = {
        -0.8205f, -0.5716f, -0.1414f, 0.9899f, -0.1939f, 0.9810f,
        0.9867f, 0.1624f, 0.4417f, -0.8971f, 0.8294f, -0.5587f,
        0.9892f, -0.1464f, 0.9984f, -0.0561f, -0.9974f, -0.0724f,
    };

    /** The single active Practice Track used by Stage 1. */
    public static final PracticeTrack FIRST_CIRCUIT = firstCircuit();

    private static PracticeTrack firstCircuit() {
        return new PracticeTrack(CONTROL_POINTS_DESIGN, WIDTH);
    }

    private final float width;
    private final float[] xs;
    private final float[] ys;
    private final float[] cumulative; // length n + 1; cumulative[n] == centerlineLength
    private final TrackBounds bounds;
    private final List<TrackGate> checkpoints;
    private final String sector1EndGateId;
    private final String sector2EndGateId;

    /** An authored checkpoint anchor in the layout design frame. */
    record CheckpointAnchor(String id, float u, float v) { }

    public String sector1EndGateId() { return sector1EndGateId; }
    public String sector2EndGateId() { return sector2EndGateId; }

    /**
     * Builds a closed track from a B-spline control polygon expressed in the OVE-64 design frame.
     * Package-private Monza-compatible constructor, also used by geometry tests.
     */
    PracticeTrack(float[] controlPointsDesign, float width) {
        this(controlPointsDesign, width, META_DESIGN_U, META_DESIGN_V, null,
                "CP-S03-EXIT", "CP-S07-EXIT");
    }

    /** Other layouts own their finish anchor and ordered checkpoint anchors. */
    PracticeTrack(float[] controlPointsDesign, float width, float finishU, float finishV,
            List<CheckpointAnchor> anchors, String sector1, String sector2) {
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
        this.width = width;

        int points = controlPointsDesign.length / 2;
        PolylineBuilder raw = new PolylineBuilder();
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
            if (i == 0) {
                raw.add(b0x, b0y); // the closed spline pass starts at the first segment's start
            }
            subdivide(raw, b0x, b0y, b1x, b1y, b2x, b2y, b3x, b3y, 0);
        }
        // The closed spline's last endpoint is the first point again; drop the duplicate.
        int samples = raw.size - 1;

        // Rotate so the sample nearest to the finish line becomes index 0 (arc-length origin).
        int start = 0;
        float best = Float.MAX_VALUE;
        float finishX=designX(finishU), finishY=designY(finishV);
        for (int i = 0; i < samples; i++) {
            float dx = raw.xs[i] - finishX;
            float dy = raw.ys[i] - finishY;
            float d = dx * dx + dy * dy;
            if (d < best) {
                best = d;
                start = i;
            }
        }
        xs = new float[samples];
        ys = new float[samples];
        for (int i = 0; i < samples; i++) {
            xs[i] = raw.xs[(start + i) % samples];
            ys[i] = raw.ys[(start + i) % samples];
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

        checkpoints = List.copyOf(anchors == null ? buildCheckpoints() : buildLayoutCheckpoints(anchors));
        sector1EndGateId = sector1;
        sector2EndGateId = sector2;
        if (anchors != null) {
            var ids = checkpoints.stream().map(TrackGate::id).toList();
            if (ids.indexOf(sector1) < 0 || ids.indexOf(sector2) <= ids.indexOf(sector1))
                throw new IllegalArgumentException("Invalid sector boundaries");
        }
    }

    /**
     * Recursively splits a cubic Bezier until each piece is flat enough, appending the end point
     * of every accepted piece. The start point is expected to be already present.
     */
    private static void subdivide(PolylineBuilder out, float x0, float y0, float x1, float y1,
            float x2, float y2, float x3, float y3, int depth) {
        float chordX = x3 - x0;
        float chordY = y3 - y0;
        float chordLength = (float) Math.hypot(chordX, chordY);
        float distance1;
        float distance2;
        if (chordLength < 1e-3f) {
            distance1 = (float) Math.hypot(x1 - x0, y1 - y0);
            distance2 = (float) Math.hypot(x2 - x0, y2 - y0);
        } else {
            distance1 = Math.abs((x1 - x0) * chordY - (y1 - y0) * chordX) / chordLength;
            distance2 = Math.abs((x2 - x0) * chordY - (y2 - y0) * chordX) / chordLength;
        }
        if (Math.max(distance1, distance2) <= SAMPLING_TOLERANCE) {
            out.add(x3, y3);
            return;
        }
        if (depth >= MAX_SUBDIVISION_DEPTH) {
            throw new IllegalArgumentException("centerline subdivision did not reach the tolerance");
        }
        // de Casteljau split at t = 0.5 (deterministic)
        float a1x = (x0 + x1) / 2f, a1y = (y0 + y1) / 2f;
        float a2x = (x1 + x2) / 2f, a2y = (y1 + y2) / 2f;
        float a3x = (x2 + x3) / 2f, a3y = (y2 + y3) / 2f;
        float b1x = (a1x + a2x) / 2f, b1y = (a1y + a2y) / 2f;
        float b2x = (a2x + a3x) / 2f, b2y = (a2y + a3y) / 2f;
        float midX = (b1x + b2x) / 2f, midY = (b1y + b2y) / 2f;
        subdivide(out, x0, y0, a1x, a1y, b1x, b1y, midX, midY, depth + 1);
        subdivide(out, midX, midY, b2x, b2y, a3x, a3y, x3, y3, depth + 1);
    }

    /** Growable primitive buffer with a hard cap; avoids per-point allocations. */
    private static final class PolylineBuilder {
        private float[] xs = new float[4096];
        private float[] ys = new float[4096];
        private int size;

        void add(float x, float y) {
            if (size == xs.length) {
                if (size >= MAX_CENTERLINE_SAMPLES) {
                    throw new IllegalArgumentException("centerline sampling exceeded the sample cap");
                }
                int grown = Math.min(MAX_CENTERLINE_SAMPLES, size * 2);
                xs = java.util.Arrays.copyOf(xs, grown);
                ys = java.util.Arrays.copyOf(ys, grown);
            }
            xs[size] = x;
            ys[size] = y;
            size++;
        }
    }

    /** Package-private copy of the approved design control polygon; contract drift tests only. */
    static float[] controlPointsDesign() {
        return CONTROL_POINTS_DESIGN.clone();
    }

    private List<TrackGate> buildCheckpoints() {
        List<TrackGate> gates = new ArrayList<>(GATE_IDS.length);
        float previousProgress = -1f;
        for (int i = 0; i < GATE_IDS.length; i++) {
            float centerX = designX(GATE_CENTERS_DESIGN[i * 2]);
            float centerY = designY(GATE_CENTERS_DESIGN[i * 2 + 1]);
            // progress is only used to validate the documented order, never to move the center
            float progress = projectionAt(centerX, centerY).progress();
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

    private List<TrackGate> buildLayoutCheckpoints(List<CheckpointAnchor> anchors) {
        var result = new ArrayList<TrackGate>();
        float previous=-1, span=width/2+TrackSurface.KERB_WIDTH+GATE_GRASS_MARGIN;
        var ids = new java.util.HashSet<String>();
        for (var anchor : anchors) {
            float p=progressAt(designX(anchor.u()),designY(anchor.v()));
            if (p<=previous || !ids.add(anchor.id())) throw new IllegalArgumentException("Unordered/duplicate checkpoint "+anchor.id());
            previous=p;
            var c=pointAt(p); var t=tangentAt(p);
            result.add(new TrackGate(anchor.id(),new TrackPoint(c.x()-t.y()*span,c.y()+t.x()*span),
                    new TrackPoint(c.x()+t.y()*span,c.y()-t.x()*span),t));
        }
        return result;
    }

    /** Design u to world x: one uniform scale for the whole route. */
    private static float designX(float u) {
        return DESIGN_SCALE * ROUTE_SCALE * (u - DESIGN_U_ORIGIN);
    }

    /** Design v (down) to world y (up): the same uniform scale, y flipped. */
    private static float designY(float v) {
        return DESIGN_SCALE * ROUTE_SCALE * (DESIGN_V_ORIGIN - v);
    }

    private static float designX(float[] points, int index) {
        return designX(points[index * 2]);
    }

    private static float designY(float[] points, int index) {
        return designY(points[index * 2 + 1]);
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

    /** Number of adaptively sampled centerline points in the closed polyline. */
    public int sampleCount() {
        return xs.length;
    }

    /**
     * Authoritative closed centerline sample X, indexed in driving order from the finish line.
     * Primitive access keeps frame-to-frame minimap reads allocation-free.
     */
    public float centerlineXAt(int index) {
        requireSampleIndex(index);
        return xs[index];
    }

    /** Authoritative closed centerline sample Y, indexed in driving order from the finish line. */
    public float centerlineYAt(int index) {
        requireSampleIndex(index);
        return ys[index];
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
        return projectionAt(x, y).progress();
    }

    /**
     * Signed lateral distance from the centerline at {@code (x, y)}: negative toward the infield,
     * positive toward the outside of the loop.
     */
    public float lateralDistanceAt(float x, float y) {
        return projectionAt(x, y).lateralDistance();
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

    /** One shared projection for callers needing both route progress and surface distance. */
    public record Projection(float progress, float lateralDistance) {}
    public Projection projectionAt(float x, float y) {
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
        return new Projection(bestProgress, bestLateral);
    }

    private void requireSampleIndex(int index) {
        if (index < 0 || index >= xs.length) {
            throw new IndexOutOfBoundsException("centerline sample index: " + index);
        }
    }

    private static void requireFinite(float value, String name) {
        if (!Float.isFinite(value)) {
            throw new IllegalArgumentException(name + " must be finite");
        }
    }
}
