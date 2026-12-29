package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.viewport.Viewport;

/** One world-only color grade. The world is drawn into a color target, then mapped to the original
 * fit viewport before the HUD. No depth buffer, per-frame allocations or changes to simulation. */
public final class WorldColorGrade implements Disposable {

    static final String VERTEX = """
        attribute vec4 a_position;
        attribute vec4 a_color;
        attribute vec2 a_texCoord0;
        uniform mat4 u_projTrans;
        varying vec4 v_color;
        varying vec2 v_uv;
        void main() {
            v_color = a_color;
            v_color.a *= 255.0/254.0;
            v_uv = a_texCoord0;
            gl_Position = u_projTrans * a_position;
        }
        """;
    private static final String FRAGMENT = """
        #ifdef GL_ES
        precision mediump float;
        #endif
        varying vec4 v_color;
        varying vec2 v_uv;
        uniform sampler2D u_texture;
        uniform vec4 u_grade;
        uniform float u_grain;
        void main() {
            vec3 c = texture2D(u_texture, v_uv).rgb;
            float l = dot(c, vec3(0.2126, 0.7152, 0.0722));
            c = mix(vec3(l), c, u_grade.y);
            // Contrast anchored at black and white: do not crush black asphalt at night.
            c += (c - vec3(0.5)) * (u_grade.x - 1.0) * (4.0 * c * (1.0 - c));
            // Split toning with a luminance envelope; fully black/white stay neutral.
            float shadow = (1.0 - smoothstep(0.08, 0.65, l)) * smoothstep(0.0, 0.18, l);
            float highlight = smoothstep(0.38, 0.9, l) * (1.0 - smoothstep(0.88, 1.0, l));
            c += shadow * u_grade.z * vec3(-0.45, 0.08, 0.85);
            c += highlight * u_grade.w * vec3(0.8, 0.32, -0.5);
            // Stable fine monochrome grain, bounded to about one intensity level in mid-tones.
            // No temporal animation, no grain on the HUD or fully black/white markings.
            float grain = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))) - 0.5;
            c += vec3(grain * u_grain * 4.0 * l * (1.0-l));
            gl_FragColor = vec4(clamp(c, 0.0, 1.0), 1.0) * v_color;
        }
        """;
    private final ShaderProgram shader;
    private final SpriteBatch batch;
    private final VisualLightingProfile profile;
    private FrameBuffer target;
    private TextureRegion region;
    private boolean capturing, disposed;

    public WorldColorGrade(VisualLightingProfile profile) {
        this.profile = java.util.Objects.requireNonNull(profile);
        shader = new ShaderProgram(VERTEX, FRAGMENT);
        if (!shader.isCompiled()) {
            String log = shader.getLog();
            shader.dispose();
            throw new IllegalStateException("World color grade shader: " + log);
        }
        try { batch = new SpriteBatch(1, shader); }
        catch (RuntimeException | Error failure) { shader.dispose(); throw failure; }
    }

    /** Respect HiDPI but cap target cost. Preserve aspect ratio even above 1920x1440. */
    static float targetScale(int width, int height) {
        return Math.min(1f, Math.min(1920f / Math.max(1,width), 1440f / Math.max(1,height)));
    }

    public void begin(Viewport viewport, Color clear) {
        if (disposed || capturing) throw new IllegalStateException("Invalid world grade capture");
        float sx = Gdx.graphics.getBackBufferWidth() / (float)Math.max(1, Gdx.graphics.getWidth());
        float sy = Gdx.graphics.getBackBufferHeight() / (float)Math.max(1, Gdx.graphics.getHeight());
        int requestedWidth = Math.max(1, Math.round(viewport.getScreenWidth() * sx));
        int requestedHeight = Math.max(1, Math.round(viewport.getScreenHeight() * sy));
        float scale = targetScale(requestedWidth, requestedHeight);
        int width = Math.max(1, Math.round(requestedWidth * scale));
        int height = Math.max(1, Math.round(requestedHeight * scale));
        if (target == null || target.getWidth() != width || target.getHeight() != height) {
            FrameBuffer next = new FrameBuffer(Pixmap.Format.RGBA8888, width, height, false);
            next.getColorBufferTexture().setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
            TextureRegion nextRegion = new TextureRegion(next.getColorBufferTexture());
            nextRegion.flip(false, true);
            if (target != null) target.dispose();
            target = next; region = nextRegion;
        }
        target.begin();
        capturing = true;
        Gdx.gl.glClearColor(clear.r, clear.g, clear.b, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
    }

    public void end() {
        if (!capturing) return;
        capturing = false;
        target.end();
    }

    /** Caller must apply the original fit viewport first. Camera is the same world camera. */
    public void draw(OrthographicCamera camera) {
        if (disposed || capturing || region == null) throw new IllegalStateException("No captured world");
        float w = camera.viewportWidth * camera.zoom, h = camera.viewportHeight * camera.zoom;
        batch.setProjectionMatrix(camera.combined);
        boolean blendEnabled=Gdx.gl.glIsEnabled(GL20.GL_BLEND);
        batch.disableBlending();
        batch.setColor(Color.WHITE);
        batch.begin();
        try {
            shader.setUniformf("u_grade", profile.contrast(), profile.saturation(),
                    profile.shadowCool(), profile.highlightWarm());
            shader.setUniformf("u_grain", profile.filmGrain());
            batch.draw(region, camera.position.x - w/2, camera.position.y - h/2, w, h);
        } finally {
            batch.end();
            batch.enableBlending();
            if (blendEnabled) Gdx.gl.glEnable(GL20.GL_BLEND);
            else Gdx.gl.glDisable(GL20.GL_BLEND);
        }
    }

    @Override public void dispose() {
        if (disposed) return;
        end(); disposed = true;
        try { batch.dispose(); } finally {
            try { shader.dispose(); } finally { if (target != null) target.dispose(); }
        }
    }
}
