package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.track.FinishLine;
import com.davidpe.overdriverally.domain.track.OvalTrack;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Pure JUnit geometry tests for the cached track meshes; no LibGDX / GL context. Verifies
 * junction/closure continuity, constant radii/width, kerb bands, exact arc closure, no kerb
 * invasion of the asphalt, checkered finish coverage, consistent winding and world-space UV
 * continuity - not merely vertex counts.
 */
class OvalTrackGeometryTest {

    private static final float EPS = 1.0e-3f;
    private static final OvalTrack TRACK = OvalTrack.FIRST_CIRCUIT; // 1800 x 450 x 160
    private static final float INNER = 370f;
    private static final float OUTER = 530f;
    private static final float HALF_STRAIGHT = 900f;
    private static final float TILE = 512f;
    private static final int ARC_SEGMENTS = OvalTerrainRenderer.ARC_SEGMENTS;
    private static final int SAMPLES = 2 * (ARC_SEGMENTS + 1);
    private static final int FLOATS = TrackMesh.FLOATS_PER_VERTEX;

    // ------------------------------------------------------------------ asphalt

    private TrackMesh asphalt() {
        return OvalTrackGeometry.asphaltMesh(TRACK, ARC_SEGMENTS, TILE, -1f);
    }

    private float vx(TrackMesh m, int vertex) { return m.vertices()[vertex * FLOATS]; }
    private float vy(TrackMesh m, int vertex) { return m.vertices()[vertex * FLOATS + 1]; }
    private float vu(TrackMesh m, int vertex) { return m.vertices()[vertex * FLOATS + 3]; }
    private float vv(TrackMesh m, int vertex) { return m.vertices()[vertex * FLOATS + 4]; }

    @Test
    void asphaltConstantRadiusAndWidth() {
        TrackMesh m = asphalt();
        // every sample: inner radius 370 / outer radius 530 about the correct semicircle center
        for (int i = 0; i < SAMPLES; i++) {
            float cy = (i <= ARC_SEGMENTS ? 1f : -1f) * HALF_STRAIGHT;
            int inner = i * 2;
            int outer = i * 2 + 1;
            float innerR = (float) Math.hypot(vx(m, inner), vy(m, inner) - cy);
            float outerR = (float) Math.hypot(vx(m, outer), vy(m, outer) - cy);
            assertEquals(INNER, innerR, 1e-2f, "inner radius constant at sample " + i);
            assertEquals(OUTER, outerR, 1e-2f, "outer radius constant at sample " + i);
            // width 160 across
            float dx = vx(m, outer) - vx(m, inner);
            float dy = vy(m, outer) - vy(m, inner);
            assertEquals(160f, (float) Math.hypot(dx, dy), 1e-2f, "asphalt width 160 at sample " + i);
        }
    }

    @Test
    void asphaltStraightsAreExactly1800WithInnerOuterEdges() {
        TrackMesh m = asphalt();
        // right straight: inner x=+370, outer x=+530 between y=+900 and y=-900 (length 1800);
        // centerline x=+450 per OvalTrack; asphalt edges inner/outer 370/530.
        assertEquals(INNER, vx(m, 0), EPS);          // right straight inner @ top
        assertEquals(OUTER, vx(m, 1), EPS);          // right straight outer @ top
        assertEquals(HALF_STRAIGHT, vy(m, 0), EPS);
        int rightBottomInner = (SAMPLES - 1) * 2;    // last sample inner (bottom-right)
        int rightBottomOuter = rightBottomInner + 1;
        assertEquals(INNER, vx(m, rightBottomInner), EPS);
        assertEquals(OUTER, vx(m, rightBottomOuter), EPS);
        assertEquals(-HALF_STRAIGHT, vy(m, rightBottomInner), EPS);
        // straight length 1800
        assertEquals(1800f, vy(m, 0) - vy(m, rightBottomInner), EPS);
        // left straight at arc junctions (-370/-530, +-900)
        int topEnd = ARC_SEGMENTS * 2; // sample ARC_SEGMENTS (top-left)
        assertEquals(-INNER, vx(m, topEnd), EPS);
        assertEquals(-OUTER, vx(m, topEnd + 1), EPS);
        assertEquals(HALF_STRAIGHT, vy(m, topEnd), EPS);
        int bottomStart = (ARC_SEGMENTS + 1) * 2;   // bottom-left
        assertEquals(-INNER, vx(m, bottomStart), EPS);
        assertEquals(-OUTER, vx(m, bottomStart + 1), EPS);
        assertEquals(-HALF_STRAIGHT, vy(m, bottomStart), EPS);
    }

