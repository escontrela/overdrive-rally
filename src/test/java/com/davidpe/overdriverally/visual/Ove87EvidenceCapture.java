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
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.AstraSpriteSheet;
import com.davidpe.overdriverally.domain.player.DrivingTuning;
import com.davidpe.overdriverally.domain.track.BrakingPanel;
import com.davidpe.overdriverally.domain.track.BrakingPlan;
import com.davidpe.overdriverally.domain.track.BrakingZonePlan;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.BrakingPanelRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.PracticeTrackTerrainRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.TerrainMaterial;
import com.davidpe.overdriverally.infrastructure.gdx.screen.Stage1Screen;
import java.util.List;

/**
 * OVE-87 real-GL evidence. Two passes, both using production renderers:
 *
 * <ol>
 *   <li>World overview: terrain + cached braking panels + Astra with a fixed camera and the same
 *       zoom for 800x600 and 1280x720, on a straight, a curve and a chicane. This shows the panel
 *       order 150 → 100 → 50 and the widened 194-unit band.</li>
 *   <li>In-game: the real {@link Stage1Screen} at the 150 m panel for all four camera levels and
 *       both resolutions, in two moments: the approach (plate fully ahead) and the pass (plate
 *       behind). Each capture lets the follow camera converge at driving speed first, so the car
 *       uses the real 50% framing and anticipation instead of the 35% spawn framing of a single
 *       teleported frame. That was the bug in the previous evidence: the camera had not moved yet,
 *       so a safe lower-straight sign appeared trapped under the lower-left HUD.</li>
 * </ol>
 *
 * <p>The optional first argument selects the output directory.
 */
public final class Ove87EvidenceCapture extends ApplicationAdapter {

    private static final int[][] RESOLUTIONS = {{800, 600}, {1280, 720}};
    private static final Color CLEAR = new Color(0.09f, 0.10f, 0.13f, 1f);
    private static String outputDirectory = "docs/evidence/ove-87";
    private static final List<WorldScene> WORLD_SCENES = List.of(
            new WorldScene("straight-S01", "S01-chicane", 4.6f),
            new WorldScene("chicane-S07", "S07-link-chicane", 4.2f),
            new WorldScene("curve-S04", "S04-upper-left", 4.2f),
            new WorldScene("u-turn-S09", "S09-u-turn", 4.2f));

    private boolean done;
    private int written;

    public static void main(String[] args) {
        if (args.length > 0 && !args[0].isBlank()) {
            outputDirectory = args[0];
        }
        Lwjgl3ApplicationConfiguration configuration = new Lwjgl3ApplicationConfiguration();
        configuration.setTitle("Overdrive Rally - OVE-87 evidence");
        configuration.setWindowedMode(640, 480);
        configuration.setResizable(false);
        configuration.setInitialVisible(false);
        configuration.setForegroundFPS(60);
        configuration.useVsync(false);
        new Lwjgl3Application(new Ove87EvidenceCapture(), configuration);
    }

    @Override
    public void create() {
        System.out.println("OVE-87 GL_VERSION=" + Gdx.gl.glGetString(GL20.GL_VERSION));
        System.out.println("OVE-87 GL_RENDERER=" + Gdx.gl.glGetString(GL20.GL_RENDERER));
    }

    @Override
    public void render() {
        if (done) {
            Gdx.app.exit();
            return;
        }
        done = true;
        try {
            captureWorldScenes();
            captureInGameZooms();
            System.out.println("OVE-87 evidence captures written: " + written + " -> " + outputDirectory);
        } catch (RuntimeException | Error failure) {
            failure.printStackTrace();
            throw failure;
        } finally {
            Gdx.app.exit();
        }
    }

