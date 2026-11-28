package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.graphics.glutils.HdpiMode;
import com.davidpe.overdriverally.application.Stage1Session;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceSettingsStore;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.ScreenFactory;
import java.util.List;
import com.davidpe.overdriverally.infrastructure.gdx.VideoDisplaySettings;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.screen.ScreenTransitionHandler;
import com.davidpe.overdriverally.infrastructure.gdx.screen.Stage1Screen;
import com.davidpe.overdriverally.infrastructure.gdx.screen.VideoSettingsScreen;
import java.io.File;
import java.util.HashSet;
import java.util.Set;

/** TEMPORARY OVE-35 GL offscreen harness; not compiled by Maven, not a desktop capture. */
public final class Ove35CameraHarness {
  private static String outDir;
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
    outDir = args[0];
    new File(outDir).mkdirs();
    Lwjgl3ApplicationConfiguration config = new Lwjgl3ApplicationConfiguration();
    config.setTitle("ove35-camera-offscreen");
    config.setWindowedMode(64, 64);
    config.setInitialVisible(false);
    config.setHdpiMode(HdpiMode.Pixels);
    new Lwjgl3Application(new ApplicationAdapter() {
      @Override public void create() {
        try { run(); System.out.println("OVE35_CAMERA_QA_DONE " + outDir); }
        catch (Throwable failure) { failure.printStackTrace(); System.exit(2); }
        finally { Gdx.app.exit(); }
      }
    }, config);
  }

  private static void run() {
    Keys keys = new Keys();
    GameInput input = new GameInput(keys);
    VideoDisplaySettings simulated = new VideoDisplaySettings(new SimulatedBackend());
    ScreenFactory factory = new ScreenFactory(input, request -> {}, new CameraDistanceState(),
        delta -> {}, simulated, new MemoryCameraStore(CameraDistance.CERCANA));
    factory.restoreCameraDistance();

    // Settings: navigate to each camera row and select it, capturing the screen after Enter.
    VideoSettingsScreen settings = (VideoSettingsScreen) factory.createVideoSettingsScreen();
    settings.show();
    // camera rows are at indices modes.size()..modes.size()+2 (2 modes -> 2,3,4)
    int firstCameraIndex = settings.menuState().modes().size();
    for (int i = 0; i < CameraDistance.values().length; i++) {
      navigateTo(settings, input, keys, firstCameraIndex + i);
      press(settings, input, keys, GameInput.KEY_CONFIRM);
      captureSettings(settings, "settings-camera-" + CameraDistance.values()[i].name().toLowerCase(), 800, 600);
    }
    settings.dispose();

    // Stage 1 at each default level, 4:3 and 16:9.
    for (CameraDistance level : CameraDistance.values()) {
      CameraDistanceState state = new CameraDistanceState(level);
      Stage1Session session = new Stage1Session(TrackDefinition.FIRST_CIRCUIT);
      Stage1Screen stage1 = new Stage1Screen(input, request -> {}, state, session,
          delta -> session.step(input.drivingActions(), delta));
      stage1.show();
      for (int[] size : new int[][] {{800, 600}, {1280, 720}}) {
        captureStage1(stage1, "stage1-" + level.name().toLowerCase() + "-" + size[0] + "x" + size[1],
            size[0], size[1]);
      }
      stage1.dispose();
    }
  }

  private static void navigateTo(VideoSettingsScreen screen, GameInput input, Keys keys, int target) {
    while (screen.menuState().selectedEntry() != target) {
      int dir = screen.menuState().selectedEntry() < target ? 1 : -1;
      press(screen, input, keys, dir > 0 ? GameInput.KEY_DOWN : GameInput.KEY_UP);
    }
  }

  private static void press(VideoSettingsScreen screen, GameInput input, Keys keys, int key) {
    keys.press(key);
    input.poll();
    screen.render(1f / 60f);
    keys.release(key);
    input.poll();
  }

  private static void captureSettings(VideoSettingsScreen screen, String name, int width, int height) {
    screen.resize(width, height);
    FrameBuffer fbo = new FrameBuffer(Pixmap.Format.RGBA8888, width, height, true);
    boolean begun = false;
    try {
      fbo.begin(); begun = true;
      Gdx.gl.glViewport(0, 0, width, height);
      Gdx.gl.glClearColor(0f, 0f, 0f, 1f);
      Gdx.gl.glClear(com.badlogic.gdx.graphics.GL20.GL_COLOR_BUFFER_BIT);
      screen.render(0.016f);
      Pixmap pixels = Pixmap.createFromFrameBuffer(0, 0, width, height);
      fbo.end(); begun = false;
      Pixmap flipped = flip(pixels);
      pixels.dispose();
      PixmapIO.writePNG(Gdx.files.absolute(outDir + "/" + name + ".png"), flipped);
      flipped.dispose();
      System.out.println("captured " + name + " " + width + "x" + height);
    } finally {
      if (begun) fbo.end();
      fbo.dispose();
    }
  }

  private static void captureStage1(Stage1Screen screen, String name, int width, int height) {
    screen.resize(width, height);
    FrameBuffer fbo = new FrameBuffer(Pixmap.Format.RGBA8888, width, height, true);
    boolean begun = false;
    try {
      fbo.begin(); begun = true;
      Gdx.gl.glViewport(0, 0, width, height);
      Gdx.gl.glClearColor(0f, 0f, 0f, 1f);
      Gdx.gl.glClear(com.badlogic.gdx.graphics.GL20.GL_COLOR_BUFFER_BIT);
      screen.render(0.016f);
      Pixmap pixels = Pixmap.createFromFrameBuffer(0, 0, width, height);
      fbo.end(); begun = false;
      Pixmap flipped = flip(pixels);
      pixels.dispose();
      PixmapIO.writePNG(Gdx.files.absolute(outDir + "/" + name + ".png"), flipped);
      flipped.dispose();
      System.out.println("captured " + name + " " + width + "x" + height + " cameraZoom=" + screen.cameraDistance().zoomFactor());
    } finally {
      if (begun) fbo.end();
      fbo.dispose();
    }
  }

  private static Pixmap flip(Pixmap source) {
    Pixmap result = new Pixmap(source.getWidth(), source.getHeight(), source.getFormat());
    for (int y = 0; y < source.getHeight(); y++) {
      for (int x = 0; x < source.getWidth(); x++) {
        result.drawPixel(x, source.getHeight() - 1 - y, source.getPixel(x, y));
      }
    }
    return result;
  }

  private static final class MemoryCameraStore implements CameraDistanceSettingsStore {
    private CameraDistance value;
    MemoryCameraStore(CameraDistance value) { this.value = value; }
    @Override public java.util.Optional<CameraDistance> load() { return java.util.Optional.ofNullable(value); }
    @Override public void save(CameraDistance distance) { value = distance; }
  }

  private static final class SimulatedBackend implements VideoDisplaySettings.DisplayBackend {
    private static final List<VideoDisplaySettings.VideoMode> MODES = modes();

    private static List<VideoDisplaySettings.VideoMode> modes() {
      java.util.ArrayList<VideoDisplaySettings.VideoMode> modes = new java.util.ArrayList<>();
      for (int index = 0; index < 23; index++) {
        modes.add(new VideoDisplaySettings.VideoMode(800 + index * 20, 600, 60));
      }
      return List.copyOf(modes);
    }

    public String monitorName() { return "Simulated monitor (OVE-35 evidence)"; }
    public List<VideoDisplaySettings.VideoMode> advertisedModes() { return MODES; }
    public VideoDisplaySettings.VideoMode currentDisplayMode() { return MODES.get(0); }
    public boolean fullscreen() { return false; }
    public int logicalWidth() { return 1280; }
    public int logicalHeight() { return 720; }
    public int framebufferWidth() { return 1280; }
    public int framebufferHeight() { return 720; }
    public boolean supportsDisplayModeChange() { return true; }
    public boolean setFullscreen(VideoDisplaySettings.VideoMode mode) { return true; }
    public boolean setWindowed(int width, int height) { return true; }
    public void setResizable(boolean resizable) {}
  }
}