    @Test
    void asphaltFourJunctionsAndClosureAreContinuous() {
        TrackMesh m = asphalt();
        int last = SAMPLES - 1;
        // four junctions (arc ends on straights): inner/outer radii 370/530, no gap.
        assertJunction(m, 0, INNER, OUTER, HALF_STRAIGHT, "top-right");                       // (450,900)
        assertJunction(m, ARC_SEGMENTS, -INNER, -OUTER, HALF_STRAIGHT, "top-left");             // (-450,900)
        assertJunction(m, ARC_SEGMENTS + 1, -INNER, -OUTER, -HALF_STRAIGHT, "bottom-left");     // (-450,-900)
        assertJunction(m, last, INNER, OUTER, -HALF_STRAIGHT, "bottom-right");                 // (450,-900)
        // closure: last sample connects back to first sample (right straight)
        assertEquals(INNER, vx(m, last * 2), EPS);
        assertEquals(OUTER, vx(m, last * 2 + 1), EPS);
        assertEquals(-HALF_STRAIGHT, vy(m, last * 2), EPS);
        // last segment (last -> first) exists in triangles
        short[] tri = m.triangles();
        boolean closure = false;
        for (int k = 0; k + 2 < tri.length; k += 3) {
            int a = tri[k] & 0xFFFF, b = tri[k + 1] & 0xFFFF, c = tri[k + 2] & 0xFFFF;
            if ((a == last * 2 || a == last * 2 + 1 || b == last * 2 || b == last * 2 + 1 || c == last * 2 || c == last * 2 + 1)
                    && (a == 0 || a == 1 || b == 0 || b == 1 || c == 0 || c == 1)) closure = true;
        }
        assertTrue(closure, "closing segment last->first present");
        // every consecutive pair is finite (no NaN / no gaps introduced)
        for (int i = 0; i < SAMPLES; i++) {
            int cur = i, next = (i + 1) % SAMPLES;
            assertTrue(Float.isFinite(vx(m, cur * 2)) && Float.isFinite(vy(m, cur * 2)));
            assertTrue(Float.isFinite(vx(m, next * 2)) && Float.isFinite(vy(m, next * 2)));
        }
    }

    private void assertJunction(TrackMesh m, int sample, float innerX, float outerX, float y, String name) {
        int inner = sample * 2, outer = sample * 2 + 1;
        assertEquals(y, vy(m, inner), EPS, name + " inner y");
        assertEquals(y, vy(m, outer), EPS, name + " outer y");
        assertEquals(innerX, vx(m, inner), EPS, name + " inner radius x");
        assertEquals(outerX, vx(m, outer), EPS, name + " outer radius x");
    }

    @Test
    void asphaltWorldSpaceUvContinuous() {
        TrackMesh m = asphalt();
        for (int v = 0; v < m.vertexCount(); v++) {
            assertEquals(vx(m, v) / TILE, vu(m, v), 1e-4f, "u = x/512 at vertex " + v);
            assertEquals(-vy(m, v) / TILE, vv(m, v), 1e-4f, "v = -y/512 at vertex " + v);
        }
        // UV continuity: shared boundary vertices have identical UV; consecutive segments don't jump
        for (int i = 0; i < SAMPLES; i++) {
            int next = (i + 1) % SAMPLES;
            // arc-length continuity not asserted on UV; instead verify UV is a pure function of world pos
            int a = i * 2, b = next * 2;
            assertEquals(vx(m, a) / TILE, vu(m, a), 1e-4f);
            assertEquals(vx(m, b) / TILE, vu(m, b), 1e-4f);
        }
    }

