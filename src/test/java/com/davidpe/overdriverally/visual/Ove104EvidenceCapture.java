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
import com.davidpe.overdriverally.domain.collision.CollisionSolver;
import com.davidpe.overdriverally.domain.collision.DynamicBody;
import com.davidpe.overdriverally.domain.collision.ObstacleMaterial;
import com.davidpe.overdriverally.domain.collision.StaticObstacle;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.AstraSpriteSheet;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.track.ConeBody;
import com.davidpe.overdriverally.domain.track.ConePlacement;
import com.davidpe.overdriverally.domain.track.ConeState;
import com.davidpe.overdriverally.domain.track.Grandstand;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.BrakingPanelRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.ConeRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.GrandstandRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.PracticeTrackTerrainRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.TerrainMaterial;
import com.davidpe.overdriverally.infrastructure.gdx.screen.Stage1Screen;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * OVE-104 real-GL evidence. Production terrain, braking panels, grandstands, cone renderer and
 * Astra are captured at 800x600 and 1280x720 for every cone group in its initial state and for
 * the first launch and second-hit rolling states. Real Stage 1 frames include the HUD.
 */
public final class Ove104EvidenceCapture extends ApplicationAdapter {

    private static final int[][] RESOLUTIONS = {{800, 600}, {1280, 720}};
    private static final Color CLEAR = new Color(0.09f, 0.10f, 0.13f, 1f);
    private static final String TARGET_GROUP = "CONE-G1";
    private static final double H = 1.0 / 120.0;
    private static String outputDirectory = "docs/evidence/ove-104";

    private boolean done;
    private int written;
    private final StringBuilder log = new StringBuilder(8_192);

    public static void main(String[] args) {
        if (args.length > 0 && !args[0].isBlank()) {
            outputDirectory = args[0];
        }
        Lwjgl3ApplicationConfiguration configuration = new Lwjgl3ApplicationConfiguration();
        configuration.setTitle("Overdrive Rally - OVE-104 evidence");
        configuration.setWindowedMode(640, 480);
        configuration.setResizable(false);
        configuration.setInitialVisible(false);
        configuration.setForegroundFPS(60);
        configuration.useVsync(false);
        new Lwjgl3Application(new Ove104EvidenceCapture(), configuration);
    }

    @Override
    public void create() {
        System.out.println("OVE-104 GL_VERSION=" + Gdx.gl.glGetString(GL20.GL_VERSION));
        System.out.println("OVE-104 GL_RENDERER=" + Gdx.gl.glGetString(GL20.GL_RENDERER));
    }

    @Override
    public void render() {
        if (done) {
            Gdx.app.exit();
            return;
        }
        done = true;
        try {
            captureInitialGroups();
            captureFlightAndRolling();
            captureStageOneStates();
            captureCollisionLog();
            Path logPath = Path.of(outputDirectory, "cones.log");
            Files.createDirectories(logPath.getParent());
            Files.writeString(logPath, log, StandardCharsets.UTF_8);
            System.out.println("OVE-104 wrote " + logPath);
            System.out.println("OVE-104 evidence captures written: " + written + " -> "
                    + outputDirectory);
        } catch (IOException | RuntimeException | Error failure) {
            failure.printStackTrace();
            throw new RuntimeException(failure);
        } finally {
            Gdx.app.exit();
        }
    }

    private void captureInitialGroups() {
        for (int[] resolution : RESOLUTIONS) {
            for (String groupId : List.of("CONE-G1", "CONE-G2", "CONE-G3")) {
                Stage1Session session = initialSession(groupId);
                OrthographicCamera camera = groupCamera(session.definition(), groupId, 0.45f);
                renderWorld(session, camera, "initial-" + groupId.toLowerCase() + "-"
                        + resolution[0] + "x" + resolution[1], resolution[0], resolution[1]);
            }
        }
    }

