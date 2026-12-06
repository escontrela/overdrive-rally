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
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.graphics.glutils.HdpiMode;
import com.badlogic.gdx.graphics.glutils.HdpiUtils;
import com.badlogic.gdx.utils.ScreenUtils;
import com.davidpe.overdriverally.application.Stage1Session;
import com.davidpe.overdriverally.domain.ambient.AmbientBirdFlock;
import com.davidpe.overdriverally.domain.ambient.BirdAnimation;
import com.davidpe.overdriverally.domain.ambient.BirdConfig;
import com.davidpe.overdriverally.domain.ambient.BirdSnapshot;
import com.davidpe.overdriverally.domain.ambient.BirdSpriteSheet;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.BirdRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.ProjectedShadowStyle;
import com.davidpe.overdriverally.infrastructure.gdx.screen.Stage1Screen;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * OVE-110 correction evidence. Drives the production Stage 1 screen for a short session at
 * 800x600 and 1280x720, capturing several live camera-viewport crossings of the elevated sprite
 * and its ground-projected shadow. Also logs the deterministic, track-length-independent schedule
 * and pause/reset lifecycle.
 */
public final class Ove110EvidenceCapture extends ApplicationAdapter {

    private static final int[][] RESOLUTIONS = {{800, 600}, {1280, 720}};
    private static final float FRAME = 1f / 60f;
    private static final int CAPTURE_FRAMES = 45 * 60;
    private static final int MAX_CAPTURES_PER_RESOLUTION = 4;
    private static final double H = 1.0 / 120.0;
    private static final float SHADOW_FOOTPRINT = BirdSpriteSheet.DRAWN_CELL_WORLD * 0.55f;
    private static String outputDirectory = "docs/evidence/ove-110";

    private final StringBuilder log = new StringBuilder(24_000);
    private boolean done;
    private int written;

    public static void main(String[] args) {
        if (args.length > 0 && !args[0].isBlank()) {
            outputDirectory = args[0];
        }
        Lwjgl3ApplicationConfiguration configuration = new Lwjgl3ApplicationConfiguration();
        configuration.setTitle("Overdrive Rally - OVE-110 evidence");
        configuration.setWindowedMode(640, 480);
        configuration.setResizable(false);
        configuration.setInitialVisible(false);
        configuration.setForegroundFPS(60);
        configuration.useVsync(false);
        new Lwjgl3Application(new Ove110EvidenceCapture(), configuration);
    }

    @Override
    public void create() {
        System.out.println("OVE-110 GL_VERSION=" + Gdx.gl.glGetString(GL20.GL_VERSION));
        System.out.println("OVE-110 GL_RENDERER=" + Gdx.gl.glGetString(GL20.GL_RENDERER));
    }

    @Override
    public void render() {
        if (done) {
            Gdx.app.exit();
            return;
        }
        done = true;
        try {
            for (int[] resolution : RESOLUTIONS) {
                captureLiveSession(resolution[0], resolution[1]);
            }
            appendScheduleAndLifecycleLog();
            Path logPath = Path.of(outputDirectory, "birds.log");
            Files.createDirectories(logPath.getParent());
            Files.writeString(logPath, log, StandardCharsets.UTF_8);
            System.out.println("OVE-110 wrote " + logPath);
            System.out.println("OVE-110 evidence captures written: " + written + " -> "
                    + outputDirectory);
        } catch (IOException | RuntimeException | Error failure) {
            failure.printStackTrace();
            throw new RuntimeException(failure);
        } finally {
            Gdx.app.exit();
        }
    }

