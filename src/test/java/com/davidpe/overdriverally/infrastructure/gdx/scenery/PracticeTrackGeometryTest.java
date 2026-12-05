package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.track.FinishLine;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.TrackSurface;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * OVE-65: pure JUnit geometry tests for the cached Practice Track meshes; no LibGDX / GL context.
 * Verifies asphalt width/closure/winding and world-space UV continuity, kerb bands outside the
 * asphalt with exact loop closure and alternating colors, and checkered finish coverage derived
 * from the domain finish line.
 */
class PracticeTrackGeometryTest {

    private static final float EPS = 1.0e-2f;
    private static final PracticeTrack TRACK = PracticeTrack.FIRST_CIRCUIT;
    private static final float TILE = 512f;
    private static final int SEGMENTS = 64;
    private static final int FLOATS = TrackMesh.FLOATS_PER_VERTEX;

    private TrackMesh asphalt() {
        return PracticeTrackGeometry.asphaltMesh(TRACK, SEGMENTS, TILE, -1f);
    }

    private float vx(TrackMesh m, int vertex) { return m.vertexX(vertex); }
    private float vy(TrackMesh m, int vertex) { return m.vertexY(vertex); }

    // ------------------------------------------------------------------ asphalt

    @Test
    void asphaltHasConstantWidthAroundTheCenterline() {
        TrackMesh m = asphalt();
        assertEquals(SEGMENTS * 2, m.vertexCount());
        assertEquals(SEGMENTS * 2, m.triangleCount());
        float length = TRACK.centerlineLength();
        for (int i = 0; i < SEGMENTS; i++) {
            int left = i * 2;
            int right = left + 1;
            float dx = vx(m, right) - vx(m, left);
            float dy = vy(m, right) - vy(m, left);
            assertEquals(160f, (float) Math.hypot(dx, dy), 0.05f, "asphalt width at sample " + i);
            // edges are symmetric around the centerline point
            TrackPoint center = TRACK.pointAt(length * i / SEGMENTS);
            assertEquals(center.x(), (vx(m, left) + vx(m, right)) / 2f, 0.05f);
            assertEquals(center.y(), (vy(m, left) + vy(m, right)) / 2f, 0.05f);
        }
    }

    @Test
    void asphaltClosesAndKeepsWorldSpaceUv() {
        TrackMesh m = asphalt();
        for (int v = 0; v < m.vertexCount(); v++) {
            assertEquals(vx(m, v) / TILE, m.u(v), 1e-4f, "u = x/tile at vertex " + v);
            assertEquals(-vy(m, v) / TILE, m.v(v), 1e-4f, "v = -y/tile at vertex " + v);
        }
        // closing segment: last pair connects back to the first pair
        short[] tri = m.triangles();
        int last = (SEGMENTS - 1) * 2;
        boolean closure = false;
        for (int k = 0; k + 2 < tri.length; k += 3) {
            int a = tri[k] & 0xFFFF, b = tri[k + 1] & 0xFFFF, c = tri[k + 2] & 0xFFFF;
            boolean hasLast = a >= last || b >= last || c >= last;
            boolean hasFirst = a <= 1 || b <= 1 || c <= 1;
            if (hasLast && hasFirst) closure = true;
        }
        assertTrue(closure, "closing segment last->first present");
    }

    @Test
    void asphaltIndicesAreValidAndTrianglesNonDegenerate() {
        TrackMesh m = asphalt();
        int vertices = m.vertexCount();
        short[] tri = m.triangles();
        for (int k = 0; k + 2 < tri.length; k += 3) {
            int a = tri[k] & 0xFFFF, b = tri[k + 1] & 0xFFFF, c = tri[k + 2] & 0xFFFF;
            assertTrue(a < vertices && b < vertices && c < vertices, "index in range");
            float area = (vx(m, b) - vx(m, a)) * (vy(m, c) - vy(m, a))
                    - (vy(m, b) - vy(m, a)) * (vx(m, c) - vx(m, a));
            assertTrue(Math.abs(area) > 1e-3f, "non-degenerate triangle " + k / 3);
        }
        assertEquals(vertices, m.vertexCount());
        assertEquals(SEGMENTS, m.triangleCount() / 2);
    }

    @Test
    void asphaltVerticesStayWithinTheAuthoritativeBounds() {
        TrackMesh m = asphalt();
        for (int v = 0; v < m.vertexCount(); v++) {
            assertTrue(TRACK.bounds().minX() <= vx(m, v) && vx(m, v) <= TRACK.bounds().maxX(), "x in bounds");
            assertTrue(TRACK.bounds().minY() <= vy(m, v) && vy(m, v) <= TRACK.bounds().maxY(), "y in bounds");
        }
    }

