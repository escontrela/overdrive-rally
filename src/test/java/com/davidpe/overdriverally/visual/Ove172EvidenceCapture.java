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
import com.davidpe.overdriverally.application.garage.CarDescriptor;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.AstraSpriteSheet;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.screen.Stage1Screen;
import com.davidpe.overdriverally.infrastructure.gdx.screen.WelcomeScreen;
import com.davidpe.overdriverally.infrastructure.gdx.screen.WorkshopScreen;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * OVE-172 real-GL evidence. Renders the production Welcome menu with the GARAGE entry, the
 * production Workshop (all four sidebar vehicles, keyboard Down/Up browsing with Enter
 * confirming the previewed car, mouse exploration/selection, and a synthetic missing
 * dimension) and Stage 1 with each car (moving straight, left pose under braking, reverse
 * lamps; the MINI also right pose under braking) at 800x600 and 1280x720, through scripted
 * keyboard/pointer input into the real {@link GameInput}. Only the synthetic "To be
 * confirmed" catalog is test-only evidence; the production catalog registers Astra, Porsche
 * 911 Carrera, Audi Q3 Sportback and the MINI John Cooper Works (OVE-178).
 */
public final class Ove172EvidenceCapture extends ApplicationAdapter {

  private static final int[][] RESOLUTIONS = {{800, 600}, {1280, 720}};
  private static final float DT = 1f / 60f;
  private static final String OUTPUT_DIRECTORY = "docs/evidence/ove-172";

  private final StringBuilder log = new StringBuilder(16_384);
  private FrameBuffer frameBuffer;
  private int captured;

  public static void main(String[] args) {
    Lwjgl3ApplicationConfiguration configuration = new Lwjgl3ApplicationConfiguration();
    configuration.setTitle("Overdrive Rally - OVE-172 evidence");
    configuration.setWindowedMode(640, 480);
    configuration.setResizable(false);
    configuration.setInitialVisible(false);
    configuration.setForegroundFPS(60);
    configuration.useVsync(false);
    new Lwjgl3Application(new Ove172EvidenceCapture(), configuration);
  }

  @Override
  public void create() {
    System.out.println("OVE-172 GL_VERSION=" + Gdx.gl.glGetString(com.badlogic.gdx.graphics.GL20.GL_VERSION));
    System.out.println("OVE-172 GL_RENDERER=" + Gdx.gl.glGetString(com.badlogic.gdx.graphics.GL20.GL_RENDERER));
    try {
      for (int[] resolution : RESOLUTIONS) {
        captureWelcome(resolution[0], resolution[1]);
        captureWorkshop(resolution[0], resolution[1]);
        captureWorkshopToBeConfirmed(resolution[0], resolution[1]);
      }
      for (CarDescriptor car : CarCatalog.production().cars()) {
        captureStage1(car, 800, 600);
        captureStage1(car, 1280, 720);
        captureStage1LargeBraking(car);
      }
      writeLog();
    } catch (IOException | RuntimeException | Error failure) {
      failure.printStackTrace();
      throw new RuntimeException(failure);
    } finally {
      disposeFrameBuffer();
    }
    System.out.println("OVE-172 evidence captures written: " + captured);
    Gdx.app.exit();
  }

  @Override
  public void render() {
    // All captures run once from create(); the hidden window only ticks until exit.
  }

  @Override
  public void dispose() {
    disposeFrameBuffer();
  }

  // ---------------------------------------------------------------- Welcome

  private void captureWelcome(int width, int height) {
    ScriptedKeys keys = new ScriptedKeys();
    GameInput input = new GameInput(keys, new ScriptedMouse());
    WelcomeScreen screen = new WelcomeScreen(input, request -> {});
    try {
      screen.show();
      resizeInPixels(screen, width, height);
      render(input, screen, width, height, 3);
      tap(input, keys, screen, width, height, GameInput.KEY_DOWN);
      render(input, screen, width, height, 2);
      capture(width, height, "welcome-workshop-option");
      log.append(String.format(Locale.ROOT,
          "OVE-172 %dx%d phase=welcome-workshop-option focused=%s options=PRACTICE,GARAGE,"
              + "HALL_OF_FAME,SETTINGS shortcut=T%n", width, height, screen.selectedMenuId()));
    } finally {
      screen.dispose();
    }
  }

