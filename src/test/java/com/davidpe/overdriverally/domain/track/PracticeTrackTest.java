package com.davidpe.overdriverally.domain.track;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * OVE-65: pure geometry tests for the closed Practice Track centerline - closure, width, bounds,
 * length/progression and basic line/curve/seam queries; no LibGDX / GL.
 */
class PracticeTrackTest {

    private static final float EPS = 1.0e-2f;
    private static final PracticeTrack TRACK = PracticeTrack.FIRST_CIRCUIT;

    // ---- dimensions ---------------------------------------------------------------

    @Test
    void routeScaleIsTheSinglePinnedUniformFactor() {
        assertEquals(2.6f, PracticeTrack.ROUTE_SCALE, 0f, "OVE-72 route factor");
        // the whole route scales by it; the asphalt width does not
        assertEquals(2.6f, TRACK.centerlineLength() / 15609.5f, 0.001f);
        assertEquals(194f, TRACK.width(), EPS, "OVE-87 one extra car in total");
    }

    @Test
    void firstCircuitKeepsApprovedWidthAndLength() {
        assertEquals(194f, TRACK.width(), EPS);
        assertEquals(97f, TRACK.halfWidth(), EPS);
        assertEquals(160f, TRACK.WIDTH - PracticeTrack.EXTRA_CAR_WIDTH, EPS,
                "the widening is exactly one visible car");
        assertEquals(17f, (TRACK.WIDTH - 160f) / 2f, EPS, "17 units per side");
        // OVE-73 tightens selected bends while keeping the route length within 0.3% of OVE-72.
        assertEquals(15609.5f * PracticeTrack.ROUTE_SCALE, TRACK.centerlineLength(), 15f);
    }

    @Test
    void centerlinePrimitiveSamplesMatchTheClosedRouteAndRejectInvalidIndexes() {
        assertTrue(TRACK.sampleCount() >= 3);
        assertEquals(TRACK.pointAt(0f).x(), TRACK.centerlineXAt(0), 1f);
        assertEquals(TRACK.pointAt(0f).y(), TRACK.centerlineYAt(0), 1f);
        for (int i = 0; i < TRACK.sampleCount(); i++) {
            assertTrue(Float.isFinite(TRACK.centerlineXAt(i)));
            assertTrue(Float.isFinite(TRACK.centerlineYAt(i)));
        }
        assertThrows(IndexOutOfBoundsException.class, () -> TRACK.centerlineXAt(-1));
        assertThrows(IndexOutOfBoundsException.class, () -> TRACK.centerlineYAt(TRACK.sampleCount()));
    }

    @Test
    void markedBendsHaveTheTighterRadiiDefinedByOve73() {
        assertTrue(radiusRange(3, 0.70f, 1f) > 430f && radiusRange(3, 0.70f, 1f) < 530f,
                "first chicane transition tightened");
        assertTrue(Math.min(radiusRange(4, 0f, 1f), radiusRange(5, 0f, 1f)) > 340f
                        && Math.min(radiusRange(4, 0f, 1f), radiusRange(5, 0f, 1f)) < 400f,
                "lower-left bend tightened without an angular kink");
        assertTrue(radiusRange(10, 0f, 1f) > 950f && radiusRange(10, 0f, 1f) < 1100f,
                "left-arm bend tightened");
        assertTrue(radiusRange(13, 0f, 1f) > 1350f && radiusRange(13, 0f, 1f) < 1500f,
                "upper-left bend tightened");
        assertTrue(Math.min(radiusRange(19, 0f, 1f), radiusRange(20, 0f, 1f)) > 510f
                        && Math.min(radiusRange(19, 0f, 1f), radiusRange(20, 0f, 1f)) < 560f,
                "top-left linked bends tightened");
        assertTrue(radiusRange(30, 0.56f, 0.61f) > 1300f
                        && radiusRange(30, 0.56f, 0.61f) < 1550f,
                "diagonal-to-straight bend tightened");
        assertTrue(radiusRange(30, 0.99f, 1f) > 560f && radiusRange(30, 0.99f, 1f) < 630f,
                "exit of the diagonal-to-straight bend tightened without changing the straight");
    }

    // ---- closure ------------------------------------------------------------------

