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
import com.davidpe.overdriverally.application.TrackSession;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.track.PitLaneLayout;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceSettingsStore;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.ScreenFactory;
import com.davidpe.overdriverally.infrastructure.gdx.VideoDisplaySettings;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.screen.TrackScreen;
import com.davidpe.overdriverally.infrastructure.gdx.screen.VideoSettingsScreen;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * OVE-148 evidence harness. Real-GL captures from the production screens at 800x600 and
 * 1280x720: the Settings camera list with the new EXTREMA_LEJANA level selected, gameplay at
 * EXTREMA_LEJANA after driving the real Page Up/Page Down input cycle through TrackScreen
 * (every effective change must hit the saver, in order), and the pit-lane fork/merge seams
 * (OVE-144) at MEDIA zoom for close inspection. No mock geometry is used.
 */
public final class Ove148EvidenceCapture extends ApplicationAdapter {

    private static final int[][] RESOLUTIONS = {{800, 600}, {1280, 720}};
    private static final float FRAME = 1f / 60f;

    private static String outputDirectory = "docs/evidence/ove-148";
    private final StringBuilder log = new StringBuilder(16_000);
    private boolean done;
    private int written;

    /** Simulated keyboard: held/just-pressed sets fed to GameInput exactly like OVE-35. */
    private static final class Keys implements GameInput.KeyState {
        final Set<Integer> held = new HashSet<>();
        final Set<Integer> just = new HashSet<>();

        @Override public boolean pressed(int key) { return held.contains(key); }
        @Override public boolean justPressed(int key) { return just.contains(key); }

        void press(int key) { held.add(key); just.add(key); }
        void release(int key) { held.remove(key); just.remove(key); }
        void clearEdges() { just.clear(); }
    }

    public static void main(String[] args) {
        if (args.length > 0 && !args[0].isBlank()) {
            outputDirectory = args[0];
        }
        Lwjgl3ApplicationConfiguration configuration = new Lwjgl3ApplicationConfiguration();
        configuration.setTitle("Overdrive Rally - OVE-148 evidence");
        configuration.setWindowedMode(640, 480);
        configuration.setResizable(false);
        configuration.setInitialVisible(false);
        configuration.setForegroundFPS(60);
        configuration.useVsync(false);
        new Lwjgl3Application(new Ove148EvidenceCapture(), configuration);
    }

    @Override
    public void create() {
        System.out.println("OVE-148 GL_VERSION=" + Gdx.gl.glGetString(GL20.GL_VERSION));
        System.out.println("OVE-148 GL_RENDERER=" + Gdx.gl.glGetString(GL20.GL_RENDERER));
    }

    @Override
    public void render() {
        if (done) {
            Gdx.app.exit();
            return;
        }
        done = true;
        try {
            captureSettingsExtrema();
            captureInputCycleAndGameplayExtrema();
            capturePitForkSeam();
            capturePitMergeSeam();
            Path logPath = Path.of(outputDirectory, "capture.log");
            Files.createDirectories(logPath.getParent());
            Files.writeString(logPath, log, StandardCharsets.UTF_8);
            System.out.println("OVE-148 wrote " + logPath);
            System.out.println("OVE-148 evidence captures written: " + written
                    + " -> " + outputDirectory);
        } catch (IOException | RuntimeException | Error failure) {
            failure.printStackTrace();
            throw new RuntimeException(failure);
        } finally {
            Gdx.app.exit();
        }
    }

    // ------------------------------------------------------------------ scenes

    private void captureSettingsExtrema() {
        Keys keys = new Keys();
        GameInput input = new GameInput(keys);
        VideoDisplaySettings simulated = new VideoDisplaySettings(new SimulatedBackend());
        MemoryCameraStore store = new MemoryCameraStore(CameraDistance.EXTREMA_LEJANA);
        ScreenFactory factory = new ScreenFactory(input, request -> {}, new CameraDistanceState(),
                delta -> {}, simulated, store);
        CameraDistance restored = factory.restoreCameraDistance();
        log.append(String.format(Locale.ROOT,
                "Scene settings-extrema: persisted store restored %s (default shown in Settings).%n",
                restored));
        VideoSettingsScreen settings = (VideoSettingsScreen) factory.createVideoSettingsScreen();
        try {
            settings.show();
            for (int[] resolution : RESOLUTIONS) {
                captureScreen(settings, "ove148-settings-extrema", resolution[0], resolution[1]);
            }
        } finally {
            settings.dispose();
        }
    }