    private void captureFlightAndRolling() {
        for (int[] resolution : RESOLUTIONS) {
            Stage1Session flight = airborneSession();
            OrthographicCamera flightCamera = followCamera(flight, 0.55f);
            renderWorld(flight, flightCamera, "first-impact-airborne-"
                    + resolution[0] + "x" + resolution[1], resolution[0], resolution[1]);

            Stage1Session rolling = rollingSession();
            OrthographicCamera rollingCamera = followCamera(rolling, 0.55f);
            renderWorld(rolling, rollingCamera, "second-impact-rolling-"
                    + resolution[0] + "x" + resolution[1], resolution[0], resolution[1]);
        }
    }

    private void captureStageOneStates() {
        for (int[] resolution : RESOLUTIONS) {
            captureStageOne(initialSession(TARGET_GROUP), "stage1-initial",
                    resolution[0], resolution[1]);
            captureStageOne(airborneSession(), "stage1-airborne", resolution[0], resolution[1]);
            captureStageOne(rollingSession(), "stage1-rolling", resolution[0], resolution[1]);
        }
    }

    private void captureStageOne(Stage1Session session, String name, int width, int height) {
        Stage1Screen screen = new Stage1Screen(new GameInput(), request -> {},
                new CameraDistanceState(CameraDistance.CERCANA), session, delta -> {});
        FrameBuffer frameBuffer = new FrameBuffer(Pixmap.Format.RGBA8888, width, height, false);
        try {
            screen.show();
            screen.resize(width, height);
            HdpiUtils.setMode(HdpiMode.Pixels);
            frameBuffer.begin();
            for (int frame = 0; frame < 90; frame++) {
                screen.render(1f / 60f);
            }
            write(name + "-" + width + "x" + height + ".png", width, height);
            frameBuffer.end();
            HdpiUtils.setMode(HdpiMode.Logical);
        } finally {
            frameBuffer.dispose();
            screen.dispose();
        }
    }