    @Test
    void closedLoopSharesStartAndEndPointAndTangent() {
        float length = TRACK.centerlineLength();
        TrackPoint start = TRACK.pointAt(0f);
        TrackPoint end = TRACK.pointAt(length);
        assertEquals(start.x(), end.x(), EPS, "closure x");
        assertEquals(start.y(), end.y(), EPS, "closure y");

        TrackPoint tangentStart = TRACK.tangentAt(0f);
        TrackPoint tangentEnd = TRACK.tangentAt(length);
        assertEquals(tangentStart.x(), tangentEnd.x(), 1e-2f, "tangent continuous at seam");
        assertEquals(tangentStart.y(), tangentEnd.y(), 1e-2f, "tangent continuous at seam");

        // no visible gap just before the seam either
        TrackPoint before = TRACK.pointAt(length - 0.5f);
        assertTrue(Math.hypot(before.x() - start.x(), before.y() - start.y()) < 1f);
    }

    @Test
    void arcLengthOriginIsTheFinishLine() {
        // The contract puts progress 0 at the meta, design (680, 560), through the route scale.
        float metaX = 6f * PracticeTrack.ROUTE_SCALE * (680f - 500f);
        float metaY = 6f * PracticeTrack.ROUTE_SCALE * (300f - 560f);
        TrackPoint origin = TRACK.pointAt(0f);
        assertEquals(metaX, origin.x(), 1f);
        assertEquals(metaY, origin.y(), 1f);
        float progress = TRACK.progressAt(metaX, metaY);
        assertTrue(progress < 1f || progress > TRACK.centerlineLength() - 1f, "meta at the seam");
        assertEquals(0f, TRACK.lateralDistanceAt(metaX, metaY), 0.5f);
    }

    // ---- progression --------------------------------------------------------------

    @Test
    void progressIsStrictlyMonotonicAndRoundTrips() {
        float length = TRACK.centerlineLength();
        float previous = -1f;
        for (int i = 0; i <= 400; i++) {
            float distance = length * i / 400f;
            TrackPoint point = TRACK.pointAt(distance);
            float progress = TRACK.progressAt(point.x(), point.y());
            // round-trip: projecting an on-line point returns its own arc length (mod length)
            float delta = Math.abs(progress - distance);
            delta = Math.min(delta, Math.abs(delta - length));
            assertTrue(delta < 2f, "round trip at " + distance + " -> " + progress);
            if (i > 0 && i < 400) {
                // unwrap the seam: at the meta, progress is 0 == length (same point)
                float step = progress - previous;
                if (step < -length / 2f) {
                    step += length;
                }
                assertTrue(step >= -0.01f, "monotonic at " + distance + " step " + step);
            }
            previous = progress;
        }
    }

    // ---- bounds -------------------------------------------------------------------

    @Test
    void boundsCoverAsphaltWithApprovedWorldExtents() {
        TrackBounds bounds = TRACK.bounds();
        // OVE-73 centerline extents grow by the new half width 97 (17 more than the old 80).
        assertEquals(-7405.5f, bounds.minX(), 6f);
        assertEquals(7886.4f, bounds.maxX(), 6f);
        assertEquals(-4334.1f, bounds.minY(), 6f);
        assertEquals(4128.8f, bounds.maxY(), 6f);
        // every sampled centerline point is inside the bounds
        for (int i = 0; i < TRACK.sampleCount(); i++) {
            float d = TRACK.centerlineLength() * i / TRACK.sampleCount();
            TrackPoint p = TRACK.pointAt(d);
            assertTrue(p.x() >= bounds.minX() && p.x() <= bounds.maxX(), "x in bounds");
            assertTrue(p.y() >= bounds.minY() && p.y() <= bounds.maxY(), "y in bounds");
        }
    }

    // ---- line / curve / seam queries ----------------------------------------------

    @Test
    void straightQueryAtTheMeta() {
        // bottom straight: driving west at the finish line
        TrackPoint tangent = TRACK.tangentAt(0f);
        assertEquals(-1f, tangent.x(), 1e-2f);
        assertEquals(0f, tangent.y(), 1e-2f);
        TrackPoint meta = TRACK.pointAt(0f);
        assertTrue(TRACK.isAsphalt(meta.x(), meta.y()), "meta on asphalt");
    }