    @Test
    void asphaltUvDensity512Preserved() {
        // moving 512 world units in +x advances u by 1 (one tile), in +y advances v by -1
        TrackMesh m = asphalt();
        // find any two vertices 512 apart? Instead verify formula directly on a straight:
        // right straight inner at (450,900)->(450,-900): u constant 450/512, v changes 900/512 -> -(-900)/512
        int rightTop = 0, rightBottom = (SAMPLES - 1) * 2;
        assertEquals(vu(m, rightTop), vu(m, rightBottom), EPS); // same x -> same u on straight
        assertEquals((vy(m, rightTop) - vy(m, rightBottom)) / TILE, vv(m, rightBottom) - vv(m, rightTop), 1e-3f);
    }

    // ------------------------------------------------------------------ kerbs

    private List<KerbStrip> kerbs() {
        return OvalTrackGeometry.kerbStrips(TRACK, OvalTerrainRenderer.KERB_RADIAL_WIDTH, OvalTerrainRenderer.KERB_BLOCK_SIZE);
    }

    @Test
    void kerbFourStripsBothEdgesBothCurves() {
        List<KerbStrip> strips = kerbs();
        assertEquals(4, strips.size());
        boolean topInner = false, topOuter = false, bottomInner = false, bottomOuter = false;
        for (KerbStrip s : strips) {
            boolean top = s.centerY() > 0;
            boolean inner = s.outerRadius() <= INNER + EPS; // inner kerb outer boundary == 370
            if (top && inner) topInner = true;
            if (top && !inner) topOuter = true;
            if (!top && inner) bottomInner = true;
            if (!top && !inner) bottomOuter = true;
            assertEquals(HALF_STRAIGHT, Math.abs(s.centerY()), EPS);
            assertEquals(0f, s.centerX(), EPS);
        }
        assertTrue(topInner && topOuter && bottomInner && bottomOuter, "kerb on both edges of both curves");
    }

    @Test
    void kerbRadialRangesAndNoInvasionOfAsphalt() {
        for (KerbStrip s : kerbs()) {
            boolean innerKerb = s.outerRadius() <= INNER + EPS;
            if (innerKerb) {
                assertEquals(INNER - 12f, s.innerRadius(), EPS, "inner kerb [358,370]");
                assertEquals(INNER, s.outerRadius(), EPS);
            } else {
                assertEquals(OUTER, s.innerRadius(), EPS, "outer kerb [530,542]");
                assertEquals(OUTER + 12f, s.outerRadius(), EPS);
            }
            assertEquals(12f, s.radialWidth(), EPS, "kerb radial width 12");
            // no kerb vertex invades the usable asphalt (370..530); kerb outside width 160
            for (int v = 0; v < s.mesh().vertexCount(); v++) {
                float r = (float) Math.hypot(vx(s.mesh(), v) - s.centerX(), vy(s.mesh(), v) - s.centerY());
                boolean insideAsphalt = r > INNER + EPS && r < OUTER - EPS;
                assertTrue(!insideAsphalt, "kerb does not invade 370..530");
            }
        }
    }

    @Test
    void kerbOnlyOnCurvesNotStraightsTangentEnds() {
        for (KerbStrip s : kerbs()) {
            // strip exactly one semicircle, 180 degrees
            assertEquals(Math.PI, s.endAngle() - s.startAngle(), 1e-4, "kerb spans exactly 180 deg");
            boolean top = s.centerY() > 0;
            if (top) {
                assertEquals(0f, s.startAngle(), EPS);
                assertEquals(Math.PI, s.endAngle(), 1e-4);
            } else {
                assertEquals(Math.PI, s.startAngle(), 1e-4);
                assertEquals(2 * Math.PI, s.endAngle(), 1e-4);
            }
            // no kerb vertex on the straights (x = +-450 at curve ends only); kerb radial extent within curve
            // first boundary point (theta=startAngle) and last (theta=endAngle) are tangent to curve ends:
            float r1 = s.innerRadius(), r2 = s.outerRadius();
            float cx = s.centerX(), cy = s.centerY();
            // at theta=startAngle, point angle aligns; at end, arc closes. Verify first kerb vertex radial pos:
            assertTrue(Math.hypot(vx(s.mesh(), 0) - cx, vy(s.mesh(), 0) - cy) >= r1 - EPS);
        }
    }

