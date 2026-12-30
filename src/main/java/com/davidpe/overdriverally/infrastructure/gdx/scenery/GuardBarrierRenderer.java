package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.PolygonSpriteBatch;
import com.badlogic.gdx.utils.BufferUtils;
import com.badlogic.gdx.utils.Disposable;
import com.davidpe.overdriverally.domain.collision.Aabb;
import com.davidpe.overdriverally.domain.track.GuardBarrier;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Reusable world-space renderer for the OVE-132 guard barrier. It receives only the pure
 * {@link GuardBarrier} runs: rail centreline points with track-side normals. Drawn quads expand
 * exactly the corners the collision pieces use ({@code point ± normal * thickness/2}), adding a
 * discrete ground shadow offset to the south-east (the same light direction as the grandstands)
 * and short posts behind the rail at the configured spacing. The rail is light metal: the
 * track-side edge is a mid steel tone and the outer edge near-white, read as a bright band from
 * the top-down camera without any bitmap.
 *
 * Street circuits may visually replace curved rails with spaced direction panels, preserving
 * the authoritative collision boundary.
 *
 * <p><b>Caching and lifecycle.</b> Meshes are built once into bounded chunks with per-chunk
 * bounds for culling; {@code render} creates nothing and restores the previous GL blending
 * state. The renderer owns its batch and solid pixel texture and disposes them exactly once.
 * Draw after terrain/panels and before the car.
 */
public final class GuardBarrierRenderer implements Disposable {

    static final int BATCH_VERTICES = 8192;
    static final int MAX_CHUNK_VERTICES = 7000;

    private static final float SHADOW_OFFSET_X = 4f;
    private static final float SHADOW_OFFSET_Y = -5f;
    private static final float SHADOW_EXTRA_HALF = 2.5f;
    private static final float POST_HALF_ALONG = 3.2f;
    private static final float POST_HALF_DEPTH = 6.5f;
    private static final float POST_OUTWARD_OFFSET = 5f;

    private static final float SHADOW = Color.toFloatBits(0.05f, 0.06f, 0.07f, 0.28f);
    private static final float RAIL_TRACK_EDGE = Color.toFloatBits(0.60f, 0.64f, 0.68f, 1f);
    private static final float RAIL_OUTER_EDGE = Color.toFloatBits(0.88f, 0.90f, 0.92f, 1f);
    private static final float POST = Color.toFloatBits(0.34f, 0.38f, 0.42f, 1f);

    private static final float PANEL_RED = Color.toFloatBits(.83f,.10f,.12f,1f);
    private static final float PANEL_RIM = Color.toFloatBits(.37f,.04f,.05f,1f);
    private static final float PANEL_ARROW = Color.toFloatBits(.99f,.94f,.87f,1f);
    private static final float PANEL_HALF_DEPTH = 10f;

    private final List<BarrierChunk> chunks;
    private final PolygonSpriteBatch batch;
    private final Texture solidPixel;
    private final IntBuffer blendState = BufferUtils.newIntBuffer(4);
    private int lastVisibleChunks;
    private int lastDrawnChunks;
    private boolean disposed;

    public GuardBarrierRenderer(GuardBarrier barrier) {
        this(barrier, null);
    }

    public GuardBarrierRenderer(TrackDefinition circuit) {
        this(circuit.runoff().barrier(), StreetCurvePanels.forCircuit(circuit));
    }

    private GuardBarrierRenderer(GuardBarrier barrier, StreetCurvePanels streetPanels) {
        Objects.requireNonNull(barrier, "barrier");
        this.chunks = List.copyOf(buildChunks(barrier, streetPanels));

        PolygonSpriteBatch createdBatch = null;
        Texture createdPixel = null;
        try {
            createdBatch = new PolygonSpriteBatch(BATCH_VERTICES);
            createdPixel = createSolidPixel();
        } catch (RuntimeException | Error failure) {
            if (createdPixel != null) {
                try { createdPixel.dispose(); } catch (RuntimeException | Error ignored) { /* preserve */ }
            }
            if (createdBatch != null) {
                try { createdBatch.dispose(); } catch (RuntimeException | Error ignored) { /* preserve */ }
            }
            throw failure;
        }
        this.batch = createdBatch;
        this.solidPixel = createdPixel;
        this.batch.setColor(Color.WHITE);
    }

    int cachedChunkCount() {
        return chunks.size();
    }

    int cachedVertexCount() {
        int total = 0;
        for (BarrierChunk chunk : chunks) {
            total += chunk.mesh().vertexCount();
        }
        return total;
    }

    int visibleChunkCount() {
        return lastVisibleChunks;
    }

    int drawnChunkCount() {
        return lastDrawnChunks;
    }

