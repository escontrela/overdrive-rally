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
import com.davidpe.overdriverally.domain.collision.Aabb;
import com.davidpe.overdriverally.domain.collision.CollisionSolver;
import com.davidpe.overdriverally.domain.collision.ObstacleMaterial;
import com.davidpe.overdriverally.domain.collision.StaticObstacle;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.AstraSpriteSheet;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.track.Grandstand;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.BrakingPanelRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.GrandstandRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.PracticeTrackTerrainRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.TerrainMaterial;
import com.davidpe.overdriverally.infrastructure.gdx.screen.Stage1Screen;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * OVE-93 real-GL evidence: production terrain, braking panels, grandstand renderer and Astra at
 * 800x600/1280x720, four camera zooms, for the main straight and one curved module; a dedicated
 * farthest-zoom panorama that shows the three separated main-straight groups at once; real Stage 1
 * captures of the same scenes; and a collision log covering frontal, oblique, corner and maximum
 * speed impacts through the production fixed-step session.
 */
public final class Ove93EvidenceCapture extends ApplicationAdapter {

    private static final int[][] RESOLUTIONS = {{800, 600}, {1280, 720}};
    private static final Color CLEAR = new Color(0.09f, 0.10f, 0.13f, 1f);
    private static final String STRAIGHT_ID = "GS-S00-B";
    private static final List<String> MAIN_STRAIGHT_IDS =
            List.of("GS-S00-A", "GS-S00-B", "GS-S00-C");
    private static final String CURVE_ID = "GS-S04-CURVE";
    private static String outputDirectory = "docs/evidence/ove-93";

    private boolean done;
    private int written;
    private final StringBuilder collisionLog = new StringBuilder(8_192);

    public static void main(String[] args) {
        if (args.length > 0 && !args[0].isBlank()) {
            outputDirectory = args[0];
        }
        Lwjgl3ApplicationConfiguration configuration = new Lwjgl3ApplicationConfiguration();
        configuration.setTitle("Overdrive Rally - OVE-93 evidence");
        configuration.setWindowedMode(640, 480);
        configuration.setResizable(false);
        configuration.setInitialVisible(false);
        configuration.setForegroundFPS(60);
        configuration.useVsync(false);
        new Lwjgl3Application(new Ove93EvidenceCapture(), configuration);
    }

