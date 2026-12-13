package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.graphics.OrthographicCamera;
import com.davidpe.overdriverally.domain.track.GuardBarrier;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackSurface;
import com.davidpe.overdriverally.infrastructure.gdx.HeadlessGdx;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** OVE-132/136: cached barrier meshes follow the solid runs, culling and lifecycle. */
class GuardBarrierRendererTest {

    private static final GuardBarrier BARRIER = TrackDefinition.FIRST_CIRCUIT.runoff().barrier();

    @BeforeAll
    static void install() {
        HeadlessGdx.install();
    }

    @AfterAll
    static void restore() {
        HeadlessGdx.restore();
    }

    @Test
    void cachesBoundedChunksCoveringEveryRun() {
        GuardBarrierRenderer renderer = new GuardBarrierRenderer(BARRIER);
        try {
            assertTrue(renderer.cachedChunkCount() >= BARRIER.runs().size());
            assertTrue(renderer.cachedVertexCount() > BARRIER.segmentCount() * 8,
                    "shadow + posts + rail cached per segment");
            for (TrackMesh mesh : renderer.cachedMeshes()) {
                assertTrue(mesh.vertexCount() > 0
                        && mesh.vertexCount() <= GuardBarrierRenderer.MAX_CHUNK_VERTICES);
            }
        } finally {
            renderer.dispose();
        }
    }

    @Test
    void everyVertexStaysOffAsphaltAndRailCornersMatchCollisionCorners() {
        GuardBarrierRenderer renderer = new GuardBarrierRenderer(BARRIER);
        try {
            TrackSurface surface = new TrackSurface(TrackDefinition.FIRST_CIRCUIT.track());
            List<TrackMesh> meshes = renderer.cachedMeshes();
            for (TrackMesh mesh : meshes) {
                for (int v = 0; v < mesh.vertexCount(); v++) {
                    assertFalse(surface.isAsphaltLike(mesh.vertexX(v), mesh.vertexY(v)),
                            "barrier drawing (incl. shadow/posts) off asphalt");
                }
            }
            // The rail corners are exactly point +/- normal * thickness/2 from the domain runs.
            GuardBarrier.Point point = BARRIER.runs().get(0).points().get(10);
            float half = BARRIER.thickness() / 2f;
            float cornerX = point.x() + point.normalTowardTrackX() * half;
            float cornerY = point.y() + point.normalTowardTrackY() * half;
            float best = Float.MAX_VALUE;
            for (TrackMesh mesh : meshes) {
                for (int v = 0; v < mesh.vertexCount(); v++) {
                    best = Math.min(best, (float) Math.hypot(
                            mesh.vertexX(v) - cornerX, mesh.vertexY(v) - cornerY));
                }
            }
            assertEquals(0f, best, 0.01f, "drawn rail corner equals the collision corner");
        } finally {
            renderer.dispose();
        }
    }

    @Test
    void cullsByChunkBounds() {
        GuardBarrierRenderer renderer = new GuardBarrierRenderer(BARRIER);
        try {
            OrthographicCamera camera = new OrthographicCamera();
            camera.setToOrtho(false, 800f, 600f);
            GuardBarrier.Point point = BARRIER.runs().get(0).points().get(100);
            camera.position.set(point.x(), point.y(), 0f);
            camera.update();
            renderer.render(camera);
            assertTrue(renderer.visibleChunkCount() >= 1);
            assertTrue(renderer.drawnChunkCount() >= 1);

            camera.position.set(1_000_000f, 1_000_000f, 0f);
            camera.update();
            renderer.render(camera);
            assertEquals(0, renderer.visibleChunkCount());
            assertEquals(0, renderer.drawnChunkCount());
        } finally {
            renderer.dispose();
        }
    }

    @Test
    void disposeIsIdempotentAndRenderAfterDisposeFails() {
        GuardBarrierRenderer renderer = new GuardBarrierRenderer(BARRIER);
        OrthographicCamera camera = new OrthographicCamera();
        camera.setToOrtho(false, 800f, 600f);
        camera.update();
        renderer.dispose();
        renderer.dispose();
        assertThrows(IllegalStateException.class, () -> renderer.render(camera));
    }
}