    List<TrackMesh> cachedMeshes() {
        List<TrackMesh> result = new ArrayList<>(chunks.size());
        for (BarrierChunk chunk : chunks) {
            result.add(chunk.mesh());
        }
        return List.copyOf(result);
    }

    public void render(OrthographicCamera camera) {
        Objects.requireNonNull(camera, "camera");
        if (disposed) {
            throw new IllegalStateException("GuardBarrierRenderer already disposed");
        }
        float halfWidth = camera.viewportWidth * camera.zoom / 2f;
        float halfHeight = camera.viewportHeight * camera.zoom / 2f;
        float left = camera.position.x - halfWidth;
        float right = camera.position.x + halfWidth;
        float bottom = camera.position.y - halfHeight;
        float top = camera.position.y + halfHeight;

        boolean blendEnabled = com.badlogic.gdx.Gdx.gl.glIsEnabled(GL20.GL_BLEND);
        int sourceRgb = readGlInteger(GL20.GL_BLEND_SRC_RGB);
        int destinationRgb = readGlInteger(GL20.GL_BLEND_DST_RGB);
        int sourceAlpha = readGlInteger(GL20.GL_BLEND_SRC_ALPHA);
        int destinationAlpha = readGlInteger(GL20.GL_BLEND_DST_ALPHA);

        int visible = 0;
        int drawn = 0;
        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        try {
            for (BarrierChunk chunk : chunks) {
                Aabb bounds = chunk.bounds();
                if (bounds.maxX() < left || bounds.minX() > right
                        || bounds.maxY() < bottom || bounds.minY() > top) {
                    continue;
                }
                visible++;
                TrackMesh mesh = chunk.mesh();
                float[] vertices = mesh.rawVertices();
                short[] triangles = mesh.rawTriangles();
                batch.draw(solidPixel, vertices, 0, vertices.length,
                        triangles, 0, triangles.length);
                drawn++;
            }
        } finally {
            batch.end();
            lastVisibleChunks = visible;
            lastDrawnChunks = drawn;
            if (blendEnabled) {
                com.badlogic.gdx.Gdx.gl.glEnable(GL20.GL_BLEND);
            } else {
                com.badlogic.gdx.Gdx.gl.glDisable(GL20.GL_BLEND);
            }
            com.badlogic.gdx.Gdx.gl.glBlendFuncSeparate(sourceRgb, destinationRgb,
                    sourceAlpha, destinationAlpha);
        }
    }

    @Override
    public void dispose() {
        if (disposed) {
            return;
        }
        disposed = true;
        RuntimeException first = null;
        try {
            batch.dispose();
        } catch (RuntimeException failure) {
            first = failure;
        }
        try {
            solidPixel.dispose();
        } catch (RuntimeException failure) {
            if (first == null) {
                first = failure;
            }
        }
        if (first != null) {
            throw first;
        }
    }

    private int readGlInteger(int name) {
        blendState.clear();
        com.badlogic.gdx.Gdx.gl.glGetIntegerv(name, blendState);
        return blendState.get(0);
    }

    // ------------------------------------------------------------------ mesh building

    private record BarrierChunk(TrackMesh mesh, Aabb bounds) {
    }

    private static List<BarrierChunk> buildChunks(GuardBarrier barrier, StreetCurvePanels streetPanels) {
        List<BarrierChunk> result = new ArrayList<>();
        ChunkBuilder builder = new ChunkBuilder(result);
        float halfThickness = barrier.thickness() / 2f;
        for (GuardBarrier.Run run : barrier.runs()) {
            List<GuardBarrier.Point> points = run.points();
            boolean[] curveSegments = streetPanels == null ? null : streetPanels.curvedSegments(run);
            boolean lastSegmentWasRail = false;
            for (int i = 0; i < run.segmentCount(); i++) {
                GuardBarrier.Point a = points.get(i);
                GuardBarrier.Point b = points.get(i + 1);
                if (curveSegments != null && curveSegments[i]) {
                    int start = i;
                    while (i+1 < run.segmentCount()
                            && curveSegments[i+1]) i++;
                    for (StreetCurvePanels.Panel panel : streetPanels.panels(points,start,i+1)) {
                        addCurvePanel(builder,panel);
                    }
                    lastSegmentWasRail = false;
                    continue;
                }
                lastSegmentWasRail = true;
                // Shadow first, then the segment-start post, then the rail over both.
                builder.ensureRoom(12);
                addBand(builder, a, b, halfThickness + SHADOW_EXTRA_HALF,
                        SHADOW_OFFSET_X, SHADOW_OFFSET_Y, SHADOW, SHADOW);
                if (i % barrier.postSpacingSamples() == 0) {
                    addPost(builder, a);
                }
                addRailBand(builder, a, b, halfThickness);
            }
            // A post at the final point closes the run, mirroring GuardBarrier.postPoints().
            GuardBarrier.Point last = points.get(points.size() - 1);
            if (lastSegmentWasRail && (points.size() - 1) % barrier.postSpacingSamples() != 0) {
                builder.ensureRoom(4);
                addPost(builder, last);
            }
            builder.flush();
        }
        builder.flush();
        return result;
    }

