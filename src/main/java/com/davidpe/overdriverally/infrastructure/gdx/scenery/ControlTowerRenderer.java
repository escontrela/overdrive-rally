package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.BufferUtils;
import com.badlogic.gdx.utils.Disposable;
import com.davidpe.overdriverally.domain.track.ControlTowerPlacement;
import com.davidpe.overdriverally.domain.track.ControlTowerVariant;
import java.nio.IntBuffer;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Reusable world-space renderer for the elevated oval control towers (OVE-160–OVE-164). It
 * reads only immutable {@link ControlTowerPlacement} data, draws the prepared transparent
 * tower sprite (roof, glazed frontage, concrete columns, exterior stair and baked shadow)
 * centred and rotated from each placement, and knows nothing about the circuit, the car
 * physics or the HUD, so any circuit can place towers through the same component.
 *
 * <p><b>Depth order.</b> The screen draws towers in the ground pass with the other solid
 * buildings, before cones and the car: the footprint is solid in the generic solver, so the
 * car can never pass under the sprite, and no later occlusion pass is needed.
 *
 * <p><b>Resources.</b> Each variant texture is loaded once, regions are cached, and one owned
 * {@link SpriteBatch} is reused. Rendering culls by each placement's visual bounds and creates
 * no texture, pixmap or array per frame. {@link #dispose()} releases the batch and every
 * texture exactly once and is idempotent. The {@code mirrored} twins flip the sprite in its
 * local long axis through a negative batch scale, moving the baked stair to the opposite end.
 */
public final class ControlTowerRenderer implements Disposable {

    private static final float CULL_MARGIN = 32f;

    private final Map<ControlTowerVariant, TextureRegion> regions;
    private final SpriteBatch batch;
    private final IntBuffer blendState = BufferUtils.newIntBuffer(4);
    private int visibleTowers;
    private int drawnTowers;
    private boolean disposed;

    public ControlTowerRenderer() {
        Map<ControlTowerVariant, TextureRegion> createdRegions = new EnumMap<>(
                ControlTowerVariant.class);
        SpriteBatch createdBatch = null;
        try {
            for (ControlTowerVariant variant : ControlTowerVariant.values()) {
                Texture texture = new Texture(variant.texturePath());
                try {
                    if (texture.getWidth() != variant.imageWidthPx()
                            || texture.getHeight() != variant.imageHeightPx()) {
                        throw new IllegalStateException(
                                "Control tower sprite must be " + variant.imageWidthPx() + "x"
                                        + variant.imageHeightPx() + " pixels: "
                                        + variant.texturePath());
                    }
                    texture.setFilter(Texture.TextureFilter.Linear,
                            Texture.TextureFilter.Linear);
                    texture.setWrap(Texture.TextureWrap.ClampToEdge,
                            Texture.TextureWrap.ClampToEdge);
                    createdRegions.put(variant, new TextureRegion(texture));
                } catch (RuntimeException | Error failure) {
                    texture.dispose();
                    throw failure;
                }
            }
            createdBatch = new SpriteBatch();
        } catch (RuntimeException | Error failure) {
            for (TextureRegion region : createdRegions.values()) {
                disposeQuietly(region.getTexture());
            }
            disposeQuietly(createdBatch);
            throw failure;
        }
        this.regions = createdRegions;
        this.batch = createdBatch;
        this.batch.setColor(Color.WHITE);
    }

    /** Draws every placement whose visual bounds intersect the camera view. */
    public void render(OrthographicCamera camera, List<ControlTowerPlacement> towers) {
        Objects.requireNonNull(camera, "camera");
        Objects.requireNonNull(towers, "towers");
        if (disposed) {
            throw new IllegalStateException("ControlTowerRenderer already disposed");
        }
        float halfWidth = camera.viewportWidth * camera.zoom / 2f;
        float halfHeight = camera.viewportHeight * camera.zoom / 2f;
        float left = camera.position.x - halfWidth - CULL_MARGIN;
        float right = camera.position.x + halfWidth + CULL_MARGIN;
        float bottom = camera.position.y - halfHeight - CULL_MARGIN;
        float top = camera.position.y + halfHeight + CULL_MARGIN;

        int visible = 0;
        for (ControlTowerPlacement tower : towers) {
            if (intersects(tower, left, bottom, right, top)) {
                visible++;
            }
        }
        int drawn = 0;
        if (visible > 0) {
            boolean blendEnabled = Gdx.gl.glIsEnabled(GL20.GL_BLEND);
            int sourceRgb = readGlInteger(GL20.GL_BLEND_SRC_RGB);
            int destinationRgb = readGlInteger(GL20.GL_BLEND_DST_RGB);
            int sourceAlpha = readGlInteger(GL20.GL_BLEND_SRC_ALPHA);
            int destinationAlpha = readGlInteger(GL20.GL_BLEND_DST_ALPHA);
            Gdx.gl.glEnable(GL20.GL_BLEND);
            Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
            batch.setProjectionMatrix(camera.combined);
            try {
                batch.begin();
                try {
                    batch.setColor(Color.WHITE);
                    for (ControlTowerPlacement tower : towers) {
                        if (!intersects(tower, left, bottom, right, top)) {
                            continue;
                        }
                        TextureRegion region = regions.get(tower.variant());
                        float length = tower.drawnLength();
                        float depth = tower.drawnDepth();
                        float scaleX = tower.mirrored() ? -1f : 1f;
                        batch.draw(region,
                                tower.centerX() - length / 2f,
                                tower.centerY() - depth / 2f,
                                length / 2f, depth / 2f,
                                length, depth,
                                scaleX, 1f, tower.spriteRotationDegrees());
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
        }
        visibleTowers = visible;
        drawnTowers = drawn;
    }

    /** Towers whose visual bounds intersected the last camera view. */
    public int visibleTowerCount() {
        return visibleTowers;
    }

    /** Towers actually submitted to the batch by the last {@link #render} call. */
    public int drawnTowerCount() {
        return drawnTowers;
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
        for (TextureRegion region : regions.values()) {
            try {
                region.getTexture().dispose();
            } catch (RuntimeException failure) {
                if (first == null) {
                    first = failure;
                }
            }
        }
        if (first != null) {
            throw first;
        }
    }

    private static boolean intersects(ControlTowerPlacement tower, float left, float bottom,
            float right, float top) {
        var bounds = tower.visualBounds();
        return bounds.maxX() >= left && bounds.minX() <= right
                && bounds.maxY() >= bottom && bounds.minY() <= top;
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