    @Test
    void curveQueryAtTheRightHandUTurn() {
        // rightmost point of the U: design (1000, 500) through the route scale; heading south there
        float x = 3000f * PracticeTrack.ROUTE_SCALE;
        float y = -1200f * PracticeTrack.ROUTE_SCALE;
        float progress = TRACK.progressAt(x, y);
        TrackPoint tangent = TRACK.tangentAt(progress);
        assertEquals(0f, tangent.x(), 0.1f, "U apex heads south");
        assertEquals(-1f, tangent.y(), 0.1f);
        // the B-spline approximates the U semicircle slightly inside the exact circle; the
        // deviation scales with the route
        assertEquals(0f, TRACK.lateralDistanceAt(x, y), 6f * PracticeTrack.ROUTE_SCALE);
    }

    @Test
    void lateralSignIsNegativeTowardTheInfield() {
        // At the meta the car drives west, so the infield is north (+Y) = right of travel.
        TrackPoint meta = TRACK.pointAt(0f);
        assertEquals(-40f, TRACK.lateralDistanceAt(meta.x(), meta.y() + 40f), 1f, "infield is negative");
        assertEquals(40f, TRACK.lateralDistanceAt(meta.x(), meta.y() - 40f), 1f, "outside is positive");
    }

    @Test
    void asphaltEdgesAreInclusiveAndGrassJustOutside() {
        TrackPoint center = TRACK.pointAt(0f);
        TrackPoint tangent = TRACK.tangentAt(0f);
        float leftX = -tangent.y();
        float leftY = tangent.x();
        // The discrete polyline agrees with the spline within the documented <= 1 unit tolerance,
        // so the exact edge is checked at halfWidth -/+ 0.5 rather than with a brittle equality.
        float half = TRACK.halfWidth();
        assertTrue(TRACK.isAsphalt(center.x() + leftX * (half - 0.5f), center.y() + leftY * (half - 0.5f)),
                "left edge");
        assertTrue(TRACK.isAsphalt(center.x() - leftX * (half - 0.5f), center.y() - leftY * (half - 0.5f)),
                "right edge");
        assertFalse(TRACK.isAsphalt(center.x() + leftX * (half + 0.5f), center.y() + leftY * (half + 0.5f)));
        assertFalse(TRACK.isAsphalt(center.x() - leftX * (half + 0.5f), center.y() - leftY * (half + 0.5f)));
    }

    @Test
    void innerEdgeNeverCollapsesAgainstAnotherPartOfTheLoop() {
        // coarse self-proximity: distant parts of the loop stay more than one asphalt width apart
        int stride = 4;
        float length = TRACK.centerlineLength();
        for (int i = 0; i < TRACK.sampleCount(); i += stride) {
            TrackPoint a = TRACK.pointAt(length * i / TRACK.sampleCount());
            for (int j = i + stride; j < TRACK.sampleCount(); j += stride) {
                float separation = Math.abs((length * j / TRACK.sampleCount()) - (length * i / TRACK.sampleCount()));
                separation = Math.min(separation, length - separation);
                if (separation < 300f) {
                    continue; // neighbouring stretches of the same loop
                }
                TrackPoint b = TRACK.pointAt(length * j / TRACK.sampleCount());
                assertTrue(Math.hypot(a.x() - b.x(), a.y() - b.y()) > TRACK.width(),
                        "no inner-edge collapse between " + i + " and " + j);
            }
        }
    }