    private void captureInputCycleAndGameplayExtrema() {
        Keys keys = new Keys();
        GameInput input = new GameInput(keys);
        TrackDefinition definition = TrackDefinition.FIRST_CIRCUIT;
        TrackSession session = new TrackSession(definition);
        CameraDistanceState state = new CameraDistanceState(CameraDistance.CERCANA);
        List<CameraDistance> saves = new ArrayList<>();
        TrackScreen screen = new TrackScreen(input, request -> {}, state, session,
                delta -> session.step(DrivingActions.neutral(), delta), () -> false,
                level -> {
                    saves.add(level);
                    storeInto(log, level);
                });
        FrameBuffer frameBuffer = null;
        try {
            screen.show();
            screen.resize(800, 600);
            // The real in-game cycle, edge by edge, through GameInput + TrackScreen.render.
            press(screen, input, keys, GameInput.KEY_CAMERA_ZOOM_OUT, "PageUp CERCANA->MEDIA");
            press(screen, input, keys, GameInput.KEY_CAMERA_ZOOM_OUT, "PageUp MEDIA->LEJANA");
            press(screen, input, keys, GameInput.KEY_CAMERA_ZOOM_OUT, "PageUp LEJANA->ULTRA");
            press(screen, input, keys, GameInput.KEY_CAMERA_ZOOM_OUT, "PageUp ULTRA->EXTREMA");
            press(screen, input, keys, GameInput.KEY_CAMERA_ZOOM_OUT, "PageUp EXTREMA->ULTRA EXTREMA");
            press(screen, input, keys, GameInput.KEY_CAMERA_ZOOM_OUT, "PageUp at ULTRA EXTREMA stays");
            hold(screen, input, keys, GameInput.KEY_CAMERA_ZOOM_OUT, 3, "held PageUp x3 no repeat");
            press(screen, input, keys, GameInput.KEY_CAMERA_ZOOM_IN, "PageDown ULTRA EXTREMA->EXTREMA");
            press(screen, input, keys, GameInput.KEY_CAMERA_ZOOM_IN, "PageDown EXTREMA->ULTRA");
            pressBoth(screen, input, keys, "both PageUp+PageDown same frame cancels");
            press(screen, input, keys, GameInput.KEY_CAMERA_ZOOM_IN, "PageDown ULTRA->LEJANA");
            press(screen, input, keys, GameInput.KEY_CAMERA_ZOOM_IN, "PageDown LEJANA->MEDIA");
            press(screen, input, keys, GameInput.KEY_CAMERA_ZOOM_OUT, "PageUp MEDIA->LEJANA");
            press(screen, input, keys, GameInput.KEY_CAMERA_ZOOM_OUT, "PageUp LEJANA->ULTRA");
            press(screen, input, keys, GameInput.KEY_CAMERA_ZOOM_OUT, "PageUp ULTRA->EXTREMA final");
            List<CameraDistance> expected = List.of(
                    CameraDistance.MEDIA, CameraDistance.LEJANA, CameraDistance.ULTRA_LEJANA,
                    CameraDistance.EXTREMA_LEJANA, CameraDistance.ULTRA_EXTREMA, CameraDistance.EXTREMA_LEJANA, CameraDistance.ULTRA_LEJANA, CameraDistance.LEJANA,
                    CameraDistance.MEDIA, CameraDistance.LEJANA, CameraDistance.ULTRA_LEJANA,
                    CameraDistance.EXTREMA_LEJANA);
            log.append(String.format(Locale.ROOT,
                    "Cycle saves=%s expected=%s%n", saves, expected));
            if (!saves.equals(expected)) {
                throw new IllegalStateException("OVE-148 input cycle saves mismatch: " + saves);
            }
            if (state.current() != CameraDistance.EXTREMA_LEJANA
                    || screen.worldCamera().zoom != CameraDistance.EXTREMA_LEJANA.zoomFactor()) {
                throw new IllegalStateException("OVE-148 final level/zoom mismatch: "
                        + state.current() + " zoom=" + screen.worldCamera().zoom);
            }
            for (int[] resolution : RESOLUTIONS) {
                frameBuffer = new FrameBuffer(Pixmap.Format.RGBA8888,
                        resolution[0], resolution[1], false);
                try {
                    screen.resize(resolution[0], resolution[1]);
                    HdpiUtils.setMode(HdpiMode.Pixels);
                    frameBuffer.begin();
                    for (int frame = 0; frame < 110; frame++) {
                        input.poll();
                        keys.clearEdges();
                        screen.render(FRAME);
                    }
                    log.append(String.format(Locale.ROOT,
                            "  capture ove148-gameplay-extrema-%dx%d car=(%.0f,%.0f) level=%s zoom=%.3f%n",
                            resolution[0], resolution[1], session.astra().x(), session.astra().y(),
                            state.current(), screen.worldCamera().zoom));
                    writeCapture("ove148-gameplay-extrema-" + resolution[0] + "x" + resolution[1],
                            resolution[0], resolution[1]);
                    frameBuffer.end();
                    HdpiUtils.setMode(HdpiMode.Logical);
                } finally {
                    frameBuffer.dispose();
                    frameBuffer = null;
                }
            }
        } finally {
            if (frameBuffer != null) {
                frameBuffer.dispose();
            }
            screen.dispose();
        }
    }

