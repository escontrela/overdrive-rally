package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.badlogic.gdx.Files;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.davidpe.overdriverally.domain.ambient.AmbientBirdFlock;
import com.davidpe.overdriverally.domain.ambient.BirdConfig;
import com.davidpe.overdriverally.infrastructure.gdx.HeadlessGdx;
import java.io.File;
import java.lang.reflect.Proxy;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** OVE-110: ambient bird shadow/sprite passes, culling and full resource lifecycle. */
class BirdRendererTest {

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
    void drawsTheShadowAndElevatedSpriteAndCullsOutsideTheCamera() {
        AmbientBirdFlock flock = new AmbientBirdFlock(new BirdConfig(
                true, 7L, 0f, 0f, 100f, 100f, 150f, 150f, 200f, 200f, 1_000f,
                1.5f, 0f, 0f, 0f));
        flock.step(1f / 120f, 0f, 0f);
        BirdRenderer renderer = new BirdRenderer();
        try {
            OrthographicCamera camera = new OrthographicCamera();
            camera.setToOrtho(false, 800f, 600f);
            camera.position.set(flock.snapshot().x(), flock.snapshot().y(), 0f);
            camera.update();

            renderer.renderShadow(camera, flock.snapshot());
            renderer.renderSprite(camera, flock.snapshot());
            assertEquals(1, renderer.visibleBirdCount());
            assertEquals(1, renderer.drawnBirdCount());

            camera.position.set(1_000_000f, 1_000_000f, 0f);
            camera.update();
            renderer.renderShadow(camera, flock.snapshot());
            renderer.renderSprite(camera, flock.snapshot());
            assertEquals(0, renderer.visibleBirdCount());
            assertEquals(0, renderer.drawnBirdCount());
        } finally {
            renderer.dispose();
            renderer.dispose();
        }
        OrthographicCamera camera = new OrthographicCamera();
        camera.setToOrtho(false, 800f, 600f);
        camera.update();
        assertThrows(IllegalStateException.class,
                () -> renderer.renderShadow(camera, flock.snapshot()));
        assertThrows(IllegalStateException.class,
                () -> renderer.renderSprite(camera, flock.snapshot()));
    }
}
