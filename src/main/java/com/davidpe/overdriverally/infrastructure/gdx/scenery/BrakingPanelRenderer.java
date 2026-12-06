package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.PolygonSpriteBatch;
import com.badlogic.gdx.utils.Disposable;
import com.davidpe.overdriverally.domain.track.BrakingPanel;
import com.davidpe.overdriverally.domain.track.BrakingPanelPlanner;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Reusable world-space renderer for braking-distance panels. It is fed a pure list of
 * {@link BrakingPanel} placements and knows nothing about Practice Track, HUD coordinates or the
 * camera's zoom level. Panels are cached as world-space triangle meshes and drawn with the world
 * camera, so they stay anchored to the grass while the camera follows and zooms.
 *
 * <p><b>Visual.</b> Each panel is a small white plate with a thin dark border and black 150/100/50
 * digits, sized about one car wide. Digits are drawn as cached seven-segment quads instead of a
 * bitmap font: they stay crisp at every zoom, require no PNG/font asset, and cannot blur or draw
 * twice. Panels are world-axis-aligned (local +X = world east, local +Y = world north) because the
 * game camera is north-up: every number reads upright in a top-down view on every part of the
 * circuit. The documented orientation is therefore "north-up screen text", not "rotate with the
 * driving direction", which would turn the digits sideways on the visible screen.
 *
 * <p><b>Caching and lifecycle.</b> Meshes are built once in the constructor. {@link #render} only
 * culls against the camera and submits cached buffers; it creates no geometry, texture, font or
 * array. The renderer owns one {@link PolygonSpriteBatch} and one 1x1 white texture, releases both
 * in {@link #dispose()}, and never mutates the screen's shared batch. Draw it after the terrain and
 * before the car/effects so the car is never hidden.
 */
public final class BrakingPanelRenderer implements Disposable {

    /** Polygon batch capacity; the full Practice Track plan stays well below this. */
    static final int BATCH_VERTICES = 8192;

    private static final float BORDER = 1.2f;
    private static final float DIGIT_HEIGHT = 14f;
    private static final float DIGIT_WIDTH = 8f;
    private static final float DIGIT_GAP = 3f;
    private static final float SEGMENT_THICKNESS = 2f;
    private static final float SEGMENT_LENGTH = 6f;

    private static final float PLATE_WHITE =
            Color.toFloatBits(0.98f, 0.98f, 0.96f, 1f);
    private static final float BORDER_DARK =
            Color.toFloatBits(0.07f, 0.07f, 0.08f, 1f);
    private static final float DIGIT_BLACK =
            Color.toFloatBits(0.02f, 0.02f, 0.02f, 1f);

    private final List<PanelMesh> panels;
    private final PolygonSpriteBatch batch;
    private final Texture solidPixel;
    private int lastVisiblePanels;
    private boolean disposed;

    public BrakingPanelRenderer(List<BrakingPanel> brakingPanels) {
        Objects.requireNonNull(brakingPanels, "brakingPanels");
        List<PanelMesh> built = new ArrayList<>(brakingPanels.size());
        for (BrakingPanel panel : brakingPanels) {
            built.add(build(Objects.requireNonNull(panel, "panel")));
        }
        this.panels = List.copyOf(built);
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
    }

    /** Number of cached panels; tests/diagnostics only. */
    int panelCount() {
        return panels.size();
    }

    /** Cached vertices across every panel; tests/diagnostics only. */
    int cachedVertexCount() {
        int total = 0;
        for (PanelMesh panel : panels) {
            total += panel.mesh().vertexCount();
        }
        return total;
    }

    /** Panels submitted by the last {@link #render}; tests/diagnostics only. */
    int visiblePanelCount() {
        return lastVisiblePanels;
    }

    /** Cached immutable meshes; tests/diagnostics only. */
    List<TrackMesh> panelMeshes() {
        List<TrackMesh> meshes = new ArrayList<>(panels.size());
        for (PanelMesh panel : panels) {
            meshes.add(panel.mesh());
        }
        return List.copyOf(meshes);
    }

    /**
     * Draws the panels visible in {@code camera}. Must be called after {@code camera.update()} and
     * outside another batch's begin/end. Uses only this renderer's batch and texture.
     */
    public void render(OrthographicCamera camera) {
        Objects.requireNonNull(camera, "camera");
        if (disposed) {
            throw new IllegalStateException("BrakingPanelRenderer already disposed");
        }
        float halfWidth = camera.viewportWidth * camera.zoom / 2f;
        float halfHeight = camera.viewportHeight * camera.zoom / 2f;
        float left = camera.position.x - halfWidth;
        float right = camera.position.x + halfWidth;
        float bottom = camera.position.y - halfHeight;
        float top = camera.position.y + halfHeight;

        int visible = 0;
        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        try {
            for (PanelMesh panel : panels) {
                if (!panel.intersects(left, bottom, right, top)) {
                    continue;
                }
                visible++;
                TrackMesh mesh = panel.mesh();
                float[] vertices = mesh.rawVertices();
                short[] triangles = mesh.rawTriangles();
                batch.draw(solidPixel, vertices, 0, vertices.length,
                        triangles, 0, triangles.length);
            }
        } finally {
            batch.end();
            lastVisiblePanels = visible;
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

    private static PanelMesh build(BrakingPanel panel) {
        MeshBuilder mesh = new MeshBuilder();
        float acrossHalf = BrakingPanelPlanner.PANEL_WIDTH_ACROSS / 2f;
        float alongHalf = BrakingPanelPlanner.PANEL_LENGTH_ALONG / 2f;
        // slightly larger dark plate first, then the white face: a thin consistent border
        appendRect(mesh, panel, 0f, 0f, acrossHalf + BORDER, alongHalf + BORDER, BORDER_DARK);
        appendRect(mesh, panel, 0f, 0f, acrossHalf, alongHalf, PLATE_WHITE);
        appendDigits(mesh, panel);
        return new PanelMesh(mesh.toMesh(), panel);
    }

    private static void appendDigits(MeshBuilder mesh, BrakingPanel panel) {
        String text = Integer.toString(panel.metres());
        float totalWidth = text.length() * DIGIT_WIDTH + (text.length() - 1) * DIGIT_GAP;
        float startX = -totalWidth / 2f;
        float startY = -DIGIT_HEIGHT / 2f;
        for (int i = 0; i < text.length(); i++) {
            appendDigit(mesh, panel, startX + i * (DIGIT_WIDTH + DIGIT_GAP), startY,
                    text.charAt(i));
        }
    }

    private static void appendDigit(MeshBuilder mesh, BrakingPanel panel, float x0, float y0,
            char digit) {
        boolean[] segments = segmentsFor(digit);
        float midX = x0 + DIGIT_WIDTH / 2f;
        float topY = y0 + DIGIT_HEIGHT - SEGMENT_THICKNESS / 2f;
        float middleY = y0 + DIGIT_HEIGHT / 2f;
        float bottomY = y0 + SEGMENT_THICKNESS / 2f;
        float leftX = x0 + SEGMENT_THICKNESS / 2f;
        float rightX = x0 + DIGIT_WIDTH - SEGMENT_THICKNESS / 2f;
        float upperY = y0 + DIGIT_HEIGHT * 0.75f;
        float lowerY = y0 + DIGIT_HEIGHT * 0.25f;
        if (segments[0]) appendRect(mesh, panel, midX, topY, SEGMENT_LENGTH / 2f, SEGMENT_THICKNESS / 2f, DIGIT_BLACK);
        if (segments[1]) appendRect(mesh, panel, rightX, upperY, SEGMENT_THICKNESS / 2f, SEGMENT_LENGTH / 2f, DIGIT_BLACK);
        if (segments[2]) appendRect(mesh, panel, rightX, lowerY, SEGMENT_THICKNESS / 2f, SEGMENT_LENGTH / 2f, DIGIT_BLACK);
        if (segments[3]) appendRect(mesh, panel, midX, bottomY, SEGMENT_LENGTH / 2f, SEGMENT_THICKNESS / 2f, DIGIT_BLACK);
        if (segments[4]) appendRect(mesh, panel, leftX, lowerY, SEGMENT_THICKNESS / 2f, SEGMENT_LENGTH / 2f, DIGIT_BLACK);
        if (segments[5]) appendRect(mesh, panel, leftX, upperY, SEGMENT_THICKNESS / 2f, SEGMENT_LENGTH / 2f, DIGIT_BLACK);
        if (segments[6]) appendRect(mesh, panel, midX, middleY, SEGMENT_LENGTH / 2f, SEGMENT_THICKNESS / 2f, DIGIT_BLACK);
    }

    /** Seven-segment map: a, b, c, d, e, f, g. Only 0, 1 and 5 can occur in 150/100/50. */
    private static boolean[] segmentsFor(char digit) {
        return switch (digit) {
            case '0' -> new boolean[] {true, true, true, true, true, true, false};
            case '1' -> new boolean[] {false, true, true, false, false, false, false};
            case '5' -> new boolean[] {true, false, true, true, false, true, true};
            default -> throw new IllegalArgumentException("unsupported panel digit: " + digit);
        };
    }

    /**
     * Appends one world-axis-aligned rectangle. Local +X is world east and local +Y is world north,
     * so the digits are upright in the north-up top-down camera.
     */
    private static void appendRect(MeshBuilder mesh, BrakingPanel panel, float centreX,
            float centreY, float halfX, float halfY, float packedColor) {
        float x0 = centreX - halfX;
        float x1 = centreX + halfX;
        float y0 = centreY - halfY;
        float y1 = centreY + halfY;
        float[] corners = {
                x0, y0, x1, y0, x1, y1, x0, y1
        };
        int base = mesh.vertexCount;
        for (int i = 0; i < 4; i++) {
            mesh.add(panel.position().x() + corners[i * 2],
                    panel.position().y() + corners[i * 2 + 1],
                    packedColor);
        }
        mesh.triangle(base, base + 1, base + 2);
        mesh.triangle(base, base + 2, base + 3);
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

    private record PanelMesh(TrackMesh mesh, float minX, float minY, float maxX, float maxY) {
        PanelMesh(TrackMesh mesh, BrakingPanel panel) {
            this(mesh, boundsOf(panel));
        }

        private static float[] boundsOf(BrakingPanel panel) {
            float ex = BrakingPanelPlanner.PANEL_WIDTH_ACROSS / 2f + BORDER;
            float ey = BrakingPanelPlanner.PANEL_LENGTH_ALONG / 2f + BORDER;
            return new float[] {panel.position().x() - ex, panel.position().y() - ey,
                    panel.position().x() + ex, panel.position().y() + ey};
        }

        PanelMesh(TrackMesh mesh, float[] bounds) {
            this(mesh, bounds[0], bounds[1], bounds[2], bounds[3]);
        }

        boolean intersects(float left, float bottom, float right, float top) {
            return maxX >= left && minX <= right && maxY >= bottom && minY <= top;
        }
    }

    /** Growable primitive buffer; meshes are built once, never in render(). */
    private static final class MeshBuilder {
        private float[] vertices = new float[256];
        private short[] triangles = new short[128];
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
            if ((triangleCount + 3) > triangles.length) {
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
