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
import com.davidpe.overdriverally.domain.track.PitLaneLayout;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.SandRunoff;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import com.davidpe.overdriverally.domain.track.TrackSide;
import com.davidpe.overdriverally.domain.track.TrackSurface;
import com.davidpe.overdriverally.domain.track.TreePlacement;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.screen.Stage1Screen;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.function.DoubleConsumer;

/**
 * OVE-139 evidence harness. Renders the production Stage 1 screen (real terrain incl. sand and
 * pit lane, car, effects and HUD) at 800x600 and 1280x720 with the normal MEDIA follow camera:
 * sand-dust birth while driving on a runoff band, dust dissipation after crossing back to
 * asphalt, a near tree cluster from the centreline, and pit entry / buildings row / exit merge.
 * No mock geometry is used; the session is driven through the same fixed-step path as the game.
 *
 * <p>An optional first argument selects the output directory (default {@code docs/evidence/ove-139}).
 */
public final class Ove139EvidenceCapture extends ApplicationAdapter {

    private static final int[][] RESOLUTIONS = {{800, 600}, {1280, 720}};
    private static final float FRAME = 1f / 60f;
    private static final DrivingActions THROTTLE = new DrivingActions(1f, 0f, 0f, false);

    private static String outputDirectory = "docs/evidence/ove-139";
    private final StringBuilder log = new StringBuilder(16_000);
    private boolean done;
    private int written;

    public static void main(String[] args) {
        if (args.length > 0 && !args[0].isBlank()) {
            outputDirectory = args[0];
        }
        Lwjgl3ApplicationConfiguration configuration = new Lwjgl3ApplicationConfiguration();
        configuration.setTitle("Overdrive Rally - OVE-139 evidence");
        configuration.setWindowedMode(640, 480);
        configuration.setResizable(false);
        configuration.setInitialVisible(false);
        configuration.setForegroundFPS(60);
        configuration.useVsync(false);
        new Lwjgl3Application(new Ove139EvidenceCapture(), configuration);
    }