    /**
     * OVE-66: the windowed nearest-sample projection must agree with an exhaustive exact-segment
     * projection. The reference is rebuilt from the public query API by densely sampling the
     * centerline and projecting onto every one of those segments; it never uses the private
     * sample arrays, so a production API is not widened for the test.
     */
    @Test
    void windowedProjectionMatchesExhaustiveProjectionAcrossTheRoute() {
        float length = TRACK.centerlineLength();
        int steps = (int) Math.ceil(length / 0.5f);
        float[] xs = new float[steps];
        float[] ys = new float[steps];
        for (int i = 0; i < steps; i++) {
            TrackPoint p = TRACK.pointAt(length * i / steps);
            xs[i] = p.x();
            ys[i] = p.y();
        }
        // representative progress positions: the whole route, the S01 chicane, the S09 U turn,
        // both sides of the seam and the top straight
        float[] progresses = new float[26];
        for (int i = 0; i <= 20; i++) {
            progresses[i] = length * i / 20f;
        }
        progresses[21] = (1736f + 100f) * PracticeTrack.ROUTE_SCALE;  // S01 chicane
        progresses[22] = (12951f + 500f) * PracticeTrack.ROUTE_SCALE; // S09 U turn
        progresses[23] = length - 0.5f; // seam, arriving
        progresses[24] = 0.5f;          // seam, leaving
        progresses[25] = (10764f + 200f) * PracticeTrack.ROUTE_SCALE; // S08 top straight
        for (float progress : progresses) {
            TrackPoint center = TRACK.pointAt(progress);
            TrackPoint tangent = TRACK.tangentAt(progress);
            float leftX = -tangent.y();
            float leftY = tangent.x();
            for (float offset : new float[] {0f, 40f, -40f, 86f, -86f, 150f, -150f}) {
                float x = center.x() + leftX * offset;
                float y = center.y() + leftY * offset;
                float[] reference = referenceProjection(x, y, xs, ys, length);
                assertEquals(reference[1], TRACK.lateralDistanceAt(x, y), 0.6f,
                        "lateral at progress " + progress + " offset " + offset);
                float progressDelta = Math.abs(TRACK.progressAt(x, y) - reference[0]);
                progressDelta = Math.min(progressDelta, length - progressDelta);
                assertEquals(0f, progressDelta, 1.5f,
                        "progress at progress " + progress + " offset " + offset);
            }
        }
        // off-track point between the parallel arms, far from both
        float betweenX = 1200f * PracticeTrack.ROUTE_SCALE;
        float betweenY = -1200f * PracticeTrack.ROUTE_SCALE;
        float[] between = referenceProjection(betweenX, betweenY, xs, ys, length);
        assertEquals(between[1], TRACK.lateralDistanceAt(betweenX, betweenY), 0.6f);
    }

    /** Exhaustive exact point-to-segment projection over the dense centerline sample. */
    private static float[] referenceProjection(float x, float y, float[] xs, float[] ys, float length) {
        int n = xs.length;
        float bestSquared = Float.MAX_VALUE;
        float bestProgress = 0f;
        float bestLateral = 0f;
        for (int i = 0; i < n; i++) {
            int next = (i + 1) % n;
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
            if (distanceSquared < bestSquared) {
                bestSquared = distanceSquared;
                bestProgress = length * i / n + t * (length / n);
                bestLateral = (dx * ey - dy * ex) / (float) Math.sqrt(segmentLengthSquared);
            }
        }
        return new float[] {bestProgress, bestLateral};
    }

    // ---- checkpoint gates ---------------------------------------------------------

    /** One checkpoint object of the OVE-64 contract JSON. */
    private static final Pattern GATE = Pattern.compile(
            "\\{\\s*\"id\": \"([^\"]+)\",\\s*\"design\": \\[[^\\]]*\\],\\s*\"world\": "
            + "\\[\\s*([-0-9.]+),\\s*([-0-9.]+)\\s*\\],\\s*\"forward\": "
            + "\\[\\s*([-0-9.]+),\\s*([-0-9.]+)\\s*\\],\\s*\"lateralTolerance\": ([0-9.]+)\\s*}",
            Pattern.DOTALL);