    @Test
    void asphaltEdgesDoNotSpikeOrFoldAtChicanesConcaveTurnsOrSeam() {
        TrackMesh m = asphalt();
        for (int edge = 0; edge < 2; edge++) { // 0 = left, 1 = right
            int previous = -1;
            float previousDx = 0f, previousDy = 0f;
            for (int i = 0; i <= SEGMENTS; i++) {
                int current = (i % SEGMENTS) * 2 + edge;
                if (previous >= 0) {
                    float dx = vx(m, current) - vx(m, previous);
                    float dy = vy(m, current) - vy(m, previous);
                    float length = (float) Math.hypot(dx, dy);
                    assertTrue(length > 1f, "edge segment does not collapse: " + length);
                    if (i > 1) {
                        float cos = (dx * previousDx + dy * previousDy) / (length * (float) Math.hypot(previousDx, previousDy));
                        assertTrue(cos > 0.5f, "no spike/fold: turn " + Math.toDegrees(Math.acos(Math.min(1f, cos))));
                    }
                    previousDx = dx;
                    previousDy = dy;
                }
                previous = current;
            }
        }
    }

    @Test
    void asphaltBandEdgesAreSimpleNoOverlap() {
        TrackMesh m = asphalt();
        float[] leftX = new float[SEGMENTS], leftY = new float[SEGMENTS];
        float[] rightX = new float[SEGMENTS], rightY = new float[SEGMENTS];
        for (int i = 0; i < SEGMENTS; i++) {
            leftX[i] = vx(m, i * 2);
            leftY[i] = vy(m, i * 2);
            rightX[i] = vx(m, i * 2 + 1);
            rightY[i] = vy(m, i * 2 + 1);
        }
        assertSimple(leftX, leftY, "left edge");
        assertSimple(rightX, rightY, "right edge");
        // the two edges never cross except at their shared cross-sections
        for (int i = 0; i < SEGMENTS; i++) {
            int iNext = (i + 1) % SEGMENTS;
            for (int j = 0; j < SEGMENTS; j++) {
                int jNext = (j + 1) % SEGMENTS;
                if (i == j || iNext == j || jNext == i) {
                    continue;
                }
                assertTrue(!intersects(leftX[i], leftY[i], leftX[iNext], leftY[iNext],
                                rightX[j], rightY[j], rightX[jNext], rightY[jNext]),
                        "band does not overlap at " + i + "/" + j);
            }
        }
    }

    private static void assertSimple(float[] xs, float[] ys, String name) {
        int n = xs.length;
        for (int i = 0; i < n; i++) {
            int iNext = (i + 1) % n;
            for (int j = i + 2; j < n; j++) {
                int jNext = (j + 1) % n;
                if (iNext == j || jNext == i) {
                    continue;
                }
                assertTrue(!intersects(xs[i], ys[i], xs[iNext], ys[iNext], xs[j], ys[j], xs[jNext], ys[jNext]),
                        name + " is simple at " + i + "/" + j);
            }
        }
    }

    private static boolean intersects(float ax, float ay, float bx, float by,
            float cx, float cy, float dx, float dy) {
        // bounding-box reject first
        if (Math.max(ax, bx) < Math.min(cx, dx) || Math.max(cx, dx) < Math.min(ax, bx)
                || Math.max(ay, by) < Math.min(cy, dy) || Math.max(cy, dy) < Math.min(ay, by)) {
            return false;
        }
        float d1 = cross(cx, cy, dx, dy, ax, ay);
        float d2 = cross(cx, cy, dx, dy, bx, by);
        float d3 = cross(ax, ay, bx, by, cx, cy);
        float d4 = cross(ax, ay, bx, by, dx, dy);
        return ((d1 > 0) != (d2 > 0)) && ((d3 > 0) != (d4 > 0));
    }

    private static float cross(float ax, float ay, float bx, float by, float px, float py) {
        return (bx - ax) * (py - ay) - (by - ay) * (px - ax);
    }

    // ------------------------------------------------------------------ kerbs

    private List<KerbStrip> kerbs() {
        return PracticeTrackGeometry.kerbStrips(TRACK, TrackSurface.KERB_WIDTH,
                PracticeTrackTerrainRenderer.KERB_BLOCK_SIZE);
    }

