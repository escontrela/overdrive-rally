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
import com.davidpe.overdriverally.domain.track.PitBuilding;
import com.davidpe.overdriverally.domain.track.PitStall;
import com.davidpe.overdriverally.application.garage.TeamLivery;
import com.davidpe.overdriverally.domain.track.PracticeTrackPitStalls;
import com.davidpe.overdriverally.domain.track.PitLaneLayout;
import com.davidpe.overdriverally.domain.track.PitLaneSpeedMarking;
import com.davidpe.overdriverally.domain.track.PitSeparationBlock;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Reusable world-space renderer for a parallel pit lane (OVE-139/OVE-144). It receives only the
 * domain {@link PitLaneLayout} and a reusable {@link TerrainMaterial}, and knows nothing about
 * Practice Track racing rules, the HUD or the session.
 *
 * <p><b>Visual (original design).</b> The circulation lane reuses the circuit asphalt texture
 * with world-space UVs, so it reads as one continuous paved surface joined to the main track at
 * the fork and merge ramps. The pit-stall apron in front of the buildings is a lighter concrete
 * tint with painted white stall outlines and edge lines; separation blocks are low concrete
 * units along the strip between the lane and the main straight; each building module shows a
 * roof slab, an identity colour band, a facade strip and garage doors, with no logos, people or
 * decorative cars. A checkered strip across the lane marks the finish inside the boxes. Every
 * coordinate comes from the same sampled layout the sampler and tracker classify against.
 *
 * <p><b>Resources and caching.</b> All meshes and bounds are built once in the constructor.
 * Drawing culls lane/buildings/markings against the camera rectangle and submits cached chunks
 * only: no texture, mesh, font or array is created in {@code render}. The renderer owns its two
 * {@link PolygonSpriteBatch} batches, the solid pixel texture and its terrain textures, disposes
 * them exactly once, and restores the previous blending state. Draw after the terrain and before
 * the car. An empty layout renders nothing.
 */
public final class PitLaneRenderer implements Disposable {

    static final int BATCH_VERTICES = 8192;
    static final int MAX_CHUNK_VERTICES = 7000;

    private static final float SHADOW = Color.toFloatBits(0.04f, 0.05f, 0.06f, 0.34f);
    private static final float CONCRETE_DARK = Color.toFloatBits(0.55f, 0.56f, 0.57f, 1f);
    private static final float ROOF = Color.toFloatBits(0.82f, 0.83f, 0.82f, 1f);
    private static final float ROOF_LINE = Color.toFloatBits(0.66f, 0.67f, 0.66f, 1f);
    private static final float WALL = Color.toFloatBits(0.88f, 0.88f, 0.85f, 1f);
    private static final float DOOR = Color.toFloatBits(0.22f, 0.26f, 0.32f, 1f);
    private static final float APRON = Color.toFloatBits(0.62f, 0.63f, 0.62f, 1f);
    private static final float LINE_WHITE = Color.toFloatBits(0.95f, 0.95f, 0.94f, 1f);
    static final float PARKING_GUIDE = Color.toFloatBits(0.99f, 0.85f, 0.17f, 1f);
    private static final float STALL_MARK_BORDER = Color.toFloatBits(0.13f, 0.15f, 0.18f, 1f);
    private static final float BLOCK_TOP = Color.toFloatBits(0.74f, 0.75f, 0.74f, 1f);
    private static final float BLOCK_FACE = Color.toFloatBits(0.44f, 0.45f, 0.46f, 1f);
    private static final float CHECK_DARK = Color.toFloatBits(0.08f, 0.08f, 0.09f, 1f);
    private static final float CHECK_LIGHT = Color.toFloatBits(0.96f, 0.96f, 0.95f, 1f);

    /** Original identity palette cycled by {@link PitBuilding#colourSlot()} (domain stores only the slot). */
    private static final float[] PALETTE = {
        Color.toFloatBits(0.10f, 0.45f, 0.50f, 1f),
        Color.toFloatBits(0.75f, 0.30f, 0.15f, 1f),
        Color.toFloatBits(0.16f, 0.27f, 0.62f, 1f),
        Color.toFloatBits(0.80f, 0.60f, 0.15f, 1f),
    };

    private static final float EDGE_LINE_WIDTH = 4f;
    private static final float STALL_LINE_WIDTH = 4f;
    private static final float FINISH_DEPTH_IN_LANE = 16f;

    private final TrackMesh laneBand;
    private final List<TrackMesh> markings;
    private final List<BuildingMesh> buildings;
    private final Aabb solidBounds;
    private final PolygonSpriteBatch roadBatch;
    private final PolygonSpriteBatch solidBatch;
    private final Texture solidPixel;
    private final TerrainTextures textures;
    private final IntBuffer blendState = BufferUtils.newIntBuffer(4);
    private int lastVisibleBuildings;
    private int lastDrawnChunks;
    private boolean disposed;