    @Test
    void checkpointGatesMatchTheDocumentedContract() throws Exception {
        String json = Files.readString(Path.of("docs/tracks/practice-track-geometry.json"));
        Matcher matcher = GATE.matcher(json);
        List<TrackGate> gates = TRACK.checkpoints();
        int index = 0;
        while (matcher.find()) {
            TrackGate gate = gates.get(index);
            assertEquals(matcher.group(1), gate.id(), "documented order and id");
            // the contract JSON documents world coordinates with one decimal
            assertEquals(Float.parseFloat(matcher.group(2)), gate.center().x(), 0.05f, "world center x");
            assertEquals(Float.parseFloat(matcher.group(3)), gate.center().y(), 0.05f, "world center y");
            assertEquals(Float.parseFloat(matcher.group(4)), gate.crossingDirection().x(), 1e-3f, "forward x");
            assertEquals(Float.parseFloat(matcher.group(5)), gate.crossingDirection().y(), 1e-3f, "forward y");
            assertEquals(Float.parseFloat(matcher.group(6)), PracticeTrack.GATE_LATERAL_TOLERANCE, 0f,
                    "lateral tolerance");
            // perpendicular to forward, extending +-127 to each side (97 asphalt + 12 kerb + 18 grass)
            float acrossX = gate.end().x() - gate.start().x();
            float acrossY = gate.end().y() - gate.start().y();
            assertEquals(0f, acrossX * gate.crossingDirection().x() + acrossY * gate.crossingDirection().y(),
                    0.1f, "gate is perpendicular to forward");
            assertEquals(254f, gate.length(), 1e-2f);
            assertEquals(127f, (float) Math.hypot(gate.start().x() - gate.center().x(),
                    gate.start().y() - gate.center().y()), 1e-2f);
            assertEquals(127f, (float) Math.hypot(gate.end().x() - gate.center().x(),
                    gate.end().y() - gate.center().y()), 1e-2f);
            index++;
        }
        assertEquals(9, index, "all 9 documented gates present");
        assertEquals(gates.size(), index);
    }

    @Test
    void checkpointGatesAreClearOfTheOtherArmsOfTheRoute() {
        // A gate is 254 long; any other part of the loop must stay clear of it so the parallel
        // arms and the U cannot trigger a gate they do not belong to.
        float length = TRACK.centerlineLength();
        for (TrackGate gate : TRACK.checkpoints()) {
            float gateProgress = TRACK.progressAt(gate.center().x(), gate.center().y());
            for (int i = 0; i < 400; i++) {
                float progress = length * i / 400f;
                float separation = Math.abs(progress - gateProgress);
                separation = Math.min(separation, length - separation);
                if (separation < 300f) {
                    continue; // the gate's own stretch of the route
                }
                TrackPoint p = TRACK.pointAt(progress);
                assertTrue(distanceToSegment(p.x(), p.y(), gate.start().x(), gate.start().y(),
                        gate.end().x(), gate.end().y()) > PracticeTrack.GATE_LATERAL_TOLERANCE,
                        gate.id() + " clear at progress " + progress);
            }
        }
    }

    private static float radiusRange(int segmentIndex, float startT, float endT) {
        float[] points = PracticeTrack.controlPointsDesign();
        int count = points.length / 2;
        float[] p0 = designPoint(points, (segmentIndex - 1 + count) % count);
        float[] p1 = designPoint(points, segmentIndex);
        float[] p2 = designPoint(points, (segmentIndex + 1) % count);
        float[] p3 = designPoint(points, (segmentIndex + 2) % count);
        float[] b0 = {(p0[0] + 4f * p1[0] + p2[0]) / 6f, (p0[1] + 4f * p1[1] + p2[1]) / 6f};
        float[] b1 = {(4f * p1[0] + 2f * p2[0]) / 6f, (4f * p1[1] + 2f * p2[1]) / 6f};
        float[] b2 = {(2f * p1[0] + 4f * p2[0]) / 6f, (2f * p1[1] + 4f * p2[1]) / 6f};
        float[] b3 = {(p1[0] + 4f * p2[0] + p3[0]) / 6f, (p1[1] + 4f * p2[1] + p3[1]) / 6f};
        float minimum = Float.POSITIVE_INFINITY;
        for (int sample = 0; sample <= 512; sample++) {
            float t = startT + (endT - startT) * sample / 512f;
            float mt = 1f - t;
            float dx = 3f * (mt * mt * (b1[0] - b0[0]) + 2f * mt * t * (b2[0] - b1[0])
                    + t * t * (b3[0] - b2[0]));
            float dy = -3f * (mt * mt * (b1[1] - b0[1]) + 2f * mt * t * (b2[1] - b1[1])
                    + t * t * (b3[1] - b2[1]));
            float ddx = 6f * (mt * (b2[0] - 2f * b1[0] + b0[0])
                    + t * (b3[0] - 2f * b2[0] + b1[0]));
            float ddy = -6f * (mt * (b2[1] - 2f * b1[1] + b0[1])
                    + t * (b3[1] - 2f * b2[1] + b1[1]));
            float cross = Math.abs(dx * ddy - dy * ddx);
            if (cross > 1e-6f) {
                float radiusDesign = (float) Math.pow(Math.hypot(dx, dy), 3) / cross;
                minimum = Math.min(minimum, radiusDesign * 6f * PracticeTrack.ROUTE_SCALE);
            }
        }
        return minimum;
    }