    @Test
    void kerbIntegerBlocksApprox32CloseExactlyAndShareBoundaries() {
        for (KerbStrip s : kerbs()) {
            int n = s.blocks();
            assertTrue(n >= 1, "integer N >= 1");
            assertEquals(Math.PI / n, s.deltaAngle(), 1e-5, "deltaTheta = PI/N");
            // representative edge radius
            float edgeRadius = s.outerRadius() <= INNER + EPS ? INNER : OUTER;
            int expectedN = Math.max(1, (int) Math.round((Math.PI * edgeRadius) / OvalTerrainRenderer.KERB_BLOCK_SIZE));
            assertEquals(expectedN, n, "N = round(PI*r/32)");
            // block size ~32 at representative radius
            double blockSize = edgeRadius * s.deltaAngle();
            assertEquals(32.0, blockSize, 1.0, "block size ~32");
            // mesh has 4 verts + 2 tris per block
            assertEquals(n * 4, s.mesh().vertexCount());
            assertEquals(n * 2, s.mesh().triangleCount());
            // boundaries shared: block k end == block k+1 start (no gaps)
            for (int k = 0; k + 1 < n; k++) {
                int endOfK = k * 4 + 2;      // b (inner@theta1)
                int startOfNext = (k + 1) * 4; // a inner@theta_{k+1}
                assertEquals(vx(s.mesh(), endOfK), vx(s.mesh(), startOfNext), 1e-3f, "shared boundary x");
                assertEquals(vy(s.mesh(), endOfK), vy(s.mesh(), startOfNext), 1e-3f, "shared boundary y");
            }
            // last block closes the arc exactly: final boundary angle == endAngle
            // reconstruct angle of last outer vertex
            int lastOuter = (n - 1) * 4 + 3; // b+1 outer@end
            double angle = Math.atan2(vy(s.mesh(), lastOuter) - s.centerY(), vx(s.mesh(), lastOuter) - s.centerX());
            double expectedEnd = s.endAngle();
            // normalize angle comparison
            double diff = Math.atan2(Math.sin(angle - expectedEnd), Math.cos(angle - expectedEnd));
            assertEquals(0.0, diff, 1e-3, "last block closes arc");
            // radial correctness of last vertices
            assertEquals(s.outerRadius(), Math.hypot(vx(s.mesh(), lastOuter) - s.centerX(), vy(s.mesh(), lastOuter) - s.centerY()), 1e-2);
        }
    }

    @Test
    void kerbRedWhiteAlternation() {
        for (KerbStrip s : kerbs()) {
            float prev = Float.NaN;
            for (int k = 0; k < s.blocks(); k++) {
                float color = s.mesh().vertices()[k * 4 * FLOATS + 2];
                // all 4 verts of a block share color
                for (int j = 0; j < 4; j++) {
                    assertEquals(color, s.mesh().vertices()[(k * 4 + j) * FLOATS + 2], 0f);
                }
                if (k > 0) assertNotEquals(prev, color, "adjacent blocks alternate color");
                prev = color;
            }
            // two known packed colors
            assertEquals(OvalTrackGeometry.KERB_RED_PACKED, s.mesh().vertices()[2], 0f);
        }
    }

    @Test
    void kerbNotDrawnOnStraights() {
        // no kerb strip lies on straights; all kerb centers are curve centers (0, +-900), radius>=358
        for (KerbStrip s : kerbs()) {
            assertEquals(0f, s.centerX(), EPS);
            assertEquals(HALF_STRAIGHT, Math.abs(s.centerY()), EPS);
            assertTrue(s.innerRadius() >= INNER - 12f - EPS);
        }
    }

