package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.Files;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.davidpe.overdriverally.application.Stage1Session;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.infrastructure.gdx.HeadlessGdx;
import java.io.File;
import java.lang.reflect.Proxy;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** OVE-106/OVE-108: cached cone renderer, culling by cone bounds and full resource lifecycle. */
class ConeRendererTest {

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
    void drawsVisibleConesAndCullsTheRest() {
        Stage1Session session = new Stage1Session(TrackDefinition.FIRST_CIRCUIT);
        ConeRenderer renderer = new ConeRenderer();
        try {
            OrthographicCamera camera = new OrthographicCamera();
            camera.setToOrtho(false, 800f, 600f);
            var first = TrackDefinition.FIRST_CIRCUIT.cones().get(0);
            camera.position.set(first.centerX(), first.centerY(), 0f);
            camera.update();
            renderer.render(camera, session.coneRenderStates());
            assertTrue(renderer.visibleConeCount() >= 1);
            assertTrue(renderer.drawnConeCount() >= 1);

            camera.position.set(1_000_000f, 1_000_000f, 0f);
            camera.update();
            renderer.render(camera, session.coneRenderStates());
            assertEquals(0, renderer.visibleConeCount());
            assertEquals(0, renderer.drawnConeCount());
        } finally {
            renderer.dispose();
        }
    }

    @Test
    void disposeIsIdempotentAndRenderAfterDisposeFails() {
        ConeRenderer renderer = new ConeRenderer();
        OrthographicCamera camera = new OrthographicCamera();
        camera.setToOrtho(false, 800f, 600f);
        camera.update();
        renderer.dispose();
        renderer.dispose();
        assertThrows(IllegalStateException.class,
                () -> renderer.render(camera, new Stage1Session(TrackDefinition.FIRST_CIRCUIT)
                        .coneRenderStates()));
    }
}
