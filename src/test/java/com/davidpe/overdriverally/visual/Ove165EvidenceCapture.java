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
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.track.BrakingPanel;
import com.davidpe.overdriverally.domain.track.ConeBody;
import com.davidpe.overdriverally.domain.track.ConePlacement;
import com.davidpe.overdriverally.domain.track.ConeState;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.PracticeTrackCenterlineCones;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.BrakingPanelRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.ConeRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.GrandstandRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.PracticeTrackTerrainRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.TerrainMaterial;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * OVE-165 real-GL evidence. Production terrain, braking panels, grandstands, cone renderer and
 * Astra show the S08 centerline row: approach with reaction room, the whole row ending before the
 * 150 m board, a clean pass in each lane, a centre hit launching a cone, and the row restored by
 * session reset. Captured at 800x600 and 1280x720.
 */
public final class Ove165EvidenceCapture extends ApplicationAdapter {

    private static final int[][] RESOLUTIONS = {{800, 600}, {1280, 720}};
    private static final Color CLEAR = new Color(0.09f, 0.10f, 0.13f, 1f);
    private static final double H = 1.0 / 120.0;
    private static String outputDirectory = "docs/evidence/ove-165";
    private static final PracticeTrack TRACK = PracticeTrack.FIRST_CIRCUIT;

    private boolean done;
    private int written;
    private final StringBuilder log = new StringBuilder(8_192);

    public static void main(String[] args) {
        if (args.length > 0 && !args[0].isBlank()) {
            outputDirectory = args[0];
        }
        Lwjgl3ApplicationConfiguration configuration = new Lwjgl3ApplicationConfiguration();
        configuration.setTitle("Overdrive Rally - OVE-165 evidence");
        configuration.setWindowedMode(640, 480);
        configuration.setResizable(false);
        configuration.setInitialVisible(false);
        configuration.setForegroundFPS(60);
        configuration.useVsync(false);
        new Lwjgl3Application(new Ove165EvidenceCapture(), configuration);
    }