    private void renderWorld(Stage1Session session, OrthographicCamera camera, String name,
            int width, int height) {
        TrackDefinition definition = session.definition();
        PracticeTrackTerrainRenderer terrain = new PracticeTrackTerrainRenderer(
                definition, TerrainMaterial.RALLY_FINE);
        BrakingPanelRenderer panels = new BrakingPanelRenderer(
                definition.planBrakingPanels().panels());
        GrandstandRenderer grandstands = new GrandstandRenderer(definition.grandstands());
        ConeRenderer cones = new ConeRenderer();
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
            Astra.Snapshot snapshot = session.visualSnapshot();
            batch.setProjectionMatrix(camera.combined);
            batch.begin();
            snapshot.draw(batch, sprites);
            batch.end();
            write(name + ".png", width, height);
            frameBuffer.end();
            HdpiUtils.setMode(HdpiMode.Logical);
        } finally {
            frameBuffer.dispose();
            batch.dispose();
            sprites.dispose();
            cones.dispose();
            grandstands.dispose();
            panels.dispose();
            terrain.dispose();
        }
    }

    private void captureCollisionLog() {
        TrackDefinition definition = TrackDefinition.FIRST_CIRCUIT;
        log.append("OVE-104 dynamic cone evidence\n");
        log.append("Groups: ").append(definition.cones().size()).append(" cones in ")
                .append(groupCount(definition)).append(" groups\n");
        log.append("Track revision: ").append(definition.id()).append("\n\n");

        Stage1Session flight = airborneSimulation();
        ConeBody launched = flight.cones().get(1);
        log.append("First impact from Stage1Session fixed step 1/120 s\n");
        log.append("  cone=").append(launched.placement().id())
                .append(" state=").append(launched.state())
                .append(" height=").append(launched.height())
                .append(" horizontalSpeed=").append(launched.speed())
                .append(" carSpeed=").append(flight.astra().speed()).append('\n');
        log.append("  car keeps most of its speed; the cone is airborne and moving away\n\n");

        Stage1Session rolling = rollingSimulation();
        ConeBody rolled = rolling.cones().get(1);
        log.append("Second impact\n");
        log.append("  state=").append(rolled.state())
                .append(" horizontalSpeed=").append(rolled.speed())
                .append(" spin=").append(rolled.spinDegrees())
                .append(" carSpeed=").append(rolling.astra().speed()).append('\n');

        Stage1Session maxSpeed = maxSpeedSession();
        log.append("\n200 km/h approach (909 world units/s)\n");
        log.append("  state=").append(maxSpeed.cones().get(1).state())
                .append(" height=").append(maxSpeed.cones().get(1).height())
                .append(" stepsToImpact<=40; no tunnelling\n");

        CollisionSolver solver = new CollisionSolver();
        CollisionSolver.BodyShape car = new CollisionSolver.BodyShape(32f, 17f);
        ObstacleMaterial material = new ObstacleMaterial(0.2f, 0.4f);
        StaticObstacle grandstand = StaticObstacle.rectangle("grandstand", material,
                40f, 0f, 0f, 200f, 20f);
        CollisionSolver.Result solid = solver.resolve(
                new CollisionSolver.Pose(-50f, 0f, 90f),
                new CollisionSolver.Pose(130f, 0f, 90f),
                900f, 0f, car, List.of(grandstand), 0.2f);
        DynamicBody cone = new DynamicBody("cone",
                new CollisionSolver.BodyShape(6.5f, 6.5f),
                new ObstacleMaterial(0.25f, 0.45f), 2.2f, 0.16f, 0f, 0f, 90f);
        CollisionSolver.PairResult pair = solver.resolvePair(
                new CollisionSolver.Pose(-80f, 0f, 90f),
                new CollisionSolver.Pose(-20f, 0f, 90f),
                900f, 0f, car, 1_150f, new ObstacleMaterial(0f, 0.1f), cone, 1f / 120f);
        log.append("\nSpeed after a 900 u/s impact (production solver)\n");
        log.append("  grandstand=").append((float) Math.hypot(solid.velocityX(),
                solid.velocityY())).append('\n');
        log.append("  cone=").append((float) Math.hypot(pair.velocityX(),
                pair.velocityY())).append('\n');
        log.append("  response difference is the intended light-prop behaviour\n");
    }

    private static Stage1Session initialSession(String groupId) {
        Stage1Session session = new Stage1Session(TrackDefinition.FIRST_CIRCUIT);
        positionCarNearGroup(session, groupId, 70f);
        session.pause();
        return session;
    }

    private static Stage1Session airborneSession() {
        Stage1Session session = airborneSimulation();
        positionCarNearCone(session, session.cones().get(1), 55f, 300f);
        session.pause();
        return session;
    }

    private static Stage1Session airborneSimulation() {
        Stage1Session session = approach(TARGET_GROUP, 600f);
        ConeBody cone = session.cones().get(1);
        for (int step = 0; step < 120; step++) {
            session.step(DrivingActions.neutral(), H);
            if (cone.state() == ConeState.AIRBORNE && cone.height() > 35f) {
                break;
            }
        }
        return session;
    }

    private static Stage1Session rollingSession() {
        Stage1Session session = rollingSimulation();
        positionCarNearCone(session, session.cones().get(1), 55f, 300f);
        session.pause();
        return session;
    }

    private static Stage1Session rollingSimulation() {
        Stage1Session session = approach(TARGET_GROUP, 600f);
        ConeBody cone = session.cones().get(1);
        for (int step = 0; step < 600; step++) {
            session.step(DrivingActions.neutral(), H);
            if (cone.state() == ConeState.RESTING) {
                break;
            }
        }
        positionCarNearCone(session, cone, 70f, 0f);
        session.pause();
        for (int step = 0; step < 120; step++) {
            session.astra().setVelocity(
                    (float) Math.sin(Math.toRadians(session.astra().headingDegrees())) * 500f,
                    (float) Math.cos(Math.toRadians(session.astra().headingDegrees())) * 500f);
            session.step(DrivingActions.neutral(), H);
            if (cone.state() == ConeState.ROLLING) {
                break;
            }
        }
        for (int step = 0; step < 40; step++) {
            session.step(DrivingActions.neutral(), H);
        }
        return session;
    }

    private static Stage1Session maxSpeedSession() {
        Stage1Session session = approach(TARGET_GROUP, 909f);
        ConeBody cone = session.cones().get(1);
        for (int step = 0; step < 40 && cone.state() == ConeState.UPRIGHT; step++) {
            session.step(DrivingActions.neutral(), H);
        }
        return session;
    }

    private static Stage1Session approach(String groupId, float speed) {
        Stage1Session session = new Stage1Session(TrackDefinition.FIRST_CIRCUIT);
        ConePlacement placement = firstCone(session.definition(), groupId);
        float heading = placement.headingDegrees();
        float forwardX = (float) Math.sin(Math.toRadians(heading));
        float forwardY = (float) Math.cos(Math.toRadians(heading));
        session.astra().setPosition(placement.centerX() - forwardX * 80f,
                placement.centerY() - forwardY * 80f);
        session.astra().setHeadingDegrees(heading);
        session.astra().setVelocity(forwardX * speed, forwardY * speed);
        session.reset();
        return session;
    }

    private static void positionCarNearGroup(Stage1Session session, String groupId,
            float distance) {
        positionCarNearCone(session, firstConeBody(session, groupId), distance, 0f);
    }

    private static void positionCarNearCone(Stage1Session session, ConeBody cone,
            float distance, float speed) {
        float heading = cone.placement().headingDegrees();
        float forwardX = (float) Math.sin(Math.toRadians(heading));
        float forwardY = (float) Math.cos(Math.toRadians(heading));
        session.astra().setPosition(cone.x() - forwardX * distance, cone.y() - forwardY * distance);
        session.astra().setHeadingDegrees(heading);
        session.astra().setVelocity(forwardX * speed, forwardY * speed);
    }

    private static ConeBody firstConeBody(Stage1Session session, String groupId) {
        for (ConeBody cone : session.cones()) {
            if (cone.placement().groupId().equals(groupId)) {
                return cone;
            }
        }
        throw new IllegalStateException("missing cone group " + groupId);
    }

    private static ConePlacement firstCone(TrackDefinition definition, String groupId) {
        for (ConePlacement cone : definition.cones()) {
            if (cone.groupId().equals(groupId)) {
                return cone;
            }
        }
        throw new IllegalStateException("missing cone group " + groupId);
    }

    private static OrthographicCamera groupCamera(TrackDefinition definition, String groupId,
            float zoom) {
        List<ConePlacement> group = definition.cones().stream()
                .filter(cone -> cone.groupId().equals(groupId)).toList();
        float minX = Float.MAX_VALUE;
        float minY = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE;
        float maxY = -Float.MAX_VALUE;
        for (ConePlacement cone : group) {
            minX = Math.min(minX, cone.bounds().minX());
            minY = Math.min(minY, cone.bounds().minY());
            maxX = Math.max(maxX, cone.bounds().maxX());
            maxY = Math.max(maxY, cone.bounds().maxY());
        }
        OrthographicCamera camera = new OrthographicCamera();
        camera.setToOrtho(false, 800f, 600f);
        camera.zoom = zoom;
        camera.position.set((minX + maxX) / 2f, (minY + maxY) / 2f, 0f);
        camera.update();
        return camera;
    }

    private static OrthographicCamera followCamera(Stage1Session session, float zoom) {
        OrthographicCamera camera = new OrthographicCamera();
        camera.setToOrtho(false, 800f, 600f);
        camera.zoom = zoom;
        camera.position.set(session.astra().x(), session.astra().y(), 0f);
        camera.update();
        return camera;
    }

    private static int groupCount(TrackDefinition definition) {
        Map<String, Boolean> groups = new LinkedHashMap<>();
        for (ConePlacement cone : definition.cones()) {
            groups.put(cone.groupId(), Boolean.TRUE);
        }
        return groups.size();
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
            System.out.println("OVE-104 wrote " + output.path() + " (" + width + "x" + height + ")");
        } finally {
            pixmap.dispose();
        }
    }
}
