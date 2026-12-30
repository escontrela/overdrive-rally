package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.PolygonSpriteBatch;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.Disposable;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackSurface;
import java.util.List;
import java.util.Objects;

/**
 * Practice Track terrain renderer: repeating grass, cached sand runoff bands (OVE-132, drawn
 * immediately after the piano so they can never cover it), cached asphalt band with world-space
 * texture coordinates, red/white curve kerbs plus thin white straight edge lines on both sides,
 * and a checkered finish line centered on the domain finish line. Draw order is grass &rarr;
 * sand &rarr; asphalt &rarr; kerbs/edge lines &rarr; finish; a car is drawn afterwards.
 *
 * <p><b>Authoritative geometry.</b> Construct with the single {@link TrackDefinition}; every
 * coordinate and the finish-line placement derive from {@code definition.track()} /
 * {@code definition.finishLine()}; no coordinates are duplicated. The reusable
 * {@link TerrainMaterial} supplies the grass/asphalt asset paths and tile size, so future circuits
 * can change materials without touching the track domain.
 *
 * <p><b>Caching.</b> All meshes ({@link TrackMesh}) and all LibGDX resources are created once in
 * the constructor, never in {@link #render(OrthographicCamera)}. Grass uses
 * {@code TextureWrap.Repeat} + {@code TextureFilter.Linear}; asphalt keeps world-space UVs
 * {@code (x / tileSize, -y / tileSize)} continuous along the whole loop; kerbs/edge lines/finish
 * use a shared owned 1x1 white pixel texture with per-vertex colors.
 *
 * <p><b>Ownership.</b> The renderer owns every resource it creates ({@link TerrainTextures},
 * three {@link SpriteBatch}/{@link PolygonSpriteBatch} batches, the solid pixel texture). On
 * partial constructor failure all already-created resources are released before rethrowing;
 * {@link #dispose()} releases everything and is safe to call once. {@code render} must be called
 * outside any other batch begin/end, after {@code camera.update()}, and balances begin/end.
 *
 * <h2>Kerbs and straight edge lines</h2>
 * The full-width red/white kerb band is used only on deterministic curve runs. Straights use a
 * thinner continuous white line at the same asphalt edge. Width transitions are resolved at
 * shared block boundaries to avoid gaps, overlaps and isolated segments, including at the
 * finish-line seam.
 *
 * <h2>Finish</h2>
 * {@value #FINISH_COLUMNS} columns &times; {@value #FINISH_ROWS} rows = 20 cells; total width =
 * the finish line length across; total depth {@value #FINISH_DEPTH}; checkered and centered on
 * the domain finish line. Visual depth is renderer-owned, not domain geometry.
 */
public final class PracticeTrackTerrainRenderer implements Disposable {

    /** Segments around the closed centerline for the asphalt band. */
    public static final int ASPHALT_SEGMENTS = 1024;
    /**
     * Capacity in vertices of the two polygon batches. One asphalt draw submits
     * {@code ASPHALT_SEGMENTS * 2 = 2048} vertices, above the LibGDX default of 2000: a single
     * {@code draw(...)} call cannot be split by an internal flush, so the batch must hold it.
     * The largest kerb strip is {@code blocks * 4} vertices (about 2020); sequential kerb draws
     * flush between strips when needed. OVE-72 scales the route uniformly, so the longest kerb
     * strip grows to 5148 vertices: 8192 keeps both bounded with headroom.
     */
    static final int BATCH_VERTICES = 8192;
    /** Kerb band width outside the asphalt edge (shared with {@link TrackSurface}). */
    public static final float KERB_WIDTH = TrackSurface.KERB_WIDTH;
    /** Thinner continuous white line width on straight asphalt edges. */
    public static final float STRAIGHT_EDGE_WIDTH = 3f;
    /** Approximate kerb block size along the loop; exact closure via equal blocks. */
    public static final float KERB_BLOCK_SIZE = 32f;
    /** Total checkered finish-line depth (along crossing), centered on the finish line. */
    public static final float FINISH_DEPTH = 16f;
    /** Checkered finish-line cells across the line. */
    public static final int FINISH_COLUMNS = 10;
    /** Checkered finish-line cells across the depth. */
    public static final int FINISH_ROWS = 2;

