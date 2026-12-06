package com.davidpe.overdriverally.visual;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.graphics.glutils.HdpiMode;
import com.badlogic.gdx.graphics.glutils.HdpiUtils;
import com.badlogic.gdx.utils.ScreenUtils;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.AstraSpriteSheet;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.PracticeTrackTerrainRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.TerrainMaterial;

/**
 * OVE-87 width-only evidence harness. It deliberately uses only classes that already existed
 * before this issue, so the exact same source can run on {@code main} (before, width 160) and on
 * the feature branch (after, width 194). The camera, zoom, car, progress and resolutions are
 * identical in both runs; any pixel difference in the asphalt band is the real widening, not a
 * camera or zoom change.
 *
 * <p>Arguments: {@code outputDirectory prefix}. Example:
 * {@code docs/evidence/ove-87 width-after} or an absolute directory and {@code width-before}.
 */
public final class Ove87WidthCapture extends ApplicationAdapter {

    private static final int[][] RESOLUTIONS = {{800, 600}, {1280, 720}};
    private static final float ZOOM = 1.25f;
    private static final Scene[] SCENES = {
            new Scene("straight", 0.052f),
            new Scene("chicane", 0.112f),
            new Scene("curve", 0.349f)
    };
    private static final Color CLEAR = new Color(0.09f, 0.10f, 0.13f, 1f);

    private static String outputDirectory = "docs/evidence/ove-87";
    private static String prefix = "width-after";

    private int sceneIndex;
    private int resolutionIndex;
    private int written;

    public static void main(String[] args) {
        if (args.length > 0 && !args[0].isBlank()) {
            outputDirectory = args[0];
        }
        if (args.length > 1 && !args[1].isBlank()) {
            prefix = args[1];
        }
        Lwjgl3ApplicationConfiguration configuration = new Lwjgl3ApplicationConfiguration();
        configuration.setTitle("Overdrive Rally - OVE-87 width evidence");
        configuration.setWindowedMode(640, 480);
        configuration.setResizable(false);
        configuration.setInitialVisible(false);
        configuration.setForegroundFPS(60);
        configuration.useVsync(false);
        new Lwjgl3Application(new Ove87WidthCapture(), configuration);
    }

    @Override
    public void create() {
        System.out.println("OVE-87 WIDTH GL_VERSION=" + Gdx.gl.glGetString(GL20.GL_VERSION));
        PracticeTrack track = TrackDefinition.FIRST_CIRCUIT.track();
        System.out.printf("OVE-87 WIDTH source width=%.1f halfWidth=%.1f zoom=%.3f prefix=%s%n",
                track.width(), track.halfWidth(), ZOOM, prefix);
    }

    @Override
    public void render() {
        if (sceneIndex >= SCENES.length) {
            Gdx.app.exit();
            return;
        }
        capture(SCENES[sceneIndex], RESOLUTIONS[resolutionIndex][0], RESOLUTIONS[resolutionIndex][1]);
        resolutionIndex++;
        if (resolutionIndex >= RESOLUTIONS.length) {
            resolutionIndex = 0;
            sceneIndex++;
        }
    }

    private void capture(Scene scene, int width, int height) {
        PracticeTrack track = TrackDefinition.FIRST_CIRCUIT.track();
        float progress = track.centerlineLength() * scene.progressFraction;
        TrackPoint carPoint = track.pointAt(progress);
        TrackPoint tangent = track.tangentAt(progress);

        OrthographicCamera camera = new OrthographicCamera();
        camera.setToOrtho(false, width, height);
        camera.zoom = ZOOM;
        camera.position.set(carPoint.x(), carPoint.y(), 0f);
        camera.update();

        PracticeTrackTerrainRenderer terrain = new PracticeTrackTerrainRenderer(
                TrackDefinition.FIRST_CIRCUIT, TerrainMaterial.RALLY_FINE);
        AstraSpriteSheet sprites = new AstraSpriteSheet();
        SpriteBatch batch = new SpriteBatch();
        FrameBuffer frameBuffer = new FrameBuffer(Pixmap.Format.RGBA8888, width, height, false);
        try {
            HdpiUtils.setMode(HdpiMode.Pixels);
            frameBuffer.begin();
            ScreenUtils.clear(CLEAR);
            terrain.render(camera);
            Astra car = new Astra(carPoint.x(), carPoint.y());
            car.setHeadingDegrees((float) Math.toDegrees(Math.atan2(tangent.x(), tangent.y())));
            car.setVelocity(0f, 0f);
            batch.setProjectionMatrix(camera.combined);
            batch.begin();
            car.snapshot().draw(batch, sprites);
            batch.end();
            write(scene.name + "-" + width + "x" + height + ".png", width, height);
            frameBuffer.end();
            HdpiUtils.setMode(HdpiMode.Logical);
        } finally {
            frameBuffer.dispose();
            batch.dispose();
            sprites.dispose();
            terrain.dispose();
        }
    }

    private void write(String name, int width, int height) {
        byte[] pixels = ScreenUtils.getFrameBufferPixels(0, 0, width, height, true);
        Pixmap pixmap = new Pixmap(width, height, Pixmap.Format.RGBA8888);
        try {
            pixmap.getPixels().clear();
            pixmap.getPixels().put(pixels);
            pixmap.getPixels().position(0);
            FileHandle output = new FileHandle(outputDirectory + "/" + prefix + "-" + name);
            output.parent().mkdirs();
            PixmapIO.writePNG(output, pixmap);
            written++;
            System.out.println("OVE-87 WIDTH wrote " + output.path() + " (" + width + "x" + height + ")");
        } finally {
            pixmap.dispose();
        }
    }

    @Override
    public void dispose() {
        System.out.println("OVE-87 WIDTH captures written: " + written + " -> " + outputDirectory);
    }

    private record Scene(String name, float progressFraction) {
    }
}
