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
import java.nio.IntBuffer;
import java.util.Objects;

/**
 * Generic ground-projected shadow component reused by every elevated world object.
 *
 * <p>It knows nothing about birds, cones, the Practice Track, gameplay or the HUD. A caller opens
 * one pass with {@link #begin(OrthographicCamera)}, submits any number of ground positions with
 * {@link #draw(float, float, float, float)} and closes it with {@link #end()}. The shadow always
 * stays on the ground plane: only its size, light-direction offset and opacity change with the
 * supplied visual height, following a {@link ProjectedShadowStyle}.
 *
 * <p>Owns one soft radial texture and one {@link SpriteBatch}; both are created for the screen
 * lifetime, never in a frame, and released exactly once by {@link #dispose()}. The pass saves the
 * previous blend enable state and blend functions and restores them even if drawing throws.
 */
public final class ProjectedShadowRenderer implements Disposable {

    private static final int TEXTURE_SIZE = 32;
    private static final int BLEND_STATE_SIZE = 5;

    private final ProjectedShadowStyle style;
    private final Texture texture;
    private final TextureRegion textureRegion;
    private final SpriteBatch batch;
    private final IntBuffer blendState = BufferUtils.newIntBuffer(BLEND_STATE_SIZE);
    private final IntBuffer glScratch = BufferUtils.newIntBuffer(4);
    private boolean drawing;
    private boolean disposed;

    public ProjectedShadowRenderer(ProjectedShadowStyle style) {
        this.style = Objects.requireNonNull(style, "style");
        Texture createdTexture = null;
        SpriteBatch createdBatch = null;
        try {
            createdTexture = createShadowTexture();
            createdBatch = new SpriteBatch();
        } catch (RuntimeException | Error failure) {
            if (createdBatch != null) {
                try {
                    createdBatch.dispose();
                } catch (RuntimeException | Error ignored) {
                    // Preserve the original construction failure.
                }
            }
            if (createdTexture != null) {
                try {
                    createdTexture.dispose();
                } catch (RuntimeException | Error ignored) {
                    // Preserve the original construction failure.
                }
            }
            throw failure;
        }
        this.texture = createdTexture;
        this.textureRegion = new TextureRegion(createdTexture);
        this.batch = createdBatch;
    }

    public ProjectedShadowStyle style() {
        return style;
    }

    /** Starts a shadow pass; every {@link #draw} must be bracketed by begin/end. */
    public void begin(OrthographicCamera camera) {
        Objects.requireNonNull(camera, "camera");
        if (disposed) {
            throw new IllegalStateException("ProjectedShadowRenderer already disposed");
        }
        if (drawing) {
            throw new IllegalStateException("ProjectedShadowRenderer pass already open");
        }
        captureBlendState();
        try {
            Gdx.gl.glEnable(GL20.GL_BLEND);
            Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
            batch.setProjectionMatrix(camera.combined);
            batch.begin();
            drawing = true;
        } catch (RuntimeException | Error failure) {
            restoreBlendState();
            throw failure;
        }
    }

    /**
     * Draws one ground shadow. {@code groundX}/{@code groundY} is the object's ground projection,
     * {@code height} only changes projection, and {@code footprint} is the object's ground size.
     */
    public void draw(float groundX, float groundY, float height, float footprint) {
        if (disposed) {
            throw new IllegalStateException("ProjectedShadowRenderer already disposed");
        }
        if (!drawing) {
            throw new IllegalStateException("ProjectedShadowRenderer pass is not open");
        }
        if (!Float.isFinite(groundX) || !Float.isFinite(groundY) || !Float.isFinite(height)
                || !Float.isFinite(footprint)) {
            throw new IllegalArgumentException("Shadow parameters must be finite");
        }
        float size = style.sizeFor(footprint, height);
        float alpha = style.alphaFor(height);
        float offsetX = style.offsetXFor(height);
        float offsetY = style.offsetYFor(height);
        batch.setColor(style.tintR(), style.tintG(), style.tintB(), alpha);
        batch.draw(texture, groundX + offsetX - size / 2f, groundY + offsetY - size / 2f,
                size, size);
    }

