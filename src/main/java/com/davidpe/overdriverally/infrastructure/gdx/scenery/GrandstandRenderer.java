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
import com.davidpe.overdriverally.domain.track.CurvedGrandstand;
import com.davidpe.overdriverally.domain.track.Grandstand;
import com.davidpe.overdriverally.domain.track.StraightGrandstand;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Reusable world-space renderer for empty grandstands. It receives a list of domain
 * {@link Grandstand} modules and knows nothing about Practice Track, the HUD, the camera zoom or
 * the race session.
 *
 * <p><b>Visual.</b> Own palette inspired only by the composition of the user's references:
 * light concrete structure, several stepped rows of empty seats, aisles and borders, with no
 * people, advertising or copied marks. Straight modules use oriented rectangles; curved modules
 * follow their annular sector with concentric rows and radial aisles, not a pile of gapped
 * rectangles. All sizes and positions come from the same authoritative geometry used by collision.
 *
 * <p><b>Resources and caching.</b> Meshes, colours and bounds are built once in the constructor.
 * Drawing only culls against the camera and submits cached chunks; no texture, mesh, font or array
 * is created in {@code render}. Each chunk stays below the batch capacity. The renderer owns its
 * {@link PolygonSpriteBatch} and 1x1 white texture, disposes them exactly once, and restores the
 * previous blending state after drawing. Draw it after the terrain/panels and before the car.
 */
public final class GrandstandRenderer implements Disposable {

    static final int BATCH_VERTICES = 8192;
    static final int MAX_CHUNK_VERTICES = 7000;

    private static final float SHADOW_OFFSET_X = 3f;
    private static final float SHADOW_OFFSET_Y = -3f;
    private static final float EDGE = 3f;
    private static final float SEAT_PITCH = 9f;
    private static final float SEAT_WIDTH = 5f;
    private static final float AISLE_WIDTH = 14f;
    private static final float SEAT_MARGIN = 6f;

    private static final float SHADOW = Color.toFloatBits(0.04f, 0.05f, 0.06f, 0.34f);
    private static final float CONCRETE_DARK = Color.toFloatBits(0.55f, 0.56f, 0.57f, 1f);
    private static final float CONCRETE = Color.toFloatBits(0.78f, 0.79f, 0.78f, 1f);
    private static final float WALL = Color.toFloatBits(0.88f, 0.88f, 0.85f, 1f);
    private static final float ROW_DARK = Color.toFloatBits(0.62f, 0.65f, 0.68f, 1f);
    private static final float ROW_LIGHT = Color.toFloatBits(0.68f, 0.71f, 0.73f, 1f);
    private static final float AISLE = Color.toFloatBits(0.72f, 0.72f, 0.70f, 1f);
    private static final float SEAT = Color.toFloatBits(0.31f, 0.43f, 0.53f, 1f);
    private static final float SEAT_ALT = Color.toFloatBits(0.27f, 0.38f, 0.47f, 1f);
    private static final float RISER = Color.toFloatBits(0.84f, 0.85f, 0.83f, 1f);

    private final List<StandMesh> stands;
    private final PolygonSpriteBatch batch;
    private final Texture solidPixel;
    private final IntBuffer blendState = BufferUtils.newIntBuffer(4);
    private int lastVisibleStands;
    private int lastDrawnChunks;
    private boolean disposed;