  // ---------------------------------------------------------------- Workshop

  private void captureWorkshop(int width, int height) {
    ScriptedKeys keys = new ScriptedKeys();
    ScriptedMouse mouse = new ScriptedMouse();
    GameInput input = new GameInput(keys, mouse);
    List<String> saved = new ArrayList<>();
    WorkshopScreen screen = new WorkshopScreen(input, request -> {}, CarCatalog.production(),
        CarCatalog.astra(), saved::add);
    try {
      screen.show();
      resizeInPixels(screen, width, height);
      render(input, mouse, screen, width, height, 3);
      capture(width, height, "workshop-astra-active");
      logPhase(width, height, "astra-active", screen, saved);

      // Keyboard: Down browses the preview (Porsche, then Audi, then MINI) without confirming.
      tapWorkshop(input, keys, screen, width, height, GameInput.KEY_DOWN);
      render(input, mouse, screen, width, height, 2);
      capture(width, height, "workshop-porsche-explored");
      logPhase(width, height, "porsche-explored-keyboard", screen, saved);

      tapWorkshop(input, keys, screen, width, height, GameInput.KEY_DOWN);
      render(input, mouse, screen, width, height, 2);
      capture(width, height, "workshop-audi-explored");
      logPhase(width, height, "audi-explored-keyboard", screen, saved);

      tapWorkshop(input, keys, screen, width, height, GameInput.KEY_DOWN);
      render(input, mouse, screen, width, height, 2);
      capture(width, height, "workshop-mini-explored");
      logPhase(width, height, "mini-explored-keyboard", screen, saved);

      // Keyboard: Enter on the focused MINI sidebar row confirms the previewed MINI directly.
      tapWorkshop(input, keys, screen, width, height, GameInput.KEY_CONFIRM);
      render(input, mouse, screen, width, height, 2);
      capture(width, height, "workshop-mini-selected");
      logPhase(width, height, "mini-selected-keyboard-enter", screen, saved);

      // Mouse: click the Porsche sidebar card (active stays MINI), then SELECT CAR.
      float[] porscheCard = WorkshopScreen.vehicleRect(1);
      clickVirtual(input, mouse, screen, width, height,
          porscheCard[0] + porscheCard[2] / 2f, porscheCard[1] + porscheCard[3] / 2f);
      render(input, mouse, screen, width, height, 2);
      capture(width, height, "workshop-porsche-explored-mouse");
      logPhase(width, height, "porsche-explored-mouse", screen, saved);

      float[] select = WorkshopScreen.selectRect();
      clickVirtual(input, mouse, screen, width, height,
          select[0] + select[2] / 2f, select[1] + select[3] / 2f);
      render(input, mouse, screen, width, height, 2);
      capture(width, height, "workshop-porsche-selected");
      logPhase(width, height, "porsche-selected-mouse", screen, saved);
    } finally {
      screen.dispose();
    }
  }

  private void captureWorkshopToBeConfirmed(int width, int height) {
    CarDescriptor missing = new CarDescriptor("test-car", "Test", "Test variant",
        "assets/images/ui/garage/astra-front-v1.png",
        "assets/images/ui/garage/astra-side-v1.png",
        AstraSpriteSheet.ASTRA, 4000, 1800, null, null, null);
    CarCatalog catalog = new CarCatalog(List.of(missing));
    ScriptedKeys keys = new ScriptedKeys();
    ScriptedMouse mouse = new ScriptedMouse();
    GameInput input = new GameInput(keys, mouse);
    WorkshopScreen screen = new WorkshopScreen(input, request -> {}, catalog, missing, id -> {});
    try {
      screen.show();
      resizeInPixels(screen, width, height);
      render(input, mouse, screen, width, height, 3);
      capture(width, height, "workshop-to-be-confirmed");
      log.append(String.format(Locale.ROOT,
          "OVE-172 %dx%d phase=to-be-confirmed dimensions=%s%n",
          width, height, missing.dimensionsText()));
    } finally {
      screen.dispose();
    }
  }

