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
import com.davidpe.overdriverally.application.PitServiceSession;
import com.davidpe.overdriverally.application.TrackSession;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.track.PitStall;
import com.davidpe.overdriverally.domain.track.PracticeTrackPitStalls;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.screen.TrackScreen;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * OVE-200 visual fixture. Captures the production TrackScreen and real pit geometry at the
 * service stall in approach, service, and retirement states for 800x600 and 1280x720.
 */
public final class Ove200EvidenceCapture extends ApplicationAdapter {
    private static final int[][] RESOLUTIONS = {{800, 600}, {1280, 720}};
    private static final float FRAME = 1f / 60f;
    private static String outputDirectory = "docs/evidence/ove-200";
    private final StringBuilder log = new StringBuilder(4_000);
    private boolean done;
    private int written;

    public static void main(String[] args) {
        if (args.length > 0 && !args[0].isBlank()) outputDirectory = args[0];
        Lwjgl3ApplicationConfiguration config = new Lwjgl3ApplicationConfiguration();
        config.setTitle("Overdrive Rally - OVE-200 visual fixture");
        config.setWindowedMode(640, 480);
        config.setResizable(false);
        config.setInitialVisible(false);
        config.setForegroundFPS(60);
        config.useVsync(false);
        new Lwjgl3Application(new Ove200EvidenceCapture(), config);
    }

    @Override public void create() {
        System.out.println("OVE-200 fixture GL_VERSION=" + Gdx.gl.glGetString(GL20.GL_VERSION));
        System.out.println("OVE-200 fixture GL_RENDERER=" + Gdx.gl.glGetString(GL20.GL_RENDERER));
    }

    @Override public void render() {
        if (done) { Gdx.app.exit(); return; }
        done = true;
        try {
            var definition = TrackDefinition.FIRST_CIRCUIT;
            PitStall player = PracticeTrackPitStalls.create(definition.track(), definition.pitLane()).get(1);
            for (int[] resolution : RESOLUTIONS) {
                capture(definition, player, "approach", resolution[0], resolution[1], 60);
                capture(definition, player, "service", resolution[0], resolution[1], 120 + 600);
                capture(definition, player, "retirement", resolution[0], resolution[1], 120 + 3600 + 60);
            }
            Path logPath = Path.of(outputDirectory, "ove200-fixture.log");
            Files.createDirectories(logPath.getParent());
            Files.writeString(logPath, log, StandardCharsets.UTF_8);
            System.out.println("OVE-200 fixture wrote " + written + " production TrackScreen captures to "
                    + outputDirectory);
        } catch (Exception failure) {
            failure.printStackTrace();
            throw new RuntimeException(failure);
        } finally {
            Gdx.app.exit();
        }
    }

    /** Steps a real session from a deterministic parked pose, then draws the production screen. */
    private void capture(TrackDefinition definition, PitStall stall, String phase,
            int width, int height, int ticksAfterArrival) {
        TrackSession session = new TrackSession(definition);
        session.astra().setPosition(stall.position().x(), stall.position().y());
        session.astra().setHeadingDegrees(stall.headingDegrees());
        session.astra().setVelocity(0f, 0f);
        session.step(DrivingActions.neutral(), 1d / 120d); // real fixed-step service arrival
        if (session.playerPitServiceState() != PitServiceSession.State.APPROACHING) {
            throw new IllegalStateException("fixture car did not enter its marked pit stall");
        }
        for (int i = 0; i < ticksAfterArrival; i++) {
            session.step(DrivingActions.neutral(), 1d / 120d);
        }
        PitServiceSession.State expected = switch (phase) {
            case "approach" -> PitServiceSession.State.APPROACHING;
            case "service" -> PitServiceSession.State.SERVICE;
            case "retirement" -> PitServiceSession.State.RETIRING;
            default -> throw new IllegalArgumentException("unknown fixture phase " + phase);
        };
        if (session.playerPitServiceState() != expected) {
            throw new IllegalStateException("expected " + expected + " but got "
                    + session.playerPitServiceState());
        }
        var car = session.visualSnapshot();
        TrackScreen screen = new TrackScreen(new GameInput(), request -> {},
                new CameraDistanceState(CameraDistance.MEDIA), session,
                delta -> session.step(DrivingActions.neutral(), delta));
        FrameBuffer frameBuffer = new FrameBuffer(Pixmap.Format.RGBA8888, width, height, false);
        try {
            screen.show();
            screen.resize(width, height);
            HdpiUtils.setMode(HdpiMode.Pixels);
            frameBuffer.begin();
            screen.render(FRAME);
            write(phase + "-" + width + "x" + height, width, height);
            frameBuffer.end();
            HdpiUtils.setMode(HdpiMode.Logical);
            log.append(String.format(Locale.ROOT,
                    "FIXTURE production TrackScreen; phase=%s size=%dx%d car=(%.1f,%.1f) heading=%.1f "
                            + "snapshot=resolved vehicle pose%n", phase, width, height,
                    car.x(), car.y(), car.headingDegrees()));
        } finally {
            frameBuffer.dispose();
            screen.dispose();
        }
    }

    private void write(String name, int width, int height) {
        byte[] pixels = ScreenUtils.getFrameBufferPixels(0, 0, width, height, true);
        Pixmap pixmap = new Pixmap(width, height, Pixmap.Format.RGBA8888);
        try {
            pixmap.getPixels().clear();
            pixmap.getPixels().put(pixels);
            PixmapIO.writePNG(new FileHandle(outputDirectory + "/ove200-crew-" + name + ".png"), pixmap);
            written++;
        } finally {
            pixmap.dispose();
        }
    }
}