    public GrandstandRenderer(List<? extends Grandstand> grandstands) {
        Objects.requireNonNull(grandstands, "grandstands");
        List<StandMesh> built = new ArrayList<>(grandstands.size());
        for (Grandstand grandstand : grandstands) {
            built.add(build(Objects.requireNonNull(grandstand, "grandstand")));
        }
        this.stands = List.copyOf(built);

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

    public int standCount() {
        return stands.size();
    }

    int cachedChunkCount() {
        int total = 0;
        for (StandMesh stand : stands) {
            total += stand.chunks().size();
        }
        return total;
    }

    int cachedVertexCount() {
        int total = 0;
        for (StandMesh stand : stands) {
            for (TrackMesh chunk : stand.chunks()) {
                total += chunk.vertexCount();
            }
        }
        return total;
    }

    int visibleStandCount() {
        return lastVisibleStands;
    }

    int drawnChunkCount() {
        return lastDrawnChunks;
    }

    List<Aabb> standBounds() {
        List<Aabb> result = new ArrayList<>(stands.size());
        for (StandMesh stand : stands) {
            result.add(stand.bounds());
        }
        return List.copyOf(result);
    }

    List<TrackMesh> cachedMeshes() {
        List<TrackMesh> result = new ArrayList<>();
        for (StandMesh stand : stands) {
            result.addAll(stand.chunks());
        }
        return List.copyOf(result);
    }

    public void render(OrthographicCamera camera) {
        Objects.requireNonNull(camera, "camera");
        if (disposed) {
            throw new IllegalStateException("GrandstandRenderer already disposed");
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
            for (StandMesh stand : stands) {
                if (!stand.intersects(left, bottom, right, top)) {
                    continue;
                }
                visible++;
                for (TrackMesh chunk : stand.chunks()) {
                    float[] vertices = chunk.rawVertices();
                    short[] triangles = chunk.rawTriangles();
                    batch.draw(solidPixel, vertices, 0, vertices.length,
                            triangles, 0, triangles.length);
                    drawn++;
                }
            }
        } finally {
            batch.end();
            lastVisibleStands = visible;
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

    private static StandMesh build(Grandstand grandstand) {
        MeshChunks mesh = new MeshChunks();
        if (grandstand instanceof StraightGrandstand straight) {
            appendStraight(mesh, straight);
        } else if (grandstand instanceof CurvedGrandstand curved) {
            appendCurved(mesh, curved);
        } else {
            throw new IllegalArgumentException("Unsupported grandstand: " + grandstand.getClass());
        }
        mesh.flush();
        return new StandMesh(grandstand.id(), grandstand.bounds().expanded(6f), mesh.chunks());
    }

    // ------------------------------------------------------------------ straight modules

    private static void appendStraight(MeshChunks out, StraightGrandstand stand) {
        float radians = (float) Math.toRadians(stand.headingDegrees());
        float alongX = (float) Math.sin(radians);
        float alongY = (float) Math.cos(radians);
        float rightX = (float) Math.cos(radians);
        float rightY = (float) -Math.sin(radians);
        float halfLength = stand.length() / 2f;
        float halfDepth = stand.depth() / 2f;

        // Shadow, outer concrete plate, inner deck.
        addLocalQuad(out, stand, alongX, alongY, rightX, rightY,
                -halfLength + SHADOW_OFFSET_X * alongX, -halfDepth + SHADOW_OFFSET_Y,
                halfLength + SHADOW_OFFSET_X * alongX, halfDepth + SHADOW_OFFSET_Y, SHADOW);
        addLocalQuad(out, stand, alongX, alongY, rightX, rightY,
                -halfLength, -halfDepth, halfLength, halfDepth, CONCRETE_DARK);
        addLocalQuad(out, stand, alongX, alongY, rightX, rightY,
                -halfLength + EDGE, -halfDepth + EDGE,
                halfLength - EDGE, halfDepth - EDGE, CONCRETE);

        float usableDepth = stand.depth() - 2f * EDGE;
        float rowDepth = usableDepth / stand.rows();
        float[] aisles = aisleCentres(stand.length(), stand.aisles());
        float aisleHalf = AISLE_WIDTH / 2f;

        for (int row = 0; row < stand.rows(); row++) {
            float inner = -halfDepth + EDGE + row * rowDepth;
            float outer = inner + rowDepth;
            float rowColor = row % 2 == 0 ? ROW_DARK : ROW_LIGHT;
            addLocalQuad(out, stand, alongX, alongY, rightX, rightY,
                    -halfLength + EDGE, inner, halfLength - EDGE, outer, rowColor);
            // Thin riser at the outer edge of the step gives the rows depth from above.
            addLocalQuad(out, stand, alongX, alongY, rightX, rightY,
                    -halfLength + EDGE, outer - 0.8f, halfLength - EDGE, outer, RISER);
        }

        // Aisles across every row, after the bands and before the seats.
        for (float aisle : aisles) {
            addLocalQuad(out, stand, alongX, alongY, rightX, rightY,
                    aisle - aisleHalf, -halfDepth + EDGE,
                    aisle + aisleHalf, halfDepth - EDGE, AISLE);
        }

        // Empty seats, row by row, skipping the aisles.
        float usableLength = stand.length() - 2f * (EDGE + SEAT_MARGIN);
        int seats = Math.max(1, (int) Math.floor(usableLength / SEAT_PITCH));
        float span = (seats - 1) * SEAT_PITCH;
        float seatHalfDepth = Math.max(0.8f, rowDepth * 0.28f);
        for (int row = 0; row < stand.rows(); row++) {
            float rowCentre = -halfDepth + EDGE + (row + 0.5f) * rowDepth;
            float seatColor = row % 2 == 0 ? SEAT : SEAT_ALT;
            for (int seat = 0; seat < seats; seat++) {
                float along = -span / 2f + seat * SEAT_PITCH;
                if (insideAisle(along, aisles, aisleHalf + SEAT_WIDTH / 2f)) {
                    continue;
                }
                addLocalQuad(out, stand, alongX, alongY, rightX, rightY,
                        along - SEAT_WIDTH / 2f, rowCentre - seatHalfDepth,
                        along + SEAT_WIDTH / 2f, rowCentre + seatHalfDepth, seatColor);
            }
        }

        // Long outer walls and end caps.
        addLocalQuad(out, stand, alongX, alongY, rightX, rightY,
                -halfLength, halfDepth - 2.5f, halfLength, halfDepth, WALL);
        addLocalQuad(out, stand, alongX, alongY, rightX, rightY,
                -halfLength, -halfDepth, -halfLength + 2.5f, halfDepth, WALL);
        addLocalQuad(out, stand, alongX, alongY, rightX, rightY,
                halfLength - 2.5f, -halfDepth, halfLength, halfDepth, WALL);
    }

    private static void addLocalQuad(MeshChunks out, StraightGrandstand stand,
            float alongX, float alongY, float rightX, float rightY, float minAlong, float minDepth,
            float maxAlong, float maxDepth, float color) {
        float x0 = stand.centerX() + alongX * minAlong + rightX * minDepth;
        float y0 = stand.centerY() + alongY * minAlong + rightY * minDepth;
        float x1 = stand.centerX() + alongX * maxAlong + rightX * minDepth;
        float y1 = stand.centerY() + alongY * maxAlong + rightY * minDepth;
        float x2 = stand.centerX() + alongX * maxAlong + rightX * maxDepth;
        float y2 = stand.centerY() + alongY * maxAlong + rightY * maxDepth;
        float x3 = stand.centerX() + alongX * minAlong + rightX * maxDepth;
        float y3 = stand.centerY() + alongY * minAlong + rightY * maxDepth;
        out.addQuad(x0, y0, x1, y1, x2, y2, x3, y3, color);
    }

    // ------------------------------------------------------------------ curved modules

    private static void appendCurved(MeshChunks out, CurvedGrandstand stand) {
        float start = (float) Math.toRadians(stand.startDegrees());
        float sweep = (float) Math.toRadians(stand.sweepDegrees());
        int arcSteps = Math.max(4, (int) Math.ceil(Math.abs(stand.sweepDegrees()) / 2f));
        float inner = stand.innerRadius();
        float outer = stand.outerRadius();
        float middle = (inner + outer) / 2f;
        float[] aisles = aisleAngles(start, sweep, stand.aisles());

        // Shadow and base plate.
        addAnnular(out, stand, inner, outer, start, sweep, arcSteps,
                SHADOW_OFFSET_X, SHADOW_OFFSET_Y, SHADOW);
        addAnnular(out, stand, inner, outer, start, sweep, arcSteps, 0f, 0f, CONCRETE_DARK);
        addAnnular(out, stand, inner + EDGE, outer - EDGE, start + EDGE / middle,
                sweep - 2f * EDGE / middle, arcSteps, 0f, 0f, CONCRETE);

        float rowDepth = (outer - inner - 2f * EDGE) / stand.rows();
        for (int row = 0; row < stand.rows(); row++) {
            float rowInner = inner + EDGE + row * rowDepth;
            float rowOuter = rowInner + rowDepth;
            float rowColor = row % 2 == 0 ? ROW_DARK : ROW_LIGHT;
            addAnnular(out, stand, rowInner, rowOuter, start, sweep, arcSteps, 0f, 0f, rowColor);
            float riser = 1.5f / Math.max(1f, rowOuter);
            addAnnular(out, stand, rowOuter - 0.8f, rowOuter, start + riser,
                    sweep - 2f * riser, arcSteps, 0f, 0f, RISER);
        }

        // Radial aisles.
        float aisleHalfAngle = AISLE_WIDTH / (2f * middle);
        for (float aisle : aisles) {
            addAnnular(out, stand, inner + EDGE, outer - EDGE,
                    aisle - aisleHalfAngle, aisleHalfAngle * 2f, 2, 0f, 0f, AISLE);
        }

        // Concentric empty seats, skipping radial aisles.
        for (int row = 0; row < stand.rows(); row++) {
            float rowInner = inner + EDGE + row * rowDepth;
            float rowOuter = rowInner + rowDepth;
            float rowMiddle = (rowInner + rowOuter) / 2f;
            float seatHalfDepth = Math.max(0.8f, rowDepth * 0.28f);
            float seatHalfAngle = SEAT_WIDTH / (2f * rowMiddle);
            float endMargin = (EDGE + SEAT_MARGIN) / rowMiddle;
            float available = Math.abs(sweep) - 2f * endMargin;
            float pitch = SEAT_PITCH / rowMiddle;
            int seats = Math.max(1, (int) Math.floor(available / pitch));
            float first = start + sweep / 2f - Math.signum(sweep) * (seats - 1) * pitch / 2f;
            float seatColor = row % 2 == 0 ? SEAT : SEAT_ALT;
            for (int seat = 0; seat < seats; seat++) {
                float angle = first + Math.signum(sweep) * seat * pitch;
                if (insideAisle(angle, aisles, aisleHalfAngle + seatHalfAngle)) {
                    continue;
                }
                addAnnular(out, stand, rowMiddle - seatHalfDepth, rowMiddle + seatHalfDepth,
                        angle - seatHalfAngle * Math.signum(sweep), seatHalfAngle * 2f
                                * Math.signum(sweep), 1, 0f, 0f, seatColor);
            }
        }

        // Inner/outer rings and radial end caps.
        addAnnular(out, stand, inner, inner + 2.5f, start, sweep, arcSteps, 0f, 0f, WALL);
        addAnnular(out, stand, outer - 2.5f, outer, start, sweep, arcSteps, 0f, 0f, WALL);
        float capAngle = 2.5f / middle;
        addAnnular(out, stand, inner, outer, start, Math.signum(sweep) * capAngle, 2,
                0f, 0f, WALL);
        addAnnular(out, stand, inner, outer, start + sweep - Math.signum(sweep) * capAngle,
                Math.signum(sweep) * capAngle, 2, 0f, 0f, WALL);
    }

    private static void addAnnular(MeshChunks out, CurvedGrandstand stand, float inner,
            float outer, float startRadians, float sweepRadians, int steps, float offsetX,
            float offsetY, float color) {
        if (steps < 1) {
            return;
        }
        for (int i = 0; i < steps; i++) {
            float a0 = startRadians + sweepRadians * i / steps;
            float a1 = startRadians + sweepRadians * (i + 1) / steps;
            float cos0 = (float) Math.cos(a0);
            float sin0 = (float) Math.sin(a0);
            float cos1 = (float) Math.cos(a1);
            float sin1 = (float) Math.sin(a1);
            float x0 = stand.centerX() + offsetX + inner * cos0;
            float y0 = stand.centerY() + offsetY + inner * sin0;
            float x1 = stand.centerX() + offsetX + outer * cos0;
            float y1 = stand.centerY() + offsetY + outer * sin0;
            float x2 = stand.centerX() + offsetX + outer * cos1;
            float y2 = stand.centerY() + offsetY + outer * sin1;
            float x3 = stand.centerX() + offsetX + inner * cos1;
            float y3 = stand.centerY() + offsetY + inner * sin1;
            out.addQuad(x0, y0, x1, y1, x2, y2, x3, y3, color);
        }
    }

    // ------------------------------------------------------------------ helpers

    private static float[] aisleCentres(float length, int aisles) {
        float[] result = new float[aisles];
        for (int i = 0; i < aisles; i++) {
            result[i] = -length / 2f + length * (i + 1f) / (aisles + 1f);
        }
        return result;
    }

    private static float[] aisleAngles(float start, float sweep, int aisles) {
        float[] result = new float[aisles];
        for (int i = 0; i < aisles; i++) {
            result[i] = start + sweep * (i + 1f) / (aisles + 1f);
        }
        return result;
    }

    private static boolean insideAisle(float position, float[] aisles, float halfWidth) {
        for (float aisle : aisles) {
            if (Math.abs(position - aisle) < halfWidth) {
                return true;
            }
        }
        return false;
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

    private record StandMesh(String id, Aabb bounds, List<TrackMesh> chunks) {

        StandMesh {
            chunks = List.copyOf(chunks);
        }

        boolean intersects(float left, float bottom, float right, float top) {
            return bounds.maxX() >= left && bounds.minX() <= right
                    && bounds.maxY() >= bottom && bounds.minY() <= top;
        }
    }

    /** Collects quads into immutable chunks that never exceed the owned batch capacity. */
    private static final class MeshChunks {
        private final List<TrackMesh> chunks = new ArrayList<>();
        private MeshBuilder current = new MeshBuilder();

        void addQuad(float x0, float y0, float x1, float y1, float x2, float y2, float x3,
                float y3, float color) {
            if (current.vertexCount + 4 > MAX_CHUNK_VERTICES) {
                flushCurrent();
            }
            int base = current.vertexCount;
            current.add(x0, y0, color);
            current.add(x1, y1, color);
            current.add(x2, y2, color);
            current.add(x3, y3, color);
            current.triangle(base, base + 1, base + 2);
            current.triangle(base, base + 2, base + 3);
        }

        void flush() {
            flushCurrent();
        }

        private void flushCurrent() {
            if (current.vertexCount == 0) {
                return;
            }
            chunks.add(current.toMesh());
            current = new MeshBuilder();
        }

        List<TrackMesh> chunks() {
            return List.copyOf(chunks);
        }
    }

    private static final class MeshBuilder {
        private float[] vertices = new float[128];
        private short[] triangles = new short[64];
        private int vertexCount;
        private int triangleCount;

        void add(float x, float y, float packedColor) {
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

        void triangle(int a, int b, int c) {
            if (triangleCount + 3 > triangles.length) {
                triangles = java.util.Arrays.copyOf(triangles, triangles.length * 2);
            }
            triangles[triangleCount++] = (short) a;
            triangles[triangleCount++] = (short) b;
            triangles[triangleCount++] = (short) c;
        }

        TrackMesh toMesh() {
            return new TrackMesh(java.util.Arrays.copyOf(vertices,
                    vertexCount * TrackMesh.FLOATS_PER_VERTEX),
                    java.util.Arrays.copyOf(triangles, triangleCount));
        }
    }
}