    /** Draws a soft, oriented ground ellipse for a vehicle whose shadow follows its heading. */
    public void drawOriented(float centerX, float centerY, float width, float length,
            float rotationDegrees, float alpha) {
        if (disposed) {
            throw new IllegalStateException("ProjectedShadowRenderer already disposed");
        }
        if (!drawing) {
            throw new IllegalStateException("ProjectedShadowRenderer pass is not open");
        }
        if (!Float.isFinite(centerX) || !Float.isFinite(centerY) || !Float.isFinite(width)
                || !Float.isFinite(length) || !Float.isFinite(rotationDegrees)
                || !Float.isFinite(alpha) || width < 0f || length < 0f) {
            throw new IllegalArgumentException("Oriented shadow parameters must be finite and non-negative in size");
        }
        batch.setColor(style.tintR(), style.tintG(), style.tintB(), Math.max(0f, Math.min(1f, alpha)));
        batch.draw(textureRegion, centerX - width / 2f, centerY - length / 2f,
                width / 2f, length / 2f, width, length, 1f, 1f, rotationDegrees);
    }

    /** Closes the pass and restores the previous GL blend state. Safe to call once per begin. */
    public void end() {
        if (!drawing) {
            return;
        }
        drawing = false;
        try {
            batch.end();
        } finally {
            restoreBlendState();
        }
    }

    @Override
    public void dispose() {
        if (disposed) {
            return;
        }
        if (drawing) {
            end();
        }
        disposed = true;
        RuntimeException first = null;
        try {
            batch.dispose();
        } catch (RuntimeException failure) {
            first = failure;
        }
        try {
            texture.dispose();
        } catch (RuntimeException failure) {
            if (first == null) {
                first = failure;
            }
        }
        if (first != null) {
            throw first;
        }
    }

    private void captureBlendState() {
        boolean blendEnabled = Gdx.gl.glIsEnabled(GL20.GL_BLEND);
        int sourceRgb = readGlInteger(GL20.GL_BLEND_SRC_RGB);
        int destinationRgb = readGlInteger(GL20.GL_BLEND_DST_RGB);
        int sourceAlpha = readGlInteger(GL20.GL_BLEND_SRC_ALPHA);
        int destinationAlpha = readGlInteger(GL20.GL_BLEND_DST_ALPHA);
        blendState.put(0, blendEnabled ? 1 : 0);
        blendState.put(1, sourceRgb);
        blendState.put(2, destinationRgb);
        blendState.put(3, sourceAlpha);
        blendState.put(4, destinationAlpha);
    }

    private void restoreBlendState() {
        if (blendState.get(0) == 1) {
            Gdx.gl.glEnable(GL20.GL_BLEND);
        } else {
            Gdx.gl.glDisable(GL20.GL_BLEND);
        }
        Gdx.gl.glBlendFuncSeparate(blendState.get(1), blendState.get(2), blendState.get(3),
                blendState.get(4));
        batch.setColor(Color.WHITE);
    }

    private int readGlInteger(int name) {
        glScratch.clear();
        Gdx.gl.glGetIntegerv(name, glScratch);
        int value = glScratch.get(0);
        glScratch.position(0);
        return value;
    }

    private static Texture createShadowTexture() {
        Pixmap pixmap = new Pixmap(TEXTURE_SIZE, TEXTURE_SIZE, Pixmap.Format.RGBA8888);
        try {
            pixmap.setColor(0f, 0f, 0f, 0f);
            pixmap.fill();
            float centre = (TEXTURE_SIZE - 1) / 2f;
            for (int y = 0; y < TEXTURE_SIZE; y++) {
                for (int x = 0; x < TEXTURE_SIZE; x++) {
                    float dx = (x - centre) / centre;
                    float dy = (y - centre) / centre;
                    float distance = (float) Math.sqrt(dx * dx + dy * dy);
                    float alpha = Math.max(0f, 1f - distance);
                    alpha = alpha * alpha;
                    pixmap.setColor(0f, 0f, 0f, alpha);
                    pixmap.drawPixel(x, y);
                }
            }
            Texture created = new Texture(pixmap);
            try {
                created.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
                created.setWrap(Texture.TextureWrap.ClampToEdge, Texture.TextureWrap.ClampToEdge);
                return created;
            } catch (RuntimeException | Error failure) {
                created.dispose();
                throw failure;
            }
        } finally {
            pixmap.dispose();
        }
    }
}