    private void capturePitForkSeam() {
        TrackDefinition definition = TrackDefinition.FIRST_CIRCUIT;
        PracticeTrack track = definition.track();
        PitLaneLayout pit = definition.pitLane();
        TrackPoint centre = track.pointAt(pit.forkProgress() + 50f);
        TrackPoint tangent = track.tangentAt(pit.forkProgress() + 50f);
        log.append(String.format(Locale.ROOT,
                "Scene pit-fork-seam: main track at the fork (progress %.0f), MEDIA zoom; "
                        + "band cross-section must match the main asphalt at the mouth.%n",
                pit.forkProgress() + 50f));
        captureParked(definition, "ove148-pit-fork-seam", centre.x(), centre.y(),
                headingDegrees(tangent), CameraDistance.MEDIA);
    }

    private void capturePitMergeSeam() {
        TrackDefinition definition = TrackDefinition.FIRST_CIRCUIT;
        PracticeTrack track = definition.track();
        PitLaneLayout pit = definition.pitLane();
        float target = pit.mergeProgress() - 250f;
        int sample = sampleNearCanonical(pit, track.centerlineLength(), target);
        float x = pit.centreXAt(sample);
        float y = pit.centreYAt(sample);
        float heading = headingTowards(x, y, pit.centreXAt(sample + 1), pit.centreYAt(sample + 1));
        log.append(String.format(Locale.ROOT,
                "Scene pit-merge-seam: parked on the pit centreline at canonical %.0f "
                        + "(250 before the merge at %.0f), MEDIA zoom; the apron wedge must "
                        + "taper into the main straight with no square edge.%n",
                pit.canonicalAtSample(sample), pit.mergeProgress()));
        captureParked(definition, "ove148-pit-merge-seam", x, y, heading, CameraDistance.MEDIA);
    }

    // ------------------------------------------------------------------ input cycle helpers

    private void storeInto(StringBuilder note, CameraDistance level) {
        note.append(String.format(Locale.ROOT, "  save -> %s%n", level));
    }

    private void press(TrackScreen screen, GameInput input, Keys keys, int key, String step) {
        keys.press(key);
        input.poll();
        screen.render(FRAME);
        keys.release(key);
        input.poll();
        screen.render(FRAME);
        keys.clearEdges();
        logCycle(screen, step);
    }

    private void pressBoth(TrackScreen screen, GameInput input, Keys keys, String step) {
        keys.press(GameInput.KEY_CAMERA_ZOOM_OUT);
        keys.press(GameInput.KEY_CAMERA_ZOOM_IN);
        input.poll();
        screen.render(FRAME);
        keys.release(GameInput.KEY_CAMERA_ZOOM_OUT);
        keys.release(GameInput.KEY_CAMERA_ZOOM_IN);
        input.poll();
        screen.render(FRAME);
        keys.clearEdges();
        logCycle(screen, step);
    }

    private void hold(TrackScreen screen, GameInput input, Keys keys, int key, int frames,
            String step) {
        keys.press(key);
        for (int i = 0; i < frames; i++) {
            input.poll();
            screen.render(FRAME);
            keys.clearEdges();
        }
        keys.release(key);
        input.poll();
        screen.render(FRAME);
        keys.clearEdges();
        logCycle(screen, step);
    }

    private void logCycle(TrackScreen screen, String step) {
        log.append(String.format(Locale.ROOT, "Cycle %-38s level=%s zoom=%.3f%n",
                step, screen.cameraDistance(), screen.worldCamera().zoom));
    }

    // ------------------------------------------------------------------ capture plumbing