    private static float[] designPoint(float[] points, int index) {
        return new float[] {points[index * 2], points[index * 2 + 1]};
    }

    private static float distanceToSegment(float x, float y, float ax, float ay, float bx, float by) {
        float dx = bx - ax;
        float dy = by - ay;
        float t = ((x - ax) * dx + (y - ay) * dy) / (dx * dx + dy * dy);
        t = Math.max(0f, Math.min(1f, t));
        return (float) Math.hypot(x - (ax + dx * t), y - (ay + dy * t));
    }

    // ---- adaptive sampling ---------------------------------------------------------

    @Test
    void controlPolygonMatchesTheDocumentedContract() throws Exception {
        float[] documented = documentedControlPoints();
        float[] implemented = PracticeTrack.controlPointsDesign();
        assertEquals(51 * 2, documented.length, "51 control points in the JSON");
        assertEquals(documented.length, implemented.length, "no drift between JSON and code");
        for (int i = 0; i < documented.length; i++) {
            assertEquals(documented[i], implemented[i], 0f, "control coordinate " + i);
        }
    }

    @Test
    void sampledCenterlineStaysWithinTheToleranceOfTheSpline() throws Exception {
        float[] design = documentedControlPoints();
        int n = design.length / 2;
        float[] wx = new float[n];
        float[] wy = new float[n];
        for (int i = 0; i < n; i++) {
            wx[i] = 6f * PracticeTrack.ROUTE_SCALE * (design[i * 2] - 500f);
            wy[i] = 6f * PracticeTrack.ROUTE_SCALE * (300f - design[i * 2 + 1]);
        }
        float maxError = 0f;
        int perSegment = 200;
        for (int i = 0; i < n; i++) {
            float c0x = wx[(i - 1 + n) % n], c0y = wy[(i - 1 + n) % n];
            float c1x = wx[i], c1y = wy[i];
            float c2x = wx[(i + 1) % n], c2y = wy[(i + 1) % n];
            float c3x = wx[(i + 2) % n], c3y = wy[(i + 2) % n];
            float b0x = (c0x + 4f * c1x + c2x) / 6f, b0y = (c0y + 4f * c1y + c2y) / 6f;
            float b1x = (4f * c1x + 2f * c2x) / 6f, b1y = (4f * c1y + 2f * c2y) / 6f;
            float b2x = (2f * c1x + 4f * c2x) / 6f, b2y = (2f * c1y + 4f * c2y) / 6f;
            float b3x = (c1x + 4f * c2x + c3x) / 6f, b3y = (c1y + 4f * c2y + c3y) / 6f;
            for (int k = 0; k <= perSegment; k++) {
                float t = (float) k / perSegment;
                float mt = 1f - t;
                float x = mt * mt * mt * b0x + 3f * mt * mt * t * b1x + 3f * mt * t * t * b2x + t * t * t * b3x;
                float y = mt * mt * mt * b0y + 3f * mt * mt * t * b1y + 3f * mt * t * t * b2y + t * t * t * b3y;
                maxError = Math.max(maxError, Math.abs(TRACK.lateralDistanceAt(x, y)));
            }
        }
        assertTrue(maxError <= 1f, "OVE-64 contract bound, measured: " + maxError);
        assertTrue(maxError <= PracticeTrack.SAMPLING_TOLERANCE,
                "documented tolerance, measured: " + maxError);
        // closure / meta: the spline start is the finish line and lies on the sampled centerline
        TrackPoint meta = TRACK.pointAt(0f);
        assertEquals(0f, TRACK.lateralDistanceAt(meta.x(), meta.y()), 0.5f, "meta on the polyline");
    }