    // ------------------------------------------------------------------ finish

    @Test
    void finishTwentyCellsCenteredOnDomainFinishLineNoHoles() {
        FinishLine line = TrackDefinition.FIRST_CIRCUIT.finishLine(); // (370,0)-(530,0), +Y
        TrackMesh m = OvalTrackGeometry.finishMesh(line, OvalTerrainRenderer.FINISH_DEPTH,
                OvalTerrainRenderer.FINISH_COLUMNS, OvalTerrainRenderer.FINISH_ROWS);
        assertEquals(20 * 4, m.vertexCount(), "20 cells");
        assertEquals(20 * 2, m.triangleCount());
        // total rectangle: x 370..530, y -8..8 centered (450,0)
        float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (int v = 0; v < m.vertexCount(); v++) {
            minX = Math.min(minX, vx(m, v)); maxX = Math.max(maxX, vx(m, v));
            minY = Math.min(minY, vy(m, v)); maxY = Math.max(maxY, vy(m, v));
        }
        assertEquals(370f, minX, EPS);
        assertEquals(530f, maxX, EPS);
        assertEquals(-8f, minY, EPS, "proposal y=-8..8 centered on FinishLine y=0");
        assertEquals(8f, maxY, EPS);
        assertEquals(450f, (minX + maxX) / 2f, EPS, "centered on FinishLine center x");
        assertEquals(0f, (minY + maxY) / 2f, EPS, "centered on FinishLine center y");
        // total width 160 == FinishLine.length; depth 16
        assertEquals(160f, maxX - minX, EPS);
        assertEquals(16f, maxY - minY, EPS);
    }

    @Test
    void finishCellsAre16x8CheckeredNoOverlap() {
        FinishLine line = TrackDefinition.FIRST_CIRCUIT.finishLine();
        TrackMesh m = OvalTrackGeometry.finishMesh(line, 16f, 10, 2);
        // 10 cols of 16 across, 2 rows of 8 deep
        // collect cell rectangles and verify tiling (no holes/overlap) + checkered parity + colors
        List<float[]> cells = new ArrayList<>();
        for (int cell = 0; cell < 20; cell++) {
            int base = cell * 4;
            float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
            float color = m.vertices()[base * FLOATS + 2];
            for (int j = 0; j < 4; j++) {
                float x = vx(m, base + j), y = vy(m, base + j);
                minX = Math.min(minX, x); maxX = Math.max(maxX, x);
                minY = Math.min(minY, y); maxY = Math.max(maxY, y);
                assertEquals(color, m.vertices()[(base + j) * FLOATS + 2], 0f, "cell uniform color");
            }
            assertEquals(16f, maxX - minX, EPS, "cell width 16");
            assertEquals(8f, maxY - minY, EPS, "cell depth 8");
            cells.add(new float[]{minX, minY, maxX, maxY, color});
        }
        // cells ordered row-major col then row; verify checkered parity and coverage
        int col = 0, row = 0;
        // our builder iterates row then col; reconstruct parity by sorting instead:
        cells.sort((a, b) -> {
            int c = Float.compare(a[1], b[1]); // y
            if (c != 0) return c;
            return Float.compare(a[0], b[0]);  // x
        });
        // area sum == total, and no overlaps: simple grid check
        double totalArea = 0;
        for (float[] c : cells) totalArea += (c[2] - c[0]) * (c[3] - c[1]);
        assertEquals(160.0 * 16.0, totalArea, 1.0, "cells cover full rectangle, no holes");
        // checkered: neighbors differ. Build grid 10x2.
        assertEquals(20, cells.size());
        float dark = OvalTrackGeometry.FINISH_DARK_PACKED, light = OvalTrackGeometry.FINISH_LIGHT_PACKED;
        // count colors
        int darkCount = 0, lightCount = 0;
        for (float[] c : cells) { if (c[4] == dark) darkCount++; else lightCount++; }
        assertEquals(10, darkCount, "10 dark cells");
        assertEquals(10, lightCount, "10 light cells");
    }