    public PitLaneRenderer(PitLaneLayout layout) {
        this(layout, TerrainMaterial.RALLY_FINE);
    }

    public PitLaneRenderer(PitLaneLayout layout, TerrainMaterial material) {
        this(layout, material, TeamLivery.ASTRA, TeamLivery.SUBARU);
    }

    public PitLaneRenderer(PitLaneLayout layout, TerrainMaterial material,
            TeamLivery playerLivery, TeamLivery rivalLivery) {
        this(layout, material, playerLivery, rivalLivery, List.of(), List.of());
    }

    public PitLaneRenderer(PitLaneLayout layout, TerrainMaterial material,RoadEdgePaint edgePaint) {
        this(layout, material, TeamLivery.ASTRA, TeamLivery.SUBARU, List.of(), List.of(),edgePaint);
    }

    /** Race bays and team trim share the exact stall ordering from TrackSession. */
    public PitLaneRenderer(PitLaneLayout layout, TerrainMaterial material, TeamLivery playerLivery,
            TeamLivery rivalLivery, List<PitStall> raceStalls, List<TeamLivery> raceLiveries) {
        this(layout,material,playerLivery,rivalLivery,raceStalls,raceLiveries,RoadEdgePaint.CIRCUIT);
    }

    public PitLaneRenderer(PitLaneLayout layout, TerrainMaterial material, TeamLivery playerLivery,
            TeamLivery rivalLivery, List<PitStall> raceStalls, List<TeamLivery> raceLiveries,RoadEdgePaint edgePaint) {
        Objects.requireNonNull(edgePaint,"edgePaint");
        if (raceStalls.size() != raceLiveries.size()) throw new IllegalArgumentException("Race stall colours");
        Objects.requireNonNull(layout, "layout");
        Objects.requireNonNull(material, "material");
        boolean empty = layout.isEmpty();
        this.laneBand = empty ? null : buildLaneBand(layout, material.tileSize());
        MeshChunks markingBuilder = new MeshChunks();
        if (!empty) {
            appendApronAndLines(markingBuilder, layout,edgePaint.drawsBoundaries());
            if (raceStalls.isEmpty()) appendStalls(markingBuilder, layout, playerLivery, rivalLivery);
            else appendStalls(markingBuilder, layout, raceStalls, raceLiveries);
            appendFinishStripes(markingBuilder, layout);
            layout.speedMarking().ifPresent(marking -> appendSpeedMarking(markingBuilder, marking));
            for (PitSeparationBlock block : layout.separationBlocks()) {
                appendBlock(markingBuilder, layout, block);
            }
        }
        markingBuilder.flush();
        this.markings = markingBuilder.chunks();
        List<BuildingMesh> built = new ArrayList<>();
        for (PitBuilding building : layout.buildings()) {
            float trim = PALETTE[Math.floorMod(building.colourSlot(), PALETTE.length)];
            int raceIndex = layout.buildings().indexOf(building);
            if (!raceStalls.isEmpty() && raceIndex < raceLiveries.size()) trim = packedLivery(raceLiveries.get(raceIndex));
            else if (building.equals(PracticeTrackPitStalls.buildingFor(layout, PitStall.Marking.PLAYER)))
                trim = packedLivery(playerLivery);
            else if (building.equals(PracticeTrackPitStalls.buildingFor(layout, PitStall.Marking.RIVAL)))
                trim = packedLivery(rivalLivery);
            built.add(buildBuilding(layout, building, trim));
        }
        this.buildings = List.copyOf(built);
        this.solidBounds = solidBoundsOf(layout);

        PolygonSpriteBatch createdRoad = null;
        PolygonSpriteBatch createdSolid = null;
        Texture createdPixel = null;
        TerrainTextures createdTextures = null;
        try {
            createdRoad = new PolygonSpriteBatch(BATCH_VERTICES);
            createdSolid = new PolygonSpriteBatch(BATCH_VERTICES);
            createdPixel = createSolidPixel();
            if (!empty) {
                createdTextures = new TerrainTextures(material);
            }
        } catch (RuntimeException | Error failure) {
            disposeQuietly(createdRoad);
            disposeQuietly(createdSolid);
            disposeQuietly(createdPixel);
            disposeQuietly(createdTextures);
            throw failure;
        }
        this.roadBatch = createdRoad;
        this.solidBatch = createdSolid;
        this.solidPixel = createdPixel;
        this.textures = createdTextures;
        this.roadBatch.setColor(Color.WHITE);
        this.solidBatch.setColor(Color.WHITE);
    }

    public int buildingCount() {
        return buildings.size();
    }

    int cachedChunkCount() {
        int total = markings.size();
        for (BuildingMesh building : buildings) {
            total += building.chunks().size();
        }
        return total + (laneBand == null ? 0 : 1);
    }

