package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.BufferUtils;
import com.badlogic.gdx.utils.Disposable;
import com.davidpe.overdriverally.domain.ambient.BirdSnapshot;
import com.davidpe.overdriverally.domain.ambient.BirdSpriteSheet;
import java.nio.IntBuffer;
import java.util.Objects;

/**
 * World-space renderer for the single ambient bird. It reads only {@link BirdSnapshot} views and
 * knows nothing about the car, track rules, HUD, camera zoom or the bird schedule.
 *
 * <p><b>Depth order.</b> The screen calls {@link #renderShadow(OrthographicCamera, BirdSnapshot)}
 * with the ground pass, then draws the car and effects, then calls {@link
 * #renderSprite(OrthographicCamera, BirdSnapshot)}. The shadow therefore stays under the car while
 * the elevated bird is drawn above it. Both passes cull by the projected bounds.
 *
 * <p>Owns the original {@link BirdSpriteSheet}, one {@link SpriteBatch} and the generic {@link
 * ProjectedShadowRenderer}; all are created once and released by {@link #dispose()}. Rendering
 * creates no texture, pixmap, snapshot or array.
 */
public final class BirdRenderer implements Disposable {

    private static final float CULL_MARGIN = 32f;
    private static final float SHADOW_FOOTPRINT = BirdSpriteSheet.DRAWN_CELL_WORLD * 0.55f;
    /** High flight: faint, larger and displaced ground shadow; same generic component as cones. */
    private static final ProjectedShadowStyle SHADOW_STYLE = new ProjectedShadowStyle(
            0.70f, 0.09f, 16f,
            2f, -1.5f, 0.16f, -0.12f,
            0.62f, 1f / 550f, 0.55f,
            0.02f, 0.03f, 0.035f);

    private final BirdSpriteSheet sprites;
    private final ProjectedShadowRenderer shadows;
    private final SpriteBatch batch;
    private final IntBuffer blendState = BufferUtils.newIntBuffer(4);
    private int visibleBirds;
    private int drawnBirds;
    private boolean disposed;

    /** Generic projection parameters used by the ambient bird's ground shadow. */
    public static ProjectedShadowStyle shadowStyle() {
        return SHADOW_STYLE;
    }

    public BirdRenderer() {
        BirdSpriteSheet createdSprites = null;
        ProjectedShadowRenderer createdShadows = null;
        SpriteBatch createdBatch = null;
        try {
            createdSprites = new BirdSpriteSheet();
            createdShadows = new ProjectedShadowRenderer(SHADOW_STYLE);
            createdBatch = new SpriteBatch();
        } catch (RuntimeException | Error failure) {
            disposeQuietly(createdBatch);
            disposeQuietly(createdShadows);
            disposeQuietly(createdSprites);
            throw failure;
        }
        this.sprites = createdSprites;
        this.shadows = createdShadows;
        this.batch = createdBatch;
        this.batch.setColor(Color.WHITE);
    }

    /** Ground pass: draws the projected shadow only when the bird is active and in view. */
    public void renderShadow(OrthographicCamera camera, BirdSnapshot bird) {
        Objects.requireNonNull(camera, "camera");
        Objects.requireNonNull(bird, "bird");
        ensureUsable();
        if (!bird.active() || !intersects(camera, bird)) {
            visibleBirds = 0;
            return;
        }
        shadows.begin(camera);
        try {
            shadows.draw(bird.x(), bird.y(), bird.height(), SHADOW_FOOTPRINT);
        } finally {
            shadows.end();
        }
        visibleBirds = 1;
    }

    /** Elevated pass: draws the winged sprite after the car so it reads above it. */
    public void renderSprite(OrthographicCamera camera, BirdSnapshot bird) {
        Objects.requireNonNull(camera, "camera");
        Objects.requireNonNull(bird, "bird");
        ensureUsable();
        if (!bird.active() || !intersects(camera, bird)) {
            drawnBirds = 0;
            return;
        }
        boolean blendEnabled = Gdx.gl.glIsEnabled(GL20.GL_BLEND);
        int sourceRgb = readGlInteger(GL20.GL_BLEND_SRC_RGB);
        int destinationRgb = readGlInteger(GL20.GL_BLEND_DST_RGB);
        int sourceAlpha = readGlInteger(GL20.GL_BLEND_SRC_ALPHA);
        int destinationAlpha = readGlInteger(GL20.GL_BLEND_DST_ALPHA);

        TextureRegion region = sprites.region(bird.wingFrame());
        float size = BirdSpriteSheet.DRAWN_CELL_WORLD * bird.scale();
        float half = size / 2f;
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        batch.setProjectionMatrix(camera.combined);
        try {
            batch.begin();
            try {
                batch.setColor(Color.WHITE);
                batch.draw(region, bird.x() - half, bird.y() + bird.height() - half,
                        half, half, size, size, 1f, 1f, -bird.headingDegrees());
            } finally {
                batch.end();
            }
        } finally {
            if (blendEnabled) {
                Gdx.gl.glEnable(GL20.GL_BLEND);
            } else {
                Gdx.gl.glDisable(GL20.GL_BLEND);
            }
            Gdx.gl.glBlendFuncSeparate(sourceRgb, destinationRgb, sourceAlpha,
                    destinationAlpha);
        }
        drawnBirds = 1;
    }

    public int visibleBirdCount() {
        return visibleBirds;
    }

    public int drawnBirdCount() {
        return drawnBirds;
    }

    @Override
    public void dispose() {
        if (disposed) {
            return;
        }
        disposed = true;
        RuntimeException first = null;
        try {
            batch.dispose();
        } catch (RuntimeException failure) {
            first = failure;
        }
        try {
            shadows.dispose();
        } catch (RuntimeException failure) {
            if (first == null) {
                first = failure;
            }
        }
        try {
            sprites.dispose();
        } catch (RuntimeException failure) {
            if (first == null) {
                first = failure;
            }
        }
        if (first != null) {
            throw first;
        }
    }

    private void ensureUsable() {
        if (disposed) {
            throw new IllegalStateException("BirdRenderer already disposed");
        }
    }

    private static boolean intersects(OrthographicCamera camera, BirdSnapshot bird) {
        float halfWidth = camera.viewportWidth * camera.zoom / 2f;
        float halfHeight = camera.viewportHeight * camera.zoom / 2f;
        float radius = BirdSpriteSheet.DRAWN_CELL_WORLD * 0.75f + CULL_MARGIN;
        float left = camera.position.x - halfWidth - radius;
        float right = camera.position.x + halfWidth + radius;
        float bottom = camera.position.y - halfHeight - radius;
        float top = camera.position.y + halfHeight + radius;
        float spriteY = bird.y() + bird.height();
        return bird.x() + radius >= left && bird.x() - radius <= right
                && spriteY + radius >= bottom && bird.y() - radius <= top;
    }

    private int readGlInteger(int name) {
        blendState.clear();
        Gdx.gl.glGetIntegerv(name, blendState);
        return blendState.get(0);
    }

    private static void disposeQuietly(Disposable disposable) {
        if (disposable == null) {
            return;
        }
        try {
            disposable.dispose();
        } catch (RuntimeException | Error ignored) {
            // Preserve the original construction failure.
        }
    }
}
