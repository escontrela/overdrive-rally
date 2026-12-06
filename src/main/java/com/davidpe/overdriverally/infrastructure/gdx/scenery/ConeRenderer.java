package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.BufferUtils;
import com.badlogic.gdx.utils.Disposable;
import com.davidpe.overdriverally.domain.track.ConeSnapshot;
import com.davidpe.overdriverally.domain.track.ConeSpriteSheet;
import com.davidpe.overdriverally.domain.track.ConeState;
import java.nio.IntBuffer;
import java.util.List;
import java.util.Objects;

/**
 * Reusable world-space renderer for dynamic cones. It reads only {@link ConeSnapshot} views
 * produced by the session, draws a ground shadow plus an elevated/rotated cone and knows nothing
 * about the car physics, Practice Track, HUD or camera zoom.
 *
 * <p>The sprite still shows the real flight: the shadow stays at {@code (x, y)} while the cone
 * sprite is raised by {@code height} and its rotation/frame comes from {@code spinDegrees}. State
 * frames are cached in {@link ConeSpriteSheet}; this renderer owns that texture, one soft shadow
 * texture and one {@link SpriteBatch}, and releases all of them in {@link #dispose()}. No texture,
 * pixmap or array is created in {@code render}.
 */
public final class ConeRenderer implements Disposable {

    private static final float SHADOW_SIZE = 15f;
    private static final float SHADOW_ALPHA = 0.32f;
    private static final float SHADOW_OFFSET_X = 1.5f;
    private static final float SHADOW_OFFSET_Y = -1.5f;
    private static final float CULL_MARGIN = 32f;

    private final ConeSpriteSheet sprites;
    private final Texture shadow;
    private final SpriteBatch batch;
    private final IntBuffer blendState = BufferUtils.newIntBuffer(4);
    private int visibleCones;
    private int drawnCones;
    private boolean disposed;

    public ConeRenderer() {
        ConeSpriteSheet createdSprites = null;
        Texture createdShadow = null;
        SpriteBatch createdBatch = null;
        try {
            createdSprites = new ConeSpriteSheet();
            createdShadow = createShadowTexture();
            createdBatch = new SpriteBatch();
        } catch (RuntimeException | Error failure) {
            if (createdBatch != null) {
                try { createdBatch.dispose(); } catch (RuntimeException | Error ignored) { /* preserve */ }
            }
            if (createdShadow != null) {
                try { createdShadow.dispose(); } catch (RuntimeException | Error ignored) { /* preserve */ }
            }
            if (createdSprites != null) {
                try { createdSprites.dispose(); } catch (RuntimeException | Error ignored) { /* preserve */ }
            }
            throw failure;
        }
        this.sprites = createdSprites;
        this.shadow = createdShadow;
        this.batch = createdBatch;
        this.batch.setColor(Color.WHITE);
    }