    int cachedVertexCount() {
        int total = laneBand == null ? 0 : laneBand.vertexCount();
        for (TrackMesh chunk : markings) {
            total += chunk.vertexCount();
        }
        for (BuildingMesh building : buildings) {
            for (TrackMesh chunk : building.chunks()) {
                total += chunk.vertexCount();
            }
        }
        return total;
    }

    int laneBandVertexCount() {
        return laneBand == null ? 0 : laneBand.vertexCount();
    }

    int visibleBuildingCount() {
        return lastVisibleBuildings;
    }

    int drawnChunkCount() {
        return lastDrawnChunks;
    }

    List<Aabb> buildingBounds() {
        List<Aabb> result = new ArrayList<>(buildings.size());
        for (BuildingMesh building : buildings) {
            result.add(building.bounds());
        }
        return List.copyOf(result);
    }

    List<TrackMesh> cachedMarkingMeshes() { return markings; }

    List<TrackMesh> cachedMeshes() {
        List<TrackMesh> result = new ArrayList<>();
        if (laneBand != null) {
            result.add(laneBand);
        }
        result.addAll(markings);
        for (BuildingMesh building : buildings) {
            result.addAll(building.chunks());
        }
        return List.copyOf(result);
    }

    public void render(OrthographicCamera camera) {
        Objects.requireNonNull(camera, "camera");
        if (disposed) {
            throw new IllegalStateException("PitLaneRenderer already disposed");
        }
        if (laneBand == null) {
            return;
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
        try {
            roadBatch.setProjectionMatrix(camera.combined);
            roadBatch.begin();
            try {
                float[] vertices = laneBand.rawVertices();
                short[] triangles = laneBand.rawTriangles();
                roadBatch.draw(textures.asphalt(), vertices, 0, vertices.length,
                        triangles, 0, triangles.length);
                drawn++;
            } finally {
                roadBatch.end();
            }
            solidBatch.setProjectionMatrix(camera.combined);
            solidBatch.begin();
            try {
                if (intersects(solidBounds, left, bottom, right, top)) {
                    for (TrackMesh chunk : markings) {
                        float[] vertices = chunk.rawVertices();
                        short[] triangles = chunk.rawTriangles();
                        solidBatch.draw(solidPixel, vertices, 0, vertices.length,
                                triangles, 0, triangles.length);
                        drawn++;
                    }
                }
                for (BuildingMesh building : buildings) {
                    if (!intersects(building.bounds(), left, bottom, right, top)) {
                        continue;
                    }
                    visible++;
                    for (TrackMesh chunk : building.chunks()) {
                        float[] vertices = chunk.rawVertices();
                        short[] triangles = chunk.rawTriangles();
                        solidBatch.draw(solidPixel, vertices, 0, vertices.length,
                                triangles, 0, triangles.length);
                        drawn++;
                    }
                }
            } finally {
                solidBatch.end();
            }
        } finally {
            lastVisibleBuildings = visible;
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
        first = disposeCollecting(first, roadBatch);
        first = disposeCollecting(first, solidBatch);
        first = disposeCollecting(first, solidPixel);
        first = disposeCollecting(first, textures);
        if (first != null) {
            throw first;
        }
    }

    private int readGlInteger(int name) {
        blendState.clear();
        com.badlogic.gdx.Gdx.gl.glGetIntegerv(name, blendState);
        return blendState.get(0);
    }

    private static boolean intersects(Aabb bounds, float left, float bottom, float right,
            float top) {
        return bounds.maxX() >= left && bounds.minX() <= right
                && bounds.maxY() >= bottom && bounds.minY() <= top;
    }

    private static RuntimeException disposeCollecting(RuntimeException first,
            Disposable disposable) {
        if (disposable == null) {
            return first;
        }
        try {
            disposable.dispose();
        } catch (RuntimeException failure) {
            return first == null ? failure : first;
        }
        return first;
    }

    private static void disposeQuietly(Disposable disposable) {
        if (disposable == null) {
            return;
        }
        try {
            disposable.dispose();
        } catch (RuntimeException | Error ignored) {
            /* preserve original failure */
        }
    }

    // ------------------------------------------------------------------ geometry construction

    /** World point at a sample for an absolute signed lateral (main-centreline frame). */
    private static float samplePointX(PitLaneLayout layout, int index, float lateral) {
        float leftX = -layout.tangentYAt(index);
        return layout.centreXAt(index) + leftX * (lateral - layout.centreLateralAtSample(index));
    }

    private static float samplePointY(PitLaneLayout layout, int index, float lateral) {
        float leftY = layout.tangentXAt(index);
        return layout.centreYAt(index) + leftY * (lateral - layout.centreLateralAtSample(index));
    }

    /** Textured circulation+apron band strip following the sampled pit centreline. */
    private static TrackMesh buildLaneBand(PitLaneLayout layout, float tileSize) {
        int samples = layout.sampleCount();
        float white = Color.WHITE_FLOAT_BITS;
        float[] vertices = new float[samples * 2 * TrackMesh.FLOATS_PER_VERTEX];
        short[] triangles = new short[Math.max(0, samples - 1) * 6];
        for (int i = 0; i < samples; i++) {
            float toward = layout.edgeLateralAtSample(i, true);
            float away = layout.edgeLateralAtSample(i, false);
            float x0 = samplePointX(layout, i, toward);
            float y0 = samplePointY(layout, i, toward);
            float x1 = samplePointX(layout, i, away);
            float y1 = samplePointY(layout, i, away);
            int base = i * 2 * TrackMesh.FLOATS_PER_VERTEX;
            vertices[base] = x0;
            vertices[base + 1] = y0;
            vertices[base + 2] = white;
            vertices[base + 3] = x0 / tileSize;
            vertices[base + 4] = -y0 / tileSize;
            vertices[base + 5] = x1;
            vertices[base + 6] = y1;
            vertices[base + 7] = white;
            vertices[base + 8] = x1 / tileSize;
            vertices[base + 9] = -y1 / tileSize;
            if (i + 1 < samples) {
                int t = i * 6;
                int a = i * 2;
                triangles[t] = (short) a;
                triangles[t + 1] = (short) (a + 1);
                triangles[t + 2] = (short) (a + 2);
                triangles[t + 3] = (short) (a + 1);
                triangles[t + 4] = (short) (a + 3);
                triangles[t + 5] = (short) (a + 2);
            }
        }
        return new TrackMesh(vertices, triangles);
    }

    /** Apron concrete tint plus continuous edge lines along both band boundaries. */
    private static void appendApronAndLines(MeshChunks out, PitLaneLayout layout,boolean drawBoundaries) {
        float side = layout.config().sideSign();
        int samples = layout.sampleCount();
        for (int i = 0; i + 1 < samples; i++) {
            // Circulation/apron boundary from the layout: it tapers to the away edge at the
            // fork/merge anchors, so the apron tint narrows to zero there instead of ending
            // in a square slab (OVE-144 seam).
            float circ0 = layout.circulationLateralAtSample(i);
            float circ1 = layout.circulationLateralAtSample(i + 1);
            float away0 = layout.edgeLateralAtSample(i, false);
            float away1 = layout.edgeLateralAtSample(i + 1, false);
            // Apron tint (circulation outer edge -> building front edge).
            out.addQuad(samplePointX(layout, i, circ0), samplePointY(layout, i, circ0),
                    samplePointX(layout, i, away0), samplePointY(layout, i, away0),
                    samplePointX(layout, i + 1, away1), samplePointY(layout, i + 1, away1),
                    samplePointX(layout, i + 1, circ1), samplePointY(layout, i + 1, circ1), APRON);
            // Edge lines, both painted just inside their paved edge: toward-main boundary
            // (inset toward the lane interior) and circulation/apron boundary (inset into
            // the apron). Inside-only insets keep both lines flush with the band at the
            // anchors, with no tick protruding past the main-track cross-section.
            if(drawBoundaries){
                appendEdgeStrip(out, layout, i, layout.edgeLateralAtSample(i, true),
                        layout.edgeLateralAtSample(i + 1, true), side * EDGE_LINE_WIDTH);
                appendEdgeStrip(out, layout, i, circ0, circ1, side * EDGE_LINE_WIDTH);
            }
        }
    }

    private static void appendEdgeStrip(MeshChunks out, PitLaneLayout layout, int index,
            float lateral0, float lateral1, float inset) {
        float next0 = lateral0 + inset;
        float next1 = lateral1 + inset;
        out.addQuad(samplePointX(layout, index, lateral0), samplePointY(layout, index, lateral0),
                samplePointX(layout, index, next0), samplePointY(layout, index, next0),
                samplePointX(layout, index + 1, next1), samplePointY(layout, index + 1, next1),
                samplePointX(layout, index + 1, lateral1),
                samplePointY(layout, index + 1, lateral1), LINE_WHITE);
    }

    /** Paint only the two serviceable bays, from the same geometry the service logic accepts. */
    private static void appendStalls(MeshChunks out, PitLaneLayout layout,
            TeamLivery playerLivery, TeamLivery rivalLivery) {
        var stalls = PracticeTrackPitStalls.create(layout.track(), layout);
        appendStalls(out, layout, stalls, stalls.stream().map(stall -> stall.marking() == PitStall.Marking.PLAYER
            ? playerLivery : rivalLivery).toList());
    }
    private static void appendStalls(MeshChunks out, PitLaneLayout layout,
            List<PitStall> stalls,List<TeamLivery> liveries) {
        for (int i=0;i<stalls.size();i++) {
            PitStall stall = stalls.get(i);
            float[] frame = frameOf(stall.position().x(), stall.position().y(),
                    stall.headingDegrees());
            float along0 = -stall.halfLength();
            float along1 = stall.halfLength();
            float depth0 = -stall.halfWidth();
            float depth1 = stall.halfWidth();
            float w = STALL_LINE_WIDTH;
            float accent = packedLivery(liveries.get(i));
            // Four exact boundary strips plus a short role accent on the circulation-side edge.
            addLocalQuad(out, stall.position().x(), stall.position().y(), frame, along0, depth0,
                    along1, depth0 + w, LINE_WHITE);
            addLocalQuad(out, stall.position().x(), stall.position().y(), frame, along0,
                    depth1 - w, along1, depth1, LINE_WHITE);
            addLocalQuad(out, stall.position().x(), stall.position().y(), frame, along0, depth0,
                    along0 + w, depth1, LINE_WHITE);
            addLocalQuad(out, stall.position().x(), stall.position().y(), frame, along1 - w,
                    depth0, along1, depth1, LINE_WHITE);
            // A contrasting inset behind the team stripe keeps even white/black cars legible
            // against the apron without changing the white physical acceptance boundary.
            float accentLength = 70f;
            float accentAlong = (along0 + along1) / 2f - accentLength / 2f;
            float accentDepth = stall.apronSideSign() > 0f ? depth0 + w : depth1 - 4f * w;
            addLocalQuad(out, stall.position().x(), stall.position().y(), frame, accentAlong,
                    accentDepth, accentAlong + accentLength, accentDepth + 3f * w, STALL_MARK_BORDER);
            addLocalQuad(out, stall.position().x(), stall.position().y(), frame, accentAlong + w,
                    accentDepth + w * 0.5f, accentAlong + accentLength - w,
                    accentDepth + 2.5f * w, accent);
            appendParkingGuide(out, layout, stall, frame);
        }
    }

    /** Four painted corners frame a nominal car pose, without changing service acceptance. */
    private static void appendParkingGuide(MeshChunks out, PitLaneLayout layout, PitStall stall, float[] frame) {
        TrackPoint centre = parkingGuideCentre(layout, stall, frame);
        if (centre == null) return;
        float cx = centre.x(), cy = centre.y();
        // The 84 x 52 guide leaves a visible margin around the 64 x 34 car.
        for (int alongSign : new int[]{-1, 1}) {
            for (int depthSign : new int[]{-1, 1}) {
                float a = alongSign * 42f, d = depthSign * 26f;
                // Underpaint both legs before either yellow fill so the joint stays continuous.
                appendGuideRect(out, cx, cy, frame, a, d, a - alongSign * 15f, d - depthSign * 5f,
                        1f, STALL_MARK_BORDER);
                appendGuideRect(out, cx, cy, frame, a, d, a - alongSign * 5f, d - depthSign * 15f,
                        1f, STALL_MARK_BORDER);
                appendGuideRect(out, cx, cy, frame, a, d, a - alongSign * 15f, d - depthSign * 5f,
                        0f, PARKING_GUIDE);
                appendGuideRect(out, cx, cy, frame, a, d, a - alongSign * 5f, d - depthSign * 15f,
                        0f, PARKING_GUIDE);
            }
        }
    }

    /** Centre the guide on the closest fully paved pose, including at a tapered box apron. */
    private static TrackPoint parkingGuideCentre(PitLaneLayout layout, PitStall stall, float[] frame) {
        if (stall.halfLength() < 58f || stall.halfWidth() < 42f) return null;
        if (guideEnvelopeIsPaved(layout, stall.position().x(), stall.position().y(), frame))
            return stall.position();
        TrackPoint best = null;
        float bestDistance = Float.POSITIVE_INFINITY;
        // Leave sixteen extra world units around the painted corners. Search only inside the
        // existing acceptance rectangle; this is static paint placement, never a parking rule.
        float alongLimit = stall.halfLength() - 58f;
        float depthLimit = stall.halfWidth() - 42f;
        for (int a = -(int)(alongLimit / 4f) * 4; a <= alongLimit; a += 4) {
            for (int d = -(int)(depthLimit / 4f) * 4; d <= depthLimit; d += 4) {
                float distance = a * a + d * d;
                if (distance >= bestDistance) continue;
                float cx = stall.position().x() + frame[0] * a + frame[2] * d;
                float cy = stall.position().y() + frame[1] * a + frame[3] * d;
                if (!guideEnvelopeIsPaved(layout, cx, cy, frame)) continue;
                best = new TrackPoint(cx, cy);
                bestDistance = distance;
            }
        }
        return best;
    }

    private static boolean guideEnvelopeIsPaved(PitLaneLayout layout, float cx, float cy, float[] frame) {
        for (float a : new float[]{-58f, 0f, 58f}) {
            for (float d : new float[]{-42f, 0f, 42f}) {
                if (!layout.isDrivable(cx + frame[0] * a + frame[2] * d,
                                      cy + frame[1] * a + frame[3] * d)) return false;
            }
        }
        return true;
    }

    private static void appendGuideRect(MeshChunks out, float cx, float cy, float[] frame,
            float a0, float d0, float a1, float d1, float border, float color) {
        addLocalQuad(out, cx, cy, frame, Math.min(a0, a1) - border, Math.min(d0, d1) - border,
                Math.max(a0, a1) + border, Math.max(d0, d1) + border, color);
    }

    static float packedLivery(TeamLivery livery) {
        int rgb = livery.rgb();
        return Color.toFloatBits((rgb >>> 16) & 255, (rgb >>> 8) & 255, rgb & 255, 255);
    }

    /** Red/white circular road sign and its entry line; cached once with the other paint meshes. */
    private static void appendSpeedMarking(MeshChunks out, PitLaneSpeedMarking sign) {
        TrackPoint a = sign.lineStart(), b = sign.lineEnd(), t = sign.tangent();
        float dx = t.x() * 3f, dy = t.y() * 3f;
        out.addQuad(a.x()-dx, a.y()-dy, a.x()+dx, a.y()+dy,
                b.x()+dx, b.y()+dy, b.x()-dx, b.y()-dy, LINE_WHITE);
        float cx = sign.signCenter().x(), cy = sign.signCenter().y(), radius = sign.radius();
        float red = Color.toFloatBits(.76f, .09f, .11f, 1f);
        appendDisc(out, cx, cy, radius, red);
        appendDisc(out, cx, cy, radius * .82f, CHECK_LIGHT);
        // North-up digits stay readable in the game's fixed overhead camera, at any pit heading.
        String digits = Integer.toString(sign.limitKmh());
        float unit = Math.min(radius * .175f, radius * 1.42f / (4 * digits.length() - 1));
        float left = cx - (4 * digits.length() - 1) * unit / 2f;
        float top = cy + 2.5f * unit;
        for (int k = 0; k < digits.length(); k++) {
            String[] glyph = SPEED_DIGITS[digits.charAt(k) - '0'];
            for (int row = 0; row < 5; row++) for (int col = 0; col < 3; col++) {
                if (glyph[row].charAt(col) != '1') continue;
                float x = left + (k * 4 + col) * unit, y = top - row * unit;
                out.addQuad(x, y, x + unit, y, x + unit, y - unit, x, y - unit, CHECK_DARK);
            }
        }
    }

    private static final String[][] SPEED_DIGITS = {
        {"111","101","101","101","111"}, {"010","110","010","010","111"},
        {"111","001","111","100","111"}, {"111","001","111","001","111"},
        {"101","101","111","001","001"}, {"111","100","111","001","111"},
        {"111","100","111","101","111"}, {"111","001","010","010","010"},
        {"111","101","111","101","111"}, {"111","101","111","001","111"}
    };

    private static void appendDisc(MeshChunks out, float cx, float cy, float radius, float color) {
        for (int i = 0; i < 48; i++) {
            double a = 2 * Math.PI * i / 48, b = 2 * Math.PI * (i + 1) / 48;
            float x1 = cx + radius * (float)Math.cos(a), y1 = cy + radius * (float)Math.sin(a);
            float x2 = cx + radius * (float)Math.cos(b), y2 = cy + radius * (float)Math.sin(b);
            out.addQuad(cx, cy, x1, y1, x2, y2, cx, cy, color);
        }
    }

    /** Checkered finish strip across the pit band at canonical progress 0. */
    private static void appendFinishStripes(MeshChunks out, PitLaneLayout layout) {
        int index = sampleNearFinish(layout);
        float toward = layout.edgeLateralAtSample(index, true);
        float away = layout.edgeLateralAtSample(index, false);
        float low = Math.min(toward, away);
        float high = Math.max(toward, away);
        TrackPoint tangent = new TrackPoint(layout.tangentXAt(index), layout.tangentYAt(index));
        int columns = 8;
        int rows = 2;
        float cell = (high - low) / columns;
        float halfDepth = FINISH_DEPTH_IN_LANE / 2f;
        for (int row = 0; row < rows; row++) {
            float along0 = -halfDepth + row * (FINISH_DEPTH_IN_LANE / rows);
            float along1 = along0 + FINISH_DEPTH_IN_LANE / rows;
            for (int column = 0; column < columns; column++) {
                float lat0 = low + column * cell;
                float lat1 = lat0 + cell;
                float colour = (column + row) % 2 == 0 ? CHECK_LIGHT : CHECK_DARK;
                float x0 = samplePointX(layout, index, lat0) + tangent.x() * along0;
                float y0 = samplePointY(layout, index, lat0) + tangent.y() * along0;
                float x1 = samplePointX(layout, index, lat1) + tangent.x() * along0;
                float y1 = samplePointY(layout, index, lat1) + tangent.y() * along0;
                float x2 = samplePointX(layout, index, lat1) + tangent.x() * along1;
                float y2 = samplePointY(layout, index, lat1) + tangent.y() * along1;
                float x3 = samplePointX(layout, index, lat0) + tangent.x() * along1;
                float y3 = samplePointY(layout, index, lat0) + tangent.y() * along1;
                out.addQuad(x0, y0, x1, y1, x2, y2, x3, y3, colour);
            }
        }
    }

    private static int sampleNearFinish(PitLaneLayout layout) {
        float length = layout.track().centerlineLength();
        int best = 0;
        float bestDistance = Float.MAX_VALUE;
        for (int i = 0; i < layout.sampleCount(); i++) {
            float distance = Math.abs(layout.canonicalAtSample(i));
            distance = Math.min(distance, length - distance);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = i;
            }
        }
        return best;
    }

    private static void appendBlock(MeshChunks out, PitLaneLayout layout,
            PitSeparationBlock block) {
        float[] frame = frameOf(block.centerX(), block.centerY(), block.headingDegrees());
        float frontSign = frontSignTowardsMain(layout, block.centerX(), block.centerY(),
                block.progress(), frame);
        float halfLength = block.lengthAlong() / 2f;
        float halfThick = block.thicknessAcross() / 2f;
        // Shadow, top face, and a darker face strip on the main-track side.
        addOffsetQuad(out, block.centerX(), block.centerY(), frame, -halfLength, -halfThick,
                halfLength, halfThick, 3f, -3f, SHADOW);
        addLocalQuad(out, block.centerX(), block.centerY(), frame, -halfLength, -halfThick,
                halfLength, halfThick, BLOCK_TOP);
        float faceInner = frontSign * (halfThick - 5f);
        float faceOuter = frontSign * halfThick;
        addLocalQuad(out, block.centerX(), block.centerY(), frame, -halfLength,
                Math.min(faceInner, faceOuter), halfLength, Math.max(faceInner, faceOuter),
                BLOCK_FACE);
    }

    private static BuildingMesh buildBuilding(PitLaneLayout layout, PitBuilding building, float trim) {
        MeshChunks mesh = new MeshChunks();
        float[] frame = frameOf(building.centerX(), building.centerY(),
                building.headingDegrees());
        float frontSign = frontSignTowardsMain(layout, building.centerX(), building.centerY(),
                building.progress(), frame);
        float halfWidth = building.widthAlong() / 2f;
        float halfDepth = building.depthAcross() / 2f;
        float cx = building.centerX();
        float cy = building.centerY();
        // Shadow and base plate.
        addOffsetQuad(mesh, cx, cy, frame, -halfWidth, -halfDepth, halfWidth, halfDepth, 4f, -4f,
                SHADOW);
        addLocalQuad(mesh, cx, cy, frame, -halfWidth, -halfDepth, halfWidth, halfDepth,
                CONCRETE_DARK);
        // Roof slab.
        addLocalQuad(mesh, cx, cy, frame, -halfWidth + 5f, -halfDepth + 5f, halfWidth - 5f,
                halfDepth - 5f, ROOF);
        // Roof seams.
        for (float seam : new float[] {-halfWidth / 3f, halfWidth / 3f}) {
            addLocalQuad(mesh, cx, cy, frame, seam - 1f, -halfDepth + 5f, seam + 1f,
                    halfDepth - 5f, ROOF_LINE);
        }
        float front = frontSign * halfDepth;
        // Identity colour band along the front, then the light facade strip.
        float bandBack = front - frontSign * 26f;
        addLocalQuad(mesh, cx, cy, frame, -halfWidth + 5f, Math.min(front, bandBack),
                halfWidth - 5f, Math.max(front, bandBack),
                trim);
        float facadeBack = bandBack - frontSign * 14f;
        addLocalQuad(mesh, cx, cy, frame, -halfWidth + 5f, Math.min(bandBack, facadeBack),
                halfWidth - 5f, Math.max(bandBack, facadeBack), WALL);
        // Three garage doors on the facade line.
        float doorWidth = (building.widthAlong() - 30f) / 3f;
        for (int door = 0; door < 3; door++) {
            float doorAlong0 = -halfWidth + 15f + door * doorWidth;
            float doorAlong1 = doorAlong0 + doorWidth;
            float doorBack = front - frontSign * 20f;
            addLocalQuad(mesh, cx, cy, frame, doorAlong0, Math.min(front, doorBack), doorAlong1,
                    Math.max(front, doorBack), DOOR);
            // Light lintel above each door.
            float lintel0 = doorBack;
            float lintel1 = doorBack - frontSign * 3f;
            addLocalQuad(mesh, cx, cy, frame, doorAlong0, Math.min(lintel0, lintel1), doorAlong1,
                    Math.max(lintel0, lintel1), WALL);
        }
        // Rear wall strip.
        float rear = -frontSign * halfDepth;
        float rearInner = rear + frontSign * 8f;
        addLocalQuad(mesh, cx, cy, frame, -halfWidth, Math.min(rear, rearInner), halfWidth,
                Math.max(rear, rearInner), WALL);
        // End caps.
        addLocalQuad(mesh, cx, cy, frame, -halfWidth, -halfDepth, -halfWidth + 4f, halfDepth,
                WALL);
        addLocalQuad(mesh, cx, cy, frame, halfWidth - 4f, -halfDepth, halfWidth, halfDepth, WALL);
        mesh.flush();
        return new BuildingMesh(building.id(), building.bounds().expanded(6f), mesh.chunks());
    }

    /** Axis frame (alongX, alongY, rightX, rightY) for a heading in degrees. */
    private static float[] frameOf(float centerX, float centerY, float headingDegrees) {
        double radians = Math.toRadians(headingDegrees);
        return new float[] {
            (float) Math.sin(radians), (float) Math.cos(radians),
            (float) Math.cos(radians), (float) -Math.sin(radians)
        };
    }

    /** Sign (+1/−1) of the right-axis direction pointing from the structure toward the main track. */
    private static float frontSignTowardsMain(PitLaneLayout layout, float centerX, float centerY,
            float progress, float[] frame) {
        TrackPoint mainCentre = layout.track().pointAt(progress);
        float toMainX = mainCentre.x() - centerX;
        float toMainY = mainCentre.y() - centerY;
        float dot = toMainX * frame[2] + toMainY * frame[3];
        return dot >= 0f ? 1f : -1f;
    }

    private static void addLocalQuad(MeshChunks out, PitBuilding building, float[] frame,
            float minAlong, float minDepth, float maxAlong, float maxDepth, float color) {
        addLocalQuad(out, building.centerX(), building.centerY(), frame, minAlong, minDepth,
                maxAlong, maxDepth, color);
    }

    private static void addLocalQuad(MeshChunks out, float centerX, float centerY, float[] frame,
            float minAlong, float minDepth, float maxAlong, float maxDepth, float color) {
        float x0 = centerX + frame[0] * minAlong + frame[2] * minDepth;
        float y0 = centerY + frame[1] * minAlong + frame[3] * minDepth;
        float x1 = centerX + frame[0] * maxAlong + frame[2] * minDepth;
        float y1 = centerY + frame[1] * maxAlong + frame[3] * minDepth;
        float x2 = centerX + frame[0] * maxAlong + frame[2] * maxDepth;
        float y2 = centerY + frame[1] * maxAlong + frame[3] * maxDepth;
        float x3 = centerX + frame[0] * minAlong + frame[2] * maxDepth;
        float y3 = centerY + frame[1] * minAlong + frame[3] * maxDepth;
        out.addQuad(x0, y0, x1, y1, x2, y2, x3, y3, color);
    }

    private static void addOffsetQuad(MeshChunks out, float centerX, float centerY, float[] frame,
            float minAlong, float minDepth, float maxAlong, float maxDepth, float offsetX,
            float offsetY, float color) {
        float x0 = centerX + offsetX + frame[0] * minAlong + frame[2] * minDepth;
        float y0 = centerY + offsetY + frame[1] * minAlong + frame[3] * minDepth;
        float x1 = centerX + offsetX + frame[0] * maxAlong + frame[2] * minDepth;
        float y1 = centerY + offsetY + frame[1] * maxAlong + frame[3] * minDepth;
        float x2 = centerX + offsetX + frame[0] * maxAlong + frame[2] * maxDepth;
        float y2 = centerY + offsetY + frame[1] * maxAlong + frame[3] * maxDepth;
        float x3 = centerX + offsetX + frame[0] * minAlong + frame[2] * maxDepth;
        float y3 = centerY + offsetY + frame[1] * minAlong + frame[3] * maxDepth;
        out.addQuad(x0, y0, x1, y1, x2, y2, x3, y3, color);
    }

    private static Aabb solidBoundsOf(PitLaneLayout layout) {
        if (layout.isEmpty() || layout.sampleCount() == 0) {
            return new Aabb(0f, 0f, 0f, 0f);
        }
        float minX = Float.MAX_VALUE;
        float minY = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE;
        float maxY = -Float.MAX_VALUE;
        for (int i = 0; i < layout.sampleCount(); i++) {
            for (boolean towardMain : new boolean[] {true, false}) {
                float lateral = layout.edgeLateralAtSample(i, towardMain);
                float x = samplePointX(layout, i, lateral);
                float y = samplePointY(layout, i, lateral);
                minX = Math.min(minX, x);
                minY = Math.min(minY, y);
                maxX = Math.max(maxX, x);
                maxY = Math.max(maxY, y);
            }
        }
        for (PitSeparationBlock block : layout.separationBlocks()) {
            Aabb bounds = block.bounds();
            minX = Math.min(minX, bounds.minX());
            minY = Math.min(minY, bounds.minY());
            maxX = Math.max(maxX, bounds.maxX());
            maxY = Math.max(maxY, bounds.maxY());
        }
        return new Aabb(minX, minY, maxX, maxY);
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

    private record BuildingMesh(String id, Aabb bounds, List<TrackMesh> chunks) {
        BuildingMesh {
            chunks = List.copyOf(chunks);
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
                triangles = java.util.Arrays.copyOf(triangles, triangleCount * 2);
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