    private final TrackMesh asphalt;
    private final List<TrackMesh> asphaltWear;
    private final List<TrackMesh> sand;
    private final List<KerbStrip> kerbs;
    private final TrackMesh finish;
    private final TerrainMaterial material;

    private final TerrainTextures textures;
    private final TerrainCoverRenderer cover;
    private final SpriteBatch ground;
    private final PolygonSpriteBatch road;
    private final PolygonSpriteBatch solid;
    private final Texture solidPixel;

    private boolean disposed;

    /**
     * Builds with the current Practice Track fine material.
     */
    public PracticeTrackTerrainRenderer(TrackDefinition definition) {
        this(definition, TerrainMaterial.forCircuit(definition));
    }

    /**
     * Build from the single authoritative {@link TrackDefinition} and a reusable material config.
     * Kerbs and asphalt derive from {@code definition.track()}, finish from
     * {@code definition.finishLine()}, and textures/UV scale from {@code material}.
     */
    public PracticeTrackTerrainRenderer(TrackDefinition definition, TerrainMaterial material) {
        Objects.requireNonNull(definition, "definition");
        this.material = Objects.requireNonNull(material, "material");
        var track = definition.track();
        var finishLine = definition.finishLine();

        // Pure, GL-free cached geometry first. UV scale comes from the generic material config.
        // The visible sand inner edge tucks under the thinnest piano/edge line so the seam at
        // the kerb outer edge is covered at every sample (sand is drawn before asphalt/kerbs).
        float sandInnerVisual = track.halfWidth() + STRAIGHT_EDGE_WIDTH - 2f;
        sand = List.copyOf(PracticeTrackGeometry.sandMeshes(definition.runoff().sand(),
                material.sandTileSize(), sandInnerVisual, Color.WHITE_FLOAT_BITS));
        int asphaltSegments=Math.max(ASPHALT_SEGMENTS, (int)Math.ceil(track.centerlineLength()/40f));
        asphalt = PracticeTrackGeometry.asphaltMesh(track, asphaltSegments,
                material.tileSize(), Color.WHITE_FLOAT_BITS);
        asphaltWear=TerrainMaterial.RALLY_FINE.asphaltPath().equals(material.asphaltPath())
                ? AsphaltWearMesh.build(track,asphaltSegments) : List.of();
        kerbs = RoadEdgePaint.forCircuit(definition).drawsBoundaries()
                ? List.copyOf(PracticeTrackGeometry.kerbStrips(track, KERB_WIDTH,
                    STRAIGHT_EDGE_WIDTH, KERB_BLOCK_SIZE,definition.sceneryConfiguration().landscape().plainKerbSections()))
                : List.of();
        finish = PracticeTrackGeometry.finishMesh(finishLine, FINISH_DEPTH, FINISH_COLUMNS, FINISH_ROWS);

        // GL resources: robust against partial construction failure.
        TerrainTextures createdTextures = null;
        TerrainCoverRenderer createdCover = null;
        SpriteBatch createdGround = null;
        PolygonSpriteBatch createdRoad = null;
        PolygonSpriteBatch createdSolid = null;
        Texture createdPixel = null;
        try {
            createdTextures = new TerrainTextures(material);
            createdCover = new TerrainCoverRenderer(definition.sceneryConfiguration().landscape().cover());
            createdGround = new SpriteBatch();
            createdRoad = new PolygonSpriteBatch(BATCH_VERTICES);
            createdPixel = createSolidPixel();
            createdSolid = new PolygonSpriteBatch(BATCH_VERTICES);
        } catch (RuntimeException | Error failure) {
            // release every created resource independently; cleanup exceptions are swallowed
            // so the original construction failure is neither masked nor short-circuits cleanup
            disposeQuietly(createdSolid);
            disposeQuietly(createdPixel);
            disposeQuietly(createdRoad);
            disposeQuietly(createdGround);
            disposeQuietly(createdCover);
            disposeQuietly(createdTextures);
            throw failure;
        }
        this.textures = createdTextures;
        this.cover = createdCover;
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
        if (disposed) throw new IllegalStateException("PracticeTrackTerrainRenderer already disposed");

        // 1) grass, world-space repeating UVs; conservative bounds cover rotated cameras.
        float halfWidth = camera.viewportWidth * camera.zoom / 2f;
        float halfHeight = camera.viewportHeight * camera.zoom / 2f;
        float extent = (float) Math.hypot(halfWidth, halfHeight);
        float left = camera.position.x - extent;
        float bottom = camera.position.y - extent;
        float size = extent * 2f;
        float tile = textures.tileSize();
        ground.setProjectionMatrix(camera.combined);
        ground.begin();
        try {
            // World-space UV via the shared scalar helpers (u=x/tile, v=-y/tile); no allocation.
            ground.draw(textures.grass(), left, bottom, size, size,
                    worldU(left, tile), worldV(bottom, tile),
                    worldU(left + size, tile), worldV(bottom + size, tile));
        } finally {
            ground.end();
        }

        // 2) sand runoff bands, then asphalt (same batch; the texture switch flushes internally)
        road.setProjectionMatrix(camera.combined);
        road.begin();
        try {
            cover.render(road,textures,solidPixel,camera,extent);
            for (TrackMesh chunk : sand) {
                float[] sandVertices = chunk.rawVertices();   // cached; no per-frame allocation
                short[] sandTriangles = chunk.rawTriangles();
                road.draw(textures.sand(), sandVertices, 0, sandVertices.length,
                        sandTriangles, 0, sandTriangles.length);
            }
            float[] asphaltVertices = asphalt.rawVertices();   // cached; no per-frame allocation
            short[] asphaltTriangles = asphalt.rawTriangles();
            road.draw(textures.asphalt(), asphaltVertices, 0, asphaltVertices.length,
                    asphaltTriangles, 0, asphaltTriangles.length);
        } finally {
            road.end();
        }

        // 3) diffuse surface wear, curve kerbs / straight edge lines, then finish.
        solid.setProjectionMatrix(camera.combined);
        solid.begin();
        try {
            for (TrackMesh wear:asphaltWear)
                solid.draw(solidPixel,wear.rawVertices(),0,wear.rawVertices().length,
                        wear.rawTriangles(),0,wear.rawTriangles().length);
            cover.renderMarkings(solid,solidPixel,camera,extent);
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

    /** World-space U for the grass (and asphalt) quad: {@code x/tile}. Camera-invariant. */
    static float worldU(float x, float tile) {
        return x / tile;
    }

    /** World-space V for the grass (and asphalt) quad: {@code -y/tile} (decreases as y grows). */
    static float worldV(float y, float tile) {
        return -y / tile;
    }

    /** Cached asphalt mesh (package-private for inspection/tests). */
    TrackMesh asphaltMesh() { return asphalt; }

    /** Cached sand runoff chunks (package-private for inspection/tests). */
    List<TrackMesh> sandMeshes() { return sand; }

    /** Cached kerb strips (package-private for inspection/tests). */
    List<KerbStrip> kerbStrips() { return kerbs; }

    /** Cached finish mesh (package-private for inspection/tests). */
    TrackMesh finishMesh() { return finish; }

    /** Material config actually loaded by this renderer (package-private for inspection/tests). */
    TerrainMaterial material() { return material; }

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
        first = disposeCollecting(first, cover);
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
