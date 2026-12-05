package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.track.FinishLine;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.TrackSurface;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackSurface;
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
        int expectedBlocks = Math.max(1, Math.round(TRACK.centerlineLength() / PracticeTrackTerrainRenderer.KERB_BLOCK_SIZE));
        for (KerbStrip s : strips) {
            assertEquals(12f, s.width(), EPS);
            assertEquals(expectedBlocks, s.blocks());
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
        // meta at x=1080, depth 16 along the crossing (-1,0); 160 across in y
        assertEquals(1072f, minX, EPS);
        assertEquals(1088f, maxX, EPS);
        assertEquals(-1640f, minY, EPS);
        assertEquals(-1480f, maxY, EPS);
        assertEquals(160f, maxY - minY, EPS, "width from FinishLine.length");
        assertEquals(16f, maxX - minX, EPS, "renderer depth");

        double area = 0;
        for (int cell = 0; cell < 20; cell++) {
            int base = cell * 4;
            float cx = (vx(m, base) + vx(m, base + 2)) / 2f;
            float cy = (vy(m, base) + vy(m, base + 2)) / 2f;
            // across runs from y=-1640 with cells of 16; depth runs westward from x=1072
            int col = Math.round((cy + 1632f) / 16f);
            int row = Math.round((1084f - cx) / 8f);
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