    private void captureWorldScenes() {
        TrackDefinition definition = TrackDefinition.FIRST_CIRCUIT;
        BrakingPlan plan = definition.planBrakingPanels();
        for (WorldScene scene : WORLD_SCENES) {
            BrakingZonePlan zone = plan.zones().stream()
                    .filter(candidate -> candidate.zone().id().equals(scene.zoneId()))
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException("missing zone " + scene.zoneId()));
            if (zone.panels().size() != 3) {
                throw new IllegalStateException("expected 150/100/50 for " + scene.zoneId());
            }
            for (int[] resolution : RESOLUTIONS) {
                captureWorldScene(definition, zone, scene, resolution[0], resolution[1]);
            }
        }
    }

    private void captureWorldScene(TrackDefinition definition, BrakingZonePlan zone,
            WorldScene scene, int width, int height) {
        PracticeTrack track = definition.track();
        BrakingPanel first = zone.panels().get(0);
        float entry = zone.zone().entryProgress();
        float centreProgress = wrap((first.progress() + entry) / 2f, track.centerlineLength());
        TrackPoint centre = track.pointAt(centreProgress);
        float carProgress = wrap(first.progress() - 120f, track.centerlineLength());
        TrackPoint carPoint = track.pointAt(carProgress);
        TrackPoint carTangent = track.tangentAt(carProgress);

        OrthographicCamera camera = new OrthographicCamera();
        camera.setToOrtho(false, width, height);
        camera.zoom = scene.zoom;
        camera.position.set(centre.x(), centre.y(), 0f);
        camera.update();

        PracticeTrackTerrainRenderer terrain = new PracticeTrackTerrainRenderer(
                definition, TerrainMaterial.RALLY_FINE);
        BrakingPanelRenderer panels = new BrakingPanelRenderer(definition.planBrakingPanels().panels());
        AstraSpriteSheet sprites = new AstraSpriteSheet();
        SpriteBatch batch = new SpriteBatch();
        FrameBuffer frameBuffer = new FrameBuffer(Pixmap.Format.RGBA8888, width, height, false);
        try {
            HdpiUtils.setMode(HdpiMode.Pixels);
            frameBuffer.begin();
            ScreenUtils.clear(CLEAR);
            terrain.render(camera);
            panels.render(camera);
            Astra car = new Astra(carPoint.x(), carPoint.y());
            car.setHeadingDegrees((float) Math.toDegrees(Math.atan2(carTangent.x(), carTangent.y())));
            car.setVelocity(0f, 0f);
            batch.setProjectionMatrix(camera.combined);
            batch.begin();
            car.snapshot().draw(batch, sprites);
            batch.end();
            write("world-" + scene.name + "-" + width + "x" + height + ".png", width, height);
            frameBuffer.end();
            HdpiUtils.setMode(HdpiMode.Logical);
        } finally {
            frameBuffer.dispose();
            batch.dispose();
            sprites.dispose();
            panels.dispose();
            terrain.dispose();
        }
    }

    private void captureInGameZooms() {
        TrackDefinition definition = TrackDefinition.FIRST_CIRCUIT;
        BrakingPlan plan = definition.planBrakingPanels();
        BrakingZonePlan straight = plan.zones().stream()
                .filter(zone -> zone.zone().id().equals("S01-chicane"))
                .findFirst()
                .orElseThrow();
        BrakingPanel first = straight.panels().get(0);
        PracticeTrack track = definition.track();
        // Approach: plate fully ahead after the follow camera has converged at driving speed.
        // Pass: the same plate behind the car, still fully on screen and clear of the HUD.
        float approachProgress = wrap(first.progress() - 300f, track.centerlineLength());
        float passProgress = wrap(first.progress() + 60f, track.centerlineLength());
        for (CameraDistance level : CameraDistance.values()) {
            for (int[] resolution : RESOLUTIONS) {
                captureInGame(definition, approachProgress, level, resolution[0], resolution[1],
                        "stage1-panel150-" + level.name().toLowerCase() + "-"
                                + resolution[0] + "x" + resolution[1] + ".png");
                captureInGame(definition, passProgress, level, resolution[0], resolution[1],
                        "stage1-panel150-" + level.name().toLowerCase() + "-paso-"
                                + resolution[0] + "x" + resolution[1] + ".png");
            }
        }
    }

    private void captureInGame(TrackDefinition definition, float carProgress, CameraDistance level,
            int width, int height, String fileName) {
        PracticeTrack track = definition.track();
        TrackPoint carPoint = track.pointAt(carProgress);
        TrackPoint carTangent = track.tangentAt(carProgress);
        float heading = (float) Math.toDegrees(Math.atan2(carTangent.x(), carTangent.y()));
        Stage1Session session = new Stage1Session(definition);
        session.astra().setPosition(carPoint.x(), carPoint.y());
        session.astra().setHeadingDegrees(heading);
        session.astra().setVelocity(carTangent.x() * DrivingTuning.MAX_ENGINE_SPEED,
                carTangent.y() * DrivingTuning.MAX_ENGINE_SPEED);
        session.reset();
        CameraDistanceState state = new CameraDistanceState(level);
        Stage1Screen screen = new Stage1Screen(new GameInput(), request -> {}, state,
                session, delta -> {});
        FrameBuffer frameBuffer = new FrameBuffer(Pixmap.Format.RGBA8888, width, height, false);
        try {
            screen.show();
            screen.resize(width, height);
            HdpiUtils.setMode(HdpiMode.Pixels);
            frameBuffer.begin();
            // Let the production follow camera converge from its spawn framing to the real
            // driving framing (car near 50%, anticipation capped at 130 units) before capture.
            for (int frame = 0; frame < 120; frame++) {
                screen.render(1f / 60f);
            }
            write(fileName, width, height);
            frameBuffer.end();
            HdpiUtils.setMode(HdpiMode.Logical);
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
            pixmap.getPixels().position(0);
            FileHandle output = new FileHandle(outputDirectory + "/" + name);
            output.parent().mkdirs();
            PixmapIO.writePNG(output, pixmap);
            written++;
            System.out.println("OVE-87 wrote " + output.path() + " (" + width + "x" + height + ")");
        } finally {
            pixmap.dispose();
        }
    }

    private static float wrap(float progress, float length) {
        float wrapped = progress % length;
        return wrapped < 0f ? wrapped + length : wrapped;
    }

    private record WorldScene(String name, String zoneId, float zoom) {
    }
}
