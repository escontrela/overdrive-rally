package com.davidpe.overdriverally.visual;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.graphics.glutils.HdpiMode;
import com.badlogic.gdx.graphics.glutils.HdpiUtils;
import com.badlogic.gdx.utils.ScreenUtils;
import com.davidpe.overdriverally.application.Stage1Session;
import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.application.race.HallOfFameQuery;
import com.davidpe.overdriverally.application.race.TrainingHallOfFameRepository;
import com.davidpe.overdriverally.application.track.CircuitCatalog;
import com.davidpe.overdriverally.domain.race.TrainingHallOfFame;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.VideoDisplaySettings;
import com.davidpe.overdriverally.infrastructure.gdx.input.ControllerMappingView;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.input.GamepadDevice;
import com.davidpe.overdriverally.infrastructure.gdx.input.GamepadSource;
import com.davidpe.overdriverally.infrastructure.gdx.screen.HallOfFameScreen;
import com.davidpe.overdriverally.infrastructure.gdx.screen.Stage1Screen;
import com.davidpe.overdriverally.infrastructure.gdx.screen.VideoSettingsScreen;
import com.davidpe.overdriverally.infrastructure.gdx.screen.WelcomeScreen;
import com.davidpe.overdriverally.infrastructure.gdx.screen.WorkshopScreen;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Fake-controller visual evidence for OVE-184. Physical Joy-Con compatibility still needs hardware. */
public final class Ove184EvidenceCapture extends ApplicationAdapter {
  private static final String OUTPUT = "docs/evidence/ove-184";
  private static final int[][] SIZES = {{800, 600}, {1280, 720}};
  private static final float DT = 1f / 60f;
  private FrameBuffer frameBuffer;
  private int captures;

  public static void main(String[] args) {
    Lwjgl3ApplicationConfiguration config = new Lwjgl3ApplicationConfiguration();
    config.setTitle("Overdrive Rally - OVE-184 Joy-Con evidence");
    config.setWindowedMode(800, 600);
    config.setResizable(false);
    config.setInitialVisible(false);
    config.setForegroundFPS(60);
    new Lwjgl3Application(new Ove184EvidenceCapture(), config);
  }

  @Override public void create() {
    try {
      for (int[] size : SIZES) captureAll(size[0], size[1]);
      Path readme = Path.of(OUTPUT, "README.txt");
      Files.createDirectories(readme.getParent());
      Files.writeString(readme, "OVE-184 visual captures use a simulated Joy-Con (L).\n"
          + "They verify menu placement and explicit absence in Stage 1 at 800x600 and 1280x720.\n"
          + "They are not physical hardware compatibility evidence.\n");
    } catch (IOException | RuntimeException failure) {
      throw new RuntimeException(failure);
    } finally {
      if (frameBuffer != null) frameBuffer.dispose();
    }
    System.out.println("OVE-184 evidence captures: " + captures);
    Gdx.app.exit();
  }

  private void captureAll(int width, int height) {
    FakeKeys keys = new FakeKeys();
    GameInput input = activeJoyCon(keys);
    WelcomeScreen welcome = new WelcomeScreen(input, request -> {});
    welcome.show();
    render(welcome, input, width, height, 2);
    capture(width, height, "welcome-active-left");
    welcome.dispose();

    VideoSettingsScreen settings = new VideoSettingsScreen(input, request -> {},
        new VideoDisplaySettings(new FakeDisplayBackend()));
    settings.show();
    settings.resize(width, height);
    for (int i = 0; i < 7; i++) tap(settings, input, keys, GameInput.KEY_DOWN, width, height);
    tap(settings, input, keys, GameInput.KEY_CONFIRM, width, height);
    render(settings, input, width, height, 2);
    capture(width, height, "settings-controls-active-left");
    settings.dispose();

    WorkshopScreen workshop = new WorkshopScreen(input, request -> {}, CarCatalog.production(),
        CarCatalog.astra(), id -> {});
    workshop.show();
    render(workshop, input, width, height, 2);
    capture(width, height, "workshop-active-left");
    workshop.dispose();

    TrainingHallOfFameRepository empty = new TrainingHallOfFameRepository() {
      @Override public LoadResult load(String trackId) { return LoadResult.loaded(TrainingHallOfFame.empty(trackId)); }
      @Override public void save(TrainingHallOfFame ranking) {}
    };
    HallOfFameScreen hall = new HallOfFameScreen(input, request -> {},
        new HallOfFameQuery(CircuitCatalog.production(), empty));
    hall.show();
    render(hall, input, width, height, 2);
    capture(width, height, "hall-of-fame-active-left");
    hall.dispose();

    input.reset();
    input.poll();
    Stage1Session session = new Stage1Session(TrackDefinition.FIRST_CIRCUIT);
    Stage1Screen stage = new Stage1Screen(input, request -> {}, new CameraDistanceState(), session,
        delta -> session.step(input.drivingActions(), delta), () -> false, distance -> {},
        null, null, CarCatalog.astra());
    stage.show();
    render(stage, input, width, height, 2);
    capture(width, height, "stage1-no-controller-icon");
    stage.dispose();
  }