    public void render(OrthographicCamera camera, List<ConeSnapshot> cones) {
        Objects.requireNonNull(camera, "camera");
        Objects.requireNonNull(cones, "cones");
        if (disposed) {
            throw new IllegalStateException("ConeRenderer already disposed");
        }
        float halfWidth = camera.viewportWidth * camera.zoom / 2f;
        float halfHeight = camera.viewportHeight * camera.zoom / 2f;
        float left = camera.position.x - halfWidth - CULL_MARGIN;
        float right = camera.position.x + halfWidth + CULL_MARGIN;
        float bottom = camera.position.y - halfHeight - CULL_MARGIN;
        float top = camera.position.y + halfHeight + CULL_MARGIN;

        boolean blendEnabled = Gdx.gl.glIsEnabled(GL20.GL_BLEND);
        int sourceRgb = readGlInteger(GL20.GL_BLEND_SRC_RGB);
        int destinationRgb = readGlInteger(GL20.GL_BLEND_DST_RGB);
        int sourceAlpha = readGlInteger(GL20.GL_BLEND_SRC_ALPHA);
        int destinationAlpha = readGlInteger(GL20.GL_BLEND_DST_ALPHA);

        int visible = 0;
        int drawn = 0;
        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        try {
            // Ground shadows first, so overlapping cones keep a readable depth order.
            for (ConeSnapshot cone : cones) {
                if (!intersects(cone, left, bottom, right, top)) {
                    continue;
                }
                visible++;
                float size = SHADOW_SIZE + Math.min(6f, cone.height() * 0.05f);
                float alpha = SHADOW_ALPHA * (1f - Math.min(0.7f, cone.height() / 150f));
                batch.setColor(0.02f, 0.03f, 0.03f, alpha);
                batch.draw(shadow, cone.x() + SHADOW_OFFSET_X - size / 2f,
                        cone.y() + SHADOW_OFFSET_Y - size / 2f, size, size);
            }
            batch.setColor(Color.WHITE);

            for (ConeSnapshot cone : cones) {
                if (!intersects(cone, left, bottom, right, top)) {
                    continue;
                }
                TextureRegion region = sprites.region(cone.state(), frame(cone));
                float size = ConeSpriteSheet.DRAWN_CELL_WORLD;
                float half = size / 2f;
                float rotation = rotation(cone);
                batch.draw(region, cone.x() - half, cone.y() + cone.height() - half,
                        half, half, size, size, 1f, 1f, rotation);
                drawn++;
            }
        } finally {
            batch.end();
            lastVisible(visible, drawn);
            if (blendEnabled) {
                Gdx.gl.glEnable(GL20.GL_BLEND);
            } else {
                Gdx.gl.glDisable(GL20.GL_BLEND);
            }
            Gdx.gl.glBlendFuncSeparate(sourceRgb, destinationRgb, sourceAlpha,
                    destinationAlpha);
        }
    }

    public int visibleConeCount() {
        return visibleCones;
    }

    public int drawnConeCount() {
        return drawnCones;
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
            shadow.dispose();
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

    private void lastVisible(int visible, int drawn) {
        this.visibleCones = visible;
        this.drawnCones = drawn;
    }

    private static boolean intersects(ConeSnapshot cone, float left, float bottom,
            float right, float top) {
        float radius = ConeSpriteSheet.DRAWN_CELL_WORLD / 2f + CULL_MARGIN;
        return cone.x() + radius >= left && cone.x() - radius <= right
                && cone.y() + radius >= bottom && cone.y() - radius <= top;
    }

    private static float rotation(ConeSnapshot cone) {
        if (cone.state() == ConeState.UPRIGHT) {
            return cone.headingDegrees();
        }
        return cone.spinDegrees();
    }

    private static int frame(ConeSnapshot cone) {
        return switch (cone.state()) {
            case UPRIGHT, TOPPLED -> 0;
            case AIRBORNE -> (int) (Math.abs(cone.spinDegrees()) / 45f);
            case ROLLING -> (int) (Math.abs(cone.spinDegrees()) / 22.5f);
            case RESTING -> 1;
        };
    }

    private int readGlInteger(int name) {
        blendState.clear();
        Gdx.gl.glGetIntegerv(name, blendState);
        return blendState.get(0);
    }

    private static Texture createShadowTexture() {
        int size = 32;
        Pixmap pixmap = new Pixmap(size, size, Pixmap.Format.RGBA8888);
        try {
            pixmap.setColor(0f, 0f, 0f, 0f);
            pixmap.fill();
            float centre = (size - 1) / 2f;
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    float dx = (x - centre) / centre;
                    float dy = (y - centre) / centre;
                    float distance = (float) Math.sqrt(dx * dx + dy * dy);
                    float alpha = Math.max(0f, 1f - distance);
                    alpha = alpha * alpha;
                    pixmap.setColor(0f, 0f, 0f, alpha);
                    pixmap.drawPixel(x, y);
                }
            }
            Texture texture = new Texture(pixmap);
            try {
                texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
                texture.setWrap(Texture.TextureWrap.ClampToEdge, Texture.TextureWrap.ClampToEdge);
                return texture;
            } catch (RuntimeException | Error failure) {
                texture.dispose();
                throw failure;
            }
        } finally {
            pixmap.dispose();
        }
    }
}
