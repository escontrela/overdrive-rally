package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import static org.junit.jupiter.api.Assertions.assertThrows;

import com.badlogic.gdx.graphics.OrthographicCamera;
import com.davidpe.overdriverally.infrastructure.gdx.HeadlessGdx;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** OVE-110: generic shadow pass lifecycle, ownership and GL-safe begin/end. */
class ProjectedShadowRendererTest {

    private static final ProjectedShadowStyle STYLE = new ProjectedShadowStyle(
            0.8f, 0.1f, 8f, 1f, -2f, 0.2f, -0.1f, 0.4f, 1f / 200f, 0.6f,
            0.02f, 0.03f, 0.04f);

    @BeforeAll
    static void install() {
        HeadlessGdx.install();
    }

    @AfterAll
    static void restore() {
        HeadlessGdx.restore();
    }

    @Test
    void drawsAWholePassAndDisposesIdempotently() {
        ProjectedShadowRenderer renderer = new ProjectedShadowRenderer(STYLE);
        OrthographicCamera camera = new OrthographicCamera();
        camera.setToOrtho(false, 800f, 600f);
        camera.update();
        try {
            renderer.begin(camera);
            try {
                renderer.draw(0f, 0f, 0f, 20f);
                renderer.draw(40f, 20f, 150f, 26f);
            } finally {
                renderer.end();
            }
        } finally {
            renderer.dispose();
            renderer.dispose();
        }
        assertThrows(IllegalStateException.class, () -> renderer.begin(camera));
        assertThrows(IllegalStateException.class, () -> renderer.draw(0f, 0f, 0f, 20f));
    }

    @Test
    void drawRequiresAnOpenPassAndNestedBeginIsRejected() {
        ProjectedShadowRenderer renderer = new ProjectedShadowRenderer(STYLE);
        OrthographicCamera camera = new OrthographicCamera();
        camera.setToOrtho(false, 800f, 600f);
        camera.update();
        try {
            assertThrows(IllegalStateException.class,
                    () -> renderer.draw(0f, 0f, 0f, 20f));
            renderer.begin(camera);
            try {
                assertThrows(IllegalStateException.class, () -> renderer.begin(camera));
            } finally {
                renderer.end();
            }
            renderer.end(); // closing an already closed pass is harmless
        } finally {
            renderer.dispose();
        }
    }
}
