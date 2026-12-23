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
import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.application.garage.CarDescriptor;
import com.davidpe.overdriverally.domain.player.AstraSpriteSheet;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.SurfaceSampler;
import com.davidpe.overdriverally.domain.track.PitStall;
import com.davidpe.overdriverally.domain.track.PracticeTrackPitStalls;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackSurface;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.screen.TrackScreen;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * OVE-200 visual fixture. Captures the production TrackScreen from the circulation lane before
 * parking, then during service and retirement, at both requested viewport sizes.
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
                captureCycle(definition, player, resolution[0], resolution[1]);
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

    /** Captures the circulation approach and the subsequent deterministic service states. */
    private void captureCycle(TrackDefinition definition, PitStall stall, int width, int height) {
        TrackSession approachView = sessionAtApproachEdge(definition, stall);
        if (approachView.playerPitServiceState() != PitServiceSession.State.WAITING) {
            throw new IllegalStateException("approach fixture must begin outside the marked stall");
        }
        capture(approachView, "approach", "WAITING", "car in circulation outside marked bay", width, height);

        // A deterministic parked pose isolates visual service phases. Player access from the
        // circulation lane is separately verified by PitServiceSessionTest with DrivingActions.
        TrackSession session = new TrackSession(definition);
        session.astra().setPosition(stall.position().x(), stall.position().y());
        session.astra().setHeadingDegrees(stall.headingDegrees());
        session.astra().setVelocity(0f, 0f);
        session.step(DrivingActions.neutral(), 1d / 120d);
        if (session.playerPitServiceState() != PitServiceSession.State.APPROACHING) {
            throw new IllegalStateException("parked fixture did not activate its marked stall");
        }
        advance(session, 120); // finish the one-second crew approach
        if (session.playerPitServiceState() != PitServiceSession.State.SERVICE) {
            throw new IllegalStateException("service phase did not start after crew approach");
        }
        capture(session, "service", "SERVICE", "deterministic parked service fixture", width, height);
        capture(session, "service-subaru", "SERVICE", "same production renderer with Subaru art identity",
                width, height, subaruDescriptor());
        advance(session, 30 * 120);
        if (session.playerPitServiceState() != PitServiceSession.State.RETIRING) {
            throw new IllegalStateException("30-second service did not enter retirement");
        }
        capture(session, "retirement", "RETIRING", "deterministic parked service fixture", width, height);
    }

    private TrackSession sessionAtApproachEdge(TrackDefinition definition, PitStall stall) {
        float radians = (float) Math.toRadians(stall.headingDegrees());
        float rightX = (float) Math.cos(radians), rightY = -(float) Math.sin(radians);
        float startX = stall.position().x() - rightX * stall.apronSideSign() * 110f;
        float startY = stall.position().y() - rightY * stall.apronSideSign() * 110f;
        if (!definition.pitLane().isDrivable(startX, startY)
                || new PitServiceSession(stall).isParkedInBay(startX, startY,
                        stall.headingDegrees())) {
            throw new IllegalStateException("pre-service capture pose must be in circulation outside the bay");
        }
        Astra player = new Astra(startX, startY);
        player.setHeadingDegrees(stall.headingDegrees());
        return new TrackSession(player, new SurfaceSampler(new TrackSurface(definition.track(),
                definition.runoff().sand(), definition.pitLane())));
    }

    private void advance(TrackSession session, int ticks) {
        for (int i = 0; i < ticks; i++) session.step(DrivingActions.neutral(), 1d / 120d);
    }

    private void capture(TrackSession session, String phase, String serviceState, String setup,
            int width, int height) {
        capture(session, phase, serviceState, setup, width, height,
                CarCatalog.production().defaultCar());
    }

    private void capture(TrackSession session, String phase, String serviceState, String setup,
            int width, int height, CarDescriptor carArt) {
        // The persistent training ghost's route is unrelated to pit service and passes through
        // this close-up. Hide it for unobstructed art evidence only.
        if (session.practiceGhostVisible()) session.togglePracticeGhost();
        var car = session.visualSnapshot();
        boolean[] freezeSessionForCameraWarmup = {true};
        TrackScreen screen = new TrackScreen(new GameInput(), request -> {},
                new CameraDistanceState(CameraDistance.CERCANA), session,
                delta -> { if (!freezeSessionForCameraWarmup[0]) {
                    session.step(DrivingActions.neutral(), delta);
                } }, () -> true,
                ignored -> {}, null, null, carArt);
        FrameBuffer frameBuffer = new FrameBuffer(Pixmap.Format.RGBA8888, width, height, false);
        try {
            screen.show();
            screen.resize(width, height);
            HdpiUtils.setMode(HdpiMode.Pixels);
            frameBuffer.begin();
            for (int i = 0; i < 120; i++) screen.render(FRAME);
            freezeSessionForCameraWarmup[0] = false;
            write(phase + "-" + width + "x" + height, width, height);
            frameBuffer.end();
            HdpiUtils.setMode(HdpiMode.Logical);
            log.append(String.format(Locale.ROOT,
                    "FIXTURE production TrackScreen; phase=%s serviceState=%s size=%dx%d "
                            + "car=(%.1f,%.1f) heading=%.1f snapshot=resolved vehicle pose; setup=%s%n",
                    phase, serviceState, width, height,
                    car.x(), car.y(), car.headingDegrees(), setup));
        } finally {
            frameBuffer.dispose();
            screen.dispose();
        }
    }

    private static CarDescriptor subaruDescriptor() {
        return new CarDescriptor("subaru-impreza-gc8-training-rival", "Subaru Impreza GC8/22B",
                "OVE-199 rival-only Subaru artwork used for crew palette evidence",
                "assets/images/vehicles/subaru-impreza-gc8-training-rival-normal-v1.png",
                "assets/images/vehicles/subaru-impreza-gc8-training-rival-normal-v1.png",
                AstraSpriteSheet.SUBARU_IMPREZA_GC8_TRAINING_RIVAL,
                null, null, null, null, null);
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
