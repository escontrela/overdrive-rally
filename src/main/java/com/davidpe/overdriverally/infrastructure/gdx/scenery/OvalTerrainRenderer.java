package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.PolygonSpriteBatch;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.Disposable;
import com.davidpe.overdriverally.domain.track.FinishLine;
import com.davidpe.overdriverally.domain.track.OvalTrack;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackSurface;
import java.util.List;
import java.util.Objects;

/**
 * Complete oval terrain renderer: repeating grass, cached asphalt strip with world-space texture
 * coordinates, kerbs ("pianos") on both edges of both curves, and a checkered finish line
 * centered on the domain {@link FinishLine}. Draw order is grass &rarr; asphalt &rarr; kerbs
 * &rarr; finish; a car is drawn afterwards by integration.
 *
 * <p><b>Authoritative geometry.</b> Construct with the single {@link TrackDefinition}
 * (OVE-9); every coordinate, radius, width and the finish-line placement is derived from
 * {@code definition.track()} / {@code definition.finishLine()}; no coordinates are duplicated.
 * A convenience {@link #OvalTerrainRenderer(OvalTrack)} overload derives the finish line with
 * {@link FinishLine#acrossRightStraight(OvalTrack)}.
 *
 * <p><b>Caching.</b> All meshes ({@link TrackMesh}) and all LibGDX resources are created once in
 * the constructor, never in {@link #render(OrthographicCamera)}. Grass uses
 * {@code TextureWrap.Repeat} + {@code TextureFilter.Linear}; asphalt keeps world-space UVs
 * {@code (x / TILE_SIZE, -y / TILE_SIZE)} continuous across segments, straights and closure;
 * kerbs/finish use a shared owned 1x1 white pixel texture with per-vertex colors.
 *
 * <p><b>Ownership.</b> The renderer owns every resource it creates ({@link TerrainTextures},
 * three {@link SpriteBatch}/{@link PolygonSpriteBatch} batches, the solid pixel texture). On
 * partial constructor failure all already-created resources are released before rethrowing;
 * {@link #dispose()} releases everything and is safe to call once. {@code render} must be called
 * outside any other batch begin/end, after {@code camera.update()}, and balances begin/end.
 *
 * <h2>Kerbs</h2>
 * Band radial width {@value #KERB_RADIAL_WIDTH}; on each semicircle, inner edge
 * {@code [innerRadius - KERB, innerRadius]} (=&nbsp;[358,370] for Stage 1) and outer edge
 * {@code [outerRadius, outerRadius + KERB]} (=&nbsp;[530,542]); kerbs never invade
 * {@code innerRadius..outerRadius}; no kerb on straights; ends tangent to curve ends; each 180&deg;
 * arc split into {@code N = max(1, round(PI * edgeRadius / KERB_BLOCK_SIZE))} integer blocks with
 * {@code deltaTheta = PI / N} so the last block closes the arc exactly; adjacent blocks share
 * boundaries; red/white alternation. {@value #KERB_BLOCK_SIZE}-unit blocks (approximate).
 *
 * <h2>Finish</h2>
 * {@value #FINISH_COLUMNS} columns &times; {@value #FINISH_ROWS} rows = 20 cells; cells
 * {@code length/10} across &times; {@code FINISH_DEPTH/2} deep; total width =
 * {@link FinishLine#length()} across; total depth {@value #FINISH_DEPTH}; checkered; centered on
 * {@link FinishLine#center()}; visual depth is renderer-owned, not domain geometry.
 */
public final class OvalTerrainRenderer implements Disposable {

    /** Segments per semicircle for the asphalt and kerb arcs. */
    public static final int ARC_SEGMENTS = 128;
    /** Kerb radial width outside the asphalt edge (shared with {@link TrackSurface}, OVE-19). */
    public static final float KERB_RADIAL_WIDTH = TrackSurface.KERB_WIDTH;
    /** Approximate kerb block size along the arc; exact closure via {@code deltaTheta = PI / N}. */
    public static final float KERB_BLOCK_SIZE = 32f;
    /** Total checkered finish-line depth (along crossing), centered on {@link FinishLine#center()}. */
    public static final float FINISH_DEPTH = 16f;
    /** Checkered finish-line cells across the line. */
    public static final int FINISH_COLUMNS = 10;
    /** Checkered finish-line cells across the depth. */
    public static final int FINISH_ROWS = 2;

