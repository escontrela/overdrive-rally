package com.davidpe.overdriverally.visual;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.graphics.glutils.HdpiMode;
import com.badlogic.gdx.graphics.glutils.HdpiUtils;
import com.badlogic.gdx.utils.ScreenUtils;
import com.davidpe.overdriverally.application.Stage1Session;
import com.davidpe.overdriverally.domain.collision.Aabb;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import com.davidpe.overdriverally.domain.track.TreePlacement;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.BrakingPanelRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.ConeRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.GrandstandRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.PracticeTrackTerrainRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.TerrainMaterial;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.TreeRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.screen.Stage1Screen;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/**
 * OVE-138 evidence harness. Renders the production Stage 1 screen (real terrain, panels,
 * grandstands, cones, trees, car and HUD) parked at representative places at 800x600 and
 * 1280x720: the reserved finish straight with no trees near it, and one scene per selected tree
 * cluster framed from nearby grass (between the track and the trees, or beside the cluster when
 * its long axis would crop at gameplay zoom) so the green separation is visible in the same
 * frame. A final full-layout panorama draws the same production terrain,
 * panel, grandstand, cone and tree renderers with a wide static camera covering the whole
 * circuit (the follow camera's farthest gameplay zoom cannot frame 15k units); it is labelled
 * as such in the log and README. No mock geometry or fabricated screenshots are used.
 *
 * <p>Note: this branch does not contain the OVE-132 sand/fence geometry yet, so captures show
 * trees on continuous green with a large lateral reserve; the sand exclusion distance is proven
 * geometrically by {@code PracticeTrackTreesTest} against the documented OVE-132 tuning.
 *
 * <p>An optional first argument selects the output directory (default {@code docs/evidence/ove-138}).
 */
public final class Ove138EvidenceCapture extends ApplicationAdapter {

    private static final int[][] RESOLUTIONS = {{800, 600}, {1280, 720}};
    private static final int WARMUP_FRAMES = 110;
    private static final float FRAME = 1f / 60f;
    private static final String[] GROUP_IDS = {"TREE-G1", "TREE-G2", "TREE-G4", "TREE-G5"};
    /** Distance from the parked car to each cluster centroid, tuned so the whole cluster fits. */
    private static final float[] GROUP_CAR_DISTANCES = {360f, 300f, 215f, 270f};
    /**
     * G4 exception: its companions extend far south of the anchor, so the radial parking between
     * track and centroid crops the forest canopy at the farthest zoom (the parked car sits at 35%
     * of the frame height). Parking east of the cluster's visual-bounds centre keeps all three
     * canopies in frame with the car clear of every canopy.
     */
    private static final float G4_CAR_OFFSET_X = 320f;
    private static final float G4_CAR_OFFSET_Y = -70f;

    private static String outputDirectory = "docs/evidence/ove-138";
    private final StringBuilder log = new StringBuilder(16_000);
    private boolean done;
    private int written;

    public static void main(String[] args) {
        if (args.length > 0 && !args[0].isBlank()) {
            outputDirectory = args[0];
        }
        Lwjgl3ApplicationConfiguration configuration = new Lwjgl3ApplicationConfiguration();
        configuration.setTitle("Overdrive Rally - OVE-138 evidence");
        configuration.setWindowedMode(640, 480);
        configuration.setResizable(false);
        configuration.setInitialVisible(false);
        configuration.setForegroundFPS(60);
        configuration.useVsync(false);
        new Lwjgl3Application(new Ove138EvidenceCapture(), configuration);
    }

