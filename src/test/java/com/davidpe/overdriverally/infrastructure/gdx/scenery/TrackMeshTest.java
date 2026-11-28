package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Focused tests for {@link TrackMesh} immutability / defensive-copy behavior; no GL context.
 */
class TrackMeshTest {

    private static final float EPS = 1e-6f;

    private static TrackMesh sample() {
        // one triangle: 3 vertices, x/y/packedColor/u/v
        float[] v = new float[]{
                0f, 0f, 1f, 0f, 0f,
                1f, 0f, 1f, 1f, 0f,
                0f, 1f, 1f, 0f, 1f};
        short[] t = new short[]{0, 1, 2};
        return new TrackMesh(v, t);
    }

    @Test
    void constructorDefensivelyCopiesInputArrays() {
        float[] v = new float[]{0, 0, 1, 0, 0, 1, 0, 1, 0, 0, 0, 1, 1, 0, 0};
        short[] t = new short[]{0, 1, 2};
        TrackMesh m = new TrackMesh(v, t);
        float origV0 = m.vertexX(0);
        short origT0 = m.triangleIndex(0);
        // mutate source arrays after construction
        v[0] = 999f;
        t[0] = 99;
        assertEquals(origV0, m.vertexX(0), EPS, "constructor copied vertices");
        assertEquals(origT0, m.triangleIndex(0), "constructor copied triangles");
    }

    @Test
    void publicAccessorsReturnDefensiveCopies() {
        TrackMesh m = sample();
        float[] v1 = m.vertices();
        short[] t1 = m.triangles();
        // mutate returned copies
        v1[0] = 999f;
        v1[1] = 999f;
        t1[0] = 99;
        // mesh unaffected
        assertEquals(0f, m.vertexX(0), EPS);
        assertEquals(0f, m.vertexY(0), EPS);
        assertEquals(0, m.triangleIndex(0));
        // fresh copy each call, not same backing
        assertNotSame(v1, m.vertices());
        assertNotSame(t1, m.triangles());
        assertArrayEquals(m.vertices(), m.vertices());
    }

    @Test
    void internalBackingNotSharedBetweenInstances() {
        float[] v = new float[]{0, 0, 1, 0, 0, 1, 0, 1, 0, 0, 0, 1, 1, 0, 0};
        short[] t = new short[]{0, 1, 2};
        TrackMesh a = new TrackMesh(v, t);
        TrackMesh b = new TrackMesh(v, t);
        assertNotSame(a.rawVertices(), b.rawVertices(), "separate backing arrays");
        assertNotSame(a.rawTriangles(), b.rawTriangles());
        // raw accessor returns same internal array on repeated calls but mesh API is otherwise immutable
        assertEquals(a.rawVertices(), a.rawVertices());
    }

    @Test
    void rawAccessorsPackagePrivateUsedByRendererDoNotAllocate() {
        TrackMesh m = sample();
        // renderer hot path reads raw arrays without allocation; identity stable
        assertTrue(m.rawVertices() == m.rawVertices());
        assertTrue(m.rawTriangles() == m.rawTriangles());
        assertEquals(m.vertices().length, m.rawVertices().length);
    }

    @Test
    void pureReadAccessors() {
        TrackMesh m = sample();
        assertEquals(3, m.vertexCount());
        assertEquals(1, m.triangleCount());
        assertEquals(TrackMesh.FLOATS_PER_VERTEX, 5);
        // vertex 1 = (1,0,packed1,u1,v0)
        assertEquals(1f, m.vertexX(1), EPS);
        assertEquals(0f, m.vertexY(1), EPS);
        assertEquals(1f, m.packedColor(1), EPS);
        assertEquals(1f, m.u(1), EPS);
        assertEquals(0f, m.v(1), EPS);
        assertEquals(0, m.triangleIndex(0));
        assertEquals(1, m.triangleIndex(1));
        assertEquals(2, m.triangleIndex(2));
    }

    @Test
    void rejectsNullAndMalformed() {
        assertThrows(IllegalArgumentException.class, () -> new TrackMesh(null, new short[0]));
        assertThrows(IllegalArgumentException.class, () -> new TrackMesh(new float[0], null));
        // vertices length must be multiple of 5
        assertThrows(IllegalArgumentException.class, () -> new TrackMesh(new float[4], new short[0]));
        // triangles length must be multiple of 3
        assertThrows(IllegalArgumentException.class, () -> new TrackMesh(new float[5], new short[1]));
    }

    @Test
    void emptyMeshValid() {
        TrackMesh m = new TrackMesh(new float[0], new short[0]);
        assertEquals(0, m.vertexCount());
        assertEquals(0, m.triangleCount());
        assertEquals(0, m.vertices().length);
        assertEquals(0, m.triangles().length);
    }
}
