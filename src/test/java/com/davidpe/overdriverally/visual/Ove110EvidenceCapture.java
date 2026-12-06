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
import com.davidpe.overdriverally.application.Stage1Session;
import com.davidpe.overdriverally.domain.ambient.AmbientBirdFlock;
import com.davidpe.overdriverally.domain.ambient.BirdConfig;
import com.davidpe.overdriverally.domain.ambient.BirdSnapshot;
import com.davidpe.overdriverally.domain.ambient.BirdSpriteSheet;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.AstraSpriteSheet;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.BirdRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.BrakingPanelRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.ConeRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.GrandstandRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.PracticeTrackTerrainRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.ProjectedShadowStyle;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.TerrainMaterial;
import com.davidpe.overdriverally.infrastructure.gdx.screen.Stage1Screen;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

/**
 * OVE-110 real-GL evidence. Captures the production Stage 1 screen with the ambient bird at
 * 800x600 and 1280x720, a world close-up with the projected shadow, and a deterministic scheduling
 * log. It uses the real renderers and a real OpenGL context; it is not a composition.
 */
public final class Ove110EvidenceCapture extends ApplicationAdapter {

    private static final int[][] RESOLUTIONS = {{800, 600}, {1280, 720}};
    private static final Color CLEAR = new Color(0.09f, 0.10f, 0.13f, 1f);
    private static final double H = 1.0 / 120.0;
    private static final float SHADOW_FOOTPRINT = BirdSpriteSheet.DRAWN_CELL_WORLD * 0.55f;
    private static String outputDirectory = "docs/evidence/ove-110";