    private final TrackMesh asphalt;
    private final List<KerbStrip> kerbs;
    private final TrackMesh finish;

    private final TerrainTextures textures;
    private final SpriteBatch ground;
    private final PolygonSpriteBatch road;
    private final PolygonSpriteBatch solid;
    private final Texture solidPixel;

    private boolean disposed;

    /**
     * Build from the single authoritative {@link TrackDefinition}; kerbs derive from
     * {@code definition.track()}, finish from {@code definition.finishLine()}.
     */
    public OvalTerrainRenderer(TrackDefinition definition) {
        this(Objects.requireNonNull(definition, "definition").track(), definition.finishLine());
    }

    /** Build from a bare {@link OvalTrack}; finish line derived across the right straight. */
    public OvalTerrainRenderer(OvalTrack track) {
        this(Objects.requireNonNull(track, "track"), FinishLine.acrossRightStraight(track));
    }

    private OvalTerrainRenderer(OvalTrack track, FinishLine finishLine) {
        Objects.requireNonNull(track, "track");
        Objects.requireNonNull(finishLine, "finishLine");

        // Pure, GL-free cached geometry first.
        asphalt = OvalTrackGeometry.asphaltMesh(track, ARC_SEGMENTS, TerrainTextures.TILE_SIZE, Color.WHITE_FLOAT_BITS);
        kerbs = List.copyOf(OvalTrackGeometry.kerbStrips(track, KERB_RADIAL_WIDTH, KERB_BLOCK_SIZE));
        finish = OvalTrackGeometry.finishMesh(finishLine, FINISH_DEPTH, FINISH_COLUMNS, FINISH_ROWS);

        // GL resources: robust against partial construction failure.
        TerrainTextures createdTextures = null;
        SpriteBatch createdGround = null;
        PolygonSpriteBatch createdRoad = null;
        PolygonSpriteBatch createdSolid = null;
        Texture createdPixel = null;
        try {
            createdTextures = new TerrainTextures();
            createdGround = new SpriteBatch();
            createdRoad = new PolygonSpriteBatch();
            createdPixel = createSolidPixel();
            createdSolid = new PolygonSpriteBatch();
        } catch (RuntimeException | Error failure) {
            // release every created resource independently; cleanup exceptions are swallowed
            // so the original construction failure is neither masked nor short-circuits cleanup
            disposeQuietly(createdSolid);
            disposeQuietly(createdPixel);
            disposeQuietly(createdRoad);
            disposeQuietly(createdGround);
            disposeQuietly(createdTextures);
            throw failure;
        }
        this.textures = createdTextures;
        this.ground = createdGround;
        this.road = createdRoad;
        this.solid = createdSolid;
        this.solidPixel = createdPixel;
    }

    private static Texture createSolidPixel() {
        Pixmap pixmap = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        try {
            pixmap.setColor(Color.WHITE);
            pixmap.fill();
            Texture texture = new Texture(pixmap);
            // if configuring the just-created texture fails, dispose it, preserving original failure
            try {
                texture.setWrap(Texture.TextureWrap.ClampToEdge, Texture.TextureWrap.ClampToEdge);
                texture.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
                return texture;
            } catch (RuntimeException | Error failure) {
                disposeQuietly(texture);
                throw failure;
            }
        } finally {
            try {
                pixmap.dispose();
            } catch (RuntimeException | Error ignored) {
                /* never mask the original failure / return value */
            }
        }
    }

