package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.utils.BufferUtils;
import com.badlogic.gdx.utils.Disposable;
import com.davidpe.overdriverally.domain.track.TreePlacement;
import com.davidpe.overdriverally.domain.track.TreeVariant;
import java.nio.IntBuffer;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Reusable world-space renderer for the decorative OVE-138 trees. It reads only immutable
 * {@link TreePlacement} data, draws the prepared transparent canopy sprite of each placement's
 * variant (canopy and baked soft shadow included in the PNG) and knows nothing about the circuit,
 * the car physics or the HUD.
 *
 * <p><b>Depth order.</b> The screen draws trees after the car, so a canopy occludes Astra when
 * the car passes under a tree in the top-down view; the elevated ambient bird still draws last.
 *
 * <p><b>Resources.</b> The three variant textures are loaded once, regions are cached, and one
 * owned {@link SpriteBatch} is reused. Rendering culls by each placement's visual bounds and
 * creates no texture, pixmap or array per frame. {@link #dispose()} releases the batch and every
 * texture exactly once and is idempotent.
 */
public final class TreeRenderer implements Disposable {

    private static final int SPRITE_PIXELS = 512;
    private static final float CULL_MARGIN = 32f;

    private final Map<TreeVariant, TextureRegion> regions;
    private static final String SCATTER_FRAGMENT = """
        #ifdef GL_ES
        precision mediump float;
        #endif
        varying vec4 v_color;
        varying vec2 v_uv;
        uniform sampler2D u_texture;
        uniform float u_scatter;
        void main() {
            vec4 source = texture2D(u_texture,v_uv);
            vec3 c = source.rgb;
            // Tint only leaf pixels; dark baked shadows and transparent silhouette stay intact.
            float foliage = smoothstep(0.005,0.12,c.g-max(c.r,c.b))
                * smoothstep(0.18,0.9,source.a) * smoothstep(0.08,0.42,c.g);
            vec2 d=vec2(0.009,0.0);
            vec4 a=texture2D(u_texture,v_uv+d);
            vec4 b=texture2D(u_texture,v_uv-d);
            vec4 e=texture2D(u_texture,v_uv+d.yx);
            vec4 f=texture2D(u_texture,v_uv-d.yx);
            // Local diffusion with alpha weights so the leaf edge never samples transparent black.
            vec3 diffuse=(a.rgb*a.a+b.rgb*b.a+e.rgb*e.a+f.rgb*f.a+c*source.a)
                / max(.001,a.a+b.a+e.a+f.a+source.a);
            float transmission=clamp(.24+max(0.0,diffuse.g-c.g)*1.8+c.g*.32,0.0,1.0);
            c=mix(c,diffuse,u_scatter*foliage*.48);
            c+=u_scatter*foliage*transmission*vec3(.22,.15,.025);
            gl_FragColor=vec4(clamp(c,0.,1.),source.a)*v_color;
        }
        """;
    private final SpriteBatch batch;
    private final ShaderProgram scatterShader;
    private final float scatter;
    private final IntBuffer blendState = BufferUtils.newIntBuffer(4);
    private int visibleTrees;
    private int drawnTrees;
    private boolean disposed;

    public TreeRenderer() { this(0f); }

    /** Optional local canopy light diffusion; no geometry or alpha silhouette change. */
    public TreeRenderer(float scatter) {
        this.scatter = scatter;
        Map<TreeVariant, TextureRegion> createdRegions = new EnumMap<>(TreeVariant.class);
        SpriteBatch createdBatch = null;
        ShaderProgram createdShader = null;
        try {
            for (TreeVariant variant : TreeVariant.values()) {
                Texture texture = new Texture(variant.texturePath());
                try {
                    if (texture.getWidth() != SPRITE_PIXELS || texture.getHeight() != SPRITE_PIXELS) {
                        throw new IllegalStateException(
                                "Tree sprite must be 512x512 pixels: " + variant.texturePath());
                    }
                    texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
                    texture.setWrap(Texture.TextureWrap.ClampToEdge, Texture.TextureWrap.ClampToEdge);
                    createdRegions.put(variant, new TextureRegion(texture));
                } catch (RuntimeException | Error failure) {
                    texture.dispose();
                    throw failure;
                }
            }
            if (scatter > 0) {
                createdShader = new ShaderProgram(WorldColorGrade.VERTEX, SCATTER_FRAGMENT);
                if (!createdShader.isCompiled())
                    throw new IllegalStateException("Canopy light shader: " + createdShader.getLog());
            }
            createdBatch = createdShader == null ? new SpriteBatch() : new SpriteBatch(1000, createdShader);
        } catch (RuntimeException | Error failure) {
            for (TextureRegion region : createdRegions.values()) {
                disposeQuietly(region.getTexture());
            }
            disposeQuietly(createdBatch);
            disposeQuietly(createdShader);
            throw failure;
        }
        this.regions = createdRegions;
        this.batch = createdBatch;
        this.scatterShader = createdShader;
        this.batch.setColor(Color.WHITE);
    }

    /** Draws every placement whose visual bounds intersect the camera view. */
    public void render(OrthographicCamera camera, List<TreePlacement> trees) {
        Objects.requireNonNull(camera, "camera");
        Objects.requireNonNull(trees, "trees");
        if (disposed) {
            throw new IllegalStateException("TreeRenderer already disposed");
        }
        float halfWidth = camera.viewportWidth * camera.zoom / 2f;
        float halfHeight = camera.viewportHeight * camera.zoom / 2f;
        float left = camera.position.x - halfWidth - CULL_MARGIN;
        float right = camera.position.x + halfWidth + CULL_MARGIN;
        float bottom = camera.position.y - halfHeight - CULL_MARGIN;
        float top = camera.position.y + halfHeight + CULL_MARGIN;

        int visible = 0;
        for (TreePlacement tree : trees) {
            if (intersects(tree, left, bottom, right, top)) {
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
                    if (scatterShader != null) scatterShader.setUniformf("u_scatter",scatter);
                    for (TreePlacement tree : trees) {
                        if (!intersects(tree, left, bottom, right, top)) {
                            continue;
                        }
                        TextureRegion region = regions.get(tree.variant());
                        float size = tree.drawnSize();
                        float half = size / 2f;
                        batch.draw(region, tree.centerX() - half, tree.centerY() - half,
                                half, half, size, size, 1f, 1f, tree.rotationDegrees());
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
        visibleTrees = visible;
        drawnTrees = drawn;
    }

    /** Trees whose visual bounds intersected the last camera view. */
    public int visibleTreeCount() {
        return visibleTrees;
    }

    /** Trees actually submitted to the batch by the last {@link #render} call. */
    public int drawnTreeCount() {
        return drawnTrees;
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
        if (scatterShader != null) {
            try { scatterShader.dispose(); } catch (RuntimeException failure) {
                if (first == null) first = failure;
            }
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

    private static boolean intersects(TreePlacement tree, float left, float bottom, float right,
            float top) {
        var bounds = tree.visualBounds();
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
