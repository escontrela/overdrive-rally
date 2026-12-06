package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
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
 * sprite is raised by {@code height} and its rotation/frame comes from {@code spinDegrees}. The
 * ground shadow is delegated to the generic {@link ProjectedShadowRenderer}, the same component
 * reused by the ambient bird and available to any future elevated object. State frames are cached
 * in {@link ConeSpriteSheet}; this renderer owns that texture, the generic shadow component and one
 * {@link SpriteBatch}, and releases all of them in {@link #dispose()}. No texture, pixmap or array
 * is created in {@code render}.
 */
public final class ConeRenderer implements Disposable {

    private static final float CULL_MARGIN = 32f;
    private static final float SHADOW_FOOTPRINT = 18f;
    /** Ground cone shadow: same soft look and height response as OVE-104, now via the generic pass. */
    private static final ProjectedShadowStyle SHADOW_STYLE = new ProjectedShadowStyle(
            0.85f, 0.05f, 6f,
            1.5f, -1.5f, 0f, 0f,
            0.32f, 1f / 150f, 0.7f,
            0.02f, 0.03f, 0.03f);

    private final ConeSpriteSheet sprites;
    private final ProjectedShadowRenderer shadows;
    private final SpriteBatch batch;
    private final IntBuffer blendState = BufferUtils.newIntBuffer(4);
    private int visibleCones;
    private int drawnCones;
    private boolean disposed;

    /** Generic projection parameters used by the cone's ground shadow. */
    public static ProjectedShadowStyle shadowStyle() {
        return SHADOW_STYLE;
    }

    public ConeRenderer() {
        ConeSpriteSheet createdSprites = null;
        ProjectedShadowRenderer createdShadows = null;
        SpriteBatch createdBatch = null;
        try {
            createdSprites = new ConeSpriteSheet();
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

        int visible = 0;
        int drawn = 0;
        try {
            // Ground shadows first, so overlapping cones keep a readable depth order.
            for (ConeSnapshot cone : cones) {
                if (intersects(cone, left, bottom, right, top)) {
                    visible++;
                }
            }
            if (visible > 0) {
                shadows.begin(camera);
                try {
                    for (ConeSnapshot cone : cones) {
                        if (intersects(cone, left, bottom, right, top)) {
                            shadows.draw(cone.x(), cone.y(), cone.height(), SHADOW_FOOTPRINT);
                        }
                    }
                } finally {
                    shadows.end();
                }
                drawn = drawSprites(camera, cones, left, bottom, right, top);
            }
        } finally {
            lastVisible(visible, drawn);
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

    private int drawSprites(OrthographicCamera camera, List<ConeSnapshot> cones, float left,
            float bottom, float right, float top) {
        boolean blendEnabled = Gdx.gl.glIsEnabled(GL20.GL_BLEND);
        int sourceRgb = readGlInteger(GL20.GL_BLEND_SRC_RGB);
        int destinationRgb = readGlInteger(GL20.GL_BLEND_DST_RGB);
        int sourceAlpha = readGlInteger(GL20.GL_BLEND_SRC_ALPHA);
        int destinationAlpha = readGlInteger(GL20.GL_BLEND_DST_ALPHA);

        int drawn = 0;
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        batch.setProjectionMatrix(camera.combined);
        try {
            batch.begin();
            try {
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
        return drawn;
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