    /** Call outside other batch begin/end blocks, after camera.update(). Balanced begin/end per batch. */
    public void render(OrthographicCamera camera) {
        Objects.requireNonNull(camera, "camera");
        if (disposed) throw new IllegalStateException("OvalTerrainRenderer already disposed");

        // 1) grass, world-space repeating UVs; conservative bounds cover rotated cameras.
        float halfWidth = camera.viewportWidth * camera.zoom / 2f;
        float halfHeight = camera.viewportHeight * camera.zoom / 2f;
        float extent = (float) Math.hypot(halfWidth, halfHeight);
        float left = camera.position.x - extent;
        float bottom = camera.position.y - extent;
        float size = extent * 2f;
        float tile = TerrainTextures.TILE_SIZE;
        ground.setProjectionMatrix(camera.combined);
        ground.begin();
        try {
            // Inlined world-space UV (u=x/tile, v=-y/tile); no per-frame allocation.
            ground.draw(textures.grass(), left, bottom, size, size,
                    left / tile, -bottom / tile, (left + size) / tile, -(bottom + size) / tile);
        } finally {
            ground.end();
        }

        // 2) asphalt
        road.setProjectionMatrix(camera.combined);
        road.begin();
        try {
            float[] asphaltVertices = asphalt.rawVertices();   // cached; no per-frame allocation
            short[] asphaltTriangles = asphalt.rawTriangles();
            road.draw(textures.asphalt(), asphaltVertices, 0, asphaltVertices.length,
                    asphaltTriangles, 0, asphaltTriangles.length);
        } finally {
            road.end();
        }

        // 3) kerbs then 4) finish (drawn after asphalt; finish never overlaps kerbs)
        solid.setProjectionMatrix(camera.combined);
        solid.begin();
        try {
            for (KerbStrip kerb : kerbs) {
                TrackMesh mesh = kerb.mesh();
                float[] meshVertices = mesh.rawVertices();
                short[] meshTriangles = mesh.rawTriangles();
                solid.draw(solidPixel, meshVertices, 0, meshVertices.length, meshTriangles, 0, meshTriangles.length);
            }
            float[] finishVertices = finish.rawVertices();
            short[] finishTriangles = finish.rawTriangles();
            solid.draw(solidPixel, finishVertices, 0, finishVertices.length, finishTriangles, 0, finishTriangles.length);
        } finally {
            solid.end();
        }
    }

    /**
     * Writes the grass quad world-space UV corners into {@code out} (no allocation), matching the
     * asphalt UV convention {@code (x/tile, -y/tile)} so grass and road stay fixed to the same world
     * when the camera moves. Camera-invariant: the UV is a pure function of world coordinates.
     */
    static void grassUv(float left, float bottom, float size, float tile, float[] out) {
        out[0] = left / tile;
        out[1] = -bottom / tile;
        out[2] = (left + size) / tile;
        out[3] = -(bottom + size) / tile;
    }

    /** Cached asphalt mesh (package-private for inspection/tests). */
    TrackMesh asphaltMesh() { return asphalt; }

    /** Cached kerb strips (package-private for inspection/tests). */
    List<KerbStrip> kerbStrips() { return kerbs; }

    /** Cached finish mesh (package-private for inspection/tests). */
    TrackMesh finishMesh() { return finish; }

    @Override
    public void dispose() {
        if (disposed) return;
        disposed = true;
        RuntimeException first = null;
        first = disposeCollecting(first, solid);
        if (solidPixel != null) {
            try { solidPixel.dispose(); } catch (RuntimeException e) { if (first == null) first = e; }
        }
        first = disposeCollecting(first, road);
        first = disposeCollecting(first, ground);
        try { textures.dispose(); } catch (RuntimeException e) { if (first == null) first = e; }
        if (first != null) throw first;
    }

    private static RuntimeException disposeCollecting(RuntimeException first, Disposable disposable) {
        if (disposable == null) return first;
        try { disposable.dispose(); } catch (RuntimeException e) { return first == null ? e : first; }
        return first;
    }

    private static void disposeQuietly(Disposable disposable) {
        if (disposable == null) return;
        try { disposable.dispose(); } catch (RuntimeException | Error ignored) { /* preserve original failure */ }
    }
}