    @Test
    void kerbTwoLoopsOutsideBothAsphaltEdges() {
        List<KerbStrip> strips = kerbs();
        assertEquals(2, strips.size());
        assertEquals(0, strips.get(0).side(), "left of travel");
        assertEquals(1, strips.get(1).side(), "right (infield) of travel");
        for (KerbStrip s : strips) {
            assertEquals(12f, s.width(), EPS);
            assertTrue(s.blocks() > 0);
            assertEquals(s.blocks() * 4, s.mesh().vertexCount());
            assertEquals(s.blocks() * 2, s.mesh().triangleCount());
            // every kerb vertex is outside the asphalt edge and at most one kerb width beyond it
            for (int v = 0; v < s.mesh().vertexCount(); v++) {
                float lateral = Math.abs(TRACK.lateralDistanceAt(vx(s.mesh(), v), vy(s.mesh(), v)));
                assertTrue(lateral >= 80f - 0.5f, "kerb outside asphalt: " + lateral);
                assertTrue(lateral <= 80f + 12f + 0.5f, "kerb within the band: " + lateral);
            }
            // exact loop closure: last block's end boundary is the first block's start
            int lastBlock = s.blocks() - 1;
            for (int corner = 0; corner < 2; corner++) {
                int endOfLast = lastBlock * 4 + 2 + corner;
                int startOfFirst = corner;
                assertEquals(vx(s.mesh(), endOfLast), vx(s.mesh(), startOfFirst), 0.05f, "closure x");
                assertEquals(vy(s.mesh(), endOfLast), vy(s.mesh(), startOfFirst), 0.05f, "closure y");
            }
            // shared boundaries between consecutive blocks
            for (int k = 0; k + 1 < s.blocks(); k++) {
                for (int corner = 0; corner < 2; corner++) {
                    assertEquals(vx(s.mesh(), k * 4 + 2 + corner), vx(s.mesh(), (k + 1) * 4 + corner), EPS);
                    assertEquals(vy(s.mesh(), k * 4 + 2 + corner), vy(s.mesh(), (k + 1) * 4 + corner), EPS);
                }
            }
        }
    }

    @Test
    void kerbBlockPitchFollowsTheEdgeDistance() {
        // block boundaries are radial and spaced so the mid-band chord is ~KERB_BLOCK_SIZE
        for (KerbStrip strip : kerbs()) {
            TrackMesh m = strip.mesh();
            float total = 0f;
            float min = Float.MAX_VALUE;
            float max = 0f;
            for (int k = 0; k < strip.blocks(); k++) {
                float mid0x = (vx(m, k * 4) + vx(m, k * 4 + 1)) / 2f;
                float mid0y = (vy(m, k * 4) + vy(m, k * 4 + 1)) / 2f;
                float mid1x = (vx(m, k * 4 + 2) + vx(m, k * 4 + 3)) / 2f;
                float mid1y = (vy(m, k * 4 + 2) + vy(m, k * 4 + 3)) / 2f;
                float chord = (float) Math.hypot(mid1x - mid0x, mid1y - mid0y);
                min = Math.min(min, chord);
                max = Math.max(max, chord);
                total += chord;
            }
            // radial boundaries make the pitch vary with curvature (tighter on the inside of the
            // tightest turn, ~169 world radius, longer outside), but it stays in a sane band
            assertTrue(min > 12f, "minimum pitch " + min);
            // Radial boundaries: on a turn of radius R the mid-band pitch is blockLength * (1 +- 86/R).
            // With the tightest approved radius (~169.5) the outer edge reaches ~1.51x the block
            // length, so 1.6x is the derived ceiling (the old flat 45 was below the geometric max).
            float blockLength = TRACK.centerlineLength() / strip.blocks();
            assertTrue(max < 1.6f * blockLength, "maximum pitch " + max + " vs block " + blockLength);
            // Independent integration of the mid-band edge length from the public query API:
            // the strip count must equal round(measured edge length / block size).
            float target = PracticeTrackTerrainRenderer.KERB_BLOCK_SIZE;
            float measured = measuredMidBandLength();
            // Both values are chord sums of the same edge length with different step counts
            // (2048 in production, 5000 here); their corner-cutting error differs by < 1%.
            assertEquals(measured / target, strip.blocks(), strip.blocks() * 0.01f,
                    "block count derived from the measured edge distance");
            // Chords cut the corners of the curved band, so their average sits a few percent
            // below the arc pitch; 3 units (under 10%) covers that with margin.
            assertEquals(target, total / strip.blocks(), 3f, "average mid-band chord");
        }
    }