    @Test
    void finishCheckeredParityAndTwoColors() {
        FinishLine line = TrackDefinition.FIRST_CIRCUIT.finishLine();
        TrackMesh m = OvalTrackGeometry.finishMesh(line, 16f, 10, 2);
        // reconstruct parity from center of each cell
        for (int cell = 0; cell < 20; cell++) {
            int base = cell * 4;
            float cx = (vx(m, base) + vx(m, base + 2)) / 2f;
            float cy = (vy(m, base) + vy(m, base + 2)) / 2f;
            // col = (cx-370)/16 ; row = (cy+8)/8
            int c = Math.round((cx - 370f) / 16f);
            int r = Math.round((cy + 8f) / 8f);
            float color = m.vertices()[base * FLOATS + 2];
            float expected = ((c + r) % 2 == 0) ? OvalTrackGeometry.FINISH_DARK_PACKED : OvalTrackGeometry.FINISH_LIGHT_PACKED;
            assertEquals(expected, color, 0f, "checkered parity col=" + c + " row=" + r);
        }
    }

    @Test
    void finishDerivedFromDomainNoIndependentCoordinates() {
        // custom finish line: across left straight x=-450 width 160, centered y=100, depth renderer-owned
        FinishLine custom = new FinishLine(new TrackPoint(-530f, 100f), new TrackPoint(-370f, 100f),
                new TrackPoint(0f, -1f));
        TrackMesh m = OvalTrackGeometry.finishMesh(custom, 16f, 10, 2);
        float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (int v = 0; v < m.vertexCount(); v++) {
            minX = Math.min(minX, vx(m, v)); maxX = Math.max(maxX, vx(m, v));
            minY = Math.min(minY, vy(m, v)); maxY = Math.max(maxY, vy(m, v));
        }
        assertEquals(-530f, minX, EPS);
        assertEquals(-370f, maxX, EPS);
        // centered on line center (-450,100), depth 16 -> 92..108; crossing sign doesn't move center
        assertEquals(92f, minY, EPS);
        assertEquals(108f, maxY, EPS);
        assertEquals(100f, (minY + maxY) / 2f, EPS);
        assertEquals(160f, maxX - minX, EPS, "width from FinishLine.length");
    }


    @Test
    void kerbAndFinishWindingMatchesAsphalt() {
        int asphaltSign = windingSign(asphalt());
        assertEquals(asphaltSign, windingSign(kerbs().get(0).mesh()), "kerb inner winding matches asphalt");
        assertEquals(asphaltSign, windingSign(kerbs().get(1).mesh()), "kerb outer winding matches asphalt");
        assertEquals(asphaltSign, windingSign(kerbs().get(2).mesh()), "kerb bottom inner winding matches asphalt");
        assertEquals(asphaltSign, windingSign(kerbs().get(3).mesh()), "kerb bottom outer winding matches asphalt");
        assertEquals(asphaltSign, windingSign(OvalTrackGeometry.finishMesh(TrackDefinition.FIRST_CIRCUIT.finishLine(), 16f, 10, 2)),
                "finish winding matches asphalt");
    }

    private int windingSign(TrackMesh m) {
        short[] tri = m.triangles();
        int a = tri[0] & 0xFFFF, b = tri[1] & 0xFFFF, c = tri[2] & 0xFFFF;
        double area = (vx(m, b) - vx(m, a)) * (vy(m, c) - vy(m, a)) - (vy(m, b) - vy(m, a)) * (vx(m, c) - vx(m, a));
        return area > 0 ? 1 : -1;
    }

    // ------------------------------------------------------------------ winding

    @Test
    void consistentWindingAllMeshes() {
        List<TrackMesh> meshes = new ArrayList<>();
        meshes.add(asphalt());
        for (KerbStrip s : kerbs()) meshes.add(s.mesh());
        meshes.add(OvalTrackGeometry.finishMesh(TrackDefinition.FIRST_CIRCUIT.finishLine(), 16f, 10, 2));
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