    /** A red temporary barricade with two high-contrast arrows seen from the overhead camera.
     * Each sign is one cached mesh group; there is no animation, texture or draw pass. */
    private static void addCurvePanel(ChunkBuilder builder, StreetCurvePanels.Panel panel) {
        builder.ensureRoom(28);
        float h=panel.halfLength(), w=PANEL_HALF_DEPTH;
        panelQuad(builder,panel,-h,-w,h,-w,h,w,-h,w,SHADOW,4f,-5f);
        panelQuad(builder,panel,-h,-w,h,-w,h,w,-h,w,PANEL_RIM,0,0);
        panelQuad(builder,panel,-h+1.5f,-w+1.5f,h-1.5f,-w+1.5f,
                h-1.5f,w-1.5f,-h+1.5f,w-1.5f,PANEL_RED,0,0);
        float arrowHalfWidth=Math.min(5.8f,h*.24f);
        float arrowDepth=6.6f;
        for(float c : new float[]{-h*.43f,h*.43f}) {
            float tip=c+arrowHalfWidth, back=c-arrowHalfWidth, stroke=Math.min(3.2f,arrowHalfWidth*.65f);
            panelQuad(builder,panel,back,-arrowDepth,back+stroke,-arrowDepth,tip+stroke,0,tip,0,PANEL_ARROW,0,0);
            panelQuad(builder,panel,tip,0,tip+stroke,0,back+stroke,arrowDepth,back,arrowDepth,PANEL_ARROW,0,0);
        }
    }

    private static void panelQuad(ChunkBuilder builder, StreetCurvePanels.Panel p,
            float a,float b,float c,float d,float e,float f,float g,float h,float color,float ox,float oy) {
        float x=p.x()+ox,y=p.y()+oy,tx=p.towardX(),ty=p.towardY();
        builder.addQuad(x+tx*a-ty*b,y+ty*a+tx*b,color,x+tx*c-ty*d,y+ty*c+tx*d,color,
                x+tx*e-ty*f,y+ty*e+tx*f,color,x+tx*g-ty*h,y+ty*g+tx*h,color);
    }

    private static void addBand(ChunkBuilder builder, GuardBarrier.Point a,
            GuardBarrier.Point b, float halfWidth, float offsetX, float offsetY,
            float colorA, float colorB) {
        float ax0 = a.x() + offsetX + a.normalTowardTrackX() * halfWidth;
        float ay0 = a.y() + offsetY + a.normalTowardTrackY() * halfWidth;
        float ax1 = a.x() + offsetX - a.normalTowardTrackX() * halfWidth;
        float ay1 = a.y() + offsetY - a.normalTowardTrackY() * halfWidth;
        float bx0 = b.x() + offsetX + b.normalTowardTrackX() * halfWidth;
        float by0 = b.y() + offsetY + b.normalTowardTrackY() * halfWidth;
        float bx1 = b.x() + offsetX - b.normalTowardTrackX() * halfWidth;
        float by1 = b.y() + offsetY - b.normalTowardTrackY() * halfWidth;
        builder.addQuad(ax0, ay0, colorA, ax1, ay1, colorB, bx1, by1, colorB, bx0, by0, colorA);
    }

    private static void addRailBand(ChunkBuilder builder, GuardBarrier.Point a,
            GuardBarrier.Point b, float halfThickness) {
        // Track-side edge (toward the circuit) in mid steel, outer edge near-white metal.
        addBand(builder, a, b, halfThickness, 0f, 0f, RAIL_TRACK_EDGE, RAIL_OUTER_EDGE);
    }