    /**
     * Mid-band edge length integrated over the closed loop with a step count of its own (5000,
     * distinct from the production 2048). The integral is a chord sum over the sampled centerline:
     * sampling much finer than the polyline vertices would resolve the radial corner jumps and
     * inflate the value, so the reference stays at the same order of resolution as the production
     * integration and the derived count is compared like for like.
     */
    private static float measuredMidBandLength() {
        float length = TRACK.centerlineLength();
        float offset = TRACK.halfWidth() + TrackSurface.KERB_WIDTH / 2f;
        int steps = 5000;
        float total = 0f;
        float previousX = 0f;
        float previousY = 0f;
        for (int i = 0; i <= steps; i++) {
            float s = length * i / steps;
            TrackPoint point = TRACK.pointAt(s);
            TrackPoint tangent = TRACK.tangentAt(s);
            float x = point.x() - tangent.y() * offset;
            float y = point.y() + tangent.x() * offset;
            if (i > 0) {
                total += (float) Math.hypot(x - previousX, y - previousY);
            }
            previousX = x;
            previousY = y;
        }
        return total;
    }

    @Test
    void kerbBlocksAlternateRedWhite() {
        for (KerbStrip s : kerbs()) {
            float previous = Float.NaN;
            for (int k = 0; k < s.blocks(); k++) {
                float color = s.mesh().packedColor(k * 4);
                for (int j = 0; j < 4; j++) {
                    assertEquals(color, s.mesh().packedColor(k * 4 + j), 0f, "block uniform color");
                }
                if (k > 0) {
                    assertNotEquals(previous, color, "adjacent blocks alternate");
                }
                previous = color;
            }
            assertEquals(PracticeTrackGeometry.KERB_RED_PACKED, s.mesh().packedColor(0), 0f);
        }
    }

    @Test
    void kerbMeshMatchesThePhysicalSurfaceLimits() {
        TrackSurface surface = new TrackSurface(TRACK);
        assertEquals(TrackSurface.KERB_WIDTH, PracticeTrackTerrainRenderer.KERB_WIDTH, 0f,
                "renderer and surface share the kerb width");
        float minLateral = Float.MAX_VALUE;
        float maxLateral = 0f;
        for (KerbStrip strip : kerbs()) {
            for (int v = 0; v < strip.mesh().vertexCount(); v++) {
                float x = vx(strip.mesh(), v);
                float y = vy(strip.mesh(), v);
                float lateral = Math.abs(TRACK.lateralDistanceAt(x, y));
                minLateral = Math.min(minLateral, lateral);
                maxLateral = Math.max(maxLateral, lateral);
            }
            // a mid-band point of the first block is physically a kerb
            TrackMesh m = strip.mesh();
            assertEquals(true, surface.isKerb((vx(m, 0) + vx(m, 1)) / 2f, (vy(m, 0) + vy(m, 1)) / 2f));
        }
        assertEquals(80f, minLateral, 1f, "kerb starts at the asphalt edge");
        assertEquals(92f, maxLateral, 1f, "kerb ends one kerb width outside");
    }

    // ------------------------------------------------------------------ finish

    @Test
    void finishRectangleCenteredOnDomainLineCheckeredNoHoles() {
        FinishLine line = TrackDefinition.FIRST_CIRCUIT.finishLine();
        TrackMesh m = PracticeTrackGeometry.finishMesh(line, 16f, 10, 2);
        assertEquals(20 * 4, m.vertexCount());
        assertEquals(20 * 2, m.triangleCount());

        float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE;
        float minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (int v = 0; v < m.vertexCount(); v++) {
            minX = Math.min(minX, vx(m, v)); maxX = Math.max(maxX, vx(m, v));
            minY = Math.min(minY, vy(m, v)); maxY = Math.max(maxY, vy(m, v));
        }
        // meta at the finish center, depth 16 along the crossing (-1,0); 160 across in y
        float metaX = line.center().x();
        float metaY = line.center().y();
        assertEquals(metaX - 8f, minX, EPS);
        assertEquals(metaX + 8f, maxX, EPS);
        assertEquals(metaY - 80f, minY, EPS);
        assertEquals(metaY + 80f, maxY, EPS);
        assertEquals(160f, maxY - minY, EPS, "width from FinishLine.length");
        assertEquals(16f, maxX - minX, EPS, "renderer depth");

        double area = 0;
        for (int cell = 0; cell < 20; cell++) {
            int base = cell * 4;
            float cx = (vx(m, base) + vx(m, base + 2)) / 2f;
            float cy = (vy(m, base) + vy(m, base + 2)) / 2f;
            // across runs from minY with cells of 16; depth runs westward from maxX
            int col = Math.round((cy - (minY + 8f)) / 16f);
            int row = Math.round(((maxX - 4f) - cx) / 8f);
            float expected = ((col + row) % 2 == 0)
                    ? PracticeTrackGeometry.FINISH_DARK_PACKED : PracticeTrackGeometry.FINISH_LIGHT_PACKED;
            assertEquals(expected, m.packedColor(base), 0f, "checkered parity col=" + col + " row=" + row);
            area += 16.0 * 8.0;
        }
        assertEquals(160.0 * 16.0, area, 1e-3, "cells cover the rectangle");
    }