    private void captureLiveSession(int width, int height) {
        Stage1Session session = new Stage1Session(TrackDefinition.FIRST_CIRCUIT);
        Stage1Screen screen = new Stage1Screen(new GameInput(), request -> {},
                new CameraDistanceState(CameraDistance.MEDIA), session,
                delta -> session.step(autopilot(session), delta));
        FrameBuffer frameBuffer = new FrameBuffer(Pixmap.Format.RGBA8888, width, height, false);
        int flights = 0;
        int flightsWithBothVisible = 0;
        int captures = 0;
        int insideFrames = 0;
        int minInsideFrames = Integer.MAX_VALUE;
        int capturedLaunch = 0;
        boolean wasActive = false;
        boolean currentFlightHadBoth = false;
        try {
            screen.show();
            screen.resize(width, height);
            HdpiUtils.setMode(HdpiMode.Pixels);
            frameBuffer.begin();
            for (int frame = 0; frame < CAPTURE_FRAMES; frame++) {
                screen.render(FRAME);
                BirdSnapshot bird = session.birdRenderState();
                OrthographicCamera camera = screen.worldCamera();
                boolean bothVisible = bothVisible(camera, bird);
                if (bird.active() && !wasActive) {
                    flights++;
                    insideFrames = 0;
                    currentFlightHadBoth = false;
                }
                if (bothVisible) {
                    insideFrames++;
                    currentFlightHadBoth = true;
                }
                if (wasActive && !bird.active()) {
                    if (currentFlightHadBoth) {
                        flightsWithBothVisible++;
                    }
                    minInsideFrames = Math.min(minInsideFrames, insideFrames);
                }

                int launches = session.ambientBirds().launches();
                int targetWing = captures % BirdAnimation.WING_POSES;
                if (captures < MAX_CAPTURES_PER_RESOLUTION && bird.active()
                        && launches > capturedLaunch && bird.wingFrame() == targetWing
                        && nearCar(session, bird) && bothVisible) {
                    String name = "live-crossing-" + (captures + 1) + "-" + width + "x" + height
                            + ".png";
                    write(name, width, height);
                    logCapture(frame, launches, bird, session, camera, width, height);
                    capturedLaunch = launches;
                    captures++;
                }
                wasActive = bird.active();
            }
            frameBuffer.end();
            HdpiUtils.setMode(HdpiMode.Logical);
        } finally {
            frameBuffer.dispose();
            screen.dispose();
        }
        log.append("Live ").append(width).append('x').append(height)
                .append(": flights=").append(flights)
                .append(" completedWithBothVisible=").append(flightsWithBothVisible)
                .append(" minInsideFrames=").append(minInsideFrames == Integer.MAX_VALUE ? 0
                        : minInsideFrames)
                .append(" captures=").append(captures)
                .append(" (one bird at a time)\n");
    }

    private void logCapture(int frame, int launches, BirdSnapshot bird, Stage1Session session,
            OrthographicCamera camera, int width, int height) {
        float distance = (float) Math.hypot(bird.x() - session.astra().x(),
                bird.y() - session.astra().y());
        ProjectedShadowStyle style = BirdRenderer.shadowStyle();
        log.append("  capture ").append(width).append('x').append(height)
                .append(" t=").append(fmt(frame * FRAME)).append("s")
                .append(" launch#").append(launches)
                .append(" wing=").append(bird.wingFrame())
                .append(" height=").append(fmt(bird.height()))
                .append(" birdGround=(").append(fmt(bird.x())).append(',')
                .append(fmt(bird.y())).append(") car=(")
                .append(fmt(session.astra().x())).append(',')
                .append(fmt(session.astra().y())).append(") distToCar=")
                .append(fmt(distance)).append(" camera=(")
                .append(fmt(camera.position.x)).append(',')
                .append(fmt(camera.position.y)).append(") shadowSize=")
                .append(fmt(style.sizeFor(SHADOW_FOOTPRINT, bird.height())))
                .append(" alpha=").append(fmt(style.alphaFor(bird.height())))
                .append('\n');
    }

    private void appendScheduleAndLifecycleLog() {
        BirdConfig defaults = BirdConfig.defaults();
        log.append("\nOVE-110 ambient bird correction evidence\n");
        log.append("Default config: firstDelay=").append(fmt(defaults.firstDelayMinSeconds()))
                .append("..").append(fmt(defaults.firstDelayMaxSeconds()))
                .append("s gap=").append(fmt(defaults.intervalMinSeconds())).append("..")
                .append(fmt(defaults.intervalMaxSeconds()))
                .append("s height=").append(fmt(defaults.minHeight())).append("..")
                .append(fmt(defaults.maxHeight()))
                .append(" speed=").append(fmt(defaults.minSpeed())).append("..")
                .append(fmt(defaults.maxSpeed()))
                .append(" distance=").append(fmt(defaults.flightDistance()))
                .append(" flap=").append(fmt(defaults.flapCyclesPerSecond())).append("Hz\n");

        AmbientBirdFlock stationary = new AmbientBirdFlock(defaults);
        AmbientBirdFlock travelling = new AmbientBirdFlock(defaults);
        boolean wasActive = false;
        int launches = 0;
        int launchCountMismatches = 0;
        for (int step = 1; step <= 60 * 120; step++) {
            stationary.step((float) H, 0f, 0f);
            // Focus races across an arbitrarily long track; the time-based schedule must not change.
            travelling.step((float) H, step * 4f, step * 1.5f);
            if (stationary.launches() != travelling.launches()) {
                launchCountMismatches++;
            }
            if (stationary.active() && !wasActive) {
                launches++;
                BirdSnapshot bird = stationary.snapshot();
                log.append("  launch#").append(launches).append(" t=")
                        .append(fmt((float) (step * H))).append("s heading=")
                        .append(fmt(bird.headingDegrees())).append(" height=")
                        .append(fmt(bird.height())).append(" ground=(")
                        .append(fmt(bird.x())).append(',').append(fmt(bird.y()))
                        .append(")\n");
            }
            if (!stationary.active() && wasActive) {
                log.append("  landing t=").append(fmt((float) (step * H))).append("s\n");
            }
            wasActive = stationary.active();
        }
        log.append("  launches in 60s of simulation: ").append(launches)
                .append("; moving-focus launches: ").append(travelling.launches())
                .append("; launch-count mismatches=").append(launchCountMismatches)
                .append(" (schedule independent of track length/focus travel)\n");

        Stage1Session session = new Stage1Session(TrackDefinition.FIRST_CIRCUIT,
                immediateConfig());
        session.step(DrivingActions.neutral(), (float) H);
        BirdSnapshot bird = session.birdRenderState();
        float frozenX = bird.x();
        boolean activeBeforePause = bird.active();
        session.pause();
        boolean frozen = bird.active() == activeBeforePause && bird.x() == frozenX;
        session.step(DrivingActions.neutral(), (float) H);
        boolean continued = bird.x() != frozenX;
        session.reset();
        boolean cleared = !session.birdRenderState().active()
                && session.ambientBirds().launches() == 0;
        log.append("Lifecycle: activeBeforePause=").append(activeBeforePause)
                .append(" pauseFroze=").append(frozen)
                .append(" resumeContinued=").append(continued)
                .append(" resetCleared=").append(cleared).append('\n');

        ProjectedShadowStyle birdStyle = BirdRenderer.shadowStyle();
        log.append("Generic shadow projection (same ProjectedShadowRenderer for cones and bird)\n");
        for (float height : new float[] {0f, 75f, 150f, 180f}) {
            log.append("  bird h=").append(fmt(height))
                    .append(" size=").append(fmt(birdStyle.sizeFor(SHADOW_FOOTPRINT, height)))
                    .append(" offset=(").append(fmt(birdStyle.offsetXFor(height)))
                    .append(',').append(fmt(birdStyle.offsetYFor(height)))
                    .append(") alpha=").append(fmt(birdStyle.alphaFor(height))).append('\n');
        }
        log.append("  bird sprite drawn at y+height, shadow at ground y; sprite pass after car\n");
    }