    private static void addPost(ChunkBuilder builder, GuardBarrier.Point point) {
        float alongX = point.normalTowardTrackY();
        float alongY = -point.normalTowardTrackX();
        float centerX = point.x() - point.normalTowardTrackX() * POST_OUTWARD_OFFSET;
        float centerY = point.y() - point.normalTowardTrackY() * POST_OUTWARD_OFFSET;
        float nx = point.normalTowardTrackX();
        float ny = point.normalTowardTrackY();
        float x0 = centerX + alongX * POST_HALF_ALONG + nx * POST_HALF_DEPTH;
        float y0 = centerY + alongY * POST_HALF_ALONG + ny * POST_HALF_DEPTH;
        float x1 = centerX + alongX * POST_HALF_ALONG - nx * POST_HALF_DEPTH;
        float y1 = centerY + alongY * POST_HALF_ALONG - ny * POST_HALF_DEPTH;
        float x2 = centerX - alongX * POST_HALF_ALONG - nx * POST_HALF_DEPTH;
        float y2 = centerY - alongY * POST_HALF_ALONG - ny * POST_HALF_DEPTH;
        float x3 = centerX - alongX * POST_HALF_ALONG + nx * POST_HALF_DEPTH;
        float y3 = centerY - alongY * POST_HALF_ALONG + ny * POST_HALF_DEPTH;
        builder.addQuad(x0, y0, POST, x1, y1, POST, x2, y2, POST, x3, y3, POST);
    }

    private static Texture createSolidPixel() {
        Pixmap pixmap = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        try {
            pixmap.setColor(Color.WHITE);
            pixmap.fill();
            Texture texture = new Texture(pixmap);
            try {
                texture.setWrap(Texture.TextureWrap.ClampToEdge, Texture.TextureWrap.ClampToEdge);
                texture.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
                return texture;
            } catch (RuntimeException | Error failure) {
                texture.dispose();
                throw failure;
            }
        } finally {
            pixmap.dispose();
        }
    }

    /** Collects coloured quads into bounded chunks with accumulated world bounds. */
    private static final class ChunkBuilder {
        private final List<BarrierChunk> out;
        private float[] vertices = new float[512];
        private short[] triangles = new short[256];
        private int vertexCount;
        private int triangleCount;
        private float minX = Float.MAX_VALUE;
        private float minY = Float.MAX_VALUE;
        private float maxX = -Float.MAX_VALUE;
        private float maxY = -Float.MAX_VALUE;

        ChunkBuilder(List<BarrierChunk> out) {
            this.out = out;
        }

        void ensureRoom(int additionalVertices) {
            if (vertexCount + additionalVertices > MAX_CHUNK_VERTICES) {
                flush();
            }
        }

        void addQuad(float x0, float y0, float c0, float x1, float y1, float c1,
                float x2, float y2, float c2, float x3, float y3, float c3) {
            int base = vertexCount;
            addVertex(x0, y0, c0);
            addVertex(x1, y1, c1);
            addVertex(x2, y2, c2);
            addVertex(x3, y3, c3);
            addTriangle(base, base + 1, base + 2);
            addTriangle(base, base + 2, base + 3);
            minX = Math.min(minX, Math.min(Math.min(x0, x1), Math.min(x2, x3)));
            minY = Math.min(minY, Math.min(Math.min(y0, y1), Math.min(y2, y3)));
            maxX = Math.max(maxX, Math.max(Math.max(x0, x1), Math.max(x2, x3)));
            maxY = Math.max(maxY, Math.max(Math.max(y0, y1), Math.max(y2, y3)));
        }

        void flush() {
            if (vertexCount == 0) {
                return;
            }
            TrackMesh mesh = new TrackMesh(
                    java.util.Arrays.copyOf(vertices, vertexCount * TrackMesh.FLOATS_PER_VERTEX),
                    java.util.Arrays.copyOf(triangles, triangleCount));
            out.add(new BarrierChunk(mesh, new Aabb(minX, minY, maxX, maxY)));
            vertices = new float[512];
            triangles = new short[256];
            vertexCount = 0;
            triangleCount = 0;
            minX = Float.MAX_VALUE;
            minY = Float.MAX_VALUE;
            maxX = -Float.MAX_VALUE;
            maxY = -Float.MAX_VALUE;
        }

        private void addVertex(float x, float y, float packedColor) {
            if ((vertexCount + 1) * TrackMesh.FLOATS_PER_VERTEX > vertices.length) {
                vertices = java.util.Arrays.copyOf(vertices, vertices.length * 2);
            }
            int offset = vertexCount * TrackMesh.FLOATS_PER_VERTEX;
            vertices[offset] = x;
            vertices[offset + 1] = y;
            vertices[offset + 2] = packedColor;
            vertices[offset + 3] = 0.5f;
            vertices[offset + 4] = 0.5f;
            vertexCount++;
        }

        private void addTriangle(int a, int b, int c) {
            if (triangleCount + 3 > triangles.length) {
                triangles = java.util.Arrays.copyOf(triangles, triangles.length * 2);
            }
            triangles[triangleCount++] = (short) a;
            triangles[triangleCount++] = (short) b;
            triangles[triangleCount++] = (short) c;
        }
    }
}