    @Test
    void adaptiveSamplingDensifiesCurvesNotStraights() {
        float length = TRACK.centerlineLength();
        List<Float> vertices = new ArrayList<>();
        float delta = 0.05f;
        TrackPoint previous = TRACK.tangentAt(0f);
        for (float s = delta; s < length; s += delta) {
            TrackPoint current = TRACK.tangentAt(s);
            // a tangent jump marks a polyline vertex (0.5 degree threshold)
            if (previous.x() * current.x() + previous.y() * current.y() < 0.99996f) {
                vertices.add(s);
            }
            previous = current;
        }
        assertTrue(vertices.size() > 100, "polyline vertices detected: " + vertices.size());
        float straight = vertexGapAt(vertices, length, 500f * PracticeTrack.ROUTE_SCALE);
        float uTurn = vertexGapAt(vertices, length, 13500f * PracticeTrack.ROUTE_SCALE);
        // the sampling tolerance is a fixed world distance, so gaps scale with the route
        assertTrue(uTurn < 40f * PracticeTrack.ROUTE_SCALE, "U turn sampled finely: " + uTurn);
        assertTrue(straight > 10f * uTurn, "straight sampled coarsely: " + straight + " vs " + uTurn);
    }

    private static float vertexGapAt(List<Float> vertices, float length, float progress) {
        float before = 0f;
        float after = length;
        for (float vertex : vertices) {
            if (vertex <= progress) {
                before = vertex;
            } else {
                after = vertex;
                break;
            }
        }
        return after - before;
    }

    private static final Pattern CONTROL_POINTS = Pattern.compile(
            "\"controlPointsDesign\":(.*?)\"sectors\"", Pattern.DOTALL);

    private static float[] documentedControlPoints() throws Exception {
        String json = Files.readString(Path.of("docs/tracks/practice-track-geometry.json"));
        Matcher matcher = CONTROL_POINTS.matcher(json);
        assertTrue(matcher.find(), "controlPointsDesign present in the contract");
        Matcher numbers = Pattern.compile("-?\\d+(?:\\.\\d+)?").matcher(matcher.group(1));
        List<Float> values = new ArrayList<>();
        while (numbers.find()) {
            values.add(Float.parseFloat(numbers.group()));
        }
        float[] result = new float[values.size()];
        for (int i = 0; i < result.length; i++) {
            result[i] = values.get(i);
        }
        return result;
    }

    // ---- degenerate data ----------------------------------------------------------

    @Test
    void rejectsDegenerateControlPolygonsAndDimensions() {
        float[] square = {0f, 0f, 0f, 100f, 100f, 100f, 100f, 0f};
        assertThrows(IllegalArgumentException.class, () -> new PracticeTrack(null, 160f));
        assertThrows(IllegalArgumentException.class, () -> new PracticeTrack(new float[] {0f, 0f, 1f, 1f}, 160f));
        assertThrows(IllegalArgumentException.class, () -> new PracticeTrack(new float[] {0f, 0f, 1f, Float.NaN, 2f, 2f, 3f, 3f}, 160f));
        assertThrows(IllegalArgumentException.class, () -> new PracticeTrack(square, 0f));
        assertThrows(IllegalArgumentException.class, () -> new PracticeTrack(square, -1f));
        assertThrows(IllegalArgumentException.class, () -> new PracticeTrack(square, Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> new PracticeTrack(square, Float.POSITIVE_INFINITY));

        // fully collapsed polygon -> zero-length segments
        assertThrows(IllegalArgumentException.class,
                () -> new PracticeTrack(new float[] {5f, 5f, 5f, 5f, 5f, 5f, 5f, 5f}, 160f));
    }

    @Test
    void rejectsNonFiniteQueryCoordinates() {
        assertThrows(IllegalArgumentException.class, () -> TRACK.pointAt(Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> TRACK.tangentAt(Float.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> TRACK.progressAt(Float.NaN, 0f));
        assertThrows(IllegalArgumentException.class, () -> TRACK.lateralDistanceAt(0f, Float.NEGATIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> TRACK.isAsphalt(Float.NaN, 0f));
    }

    @Test
    void wrapsProgressOutsideTheLoop() {
        float length = TRACK.centerlineLength();
        TrackPoint atZero = TRACK.pointAt(0f);
        TrackPoint atLength = TRACK.pointAt(length);
        TrackPoint atNegative = TRACK.pointAt(-length);
        assertEquals(atZero.x(), atLength.x(), EPS);
        assertEquals(atZero.y(), atLength.y(), EPS);
        assertEquals(atZero.x(), atNegative.x(), EPS);
        assertEquals(atZero.y(), atNegative.y(), EPS);
    }
}