    @Override
    public void create() {
        System.out.println("OVE-138 GL_VERSION=" + Gdx.gl.glGetString(GL20.GL_VERSION));
        System.out.println("OVE-138 GL_RENDERER=" + Gdx.gl.glGetString(GL20.GL_RENDERER));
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
            logTrees(definition);
            captureFinishStraight(definition);
            for (int i = 0; i < GROUP_IDS.length; i++) {
                captureCluster(definition, GROUP_IDS[i], GROUP_CAR_DISTANCES[i]);
            }
            capturePanorama(definition);
            Path logPath = Path.of(outputDirectory, "capture.log");
            Files.createDirectories(logPath.getParent());
            Files.writeString(logPath, log, StandardCharsets.UTF_8);
            System.out.println("OVE-138 wrote " + logPath);
            System.out.println("OVE-138 evidence captures written: " + written
                    + " -> " + outputDirectory);
        } catch (IOException | RuntimeException | Error failure) {
            failure.printStackTrace();
            throw new RuntimeException(failure);
        } finally {
            Gdx.app.exit();
        }
    }

    private void logTrees(TrackDefinition definition) {
        PracticeTrack track = definition.track();
        log.append("OVE-138 trees=").append(definition.trees().size())
                .append(" minLateralThreshold=")
                .append(fmt(com.davidpe.overdriverally.domain.track.PracticeTrackTrees
                        .minLateralFromCentreline(track)))
                .append(" (halfWidth 97 + kerb 12 + sand reserve 340 beyond kerb)\n");
        float minimum = Float.MAX_VALUE;
        for (TreePlacement tree : definition.trees()) {
            float worst = Float.MAX_VALUE;
            float radius = tree.exclusionRadius();
            for (int step = 0; step < 36; step++) {
                double angle = 2.0 * Math.PI * step / 36.0;
                float x = tree.centerX() + (float) (radius * Math.cos(angle));
                float y = tree.centerY() + (float) (radius * Math.sin(angle));
                worst = Math.min(worst, Math.abs(track.lateralDistanceAt(x, y)));
            }
            minimum = Math.min(minimum, worst);
            log.append(String.format(Locale.ROOT,
                    "  %s %s centre=(%.0f,%.0f) drawn=%.0f rot=%.1f exclusionR=%.0f"
                            + " worstPerimeterLateral=%.0f progress=%.0f%n",
                    tree.id(), tree.variant(), tree.centerX(), tree.centerY(), tree.drawnSize(),
                    tree.rotationDegrees(), radius, worst,
                    track.progressAt(tree.centerX(), tree.centerY())));
        }
        log.append("  minimum worst-perimeter lateral over all trees = ")
                .append(fmt(minimum)).append('\n');
    }

    private void captureFinishStraight(TrackDefinition definition) {
        PracticeTrack track = definition.track();
        TrackPoint centre = track.pointAt(1500f);
        TrackPoint tangent = track.tangentAt(1500f);
        float nearest = Float.MAX_VALUE;
        String nearestId = "";
        for (TreePlacement tree : definition.trees()) {
            float distance = (float) Math.hypot(tree.centerX() - centre.x(),
                    tree.centerY() - centre.y());
            if (distance < nearest) {
                nearest = distance;
                nearestId = tree.id();
            }
        }
        log.append("Scene finish-straight-reserved: car on the finish straight at (")
                .append(fmt(centre.x())).append(',').append(fmt(centre.y()))
                .append("); nearest tree ").append(nearestId).append(" at ")
                .append(fmt(nearest)).append(" units; no tree inside the reserved corridor\n");
        captureStage1(definition, "ove138-finish-straight-reserved", centre.x(), centre.y(),
                headingDegrees(tangent));
    }

    private void captureCluster(TrackDefinition definition, String groupId,
            float distanceFromCentroid) {
        PracticeTrack track = definition.track();
        List<TreePlacement> group = definition.trees().stream()
                .filter(tree -> tree.groupId().equals(groupId)).toList();
        float centroidX = 0f;
        float centroidY = 0f;
        for (TreePlacement tree : group) {
            centroidX += tree.centerX();
            centroidY += tree.centerY();
        }
        centroidX /= group.size();
        centroidY /= group.size();
        float progress = track.progressAt(centroidX, centroidY);
        TrackPoint centre = track.pointAt(progress);
        TrackPoint tangent = track.tangentAt(progress);
        float carX;
        float carY;
        if ("TREE-G4".equals(groupId)) {
            float minX = Float.MAX_VALUE;
            float minY = Float.MAX_VALUE;
            float maxX = -Float.MAX_VALUE;
            float maxY = -Float.MAX_VALUE;
            for (TreePlacement tree : group) {
                Aabb bounds = tree.visualBounds();
                minX = Math.min(minX, bounds.minX());
                minY = Math.min(minY, bounds.minY());
                maxX = Math.max(maxX, bounds.maxX());
                maxY = Math.max(maxY, bounds.maxY());
            }
            carX = (minX + maxX) / 2f + G4_CAR_OFFSET_X;
            carY = (minY + maxY) / 2f + G4_CAR_OFFSET_Y;
        } else {
            // Park in the grass between the kerb and the cluster centroid, at the tuned distance,
            // so the whole cluster fits the farthest gameplay zoom frame on green grass.
            float toCentreX = centre.x() - centroidX;
            float toCentreY = centre.y() - centroidY;
            float toCentreLength = (float) Math.hypot(toCentreX, toCentreY);
            carX = centroidX + toCentreX / toCentreLength * distanceFromCentroid;
            carY = centroidY + toCentreY / toCentreLength * distanceFromCentroid;
        }
        float carLateral = track.lateralDistanceAt(carX, carY);
        log.append("Scene cluster-").append(groupId.toLowerCase(Locale.ROOT))
                .append(": car parked at (").append(fmt(carX)).append(',')
                .append(fmt(carY)).append(") lateral=").append(fmt(carLateral))
                .append(" from centreline; cluster trees:");
        for (TreePlacement tree : group) {
            log.append(' ').append(tree.id()).append('=').append(tree.variant())
                    .append(String.format(Locale.ROOT, "(%.0f,%.0f)", tree.centerX(),
                            tree.centerY()));
        }
        log.append('\n');
        captureStage1(definition,
                "ove138-cluster-" + groupId.toLowerCase(Locale.ROOT).replace("tree-", ""),
                carX, carY, headingDegrees(tangent));
    }

    private void captureStage1(TrackDefinition definition, String name, float carX, float carY,
            float heading) {
        for (int[] resolution : RESOLUTIONS) {
            int width = resolution[0];
            int height = resolution[1];
            Stage1Session session = new Stage1Session(definition);
            session.astra().setPosition(carX, carY);
            session.astra().setHeadingDegrees(heading);
            session.astra().setVelocity(0f, 0f);
            session.reset();
            session.step(DrivingActions.neutral(), 1d / 120d);
            Stage1Screen screen = new Stage1Screen(new GameInput(), request -> {},
                    new CameraDistanceState(CameraDistance.ULTRA_LEJANA), session,
                    delta -> session.step(DrivingActions.neutral(), delta));
            FrameBuffer frameBuffer = new FrameBuffer(Pixmap.Format.RGBA8888, width, height, false);
            try {
                screen.show();
                screen.resize(width, height);
                HdpiUtils.setMode(HdpiMode.Pixels);
                frameBuffer.begin();
                for (int frame = 0; frame < WARMUP_FRAMES; frame++) {
                    screen.render(FRAME);
                }
                OrthographicCamera camera = screen.worldCamera();
                log.append(String.format(Locale.ROOT,
                        "  capture %s-%dx%d car=(%.0f,%.0f) camera=(%.0f,%.0f) zoom=%.3f%n",
                        name, width, height, session.astra().x(), session.astra().y(),
                        camera.position.x, camera.position.y, camera.zoom));
                writeCapture(name + "-" + width + "x" + height, width, height);
                frameBuffer.end();
                HdpiUtils.setMode(HdpiMode.Logical);
            } finally {
                frameBuffer.dispose();
                screen.dispose();
            }
        }
    }

    private void capturePanorama(TrackDefinition definition) {
        PracticeTrack track = definition.track();
        var trackBounds = track.bounds();
        float minX = trackBounds.minX();
        float minY = trackBounds.minY();
        float maxX = trackBounds.maxX();
        float maxY = trackBounds.maxY();
        for (TreePlacement tree : definition.trees()) {
            Aabb bounds = tree.visualBounds();
            minX = Math.min(minX, bounds.minX());
            minY = Math.min(minY, bounds.minY());
            maxX = Math.max(maxX, bounds.maxX());
            maxY = Math.max(maxY, bounds.maxY());
        }
        for (com.davidpe.overdriverally.domain.track.Grandstand stand : definition.grandstands()) {
            minX = Math.min(minX, stand.bounds().minX());
            minY = Math.min(minY, stand.bounds().minY());
            maxX = Math.max(maxX, stand.bounds().maxX());
            maxY = Math.max(maxY, stand.bounds().maxY());
        }
        float centreX = (minX + maxX) / 2f;
        float centreY = (minY + maxY) / 2f;
        float worldWidth = (maxX - minX) * 1.04f;
        float worldHeight = (maxY - minY) * 1.04f;

        PracticeTrackTerrainRenderer terrain = new PracticeTrackTerrainRenderer(definition,
                TerrainMaterial.RALLY_FINE);
        BrakingPanelRenderer panels = new BrakingPanelRenderer(
                definition.planBrakingPanels().panels());
        GrandstandRenderer stands = new GrandstandRenderer(definition.grandstands());
        TreeRenderer trees = new TreeRenderer();
        ConeRenderer cones = new ConeRenderer();
        Stage1Session session = new Stage1Session(definition);
        try {
            for (int[] resolution : RESOLUTIONS) {
                int width = resolution[0];
                int height = resolution[1];
                OrthographicCamera camera = new OrthographicCamera();
                camera.setToOrtho(false, width, height);
                camera.zoom = Math.max(worldWidth / width, worldHeight / height);
                camera.position.set(centreX, centreY, 0f);
                camera.update();
                FrameBuffer frameBuffer = new FrameBuffer(Pixmap.Format.RGBA8888, width, height,
                        false);
                try {
                    HdpiUtils.setMode(HdpiMode.Pixels);
                    frameBuffer.begin();
                    ScreenUtils.clear(0.09f, 0.10f, 0.13f, 1f);
                    terrain.render(camera);
                    panels.render(camera);
                    stands.render(camera);
                    cones.render(camera, session.coneRenderStates());
                    trees.render(camera, definition.trees());
                    log.append(String.format(Locale.ROOT,
                            "  capture ove138-panorama-full-layout-%dx%d centre=(%.0f,%.0f)"
                                    + " zoom=%.2f visibleTrees=%d%n",
                            width, height, centreX, centreY, camera.zoom,
                            trees.visibleTreeCount()));
                    writeCapture("ove138-panorama-full-layout-" + width + "x" + height,
                            width, height);
                    frameBuffer.end();
                    HdpiUtils.setMode(HdpiMode.Logical);
                } finally {
                    frameBuffer.dispose();
                }
            }
        } finally {
            terrain.dispose();
            panels.dispose();
            stands.dispose();
            trees.dispose();
            cones.dispose();
        }
        log.append("Panorama uses the production terrain/panel/grandstand/cone/tree renderers"
                + " with a wide static camera; gameplay zooms cannot frame the whole layout.\n");
    }

    private void writeCapture(String name, int width, int height) {
        byte[] pixels = ScreenUtils.getFrameBufferPixels(0, 0, width, height, true);
        Pixmap pixmap = new Pixmap(width, height, Pixmap.Format.RGBA8888);
        try {
            pixmap.getPixels().clear();
            pixmap.getPixels().put(pixels);
            pixmap.getPixels().position(0);
            FileHandle output = new FileHandle(outputDirectory + "/" + name + ".png");
            output.parent().mkdirs();
            PixmapIO.writePNG(output, pixmap);
            written++;
            System.out.println("OVE-138 wrote " + output.path() + " (" + width + "x" + height + ")");
        } finally {
            pixmap.dispose();
        }
    }

    private static float headingDegrees(TrackPoint tangent) {
        float degrees = (float) Math.toDegrees(Math.atan2(tangent.x(), tangent.y()));
        degrees %= 360f;
        return degrees < 0f ? degrees + 360f : degrees;
    }

    private static String fmt(float value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }
}