    private void captureParked(TrackDefinition definition, String name, float carX, float carY,
            float heading, CameraDistance distance) {
        Keys keys = new Keys();
        GameInput input = new GameInput(keys);
        for (int[] resolution : RESOLUTIONS) {
            int width = resolution[0];
            int height = resolution[1];
            TrackSession session = new TrackSession(definition);
            session.astra().setPosition(carX, carY);
            session.astra().setHeadingDegrees(heading);
            session.astra().setVelocity(0f, 0f);
            session.reset();
            session.step(DrivingActions.neutral(), 1d / 120d);
            TrackScreen screen = new TrackScreen(input, request -> {},
                    new CameraDistanceState(distance), session,
                    delta -> session.step(DrivingActions.neutral(), delta));
            try {
                screen.show();
                captureStage1Frames(screen, input, keys, name, width, height);
            } finally {
                screen.dispose();
            }
        }
    }

    private void captureStage1Frames(TrackScreen screen, GameInput input, Keys keys, String name,
            int width, int height) {
        FrameBuffer frameBuffer = new FrameBuffer(Pixmap.Format.RGBA8888, width, height, false);
        try {
            screen.resize(width, height);
            HdpiUtils.setMode(HdpiMode.Pixels);
            frameBuffer.begin();
            for (int frame = 0; frame < 110; frame++) {
                input.poll();
                keys.clearEdges();
                screen.render(FRAME);
            }
            log.append(String.format(Locale.ROOT,
                    "  capture %s-%dx%d level=%s zoom=%.3f%n",
                    name, width, height, screen.cameraDistance(), screen.worldCamera().zoom));
            writeCapture(name + "-" + width + "x" + height, width, height);
            frameBuffer.end();
            HdpiUtils.setMode(HdpiMode.Logical);
        } finally {
            frameBuffer.dispose();
        }
    }

    private void captureScreen(com.badlogic.gdx.Screen screen, String name, int width, int height) {
        FrameBuffer frameBuffer = new FrameBuffer(Pixmap.Format.RGBA8888, width, height, false);
        try {
            screen.resize(width, height);
            HdpiUtils.setMode(HdpiMode.Pixels);
            frameBuffer.begin();
            for (int frame = 0; frame < 30; frame++) {
                screen.render(FRAME);
            }
            log.append(String.format(Locale.ROOT, "  capture %s-%dx%d%n", name, width, height));
            writeCapture(name + "-" + width + "x" + height, width, height);
            frameBuffer.end();
            HdpiUtils.setMode(HdpiMode.Logical);
        } finally {
            frameBuffer.dispose();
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
            System.out.println("OVE-148 wrote " + outputDirectory + "/" + name + ".png");
        } finally {
            pixmap.dispose();
        }
    }

    // ------------------------------------------------------------------ helpers

    private int sampleNearCanonical(PitLaneLayout pit, float length, float canonical) {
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

    private static float headingDegrees(TrackPoint tangent) {
        float degrees = (float) Math.toDegrees(Math.atan2(tangent.x(), tangent.y()));
        degrees %= 360f;
        return degrees < 0f ? degrees + 360f : degrees;
    }

    private static final class MemoryCameraStore implements CameraDistanceSettingsStore {
        private CameraDistance value;

        MemoryCameraStore(CameraDistance value) { this.value = value; }

        @Override public Optional<CameraDistance> load() { return Optional.ofNullable(value); }
        @Override public void save(CameraDistance distance) { value = distance; }
    }

    private static final class SimulatedBackend implements VideoDisplaySettings.DisplayBackend {
        private static final List<VideoDisplaySettings.VideoMode> MODES = modes();

        private static List<VideoDisplaySettings.VideoMode> modes() {
            List<VideoDisplaySettings.VideoMode> modes = new ArrayList<>();
            for (int index = 0; index < 23; index++) {
                modes.add(new VideoDisplaySettings.VideoMode(800 + index * 20, 600, 60));
            }
            return List.copyOf(modes);
        }

        @Override public String monitorName() { return "Simulated monitor (OVE-148 evidence)"; }
        @Override public List<VideoDisplaySettings.VideoMode> advertisedModes() { return MODES; }
        @Override public VideoDisplaySettings.VideoMode currentDisplayMode() { return MODES.get(0); }
        @Override public boolean fullscreen() { return false; }
        @Override public int logicalWidth() { return 1280; }
        @Override public int logicalHeight() { return 720; }
        @Override public int framebufferWidth() { return 1280; }
        @Override public int framebufferHeight() { return 720; }
        @Override public boolean supportsDisplayModeChange() { return true; }
        @Override public boolean setFullscreen(VideoDisplaySettings.VideoMode mode) { return true; }
        @Override public boolean setWindowed(int width, int height) { return true; }
        @Override public void setResizable(boolean resizable) {}
    }
}