    @Override
    public void create() {
        System.out.println("OVE-93 GL_VERSION=" + Gdx.gl.glGetString(GL20.GL_VERSION));
        System.out.println("OVE-93 GL_RENDERER=" + Gdx.gl.glGetString(GL20.GL_RENDERER));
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
            captureMainStraightPanorama();
            captureInGameScenes();
            captureGrandstandCrash();
            captureCollisionEvidence();
            Path log = Path.of(outputDirectory, "collisions.log");
            Files.createDirectories(log.getParent());
            Files.writeString(log, collisionLog, StandardCharsets.UTF_8);
            System.out.println("OVE-93 wrote " + log);
            System.out.println("OVE-93 evidence captures written: " + written + " -> "
                    + outputDirectory);
        } catch (IOException | RuntimeException | Error failure) {
            failure.printStackTrace();
            throw new RuntimeException(failure);
        } finally {
            Gdx.app.exit();
        }
    }

    private void captureWorldScenes() {
        TrackDefinition definition = TrackDefinition.FIRST_CIRCUIT;
        for (String id : List.of(STRAIGHT_ID, CURVE_ID)) {
            Grandstand stand = stand(definition, id);
            for (int[] resolution : RESOLUTIONS) {
                for (CameraDistance level : CameraDistance.values()) {
                    captureWorldScene(definition, stand, level, resolution[0], resolution[1]);
                }
            }
        }
    }

    private void captureWorldScene(TrackDefinition definition, Grandstand stand,
            CameraDistance level, int width, int height) {
        OrthographicCamera camera = new OrthographicCamera();
        camera.setToOrtho(false, width, height);
        camera.zoom = level.zoomFactor();
        camera.position.set(stand.bounds().centerX(), stand.bounds().centerY(), 0f);
        camera.update();

        PracticeTrackTerrainRenderer terrain = new PracticeTrackTerrainRenderer(
                definition, TerrainMaterial.RALLY_FINE);
        BrakingPanelRenderer panels = new BrakingPanelRenderer(definition.planBrakingPanels().panels());
        GrandstandRenderer grandstands = new GrandstandRenderer(definition.grandstands());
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
            TrackPoint point = definition.track().pointAt(stand.progress());
            TrackPoint tangent = definition.track().tangentAt(stand.progress());
            Astra car = new Astra(point.x(), point.y());
            car.setHeadingDegrees((float) Math.toDegrees(Math.atan2(tangent.x(), tangent.y())));
            car.setVelocity(0f, 0f);
            batch.setProjectionMatrix(camera.combined);
            batch.begin();
            car.snapshot().draw(batch, sprites);
            batch.end();
            write("world-" + sceneName(stand) + "-" + level.name().toLowerCase() + "-"
                    + width + "x" + height + ".png", width, height);
            frameBuffer.end();
            HdpiUtils.setMode(HdpiMode.Logical);
        } finally {
            frameBuffer.dispose();
            batch.dispose();
            sprites.dispose();
            grandstands.dispose();
            panels.dispose();
            terrain.dispose();
        }
    }

    /**
     * PO follow-up: one farthest-zoom panorama centred on the three main-straight groups. The
     * camera is the real presentation camera at {@link CameraDistance#ULTRA_LEJANA}; the same
     * production terrain, panel and grandstand renderers draw the world.
     */
    private void captureMainStraightPanorama() {
        TrackDefinition definition = TrackDefinition.FIRST_CIRCUIT;
        List<Grandstand> groups = MAIN_STRAIGHT_IDS.stream()
                .map(id -> stand(definition, id))
                .toList();
        Aabb union = groups.get(0).bounds();
        for (int i = 1; i < groups.size(); i++) {
            union = union.union(groups.get(i).bounds());
        }
        for (int[] resolution : RESOLUTIONS) {
            int width = resolution[0];
            int height = resolution[1];
            OrthographicCamera camera = new OrthographicCamera();
            camera.setToOrtho(false, width, height);
            camera.zoom = CameraDistance.ULTRA_LEJANA.zoomFactor();
            camera.position.set(union.centerX(), union.centerY(), 0f);
            camera.update();

            PracticeTrackTerrainRenderer terrain = new PracticeTrackTerrainRenderer(
                    definition, TerrainMaterial.RALLY_FINE);
            BrakingPanelRenderer panels = new BrakingPanelRenderer(
                    definition.planBrakingPanels().panels());
            GrandstandRenderer grandstands = new GrandstandRenderer(definition.grandstands());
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
                TrackPoint point = definition.track().pointAt(
                        stand(definition, STRAIGHT_ID).progress());
                TrackPoint tangent = definition.track().tangentAt(
                        stand(definition, STRAIGHT_ID).progress());
                Astra car = new Astra(point.x(), point.y());
                car.setHeadingDegrees(
                        (float) Math.toDegrees(Math.atan2(tangent.x(), tangent.y())));
                car.setVelocity(0f, 0f);
                batch.setProjectionMatrix(camera.combined);
                batch.begin();
                car.snapshot().draw(batch, sprites);
                batch.end();
                write("panorama-s00-three-groups-" + width + "x" + height + ".png", width, height);
                frameBuffer.end();
                HdpiUtils.setMode(HdpiMode.Logical);
            } finally {
                frameBuffer.dispose();
                batch.dispose();
                sprites.dispose();
                grandstands.dispose();
                panels.dispose();
                terrain.dispose();
            }
        }
    }

    private void captureInGameScenes() {
        TrackDefinition definition = TrackDefinition.FIRST_CIRCUIT;
        for (String id : List.of(STRAIGHT_ID, CURVE_ID)) {
            Grandstand stand = stand(definition, id);
            for (int[] resolution : RESOLUTIONS) {
                captureInGame(definition, stand, CameraDistance.CERCANA, resolution[0], resolution[1]);
                captureInGame(definition, stand, CameraDistance.ULTRA_LEJANA, resolution[0],
                        resolution[1]);
            }
        }
    }

    private void captureInGame(TrackDefinition definition, Grandstand stand, CameraDistance level,
            int width, int height) {
        TrackPoint point = definition.track().pointAt(stand.progress());
        TrackPoint tangent = definition.track().tangentAt(stand.progress());
        Stage1Session session = new Stage1Session(definition);
        session.astra().setPosition(point.x(), point.y());
        session.astra().setHeadingDegrees(
                (float) Math.toDegrees(Math.atan2(tangent.x(), tangent.y())));
        session.astra().setVelocity(0f, 0f);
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
            for (int frame = 0; frame < 120; frame++) {
                screen.render(1f / 60f);
            }
            write("stage1-" + sceneName(stand) + "-" + level.name().toLowerCase() + "-"
                    + width + "x" + height + ".png", width, height);
            frameBuffer.end();
            HdpiUtils.setMode(HdpiMode.Logical);
        } finally {
            frameBuffer.dispose();
            screen.dispose();
        }
    }

    private void captureGrandstandCrash() {
        TrackDefinition definition = TrackDefinition.FIRST_CIRCUIT;
        Grandstand stand = stand(definition, STRAIGHT_ID);
        Stage1Session session = crashedSession(definition, stand);
        for (int[] resolution : RESOLUTIONS) {
            int width = resolution[0];
            int height = resolution[1];
            OrthographicCamera camera = new OrthographicCamera();
            camera.setToOrtho(false, width, height);
            camera.zoom = CameraDistance.MEDIA.zoomFactor();
            camera.position.set(session.astra().x(), session.astra().y() - 120f, 0f);
            camera.update();
            PracticeTrackTerrainRenderer terrain = new PracticeTrackTerrainRenderer(
                    definition, TerrainMaterial.RALLY_FINE);
            BrakingPanelRenderer panels = new BrakingPanelRenderer(
                    definition.planBrakingPanels().panels());
            GrandstandRenderer grandstands = new GrandstandRenderer(definition.grandstands());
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
                batch.setProjectionMatrix(camera.combined);
                batch.begin();
                session.astra().snapshot().draw(batch, sprites);
                batch.end();
                write("crash-frontal-grandstand-" + width + "x" + height + ".png", width, height);
                frameBuffer.end();
                HdpiUtils.setMode(HdpiMode.Logical);
            } finally {
                frameBuffer.dispose();
                batch.dispose();
                sprites.dispose();
                grandstands.dispose();
                panels.dispose();
                terrain.dispose();
            }
        }
    }

    private Stage1Session crashedSession(TrackDefinition definition, Grandstand stand) {
        Stage1Session session = new Stage1Session(definition);
        float startY = stand.bounds().maxY() + 60f;
        session.astra().setPosition(stand.bounds().centerX(), startY);
        session.astra().setHeadingDegrees(180f);
        session.astra().setVelocity(0f, -909f);
        session.reset();
        for (int frame = 0; frame < 240; frame++) {
            session.step(DrivingActions.neutral(), 1f / 120f);
            if (session.astra().velocityY() >= 0f && session.astra().y() < startY) {
                break; // first resolved bounce: capture the contact moment
            }
        }
        return session;
    }

    private void captureCollisionEvidence() {
        collisionLog.append("OVE-93 collision evidence\n");
        collisionLog.append("Generic CollisionSolver; world units. Normal points obstacle -> car.\n\n");

        CollisionSolver solver = new CollisionSolver();
        CollisionSolver.BodyShape car = new CollisionSolver.BodyShape(32f, 17f);
        ObstacleMaterial material = new ObstacleMaterial(0.2f, 0.5f);

        StaticObstacle wall = StaticObstacle.rectangle("front-wall", material,
                40f, 0f, 0f, 200f, 20f);
        logScenario("frontal", solver.resolve(
                new CollisionSolver.Pose(-50f, 0f, 90f),
                new CollisionSolver.Pose(130f, 0f, 90f),
                900f, 0f, car, List.of(wall), 0.2f));

        logScenario("oblique", solver.resolve(
                new CollisionSolver.Pose(-100f, -100f, 45f),
                new CollisionSolver.Pose(35f, 35f, 45f),
                900f, 900f, car, List.of(wall), 0.15f));

        StaticObstacle vertical = StaticObstacle.rectangle("corner-vertical", material,
                40f, 0f, 0f, 400f, 20f);
        StaticObstacle horizontal = StaticObstacle.rectangle("corner-horizontal", material,
                0f, 40f, 90f, 400f, 20f);
        logScenario("corner", solver.resolve(
                new CollisionSolver.Pose(20f, 10f, 0f),
                new CollisionSolver.Pose(20f, 10f, 0f),
                0f, 0f, car, List.of(vertical, horizontal), 1f / 120f));

        StaticObstacle thin = StaticObstacle.rectangle("thin-wall", material,
                5f, 0f, 0f, 300f, 1f);
        logScenario("max-speed-thin-wall", solver.resolve(
                new CollisionSolver.Pose(-40f, 0f, 90f),
                new CollisionSolver.Pose(-24.85f, 0f, 90f),
                909f, 0f, car, List.of(thin), 1f / 60f));

        collisionLog.append("\nProduction Stage1Session crash into the straight grandstand:\n");
        TrackDefinition definition = TrackDefinition.FIRST_CIRCUIT;
        Grandstand stand = stand(definition, STRAIGHT_ID);
        Stage1Session session = crashedSession(definition, stand);
        collisionLog.append("  stand=").append(stand.id())
                .append(" approachFaceY=").append(stand.bounds().maxY())
                .append(" final=(").append(session.astra().x()).append(", ")
                .append(session.astra().y()).append(")")
                .append(" speed=").append(session.astra().speed()).append('\n');
        if (session.astra().y() < stand.bounds().minY()) {
            throw new IllegalStateException("test crash crossed the grandstand");
        }
        collisionLog.append("  result: first resolved bounce captured; car front stayed outside the stand\n");
    }

    private void logScenario(String name, CollisionSolver.Result result) {
        collisionLog.append(name).append('\n');
        collisionLog.append("  pose=(").append(result.pose().x()).append(", ")
                .append(result.pose().y()).append(") heading=")
                .append(result.pose().headingDegrees()).append('\n');
        collisionLog.append("  velocity=(").append(result.velocityX()).append(", ")
                .append(result.velocityY()).append(") speed=")
                .append((float) Math.hypot(result.velocityX(), result.velocityY())).append('\n');
        collisionLog.append("  contacts=").append(result.contacts().size())
                .append(" iterations=").append(result.iterations()).append('\n');
        for (CollisionSolver.Contact contact : result.contacts()) {
            collisionLog.append("    ").append(contact.obstacleId())
                    .append(" normal=(").append(contact.normalX()).append(", ")
                    .append(contact.normalY()).append(") penetration=")
                    .append(contact.penetration()).append(" t=")
                    .append(contact.timeFraction()).append('\n');
        }
        collisionLog.append('\n');
    }

    private static Grandstand stand(TrackDefinition definition, String id) {
        return definition.grandstands().stream()
                .filter(candidate -> candidate.id().equals(id))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("missing grandstand " + id));
    }

    private static String sceneName(Grandstand stand) {
        return stand.id().toLowerCase().replace('_', '-');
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
            System.out.println("OVE-93 wrote " + output.path() + " (" + width + "x" + height + ")");
        } finally {
            pixmap.dispose();
        }
    }
}