  private static GameInput activeJoyCon(FakeKeys keys) {
    FakeSource source = new FakeSource();
    source.devices = List.of(new FakeDevice());
    GameInput input = new GameInput(source, keys);
    input.poll();
    input.selectDevice("mock-left");
    input.poll(); // full neutral sample makes the non-gameplay icon active
    return input;
  }

  private void tap(com.badlogic.gdx.Screen screen, GameInput input, FakeKeys keys, int key,
      int width, int height) {
    keys.press(key);
    render(screen, input, width, height, 1);
    keys.release(key);
    render(screen, input, width, height, 1);
  }

  private void render(com.badlogic.gdx.Screen screen, GameInput input, int width, int height,
      int frames) {
    ensureBuffer(width, height);
    HdpiUtils.setMode(HdpiMode.Pixels);
    frameBuffer.begin();
    screen.resize(width, height);
    for (int i = 0; i < frames; i++) {
      input.poll();
      screen.render(DT);
    }
    frameBuffer.end();
    HdpiUtils.setMode(HdpiMode.Logical);
  }

  private void ensureBuffer(int width, int height) {
    if (frameBuffer != null && frameBuffer.getWidth() == width && frameBuffer.getHeight() == height) return;
    if (frameBuffer != null) frameBuffer.dispose();
    frameBuffer = new FrameBuffer(Pixmap.Format.RGBA8888, width, height, false);
  }

  private void capture(int width, int height, String name) {
    HdpiUtils.setMode(HdpiMode.Pixels);
    frameBuffer.begin();
    byte[] pixels = ScreenUtils.getFrameBufferPixels(0, 0, width, height, true);
    Pixmap image = new Pixmap(width, height, Pixmap.Format.RGBA8888);
    try {
      image.getPixels().clear();
      image.getPixels().put(pixels);
      image.getPixels().position(0);
      FileHandle output = new FileHandle(OUTPUT + "/" + name + "-" + width + "x" + height + ".png");
      output.parent().mkdirs();
      PixmapIO.writePNG(output, image);
      captures++;
    } finally {
      image.dispose();
      frameBuffer.end();
      HdpiUtils.setMode(HdpiMode.Logical);
    }
  }

  private static final class FakeKeys implements GameInput.KeyState {
    private final boolean[] down = new boolean[com.badlogic.gdx.Input.Keys.MAX_KEYCODE + 1];
    private final boolean[] edge = new boolean[com.badlogic.gdx.Input.Keys.MAX_KEYCODE + 1];
    void press(int key) { down[key] = true; edge[key] = true; }
    void release(int key) { down[key] = false; edge[key] = false; }
    @Override public boolean pressed(int key) { return down[key]; }
    @Override public boolean justPressed(int key) { return edge[key]; }
  }

  private static final class FakeSource implements GamepadSource {
    List<GamepadDevice> devices = List.of();
    @Override public List<GamepadDevice> devices() { return devices; }
  }

  private static final class FakeDevice implements GamepadDevice {
    @Override public String uniqueId() { return "mock-left"; }
    @Override public String name() { return "Joy-Con (L)"; }
    @Override public int buttonCount() { return 12; }
    @Override public int axisCount() { return 2; }
    @Override public ControllerMappingView mapping() { return ControllerMappingView.unknown(); }
    @Override public boolean button(int index) { return false; }
    @Override public float axis(int index) { return 0f; }
  }

  private static final class FakeDisplayBackend implements VideoDisplaySettings.DisplayBackend {
    private final VideoDisplaySettings.VideoMode mode = new VideoDisplaySettings.VideoMode(800, 600, 60);
    @Override public String monitorName() { return "Evidence display"; }
    @Override public List<VideoDisplaySettings.VideoMode> advertisedModes() { return List.of(mode,
        new VideoDisplaySettings.VideoMode(1280, 720, 60)); }
    @Override public VideoDisplaySettings.VideoMode currentDisplayMode() { return mode; }
    @Override public boolean fullscreen() { return false; }
    @Override public int logicalWidth() { return 800; }
    @Override public int logicalHeight() { return 600; }
    @Override public int framebufferWidth() { return 800; }
    @Override public int framebufferHeight() { return 600; }
    @Override public boolean supportsDisplayModeChange() { return true; }
    @Override public boolean setFullscreen(VideoDisplaySettings.VideoMode requested) { return true; }
    @Override public boolean setWindowed(int width, int height) { return true; }
    @Override public void setResizable(boolean resizable) {}
  }
}