  private void logPhase(int width, int height, String phase, WorkshopScreen screen,
      List<String> saved) {
    float[] front = WorkshopScreen.frontViewRect();
    float[] side = WorkshopScreen.sideViewRect();
    log.append(String.format(Locale.ROOT,
        "OVE-172 %dx%d phase=%s open=%s active=%s saved=%s status=%s views=front+side"
            + " frontBox=%.0fx%.0f sideBox=%.0fx%.0f sharedFloorY=%.0f%n",
        width, height, phase, screen.openCarId(), screen.activeCarId(), saved,
        screen.statusMessage(), front[2], front[3], side[2], side[3], front[1]));
  }

  // ---------------------------------------------------------------- Stage 1

  private void captureStage1(CarDescriptor car, int width, int height) {
    ScriptedKeys keys = new ScriptedKeys();
    GameInput input = new GameInput(keys, new ScriptedMouse());
    Stage1Session session = new Stage1Session(TrackDefinition.FIRST_CIRCUIT);
    CameraDistanceState cameraDistance = new CameraDistanceState();
    Stage1Screen screen = new Stage1Screen(input, request -> {}, cameraDistance, session,
        delta -> session.step(input.drivingActions(), delta), () -> false, distance -> {},
        null, null, car);
    try {
      screen.show();
      resizeInPixels(screen, width, height);
      String carId = slug(car);

      // Moving straight along the spawn straight at the nearest zoom.
      resetStage1(session, screen, keys, 270f, 0f);
      keys.hold(GameInput.KEY_ACCELERATE_W);
      render(input, screen, width, height, 90);
      capture(width, height, "stage1-" + carId + "-straight-moving");
      logStage(width, height, carId + "-straight-moving", session, screen);

      // Left pose under service braking at speed (red lamps; dive telemetry logged).
      resetStage1(session, screen, keys, 270f, 320f);
      keys.hold(GameInput.KEY_STEER_LEFT_A);
      keys.hold(GameInput.KEY_BRAKE_S);
      render(input, screen, width, height, 18);
      capture(width, height, "stage1-" + carId + "-left-braking");
      logStage(width, height, carId + "-left-braking", session, screen);

      // Right pose under braking as well (MINI only: proves the mirrored turned-wheel art).
      if (CarCatalog.MINI_ID.equals(car.id())) {
        resetStage1(session, screen, keys, 270f, 320f);
        keys.hold(GameInput.KEY_STEER_RIGHT_D);
        keys.hold(GameInput.KEY_BRAKE_S);
        render(input, screen, width, height, 18);
        capture(width, height, "stage1-" + carId + "-right-braking");
        logStage(width, height, carId + "-right-braking", session, screen);
      }

      // Reverse engaged from rest: the S/Down accelerator held past the engage timer.
      resetStage1(session, screen, keys, 270f, 0f);
      keys.hold(GameInput.KEY_BRAKE_S);
      render(input, screen, width, height, 55);
      capture(width, height, "stage1-" + carId + "-reverse");
      logStage(width, height, carId + "-reverse", session, screen);
    } finally {
      screen.dispose();
    }
  }

  /** 1600x1200 braking close-up so lamp alignment on each body can be inspected pixel-wise. */
  private void captureStage1LargeBraking(CarDescriptor car) {
    ScriptedKeys keys = new ScriptedKeys();
    GameInput input = new GameInput(keys, new ScriptedMouse());
    Stage1Session session = new Stage1Session(TrackDefinition.FIRST_CIRCUIT);
    Stage1Screen screen = new Stage1Screen(input, request -> {}, new CameraDistanceState(),
        session, delta -> session.step(input.drivingActions(), delta), () -> false,
        distance -> {}, null, null, car);
    try {
      screen.show();
      resizeInPixels(screen, 1600, 1200);
      String carId = slug(car);
      resetStage1(session, screen, keys, 270f, 340f);
      keys.hold(GameInput.KEY_STEER_LEFT_A);
      keys.hold(GameInput.KEY_BRAKE_S);
      render(input, screen, 1600, 1200, 18);
      capture(1600, 1200, "stage1-" + carId + "-left-braking-large");
      logStage(1600, 1200, carId + "-left-braking-large", session, screen);
    } finally {
      screen.dispose();
    }
  }