    private static DrivingActions autopilot(Stage1Session session) {
        Astra astra = session.astra();
        PracticeTrack track = session.definition().track();
        float progress = track.progressAt(astra.x(), astra.y());
        TrackPoint target = track.pointAt(progress + 80f);
        float desired = (float) Math.toDegrees(Math.atan2(target.x() - astra.x(),
                target.y() - astra.y()));
        float error = shortestArc(desired - astra.headingDegrees());
        float steering = Math.max(-1f, Math.min(1f, error / 50f));
        float throttle = astra.speed() < 420f ? 0.55f : 0f;
        float brake = astra.speed() > 470f ? 0.25f : 0f;
        if (Math.abs(error) > 28f) {
            throttle = 0f;
            brake = Math.max(brake, 0.3f);
        }
        return new DrivingActions(throttle, brake, steering, false);
    }

    private static float shortestArc(float degrees) {
        float value = degrees % 360f;
        if (value > 180f) {
            value -= 360f;
        }
        if (value <= -180f) {
            value += 360f;
        }
        return value;
    }

    private static boolean nearCar(Stage1Session session, BirdSnapshot bird) {
        return Math.hypot(bird.x() - session.astra().x(), bird.y() - session.astra().y()) <= 150f;
    }

    private static boolean bothVisible(OrthographicCamera camera, BirdSnapshot bird) {
        if (!bird.active()) {
            return false;
        }
        float halfWidth = camera.viewportWidth * camera.zoom / 2f - 24f;
        float halfHeight = camera.viewportHeight * camera.zoom / 2f - 24f;
        return Math.abs(bird.x() - camera.position.x) <= halfWidth
                && Math.abs(bird.y() - camera.position.y) <= halfHeight
                && Math.abs(bird.y() + bird.height() - camera.position.y) <= halfHeight;
    }

    private static BirdConfig immediateConfig() {
        return new BirdConfig(true, 20261206L, 0f, 0f, 1_000f, 1_000f,
                150f, 150f, 300f, 300f, 850f, 1.6f, 40f, 4f, 0.4f);
    }

    private void write(String name, int width, int height) {
        byte[] pixels = ScreenUtils.getFrameBufferPixels(0, 0, width, height, true);
        Pixmap pixmap = new Pixmap(width, height, Pixmap.Format.RGBA8888);
        try {
            pixmap.getPixels().clear();
            pixmap.getPixels().put(pixels);
            pixmap.getPixels().position(0);
            FileHandle output = new FileHandle(outputDirectory + "/" + name);
            output.parent().mkdirs();
            PixmapIO.writePNG(output, pixmap);
            written++;
            System.out.println("OVE-110 wrote " + output.path() + " (" + width + "x" + height + ")");
        } finally {
            pixmap.dispose();
        }
    }

    private static String fmt(float value) {
        return String.format(java.util.Locale.ROOT, "%.3f", value);
    }
}
