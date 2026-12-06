package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.graphics.OrthographicCamera;
import com.davidpe.overdriverally.domain.track.BrakingPanel;
import com.davidpe.overdriverally.domain.track.BrakingPlan;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackSurface;
import com.davidpe.overdriverally.infrastructure.gdx.HeadlessGdx;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * OVE-91: cached world-space braking-panel meshes, camera culling and lifecycle under a headless
 * GL stub. Visual legibility is covered by the real-capture evidence; this test covers geometry
 * ownership, grass-only placement and the draw path.
 */
class BrakingPanelRendererTest {

    @BeforeAll
    static void install() {
        HeadlessGdx.install();
    }

    @AfterAll
    static void restore() {
        HeadlessGdx.restore();
    }

    @Test
    void cachesAllPanelsAndOnlyDrawsThoseInsideTheCamera() {
        BrakingPlan plan = TrackDefinition.FIRST_CIRCUIT.planBrakingPanels();
        assertFalse(plan.panels().isEmpty(), "the active circuit has braking panels");
        BrakingPanelRenderer renderer = new BrakingPanelRenderer(plan.panels());
        try {
            assertEquals(plan.panels().size(), renderer.panelCount());
            assertTrue(renderer.cachedVertexCount() > plan.panels().size() * 20,
                    "plate, border and three digits are cached per panel");
            assertTrue(renderer.cachedVertexCount() < BrakingPanelRenderer.BATCH_VERTICES,
                    "all cached panels fit the owned batch");

            OrthographicCamera camera = new OrthographicCamera();
            camera.setToOrtho(false, 800f, 600f);
            BrakingPanel first = plan.panels().get(0);
            camera.position.set(first.position().x(), first.position().y(), 0f);
            camera.update();
            renderer.render(camera);
            assertEquals(1, renderer.visiblePanelCount(), "one panel in a tight view");

            camera.position.set(1_000_000f, 1_000_000f, 0f);
            camera.update();
            renderer.render(camera);
            assertEquals(0, renderer.visiblePanelCount(), "far camera culls every panel");

            camera.position.set(0f, 0f, 0f);
            camera.zoom = 20f;
            camera.update();
            renderer.render(camera);
            assertEquals(plan.panels().size(), renderer.visiblePanelCount(),
                    "wide zoom shows the whole plan");
        } finally {
            renderer.dispose();
        }
    }

    @Test
    void everyCachedVertexStaysOnGrassAndLeavesTheCarAlone() {
        BrakingPlan plan = TrackDefinition.FIRST_CIRCUIT.planBrakingPanels();
        BrakingPanelRenderer renderer = new BrakingPanelRenderer(plan.panels());
        try {
            TrackSurface surface = new TrackSurface(TrackDefinition.FIRST_CIRCUIT.track());
            List<TrackMesh> meshes = renderer.panelMeshes();
            assertEquals(plan.panels().size(), meshes.size());
            for (TrackMesh mesh : meshes) {
                assertTrue(mesh.vertexCount() > 0);
                for (int vertex = 0; vertex < mesh.vertexCount(); vertex++) {
                    assertFalse(surface.isAsphaltLike(mesh.vertexX(vertex), mesh.vertexY(vertex)),
                            "plate/border/digits never invade asphalt, kerb or another arm");
                }
            }
        } finally {
            renderer.dispose();
        }
    }

    @Test
    void disposeIsIdempotentAndRenderAfterDisposeFails() {
        BrakingPanelRenderer renderer = new BrakingPanelRenderer(
                TrackDefinition.FIRST_CIRCUIT.planBrakingPanels().panels());
        OrthographicCamera camera = new OrthographicCamera();
        camera.setToOrtho(false, 800f, 600f);
        camera.update();
        renderer.dispose();
        renderer.dispose();
        assertThrows(IllegalStateException.class, () -> renderer.render(camera));
    }
}