  private void resetStage1(Stage1Session session, Stage1Screen screen, ScriptedKeys keys,
      float headingDegrees, float forwardSpeed) {
    keys.clear();
    Astra astra = session.astra();
    var spawn = session.definition().spawn();
    astra.setPosition(spawn.position().x(), spawn.position().y());
    astra.setHeadingDegrees(headingDegrees);
    astra.setWheelAngles(0f, 0f);
    astra.setVelocity((float) Math.sin(Math.toRadians(headingDegrees)) * forwardSpeed,
        (float) Math.cos(Math.toRadians(headingDegrees)) * forwardSpeed);
    session.reset();
    // session.reset() clears transient reverse state but keeps the placed velocity above.
    astra.setVelocity((float) Math.sin(Math.toRadians(headingDegrees)) * forwardSpeed,
        (float) Math.cos(Math.toRadians(headingDegrees)) * forwardSpeed);
    screen.cameraDistanceState().resetTo(CameraDistance.CERCANA);
    screen.worldCamera().zoom = CameraDistance.CERCANA.zoomFactor();
    screen.worldCamera().update();
  }

  private static String slug(CarDescriptor car) {
    return car.id().replace("porsche-911-carrera", "porsche")
        .replace("audi-q3-sportback", "audi")
        .replace("mini-john-cooper-works", "mini");
  }

  private void tapWorkshop(GameInput input, ScriptedKeys keys, WorkshopScreen screen,
      int width, int height, int key) {
    keys.tap(key);
    render(input, screen, width, height, 1);
    keys.clear();
    render(input, screen, width, height, 1);
  }

  private void logStage(int width, int height, String phase, Stage1Session session,
      Stage1Screen screen) {
    Astra.Snapshot snapshot = session.visualSnapshot();
    log.append(String.format(Locale.ROOT,
        "OVE-172 %dx%d phase=%s car=%s pose=%s lights=%s reverse=%s speedKmh=%.1f "
            + "heading=%.1f pitch=%.3f roll=%.3f gear=%d%n",
        width, height, phase, screen.selectedCar().id(), snapshot.steeringPose(),
        snapshot.lightState(), snapshot.reverseEngaged(), snapshot.speed() * 0.22f,
        snapshot.headingDegrees(), snapshot.pitchNorm(), snapshot.rollNorm(),
        session.engineSnapshot().gear()));
  }

  // ---------------------------------------------------------------- plumbing

  private void render(GameInput input, WorkshopScreen screen, int width, int height, int frames) {
    ensureFrameBuffer(width, height);
    HdpiUtils.setMode(HdpiMode.Pixels);
    frameBuffer.begin();
    for (int frame = 0; frame < frames; frame++) {
      input.poll();
      screen.render(DT);
    }
    frameBuffer.end();
    HdpiUtils.setMode(HdpiMode.Logical);
  }

  private void render(GameInput input, ScriptedMouse mouse, WorkshopScreen screen,
      int width, int height, int frames) {
    render(input, screen, width, height, frames);
  }

  private void render(GameInput input, Stage1Screen screen, int width, int height, int frames) {
    ensureFrameBuffer(width, height);
    HdpiUtils.setMode(HdpiMode.Pixels);
    frameBuffer.begin();
    for (int frame = 0; frame < frames; frame++) {
      input.poll();
      screen.render(DT);
    }
    frameBuffer.end();
    HdpiUtils.setMode(HdpiMode.Logical);
  }

  private void render(GameInput input, WelcomeScreen screen, int width, int height, int frames) {
    ensureFrameBuffer(width, height);
    HdpiUtils.setMode(HdpiMode.Pixels);
    frameBuffer.begin();
    for (int frame = 0; frame < frames; frame++) {
      input.poll();
      screen.render(DT);
    }
    frameBuffer.end();
    HdpiUtils.setMode(HdpiMode.Logical);
  }

  private void tap(GameInput input, ScriptedKeys keys, WelcomeScreen screen,
      int width, int height, int key) {
    keys.tap(key);
    render(input, screen, width, height, 1);
    keys.clear();
    render(input, screen, width, height, 1);
  }