    @Override
    public void create() {
        System.out.println("OVE-165 GL_VERSION=" + Gdx.gl.glGetString(GL20.GL_VERSION));
        System.out.println("OVE-165 GL_RENDERER=" + Gdx.gl.glGetString(GL20.GL_RENDERER));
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
                captureScenes(resolution[0], resolution[1]);
            }
            writeLog();
            System.out.println("OVE-165 evidence captures written: " + written + " -> "
                    + outputDirectory);
        } catch (IOException | RuntimeException | Error failure) {
            failure.printStackTrace();
            throw new RuntimeException(failure);
        } finally {
            Gdx.app.exit();
        }
    }

    private void captureScenes(int width, int height) {
        String suffix = "-" + width + "x" + height;

        // Approach: car still on the straight before the row, first cones ahead in view.
        Stage1Session approach = laneSession(-650f, 1f);
        renderWorld(approach,
                cameraAt((approach.astra().x() + row().get(0).centerX()) / 2f,
                        (approach.astra().y() + row().get(0).centerY()) / 2f, 1.5f),
                "approach-left" + suffix, width, height);

        // Whole row in one frame, ending before the braking boards.
        Stage1Session panorama = laneSession(0f, 1f);
        ConePlacement first = row().get(0);
        ConePlacement last = row().get(row().size() - 1);
        renderWorld(panorama,
                cameraAt((first.centerX() + last.centerX()) / 2f,
                        (first.centerY() + last.centerY()) / 2f, 1.5f),
                "row-panorama" + suffix, width, height);

        // Row end and the 150 m board: the gap that keeps braking and turn-in clear.
        BrakingPanel firstPanel = firstPanel();
        Stage1Session afterRow = laneSessionAtProgress(last.progress() + 400f, 1f);
        renderWorld(afterRow,
                cameraAt((last.centerX() + firstPanel.position().x()) / 2f,
                        (TRACK.pointAt(last.progress()).y()
                                + firstPanel.position().y()) / 2f, 1.5f),
                "row-end-before-panel" + suffix, width, height);

        // Clean passes in each lane, mid-row.
        float midProgress = row().get(row().size() / 2).progress();
        Stage1Session left = laneSessionAtProgress(midProgress, 1f);
        renderWorld(left, followCamera(left, 1.25f), "left-lane-pass" + suffix, width, height);
        Stage1Session right = laneSessionAtProgress(midProgress, -1f);
        renderWorld(right, followCamera(right, 1.25f), "right-lane-pass" + suffix, width, height);

        // Centre hit: cone airborne with the existing launch behaviour.
        Stage1Session hit = hitSession();
        renderWorld(hit, followCamera(hit, 1.0f), "centre-hit-airborne" + suffix, width, height);

        // Session reset restores the whole row upright (panorama framing shows every cone).
        Stage1Session reset = hitSession();
        reset.reset();
        placeCar(reset, first.progress() - 150f, 1f, 0f);
        reset.pause();
        renderWorld(reset,
                cameraAt((first.centerX() + last.centerX()) / 2f,
                        (first.centerY() + last.centerY()) / 2f, 1.5f),
                "reset-row-restored" + suffix, width, height);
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

    private void writeLog() throws IOException {
        TrackDefinition definition = TrackDefinition.FIRST_CIRCUIT;
        PracticeTrack track = definition.track();
        List<ConePlacement> row = row();
        float straightStart = PracticeTrackCenterlineCones.straightStartProgress(track);
        BrakingPanel firstPanel = firstPanel();
        float entry = PracticeTrackCenterlineCones.uTurnZone().entryProgress();
        log.append("OVE-165 centerline cone row evidence\n");
        log.append("Track revision (unchanged): ").append(definition.id()).append("\n");
        log.append("Straight start CP-S07-EXIT progress=").append(straightStart).append("\n");
        log.append("First S09 panel (150 m) progress=").append(firstPanel.progress())
                .append(" position=").append(firstPanel.position()).append("\n");
        log.append("U-turn entry progress=").append(entry).append("\n");
        log.append("Reaction straight-start -> first cone=")
                .append(row.get(0).progress() - straightStart).append("\n");
        log.append("Last cone -> first panel=")
                .append(firstPanel.progress() - row.get(row.size() - 1).progress()).append("\n");
        log.append("Last cone -> U-turn entry=")
                .append(entry - row.get(row.size() - 1).progress()).append("\n\n");
        for (ConePlacement cone : row) {
            log.append("  ").append(cone.id()).append(" progress=").append(cone.progress())
                    .append(" lateral=").append(cone.lateralOffset())
                    .append(" centre=").append(cone.centerX()).append(",")
                    .append(cone.centerY()).append(" heading=").append(cone.headingDegrees())
                    .append("\n");
        }
        log.append("\nLane passes through the real fixed step (throttle 0.45, no steering):\n");
        for (float sign : new float[] {1f, -1f}) {
            log.append("  lane ").append(sign > 0f ? "left" : "right")
                    .append(lanePassLog(sign)).append("\n");
        }
        Stage1Session hit = hitSession();
        ConeBody launched = rowBody(hit, row().get(row().size() / 2).id());
        log.append("\nCentre hit: cone=").append(launched.placement().id())
                .append(" state=").append(launched.state())
                .append(" height=").append(launched.height())
                .append(" horizontalSpeed=").append(launched.speed())
                .append(" carSpeed=").append(hit.astra().speed()).append("\n");
        hit.reset();
        long upright = hit.cones().stream()
                .filter(body -> body.placement().groupId()
                        .equals(PracticeTrackCenterlineCones.GROUP_ID)
                        && body.state() == ConeState.UPRIGHT)
                .count();
        log.append("After session reset: ").append(upright).append("/")
                .append(row.size()).append(" row cones upright at their placements\n");
        Path logPath = Path.of(outputDirectory, "cones.log");
        Files.createDirectories(logPath.getParent());
        Files.writeString(logPath, log, StandardCharsets.UTF_8);
        System.out.println("OVE-165 wrote " + logPath);
    }

    private String lanePassLog(float laneSign) {
        Stage1Session session = new Stage1Session(TrackDefinition.FIRST_CIRCUIT);
        placeCar(session, row().get(0).progress() - 300f, laneSign, 550f);
        float pastRow = row().get(row().size() - 1).progress() + 300f;
        DrivingActions cruise = new DrivingActions(0.45f, 0f, 0f, false);
        int steps = 0;
        while (steps < 3_000
                && TRACK.progressAt(session.astra().x(), session.astra().y()) < pastRow) {
            session.step(cruise, H);
            steps++;
        }
        long untouched = row().stream()
                .filter(cone -> rowBody(session, cone.id()).state() == ConeState.UPRIGHT)
                .count();
        return " untouched=" + untouched + "/" + row().size() + " steps=" + steps;
    }

    private static List<ConePlacement> row() {
        return TrackDefinition.FIRST_CIRCUIT.cones().stream()
                .filter(cone -> cone.groupId().equals(PracticeTrackCenterlineCones.GROUP_ID))
                .toList();
    }

    private static BrakingPanel firstPanel() {
        return TrackDefinition.FIRST_CIRCUIT.planBrakingPanels().panels().stream()
                .filter(panel -> panel.zoneId()
                        .equals(PracticeTrackCenterlineCones.U_TURN_ZONE_ID))
                .findFirst().orElseThrow();
    }

    /** Session with the car parked {@code offsetFromFirstCone} before the row in the given lane. */
    private static Stage1Session laneSession(float offsetFromFirstCone, float laneSign) {
        return laneSessionAtProgress(row().get(0).progress() + offsetFromFirstCone, laneSign);
    }

    private static Stage1Session laneSessionAtProgress(float progress, float laneSign) {
        Stage1Session session = new Stage1Session(TrackDefinition.FIRST_CIRCUIT);
        placeCar(session, progress, laneSign, 0f);
        session.pause();
        return session;
    }

    private static Stage1Session hitSession() {
        Stage1Session session = new Stage1Session(TrackDefinition.FIRST_CIRCUIT);
        ConePlacement target = row().get(row().size() / 2);
        placeCar(session, target.progress() - 80f, 0f, 600f);
        ConeBody cone = rowBody(session, target.id());
        for (int step = 0; step < 120; step++) {
            session.step(DrivingActions.neutral(), H);
            if (cone.state() == ConeState.AIRBORNE && cone.height() > 35f) {
                break;
            }
        }
        session.pause();
        return session;
    }

    private static void placeCar(Stage1Session session, float progress, float laneSign,
            float speed) {
        placeCarLateral(session, progress, laneSign * TRACK.halfWidth() / 2f, speed);
    }

    private static void placeCarLateral(Stage1Session session, float progress,
            float lateralOffset, float speed) {
        TrackPoint point = TRACK.pointAt(progress);
        TrackPoint tangent = TRACK.tangentAt(progress);
        float leftX = -tangent.y();
        float leftY = tangent.x();
        Astra astra = session.astra();
        astra.setPosition(point.x() + leftX * lateralOffset,
                point.y() + leftY * lateralOffset);
        float heading = (float) Math.toDegrees(Math.atan2(tangent.x(), tangent.y())) % 360f;
        if (heading < 0f) {
            heading += 360f;
        }
        astra.setHeadingDegrees(heading);
        astra.setVelocity(tangent.x() * speed, tangent.y() * speed);
        session.reset();
    }

    private static ConeBody rowBody(Stage1Session session, String coneId) {
        for (ConeBody body : session.cones()) {
            if (body.placement().id().equals(coneId)) {
                return body;
            }
        }
        throw new IllegalStateException("missing row cone " + coneId);
    }

    private static OrthographicCamera cameraAt(float x, float y, float zoom) {
        OrthographicCamera camera = new OrthographicCamera();
        camera.setToOrtho(false, 800f, 600f);
        camera.zoom = zoom;
        camera.position.set(x, y, 0f);
        camera.update();
        return camera;
    }

    private static OrthographicCamera followCamera(Stage1Session session, float zoom) {
        return cameraAt(session.astra().x(), session.astra().y(), zoom);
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
            System.out.println("OVE-165 wrote " + output.path() + " (" + width + "x" + height + ")");
        } finally {
            pixmap.dispose();
        }
    }
}
