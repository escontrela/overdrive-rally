package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.ProgressInterval;
import com.davidpe.overdriverally.domain.track.SandRunoff;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackSurface;
import com.davidpe.overdriverally.infrastructure.gdx.HeadlessGdx;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** OVE-132/135: cached sand meshes, world UVs, clean joints and pit-straight exclusion. */
class SandRunoffMeshTest {

    private static final PracticeTrack TRACK = PracticeTrack.FIRST_CIRCUIT;
    private static final SandRunoff SAND = TrackDefinition.FIRST_CIRCUIT.runoff().sand();
    private static final float TILE = TerrainMaterial.RALLY_FINE.sandTileSize();
    private static final float INNER_VISUAL = TRACK.halfWidth() + 3f - 2f;

    @BeforeAll
    static void install() {
        HeadlessGdx.install();
    }

    @AfterAll
    static void restore() {
        HeadlessGdx.restore();
    }

    private static List<TrackMesh> meshes() {
        return PracticeTrackGeometry.sandMeshes(SAND, TILE, INNER_VISUAL,
                com.badlogic.gdx.graphics.Color.WHITE_FLOAT_BITS);
    }

    @Test
    void meshesAreBoundedNonDegenerateAndWorldUv() {
        List<TrackMesh> meshes = meshes();
        assertTrue(meshes.size() >= 2, "both sides chunked");
        int totalTriangles = 0;
        for (TrackMesh mesh : meshes) {
            assertTrue(mesh.vertexCount() > 0
                    && mesh.vertexCount() <= PracticeTrackGeometry.MAX_SAND_CHUNK_VERTICES);
            totalTriangles += mesh.triangleCount();
            for (int v = 0; v < mesh.vertexCount(); v++) {
                assertEquals(mesh.vertexX(v) / TILE, mesh.u(v), 1e-4f, "world U");
                assertEquals(-mesh.vertexY(v) / TILE, mesh.v(v), 1e-4f, "world V");
            }
            for (int t = 0; t < mesh.triangleCount(); t++) {
                int a = mesh.triangleIndex(t * 3);
                int b = mesh.triangleIndex(t * 3 + 1);
                int c = mesh.triangleIndex(t * 3 + 2);
                float area = Math.abs((mesh.vertexX(b) - mesh.vertexX(a))
                                * (mesh.vertexY(c) - mesh.vertexY(a))
                        - (mesh.vertexY(b) - mesh.vertexY(a))
                                * (mesh.vertexX(c) - mesh.vertexX(a))) * 0.5f;
                assertTrue(area > 0.01f, "no degenerate triangles, area=" + area);
            }
        }
        assertTrue(totalTriangles > 1000, "sand covers the lap: " + totalTriangles);
    }

    @Test
    void noSandGeometryDeepInsideTheReservedStraight() {
        ProgressInterval pit = TrackDefinition.FIRST_CIRCUIT.runoff().pitStraightExclusion();
        float length = TRACK.centerlineLength();
        for (TrackMesh mesh : meshes()) {
            for (int v = 0; v < mesh.vertexCount(); v++) {
                float progress = TRACK.progressAt(mesh.vertexX(v), mesh.vertexY(v));
                if (!pit.contains(progress)) {
                    continue;
                }
                float fromStart = progress - pit.startProgress();
                if (fromStart < 0f) {
                    fromStart += length;
                }
                assertFalse(fromStart > 300f && fromStart < pit.span() - 300f,
                        "no sand vertex deep inside the pit reservation at " + progress);
            }
        }
    }

    @Test
    void outerVerticesMatchTheDomainEdgeAndStayOffAsphalt() {
        TrackSurface surface = new TrackSurface(TRACK, SAND);
        int outerChecked = 0;
        for (TrackMesh mesh : meshes()) {
            for (int v = 0; v < mesh.vertexCount(); v++) {
                float x = mesh.vertexX(v);
                float y = mesh.vertexY(v);
                float lateral = TRACK.lateralDistanceAt(x, y);
                float progress = TRACK.progressAt(x, y);
                float absolute = Math.abs(lateral);
                boolean innerTuck = Math.abs(absolute - INNER_VISUAL) < 2.5f;
                boolean tip = Math.abs(absolute - SAND.innerLateral()) < 2.5f;
                if (innerTuck || tip) {
                    continue;
                }
                float domainOuter = SAND.outerLateralAt(progress,
                        lateral >= 0f ? com.davidpe.overdriverally.domain.track.TrackSide.LEFT_OF_TRAVEL
                                : com.davidpe.overdriverally.domain.track.TrackSide.RIGHT_OF_TRAVEL);
                assertEquals(domainOuter, absolute, 3f,
                        "mesh outer vertex matches domain edge at progress " + progress);
                assertFalse(surface.isAsphaltLike(x, y),
                        "visible sand never on asphalt/kerb at progress " + progress);
                outerChecked++;
            }
        }
        assertTrue(outerChecked > 1000, "checked domain outer vertices: " + outerChecked);
    }

    @Test
    void emptyRunoffBuildsNoMeshesAndRendererLoadsSandTexture() {
        assertTrue(PracticeTrackGeometry.sandMeshes(SandRunoff.empty(TRACK), TILE, INNER_VISUAL,
                com.badlogic.gdx.graphics.Color.WHITE_FLOAT_BITS).isEmpty());
        PracticeTrackTerrainRenderer renderer = new PracticeTrackTerrainRenderer(
                TrackDefinition.FIRST_CIRCUIT);
        try {
            assertFalse(renderer.sandMeshes().isEmpty());
            for (TrackMesh mesh : renderer.sandMeshes()) {
                assertTrue(mesh.vertexCount() <= PracticeTrackGeometry.MAX_SAND_CHUNK_VERTICES);
            }
        } finally {
            renderer.dispose();
        }
        TerrainTextures textures = new TerrainTextures();
        try {
            assertEquals(com.badlogic.gdx.graphics.Texture.TextureFilter.MipMapLinearLinear, textures.asphalt().getMinFilter());
            assertEquals(512, textures.asphalt().getWidth());
            assertEquals(512, textures.sand().getWidth());
            assertEquals(512, textures.sand().getHeight());
            assertEquals(TerrainMaterial.DEFAULT_SAND_TILE_SIZE, textures.sandTileSize(), 0f);
        } finally {
            textures.dispose();
        }
    }
}