    @Override
    public void create() {
        System.out.println("OVE-139 GL_VERSION=" + Gdx.gl.glGetString(GL20.GL_VERSION));
        System.out.println("OVE-139 GL_RENDERER=" + Gdx.gl.glGetString(GL20.GL_RENDERER));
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
            captureDustBirth(definition);
            captureDustDissipation(definition);
            captureTreesNormal(definition);
            capturePitEntry(definition);
            capturePitBuildings(definition);
            capturePitExit(definition);
            Path logPath = Path.of(outputDirectory, "capture.log");
            Files.createDirectories(logPath.getParent());
            Files.writeString(logPath, log, StandardCharsets.UTF_8);
            System.out.println("OVE-139 wrote " + logPath);
            System.out.println("OVE-139 evidence captures written: " + written
                    + " -> " + outputDirectory);
        } catch (IOException | RuntimeException | Error failure) {
            failure.printStackTrace();
            throw new RuntimeException(failure);
        } finally {
            Gdx.app.exit();
        }
    }

    // ------------------------------------------------------------------ scenes

    private void captureDustBirth(TrackDefinition definition) {
        SandSpot spot = findSandSpot(definition);
        log.append(String.format(Locale.ROOT,
                "Scene dust-birth: car centred on sand at progress %.0f lateral %.0f, driven "
                        + "along the band with pursuit steering so the cloud keeps being born "
                        + "at the sand wheels.%n", spot.progress(), spot.lateral()));
        captureSandDrive(definition, "ove139-dust-birth", spot, 110);
    }

    private void captureDustDissipation(TrackDefinition definition) {
        SandSpot spot = findSandSpot(definition);
        log.append(String.format(Locale.ROOT,
                "Scene dust-dissipation: drive the sand band, then aim back at the centreline "
                        + "and cross to asphalt; the cloud must linger and fade behind the car "
                        + "after emission stops.%n"));
        captureSandDrive(definition, "ove139-dust-dissipation", spot, 105);
    }

    /** Drives along the sand band; past frame 75 aims at the centreline (dissipation scene). */
    private void captureSandDrive(TrackDefinition definition, String name, SandSpot spot,
            int frames) {
        PracticeTrack track = definition.track();
        for (int[] resolution : RESOLUTIONS) {
            int width = resolution[0];
            int height = resolution[1];
            Stage1Session session = new Stage1Session(definition);
            session.astra().setPosition(spot.x(), spot.y());
            session.astra().setHeadingDegrees(spot.heading());
            session.astra().setVelocity(0f, 0f);
            session.reset();
            int[] frame = {0};
            DoubleConsumer driving = delta -> {
                // Pure-pursuit steering through the real driving actions (no heading teleports):
                // along the sand band first, then aiming across to the centreline so the car
                // leaves the sand and the cloud is left behind to dissipate.
                float carX = session.astra().x();
                float carY = session.astra().y();
                float progress = track.progressAt(carX, carY);
                TrackPoint target;
                if (name.contains("dissipation") && frame[0] >= 60) {
                    target = track.pointAt(progress + 300f);
                } else {
                    target = sandMidPoint(definition, progress + 500f);
                }
                float desired = headingTowards(carX, carY, target.x(), target.y());
                float diff = shortestArcDegrees(session.astra().headingDegrees(), desired);
                float steer = Math.max(-1f, Math.min(1f, diff / 25f));
                frame[0]++;
                session.step(new DrivingActions(1f, 0f, steer, false), delta);
            };
            Stage1Screen screen = new Stage1Screen(new GameInput(), request -> {},
                    new CameraDistanceState(CameraDistance.MEDIA), session, driving);
            captureScreen(screen, session, name, width, height, frames);
        }
    }

    /** Point mid-band on the left sand runoff at the given canonical progress. */
    private static TrackPoint sandMidPoint(TrackDefinition definition, float progress) {
        PracticeTrack track = definition.track();
        float beyond = definition.runoff().sand()
                .widthBeyondKerbAt(progress, TrackSide.LEFT_OF_TRAVEL);
        float lateral = track.halfWidth() + TrackSurface.KERB_WIDTH + beyond * 0.5f;
        TrackPoint centre = track.pointAt(progress);
        TrackPoint tangent = track.tangentAt(progress);
        return new TrackPoint(centre.x() - tangent.y() * lateral,
                centre.y() + tangent.x() * lateral);
    }

    private void captureTreesNormal(TrackDefinition definition) {
        PracticeTrack track = definition.track();
        TreePlacement nearest = null;
        float bestEdge = Float.MAX_VALUE;
        for (TreePlacement tree : definition.trees()) {
            float edge = Math.abs(track.lateralDistanceAt(tree.centerX(), tree.centerY()))
                    - tree.canopyRadius();
            if (edge < bestEdge) {
                bestEdge = edge;
                nearest = tree;
            }
        }
        float progress = track.progressAt(nearest.centerX(), nearest.centerY());
        TrackPoint centre = track.pointAt(Math.max(0f, progress - 40f));
        TrackPoint tangent = track.tangentAt(Math.max(0f, progress - 40f));
        log.append(String.format(Locale.ROOT,
                "Scene trees-normal: nearest canopy %s centre-lateral-edge %.0f; car parked on "
                        + "the centreline abreast of it (progress %.0f) with LEJANA follow camera.%n",
                nearest.id(), bestEdge, progress - 40f));
        captureParked(definition, "ove139-trees-normal", centre.x(), centre.y(),
                headingDegrees(tangent), CameraDistance.LEJANA);
    }

    private void capturePitEntry(TrackDefinition definition) {
        PracticeTrack track = definition.track();
        PitLaneLayout pit = definition.pitLane();
        TrackPoint centre = track.pointAt(pit.forkProgress() + 50f);
        TrackPoint tangent = track.tangentAt(pit.forkProgress() + 50f);
        log.append(String.format(Locale.ROOT,
                "Scene pit-entry: main track at the fork (progress %.0f); the lane branches "
                        + "to the infield (right of travel) with no blocks in the mouth.%n",
                pit.forkProgress() + 50f));
        captureParked(definition, "ove139-pit-entry", centre.x(), centre.y(),
                headingDegrees(tangent), CameraDistance.MEDIA);
    }

    private void capturePitBuildings(TrackDefinition definition) {
        PitLaneLayout pit = definition.pitLane();
        int sample = sampleNearCanonical(pit, definition.track().centerlineLength(), -600f);
        float x = pit.centreXAt(sample);
        float y = pit.centreYAt(sample);
        float heading = headingTowards(x, y, pit.centreXAt(sample + 1), pit.centreYAt(sample + 1));
        log.append(String.format(Locale.ROOT,
                "Scene pit-buildings: driving the lane before the finish (canonical -600); "
                        + "buildings row, apron stalls and separation blocks in frame.%n"));
        captureDriving(definition, "ove139-pit-buildings", x, y, heading, 90, THROTTLE);
    }

    private void capturePitExit(TrackDefinition definition) {
        PitLaneLayout pit = definition.pitLane();
        int sample = sampleNearCanonical(pit, definition.track().centerlineLength(), 800f);
        float x = pit.centreXAt(sample);
        float y = pit.centreYAt(sample);
        float heading = headingTowards(x, y, pit.centreXAt(sample + 1), pit.centreYAt(sample + 1));
        log.append(String.format(Locale.ROOT,
                "Scene pit-exit: driving the merge ramp (canonical 800); lane rejoins the main "
                        + "straight ahead of the S01 panels.%n"));
        captureDriving(definition, "ove139-pit-exit", x, y, heading, 90, THROTTLE);
    }

    // ------------------------------------------------------------------ capture plumbing

    private void captureParked(TrackDefinition definition, String name, float carX, float carY,
            float heading, CameraDistance distance) {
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
                    new CameraDistanceState(distance), session,
                    delta -> session.step(DrivingActions.neutral(), delta));
            captureScreen(screen, session, name, width, height, 110);
        }
    }

    private void captureDriving(TrackDefinition definition, String name, float carX, float carY,
            float heading, int frames, DrivingActions actions) {
        for (int[] resolution : RESOLUTIONS) {
            int width = resolution[0];
            int height = resolution[1];
            Stage1Session session = new Stage1Session(definition);
            session.astra().setPosition(carX, carY);
            session.astra().setHeadingDegrees(heading);
            session.astra().setVelocity(0f, 0f);
            session.reset();
            Stage1Screen screen = new Stage1Screen(new GameInput(), request -> {},
                    new CameraDistanceState(CameraDistance.MEDIA), session,
                    delta -> session.step(actions, delta));
            captureScreen(screen, session, name, width, height, frames);
        }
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
                    "  capture %s-%dx%d car=(%.0f,%.0f) sandMask=%d dustPuffs=%d%n",
                    name, width, height, session.astra().x(), session.astra().y(),
                    session.sandMask(), screen.sandDustPuffCount()));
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
            System.out.println("OVE-139 wrote " + outputDirectory + "/" + name + ".png");
        } finally {
            pixmap.dispose();
        }
    }

    // ------------------------------------------------------------------ helpers

    private record SandSpot(float progress, float lateral, float x, float y, float heading) {
    }

    /** First wide left-side sand band past progress 4000 (deterministic evidence location). */
    private static SandSpot findSandSpot(TrackDefinition definition) {
        PracticeTrack track = definition.track();
        SandRunoff sand = definition.runoff().sand();
        float length = track.centerlineLength();
        for (float progress = 4000f; progress < length; progress += 50f) {
            float beyond = sand.widthBeyondKerbAt(progress, TrackSide.LEFT_OF_TRAVEL);
            if (beyond < 140f) {
                continue;
            }
            float lateral = track.halfWidth() + TrackSurface.KERB_WIDTH + beyond * 0.5f;
            TrackPoint centre = track.pointAt(progress);
            TrackPoint tangent = track.tangentAt(progress);
            float x = centre.x() - tangent.y() * lateral;
            float y = centre.y() + tangent.x() * lateral;
            if (sand.isSand(x, y)) {
                return new SandSpot(progress, lateral, x, y, headingDegrees(tangent));
            }
        }
        throw new IllegalStateException("no wide sand band found for evidence");
    }

    private static int sampleNearCanonical(PitLaneLayout pit, float length, float canonical) {
        int best = 0;
        float bestDistance = Float.MAX_VALUE;
        float target = canonical < 0f ? canonical + length : canonical;
        for (int i = 0; i < pit.sampleCount(); i++) {
            float distance = Math.abs(pit.canonicalAtSample(i) - target);
            distance = Math.min(distance, length - distance);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = i;
            }
        }
        return Math.min(best, pit.sampleCount() - 2);
    }

    private static float headingTowards(float fromX, float fromY, float toX, float toY) {
        float degrees = (float) Math.toDegrees(Math.atan2(toX - fromX, toY - fromY));
        return degrees < 0f ? degrees + 360f : degrees;
    }

    private static float shortestArcDegrees(float from, float to) {
        float delta = (to - from) % 360f;
        if (delta > 180f) {
            delta -= 360f;
        } else if (delta <= -180f) {
            delta += 360f;
        }
        return delta;
    }

    private static float headingDegrees(TrackPoint tangent) {
        float degrees = (float) Math.toDegrees(Math.atan2(tangent.x(), tangent.y()));
        degrees %= 360f;
        return degrees < 0f ? degrees + 360f : degrees;
    }
}
