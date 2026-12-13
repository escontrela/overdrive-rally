package com.davidpe.overdriverally.visual;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.graphics.glutils.HdpiMode;
import com.badlogic.gdx.graphics.glutils.HdpiUtils;
import com.badlogic.gdx.utils.ScreenUtils;
import com.davidpe.overdriverally.application.Stage1Session;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.track.ControlTowerPlacement;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.screen.Stage1Screen;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * OVE-160–OVE-164 evidence harness. Renders the production Stage 1 screen (real terrain, pit
 * lane, grandstands, car and HUD) driving abreast of each control tower with the normal MEDIA
 * follow camera at 800x600 and 1280x720 (the moving follow camera drops its parked initial
 * offset, as in real driving), plus the north tower parked abreast at all five CameraDistance
 * levels at 800x600. No mock geometry is used; the session is driven through the same
 * fixed-step path as the driving scenes of the OVE-139 harness.
 *
 * <p>An optional first argument selects the output directory (default {@code docs/evidence/ove-160}).
 */
public final class Ove160EvidenceCapture extends ApplicationAdapter {

    private static final int[][] RESOLUTIONS = {{800, 600}, {1280, 720}};
    private static final float FRAME = 1f / 60f;

    private static String outputDirectory = "docs/evidence/ove-160";
    private final StringBuilder log = new StringBuilder(8_000);
    private boolean done;
    private int written;

    public static void main(String[] args) {
        if (args.length > 0 && !args[0].isBlank()) {
            outputDirectory = args[0];
        }
        Lwjgl3ApplicationConfiguration configuration = new Lwjgl3ApplicationConfiguration();
        configuration.setTitle("Overdrive Rally - OVE-160 evidence");
        configuration.setWindowedMode(640, 480);
        configuration.setResizable(false);
        configuration.setInitialVisible(false);
        configuration.setForegroundFPS(60);
        configuration.useVsync(false);
        new Lwjgl3Application(new Ove160EvidenceCapture(), configuration);
    }

    @Override
    public void create() {
        System.out.println("OVE-160 GL_VERSION=" + Gdx.gl.glGetString(GL20.GL_VERSION));
        System.out.println("OVE-160 GL_RENDERER=" + Gdx.gl.glGetString(GL20.GL_RENDERER));
    }

    @Override
    public void render() {
        if (done) {
            Gdx.app.exit();
            return;
        }
        done = true;
        try {
            TrackDefinition definition = TrackDefinition.FIRST_CIRCUIT;
            for (ControlTowerPlacement tower : definition.controlTowers()) {
                String scene = tower.id().toLowerCase(Locale.ROOT).replace('_', '-');
                for (int[] resolution : RESOLUTIONS) {
                    captureDriving(definition, tower, scene + "-drive-media",
                            resolution[0], resolution[1]);
                }
            }
            ControlTowerPlacement north = definition.controlTowers().get(0);
            for (CameraDistance distance : CameraDistance.values()) {
                String scene = "ct-s00-north-" + distance.name().toLowerCase(Locale.ROOT)
                        .replace('_', '-');
                captureParked(definition, north, scene, 800, 600, distance);
            }
            Path logPath = Path.of(outputDirectory, "capture.log");
            Files.createDirectories(logPath.getParent());
            Files.writeString(logPath, log, StandardCharsets.UTF_8);
            System.out.println("OVE-160 wrote " + logPath);
            System.out.println("OVE-160 evidence captures written: " + written
                    + " -> " + outputDirectory);
        } catch (IOException | RuntimeException | Error failure) {
            failure.printStackTrace();
            throw new RuntimeException(failure);
        } finally {
            Gdx.app.exit();
        }
    }