    @Test
    void finishDerivedFromDomainNoIndependentCoordinates() {
        // arbitrary finish line: across the top straight, crossing east
        FinishLine custom = new FinishLine(new TrackPoint(1000f, 800f), new TrackPoint(1000f, 960f),
                new TrackPoint(1f, 0f));
        TrackMesh m = PracticeTrackGeometry.finishMesh(custom, 16f, 10, 2);
        float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE;
        float minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (int v = 0; v < m.vertexCount(); v++) {
            minX = Math.min(minX, vx(m, v)); maxX = Math.max(maxX, vx(m, v));
            minY = Math.min(minY, vy(m, v)); maxY = Math.max(maxY, vy(m, v));
        }
        assertEquals(992f, minX, EPS);
        assertEquals(1008f, maxX, EPS);
        assertEquals(800f, minY, EPS);
        assertEquals(960f, maxY, EPS);
        assertEquals(160f, maxY - minY, EPS, "width from FinishLine.length");
    }

    @Test
    void finishIsPerpendicularToTravelExactlyAtTheDomainFinishLine() {
        FinishLine line = TrackDefinition.FIRST_CIRCUIT.finishLine();
        assertEquals(FinishLine.acrossTrack(TRACK, 0f), line, "exactly the domain finish line");
        float acrossX = line.end().x() - line.start().x();
        float acrossY = line.end().y() - line.start().y();
        float dot = acrossX * line.crossingDirection().x() + acrossY * line.crossingDirection().y();
        assertEquals(0f, dot, 0.5f, "checker across is perpendicular to the driving direction");
        // the checkered rectangle is centered on the line and spans its full length
        TrackMesh m = PracticeTrackGeometry.finishMesh(line, 16f, 10, 2);
        float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (int v = 0; v < m.vertexCount(); v++) {
            minX = Math.min(minX, vx(m, v)); maxX = Math.max(maxX, vx(m, v));
            minY = Math.min(minY, vy(m, v)); maxY = Math.max(maxY, vy(m, v));
        }
        assertEquals(line.center().x(), (minX + maxX) / 2f, EPS);
        assertEquals(line.center().y(), (minY + maxY) / 2f, EPS);
        assertEquals(line.length(), maxY - minY, EPS);
    }

    // ------------------------------------------------------------------ winding

    @Test
    void consistentWindingAllMeshes() {
        List<TrackMesh> meshes = new ArrayList<>();
        meshes.add(asphalt());
        for (KerbStrip s : kerbs()) meshes.add(s.mesh());
        meshes.add(PracticeTrackGeometry.finishMesh(TrackDefinition.FIRST_CIRCUIT.finishLine(), 16f, 10, 2));
        for (TrackMesh m : meshes) assertConsistentWinding(m);
    }

    private void assertConsistentWinding(TrackMesh m) {
        short[] tri = m.triangles();
        int sign = 0;
        for (int k = 0; k + 2 < tri.length; k += 3) {
            int a = tri[k] & 0xFFFF, b = tri[k + 1] & 0xFFFF, c = tri[k + 2] & 0xFFFF;
            float ax = vx(m, a), ay = vy(m, a);
            float bx = vx(m, b), by = vy(m, b);
            float cx = vx(m, c), cy = vy(m, c);
            double area = (bx - ax) * (cy - ay) - (by - ay) * (cx - ax);
            assertNotEquals(0.0, Math.abs(area), "non-degenerate triangle");
            int s = area > 0 ? 1 : -1;
            if (sign == 0) sign = s;
            else assertEquals(sign, s, "consistent winding");
        }
    }
}
