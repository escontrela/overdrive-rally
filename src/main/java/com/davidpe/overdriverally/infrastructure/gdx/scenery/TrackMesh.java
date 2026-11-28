package com.davidpe.overdriverally.infrastructure.gdx.scenery;

/**
 * Immutable cached triangle mesh in LibGDX {@code PolygonSpriteBatch} vertex layout.
 *
 * <p>Vertices are packed as {@value #FLOATS_PER_VERTEX} floats per vertex: {@code x, y,
 * packedColor, u, v} where {@code packedColor} is a {@link com.badlogic.gdx.graphics.Color}
 * packed float ({@code Color.toFloatBits()}) and {@code u/v} are texture coordinates. Triangles
 * are vertex indices (three per triangle). Pure data: no LibGDX GL types, safe to build and test
 * without a GL context.
 *
 * <p><b>Immutability.</b> This is a {@code final} class (not a record with array components). The
 * constructor defensively copies the input arrays; the public {@link #vertices()} /
 * {@link #triangles()} accessors return defensive copies; the backing arrays are never exposed
 * except through package-private raw accessors {@link #rawVertices()} / {@link #rawTriangles()}
 * for the renderer and tests only, which must not mutate them. Pure read accessors
 * ({@link #vertexX(int)} etc.) allocate nothing.
 */
public final class TrackMesh {

    /** Floats per vertex: x, y, packedColor, u, v. */
    public static final int FLOATS_PER_VERTEX = 5;

    private final float[] vertices;
    private final short[] triangles;

    public TrackMesh(float[] vertices, short[] triangles) {
        if (vertices == null || triangles == null) {
            throw new IllegalArgumentException("TrackMesh requires non-null vertices and triangles");
        }
        if (vertices.length % FLOATS_PER_VERTEX != 0) {
            throw new IllegalArgumentException("vertices length must be a multiple of " + FLOATS_PER_VERTEX);
        }
        if (triangles.length % 3 != 0) {
            throw new IllegalArgumentException("triangles length must be a multiple of 3");
        }
        // defensive copy: cached mesh is immutable once built
        this.vertices = vertices.clone();
        this.triangles = triangles.clone();
    }

    /** Number of vertices. */
    public int vertexCount() {
        return vertices.length / FLOATS_PER_VERTEX;
    }

    /** Number of triangles. */
    public int triangleCount() {
        return triangles.length / 3;
    }

    /** Defensive copy of packed vertices; mutating it never affects this mesh. */
    public float[] vertices() {
        return vertices.clone();
    }

    /** Defensive copy of triangle indices; mutating it never affects this mesh. */
    public short[] triangles() {
        return triangles.clone();
    }

    // ------------------------------------------------------- pure, allocation-free reads

    /** Vertex x. */
    public float vertexX(int vertex) { return vertices[vertex * FLOATS_PER_VERTEX]; }
    /** Vertex y. */
    public float vertexY(int vertex) { return vertices[vertex * FLOATS_PER_VERTEX + 1]; }
    /** Vertex packed color float. */
    public float packedColor(int vertex) { return vertices[vertex * FLOATS_PER_VERTEX + 2]; }
    /** Vertex u. */
    public float u(int vertex) { return vertices[vertex * FLOATS_PER_VERTEX + 3]; }
    /** Vertex v. */
    public float v(int vertex) { return vertices[vertex * FLOATS_PER_VERTEX + 4]; }
    /** Triangle vertex index at {@code slot} (0..triangles.length-1). */
    public short triangleIndex(int slot) { return triangles[slot]; }

    // ------------------------------------------------------- package-private raw (renderer/tests only; do not mutate)

    /** Raw backing vertex array; package-private, used by renderer hot path; MUST NOT be mutated. */
    float[] rawVertices() { return vertices; }

    /** Raw backing triangle array; package-private, used by renderer hot path; MUST NOT be mutated. */
    short[] rawTriangles() { return triangles; }
}
