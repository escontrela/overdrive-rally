package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.Files;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.infrastructure.gdx.HeadlessGdx;
import java.io.File;
import java.lang.reflect.Proxy;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** OVE-138: cached tree renderer, culling by visual bounds and full resource lifecycle. */
class TreeRendererTest {

    private static Files previousFiles;

    @BeforeAll
    static void install() {
        HeadlessGdx.install();
        previousFiles = Gdx.files;
        Gdx.files = (Files) Proxy.newProxyInstance(
                Files.class.getClassLoader(), new Class<?>[] {Files.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("internal") && args != null && args.length == 1) {
                        return new FileHandle(new File("src/main/resources", (String) args[0]));
                    }
                    return null;
                });
    }

    @AfterAll
    static void restore() {
        Gdx.files = previousFiles;
        HeadlessGdx.restore();
    }

    @Test
    void drawsVisibleTreesAndCullsTheRest() {
        TreeRenderer renderer = new TreeRenderer();
        try {
            OrthographicCamera camera = new OrthographicCamera();
            camera.setToOrtho(false, 800f, 600f);
            var first = TrackDefinition.FIRST_CIRCUIT.trees().get(0);
            camera.position.set(first.centerX(), first.centerY(), 0f);
            camera.update();
            renderer.render(camera, TrackDefinition.FIRST_CIRCUIT.trees());
            assertTrue(renderer.visibleTreeCount() >= 1,
                    "the framed cluster is visible: " + renderer.visibleTreeCount());
            assertTrue(renderer.drawnTreeCount() >= 1);
            assertTrue(renderer.drawnTreeCount() < TrackDefinition.FIRST_CIRCUIT.trees().size(),
                    "distant clusters are culled");

            camera.position.set(1_000_000f, 1_000_000f, 0f);
            camera.update();
            renderer.render(camera, TrackDefinition.FIRST_CIRCUIT.trees());
            assertEquals(0, renderer.visibleTreeCount());
            assertEquals(0, renderer.drawnTreeCount());
        } finally {
            renderer.dispose();
        }
    }

    @Test
    void disposeIsIdempotentAndRenderAfterDisposeFails() {
        TreeRenderer renderer = new TreeRenderer();
        OrthographicCamera camera = new OrthographicCamera();
        camera.setToOrtho(false, 800f, 600f);
        camera.update();
        renderer.dispose();
        renderer.dispose();
        assertThrows(IllegalStateException.class,
                () -> renderer.render(camera, TrackDefinition.FIRST_CIRCUIT.trees()));
    }
}