    /** Drives along the straight toward the tower anchor so the moving camera settles on it. */
    private void captureDriving(TrackDefinition definition, ControlTowerPlacement tower,
            String name, int width, int height) {
        PracticeTrack track = definition.track();
        float startProgress = tower.progress() - 650f;
        TrackPoint start = track.pointAt(startProgress);
        TrackPoint tangent = track.tangentAt(startProgress);
        log.append(String.format(Locale.ROOT,
                "Scene %s: tower %s centre=(%.0f,%.0f) progress=%.0f lateral=%.0f "
                        + "spriteRotation=%.1f mirrored=%s; car drives the centreline from "
                        + "progress %.0f toward the tower with MEDIA follow camera.%n",
                name, tower.id(), tower.centerX(), tower.centerY(), tower.progress(),
                tower.lateralOffset(), tower.spriteRotationDegrees(), tower.mirrored(),
                startProgress));
        Stage1Session session = new Stage1Session(definition);
        session.astra().setPosition(start.x(), start.y());
        session.astra().setHeadingDegrees(headingDegrees(tangent));
        session.astra().setVelocity(0f, 0f);
        session.reset();
        Stage1Screen screen = new Stage1Screen(new GameInput(), request -> {},
                new CameraDistanceState(CameraDistance.MEDIA), session,
                delta -> session.step(new DrivingActions(1f, 0f, 0f, false), delta));
        captureScreen(screen, session, name, width, height, 170);
    }

    private void captureParked(TrackDefinition definition, ControlTowerPlacement tower,
            String name, int width, int height, CameraDistance distance) {
        PracticeTrack track = definition.track();
        TrackPoint car = track.pointAt(tower.progress());
        TrackPoint tangent = track.tangentAt(tower.progress());
        log.append(String.format(Locale.ROOT,
                "Scene %s: tower %s centre=(%.0f,%.0f) progress=%.0f lateral=%.0f "
                        + "spriteRotation=%.1f mirrored=%s; car parked on the centreline "
                        + "abreast of it (%.0f,%.0f) with %s follow camera.%n",
                name, tower.id(), tower.centerX(), tower.centerY(), tower.progress(),
                tower.lateralOffset(), tower.spriteRotationDegrees(), tower.mirrored(),
                car.x(), car.y(), distance));
        Stage1Session session = new Stage1Session(definition);
        session.astra().setPosition(car.x(), car.y());
        session.astra().setHeadingDegrees(headingDegrees(tangent));
        session.astra().setVelocity(0f, 0f);
        session.reset();
        session.step(DrivingActions.neutral(), 1d / 120d);
        Stage1Screen screen = new Stage1Screen(new GameInput(), request -> {},
                new CameraDistanceState(distance), session,
                delta -> session.step(DrivingActions.neutral(), delta));
        captureScreen(screen, session, name, width, height, 110);
    }

    private void captureScreen(Stage1Screen screen, Stage1Session session, String name,
            int width, int height, int frames) {
        FrameBuffer frameBuffer = new FrameBuffer(Pixmap.Format.RGBA8888, width, height, false);
        try {
            screen.show();
            screen.resize(width, height);
            HdpiUtils.setMode(HdpiMode.Pixels);
            frameBuffer.begin();
            for (int frame = 0; frame < frames; frame++) {
                screen.render(FRAME);
            }
            log.append(String.format(Locale.ROOT,
                    "  capture %s-%dx%d car=(%.0f,%.0f)%n",
                    name, width, height, session.astra().x(), session.astra().y()));
            writeCapture(name + "-" + width + "x" + height, width, height);
            frameBuffer.end();
            HdpiUtils.setMode(HdpiMode.Logical);
        } finally {
            frameBuffer.dispose();
            screen.dispose();
        }
    }

    private void writeCapture(String name, int width, int height) {
        byte[] pixels = ScreenUtils.getFrameBufferPixels(0, 0, width, height, true);
        Pixmap pixmap = new Pixmap(width, height, Pixmap.Format.RGBA8888);
        try {
            pixmap.getPixels().clear();
            pixmap.getPixels().put(pixels);
            PixmapIO.writePNG(new FileHandle(outputDirectory + "/" + name + ".png"), pixmap);
            written++;
            System.out.println("OVE-160 wrote " + outputDirectory + "/" + name + ".png");
        } finally {
            pixmap.dispose();
        }
    }

    private static float headingDegrees(TrackPoint tangent) {
        float degrees = (float) Math.toDegrees(Math.atan2(tangent.x(), tangent.y()));
        degrees %= 360f;
        return degrees < 0f ? degrees + 360f : degrees;
    }
}