  /** Clicks a virtual 800x600 point, converting through the FitViewport letterbox maths.
   * Camera.unproject measures Y from the bottom of the actual window
   * (Gdx.graphics.getHeight()), which differs from the framebuffer height in this harness;
   * in the real game resize and window heights always agree. */
  private void clickVirtual(GameInput input, ScriptedMouse mouse, WorkshopScreen screen,
      int width, int height, float virtualX, float virtualY) {
    float scale = Math.min(width / 800f, height / 600f);
    float offsetX = (width - 800f * scale) / 2f;
    float offsetY = (height - 600f * scale) / 2f;
    int rawX = Math.round(offsetX + virtualX * scale);
    int rawYFromTop = Math.round(Gdx.graphics.getHeight() - (offsetY + virtualY * scale));
    mouse.press(rawX, rawYFromTop);
    render(input, screen, width, height, 1);
    mouse.release();
    render(input, screen, width, height, 1);
  }

  private void capture(int width, int height, String name) {
    ensureFrameBuffer(width, height);
    HdpiUtils.setMode(HdpiMode.Pixels);
    frameBuffer.begin();
    writeImage(width, height, name);
    frameBuffer.end();
    HdpiUtils.setMode(HdpiMode.Logical);
  }

  private void ensureFrameBuffer(int width, int height) {
    if (frameBuffer != null && frameBuffer.getWidth() == width
        && frameBuffer.getHeight() == height) {
      return;
    }
    disposeFrameBuffer();
    frameBuffer = new FrameBuffer(Pixmap.Format.RGBA8888, width, height, false);
  }

  private void writeImage(int width, int height, String name) {
    byte[] pixels = ScreenUtils.getFrameBufferPixels(0, 0, width, height, true);
    Pixmap pixmap = new Pixmap(width, height, Pixmap.Format.RGBA8888);
    try {
      pixmap.getPixels().clear();
      pixmap.getPixels().put(pixels);
      pixmap.getPixels().position(0);
      FileHandle output = new FileHandle(OUTPUT_DIRECTORY + "/" + name
          + "-" + width + "x" + height + ".png");
      output.parent().mkdirs();
      PixmapIO.writePNG(output, pixmap);
      System.out.println("OVE-172 wrote " + output.path() + " (" + width + "x" + height + ")");
      captured++;
    } finally {
      pixmap.dispose();
    }
  }

  /** Resizes in device-pixel space so FitViewport bounds match the framebuffer mouse maths. */
  private void resizeInPixels(com.badlogic.gdx.Screen screen, int width, int height) {
    HdpiUtils.setMode(HdpiMode.Pixels);
    screen.resize(width, height);
  }

  private void writeLog() throws IOException {
    Path logPath = Path.of(OUTPUT_DIRECTORY, "ove172-evidence.log");
    Files.createDirectories(logPath.getParent());
    Files.writeString(logPath, log, StandardCharsets.UTF_8);
    System.out.println("OVE-172 log " + logPath);
  }

  private void disposeFrameBuffer() {
    if (frameBuffer != null) {
      frameBuffer.dispose();
      frameBuffer = null;
    }
  }

  /** Deterministic held-key state for the real {@link GameInput} translator. */
  private static final class ScriptedKeys implements GameInput.KeyState {
    private final Set<Integer> held = new HashSet<>();

    void tap(int key) { held.add(key); }

    void hold(int key) { held.add(key); }

    void clear() { held.clear(); }

    @Override public boolean pressed(int key) { return held.contains(key); }

    @Override public boolean justPressed(int key) { return false; }
  }

  private static final class ScriptedMouse implements GameInput.MouseState {
    private final Set<Integer> held = new HashSet<>();
    private int x;
    private int y;

    void press(int x, int y) {
      this.x = x;
      this.y = y;
      held.add(GameInput.BUTTON_LEFT);
    }

    void release() { held.clear(); }

    @Override public int x() { return x; }

    @Override public int y() { return y; }

    @Override public boolean pressed(int button) { return held.contains(button); }

    @Override public boolean justPressed(int button) { return false; }
  }
}
