package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.graphics.OrthographicCamera;
import com.davidpe.overdriverally.domain.collision.Aabb;
import com.davidpe.overdriverally.domain.track.Grandstand;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.infrastructure.gdx.HeadlessGdx;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** OVE-97: cached reusable grandstand meshes, culling, batch limits and lifecycle. */
class GrandstandRendererTest {

    @BeforeAll
    static void install() {
        HeadlessGdx.install();
    }

    @AfterAll
    static void restore() {
        HeadlessGdx.restore();
    }

    @Test
    void cachesAllStandGeometryInBoundedChunks() {
        List<Grandstand> stands = TrackDefinition.FIRST_CIRCUIT.grandstands();
        GrandstandRenderer renderer = new GrandstandRenderer(stands);
        try {
            assertEquals(stands.size(), renderer.standCount());
            assertTrue(renderer.cachedChunkCount() >= stands.size());
            assertTrue(renderer.cachedVertexCount() > stands.size() * 100,
                    "rows, seats, aisles and borders are cached");
            for (TrackMesh mesh : renderer.cachedMeshes()) {
                assertTrue(mesh.vertexCount() > 0);
                assertTrue(mesh.vertexCount() <= GrandstandRenderer.MAX_CHUNK_VERTICES,
                        "each draw stays safely inside the owned PolygonSpriteBatch");
                assertTrue(mesh.triangleCount() > 0);
            }
        } finally {
            renderer.dispose();
        }
    }

    @Test
    void cullsByStandBoundsAndDrawsCachedChunks() {
        GrandstandRenderer renderer = new GrandstandRenderer(
                TrackDefinition.FIRST_CIRCUIT.grandstands());
        try {
            OrthographicCamera camera = new OrthographicCamera();
            camera.setToOrtho(false, 800f, 600f);
            Aabb first = renderer.standBounds().get(0);
            camera.position.set(first.centerX(), first.centerY(), 0f);
            camera.update();
            renderer.render(camera);
            assertTrue(renderer.visibleStandCount() >= 1);
            assertTrue(renderer.drawnChunkCount() >= 1);

            camera.position.set(1_000_000f, 1_000_000f, 0f);
            camera.update();
            renderer.render(camera);
            assertEquals(0, renderer.visibleStandCount());
            assertEquals(0, renderer.drawnChunkCount());
        } finally {
            renderer.dispose();
        }
    }

    @Test
    void disposeIsIdempotentAndRenderAfterDisposeFails() {
        GrandstandRenderer renderer = new GrandstandRenderer(
                TrackDefinition.FIRST_CIRCUIT.grandstands());
        OrthographicCamera camera = new OrthographicCamera();
        camera.setToOrtho(false, 800f, 600f);
        camera.update();
        renderer.dispose();
        renderer.dispose();
        assertThrows(IllegalStateException.class, () -> renderer.render(camera));
    }
}