    private final StringBuilder log = new StringBuilder(16_384);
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
                captureStageOne(resolution[0], resolution[1]);
            }
            for (int[] resolution : RESOLUTIONS) {
                captureWorldCloseUp(resolution[0], resolution[1]);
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

    private void captureStageOne(int width, int height) {
        Stage1Session session = birdSession();
        Stage1Screen screen = new Stage1Screen(new GameInput(), request -> {},
                new CameraDistanceState(CameraDistance.MEDIA), session, delta -> {});
        FrameBuffer frameBuffer = new FrameBuffer(Pixmap.Format.RGBA8888, width, height, false);
        Set<Integer> capturedFrames = new HashSet<>();
        StringBuilder captured = new StringBuilder();
        try {
            screen.show();
            screen.resize(width, height);
            HdpiUtils.setMode(HdpiMode.Pixels);
            frameBuffer.begin();
            int guard = 0;
            while (capturedFrames.size() < 3 && guard++ < 600) {
                BirdSnapshot bird = session.birdRenderState();
                if (bird.active() && capturedFrames.add(bird.wingFrame())) {
                    screen.render(1f / 60f);
                    String name = "stage1-bird-flap-" + bird.wingFrame() + "-"
                            + width + "x" + height + ".png";
                    write(name, width, height);
                    captured.append("frame=").append(bird.wingFrame())
                            .append(" height=").append(fmt(bird.height()))
                            .append(" ground=(").append(fmt(bird.x())).append(',')
                            .append(fmt(bird.y())).append(") ");
                }
                session.step(DrivingActions.neutral(), H);
            }
            frameBuffer.end();
            HdpiUtils.setMode(HdpiMode.Logical);
        } finally {
            frameBuffer.dispose();
            screen.dispose();
        }
        log.append("Stage 1 ").append(width).append('x').append(height)
                .append(" wing poses: ").append(captured).append('\n');
    }

    private void captureWorldCloseUp(int width, int height) {
        Stage1Session session = birdSession();
        TrackDefinition definition = session.definition();
        OrthographicCamera camera = new OrthographicCamera();
        camera.setToOrtho(false, 800f, 600f);
        camera.zoom = 0.65f;
        camera.position.set(session.astra().x(), session.astra().y() + 55f, 0f);
        camera.update();

        PracticeTrackTerrainRenderer terrain = new PracticeTrackTerrainRenderer(
                definition, TerrainMaterial.RALLY_FINE);
        BrakingPanelRenderer panels = new BrakingPanelRenderer(
                definition.planBrakingPanels().panels());
        GrandstandRenderer grandstands = new GrandstandRenderer(definition.grandstands());
        ConeRenderer cones = new ConeRenderer();
        BirdRenderer birds = new BirdRenderer();
        AstraSpriteSheet sprites = new AstraSpriteSheet();
        SpriteBatch batch = new SpriteBatch();
        FrameBuffer frameBuffer = new FrameBuffer(Pixmap.Format.RGBA8888, width, height, false);
        try {
            HdpiUtils.setMode(HdpiMode.Pixels);
            frameBuffer.begin();
            ScreenUtils.clear(CLEAR);
            terrain.render(camera);
            panels.render(camera);
            grandstands.render(camera);
            cones.render(camera, session.coneRenderStates());
            BirdSnapshot bird = session.birdRenderState();
            birds.renderShadow(camera, bird);
            Astra.Snapshot snapshot = session.visualSnapshot();
            batch.setProjectionMatrix(camera.combined);
            batch.begin();
            snapshot.draw(batch, sprites);
            batch.end();
            birds.renderSprite(camera, bird);
            write("world-bird-shadow-" + width + "x" + height + ".png", width, height);
            frameBuffer.end();
            HdpiUtils.setMode(HdpiMode.Logical);
            log.append("World close-up ").append(width).append('x').append(height)
                    .append(" birdH=").append(fmt(bird.height()))
                    .append(" shadowSize=").append(fmt(BirdRenderer.shadowStyle()
                            .sizeFor(SHADOW_FOOTPRINT, bird.height())))
                    .append(" shadowOffset=(")
                    .append(fmt(BirdRenderer.shadowStyle().offsetXFor(bird.height())))
                    .append(',').append(fmt(BirdRenderer.shadowStyle()
                            .offsetYFor(bird.height())))
                    .append(") alpha=").append(fmt(BirdRenderer.shadowStyle()
                            .alphaFor(bird.height())))
                    .append('\n');
        } finally {
            frameBuffer.dispose();
            batch.dispose();
            sprites.dispose();
            birds.dispose();
            cones.dispose();
            grandstands.dispose();
            panels.dispose();
            terrain.dispose();
        }
    }

    private void appendScheduleAndLifecycleLog() {
        BirdConfig defaults = BirdConfig.defaults();
        log.append("\nOVE-110 ambient bird evidence\n");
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

        AmbientBirdFlock flock = new AmbientBirdFlock(defaults);
        boolean wasActive = false;
        int launches = 0;
        for (int step = 1; step <= 120 * 120; step++) {
            flock.step((float) H, 0f, 0f);
            if (flock.active() && !wasActive) {
                launches++;
                BirdSnapshot bird = flock.snapshot();
                log.append("  launch#").append(launches).append(" t=")
                        .append(fmt((float) (step * H))).append("s heading=")
                        .append(fmt(bird.headingDegrees())).append(" height=")
                        .append(fmt(bird.height())).append(" ground=(")
                        .append(fmt(bird.x())).append(',').append(fmt(bird.y()))
                        .append(")\n");
            }
            if (!flock.active() && wasActive) {
                log.append("  landing t=").append(fmt((float) (step * H))).append("s\n");
            }
            wasActive = flock.active();
        }
        log.append("  launches in 120s of simulation: ").append(launches)
                .append(" (one at a time)\n");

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
        ProjectedShadowStyle coneStyle = ConeRenderer.shadowStyle();
        log.append("\nGeneric shadow projection (same ProjectedShadowRenderer for cones and bird)\n");
        for (float height : new float[] {0f, 75f, 150f, 170f}) {
            log.append("  bird h=").append(fmt(height))
                    .append(" size=").append(fmt(birdStyle.sizeFor(SHADOW_FOOTPRINT, height)))
                    .append(" offset=(").append(fmt(birdStyle.offsetXFor(height)))
                    .append(',').append(fmt(birdStyle.offsetYFor(height)))
                    .append(") alpha=").append(fmt(birdStyle.alphaFor(height))).append('\n');
        }
        log.append("  cone h=40 size=").append(fmt(coneStyle.sizeFor(18f, 40f)))
                .append(" offset=(").append(fmt(coneStyle.offsetXFor(40f))).append(',')
                .append(fmt(coneStyle.offsetYFor(40f))).append(") alpha=")
                .append(fmt(coneStyle.alphaFor(40f))).append('\n');
        log.append("  bird sprite drawn at y+height, shadow at ground y; sprite pass after car\n");
    }

    private static Stage1Session birdSession() {
        Stage1Session session = new Stage1Session(TrackDefinition.FIRST_CIRCUIT,
                immediateConfig());
        for (int step = 0; step < 2_000; step++) {
            BirdSnapshot bird = session.birdRenderState();
            float distance = (float) Math.hypot(bird.x() - session.astra().x(),
                    bird.y() - session.astra().y());
            if (bird.active() && distance < 75f) {
                break;
            }
            session.step(DrivingActions.neutral(), (float) H);
        }
        return session;
    }

    private static BirdConfig immediateConfig() {
        return new BirdConfig(true, 20261206L, 0f, 0f, 1_000f, 1_000f,
                150f, 150f, 190f, 190f, 1_150f, 1.5f, 40f, 4f, 0.4f);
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
