package com.davidpe.overdriverally.visual;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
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
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.screen.Stage1Screen;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Manual OVE-99/102 evidence harness. It feeds the real keyboard translation path into the
 * production {@link Stage1Screen}, renders to framebuffers, and writes comparative ON/OFF PNGs at
 * near/far zoom, the three steering poses, world headings 0/45/90/180/270 and stopped/moving.
 *
 * <p>Run through {@code scripts/capture_ove99_brake_lights.sh}; this class is not a Surefire test.
 */
public final class Stage1BrakeLightsCapture extends ApplicationAdapter {
  private static final int WARMUP_FRAMES = 24;
  private static final float DT = 1f / 60f;
  private static final String OUTPUT_DIRECTORY = "docs/evidence/ove-99";

  private record Scenario(String name, int width, int height, CameraDistance zoom,
      float headingDegrees, int poseKey, int brakeKey, float forwardSpeed) {}

  private static final List<Scenario> SCENARIOS = List.of(
      // Near zoom, three poses, lights ON/OFF.
      new Scenario("straight-on-near", 800, 600, CameraDistance.CERCANA, 0f, 0,
          Input.Keys.S, 0f),
      new Scenario("straight-off-near", 800, 600, CameraDistance.CERCANA, 0f, 0, 0, 0f),
      new Scenario("left-handbrake-on-near", 800, 600, CameraDistance.CERCANA, 0f,
          Input.Keys.A, Input.Keys.SPACE, 0f),
      new Scenario("left-off-near", 800, 600, CameraDistance.CERCANA, 0f, Input.Keys.A, 0, 0f),
      new Scenario("right-on-near", 800, 600, CameraDistance.CERCANA, 0f,
          Input.Keys.D, Input.Keys.S, 0f),
      new Scenario("right-off-near", 800, 600, CameraDistance.CERCANA, 0f, Input.Keys.D, 0, 0f),
      // Far zoom, lights ON/OFF.
      new Scenario("straight-on-far", 800, 600, CameraDistance.LEJANA, 0f, 0, Input.Keys.S, 0f),
      new Scenario("straight-off-far", 800, 600, CameraDistance.LEJANA, 0f, 0, 0, 0f),
      new Scenario("left-on-far", 800, 600, CameraDistance.LEJANA, 0f, Input.Keys.A, Input.Keys.S, 0f),
      new Scenario("right-on-far", 800, 600, CameraDistance.LEJANA, 0f, Input.Keys.D, Input.Keys.S, 0f),
      // World headings, straight pose, brakes held.
      new Scenario("straight-on-rot045-near", 800, 600, CameraDistance.CERCANA, 45f, 0,
          Input.Keys.S, 0f),
      new Scenario("straight-on-rot090-near", 800, 600, CameraDistance.CERCANA, 90f, 0,
          Input.Keys.S, 0f),
      new Scenario("straight-on-rot180-near", 800, 600, CameraDistance.CERCANA, 180f, 0,
          Input.Keys.S, 0f),
      new Scenario("straight-on-rot270-near", 800, 600, CameraDistance.CERCANA, 270f, 0,
          Input.Keys.S, 0f),
      // Stopped vs moving (brake held while the car still moves forward).
      new Scenario("straight-moving-on-near", 800, 600, CameraDistance.CERCANA, 0f, 0,
          Input.Keys.S, 260f),
      new Scenario("straight-moving-off-near", 800, 600, CameraDistance.CERCANA, 0f, 0, 0, 260f),
      // Larger framebuffers for pixel inspection (the world viewport scales the car up).
      new Scenario("straight-on-near-hd", 1280, 720, CameraDistance.CERCANA, 0f, 0,
          Input.Keys.S, 0f),
      new Scenario("straight-off-near-hd", 1280, 720, CameraDistance.CERCANA, 0f, 0, 0, 0f),
      new Scenario("straight-on-near-large", 1600, 1200, CameraDistance.CERCANA, 0f, 0,
          Input.Keys.S, 0f),
      new Scenario("straight-off-near-large", 1600, 1200, CameraDistance.CERCANA, 0f, 0, 0, 0f),
      new Scenario("left-handbrake-on-near-large", 1600, 1200, CameraDistance.CERCANA, 0f,
          Input.Keys.A, Input.Keys.SPACE, 0f),
      new Scenario("right-on-near-large", 1600, 1200, CameraDistance.CERCANA, 0f,
          Input.Keys.D, Input.Keys.S, 0f),
      new Scenario("straight-on-far-large", 1600, 1200, CameraDistance.LEJANA, 0f, 0,
          Input.Keys.S, 0f),
      new Scenario("straight-off-far-large", 1600, 1200, CameraDistance.LEJANA, 0f, 0, 0, 0f));

  private final ScriptedKeys keys = new ScriptedKeys();
  private final GameInput input = new GameInput(keys);
  private Stage1Session session;
  private Stage1Screen screen;
  private FrameBuffer frameBuffer;
  private int captured;

  public static void main(String[] args) {
    Lwjgl3ApplicationConfiguration configuration = new Lwjgl3ApplicationConfiguration();
    configuration.setTitle("Overdrive Rally - OVE-99 brake-light evidence");
    configuration.setWindowedMode(640, 480);
    configuration.setResizable(false);
    configuration.setInitialVisible(false);
    configuration.setForegroundFPS(60);
    configuration.useVsync(false);
    new Lwjgl3Application(new Stage1BrakeLightsCapture(), configuration);
  }

  @Override
  public void create() {
    session = new Stage1Session(TrackDefinition.FIRST_CIRCUIT);
    CameraDistanceState cameraDistance = new CameraDistanceState();
    screen = new Stage1Screen(input, request -> {}, cameraDistance, session,
        delta -> session.step(input.drivingActions(), delta));
    screen.show();

    System.out.println("OVE-99 GL_VERSION=" + Gdx.gl.glGetString(com.badlogic.gdx.graphics.GL20.GL_VERSION));
    System.out.println("OVE-99 GL_RENDERER=" + Gdx.gl.glGetString(com.badlogic.gdx.graphics.GL20.GL_RENDERER));
    try {
      for (Scenario scenario : SCENARIOS) {
        capture(scenario);
      }
    } finally {
      if (frameBuffer != null) {
        frameBuffer.dispose();
        frameBuffer = null;
      }
      screen.dispose();
    }
    System.out.println("OVE-99 evidence captures written: " + captured);
    Gdx.app.exit();
  }

  @Override
  public void render() {
    // All captures run once from create(); the hidden window still ticks until exit.
  }

  @Override
  public void dispose() {
    if (frameBuffer != null) {
      frameBuffer.dispose();
    }
  }

  private void capture(Scenario scenario) {
    resetScenario(scenario);
    boolean resolutionChanged = frameBuffer == null
        || frameBuffer.getWidth() != scenario.width()
        || frameBuffer.getHeight() != scenario.height();
    if (resolutionChanged) {
      if (frameBuffer != null) {
        frameBuffer.dispose();
      }
      frameBuffer = new FrameBuffer(Pixmap.Format.RGBA8888, scenario.width(), scenario.height(),
          false);
    }

    HdpiUtils.setMode(HdpiMode.Pixels);
    frameBuffer.begin();
    screen.resize(scenario.width(), scenario.height());
    for (int frame = 0; frame < WARMUP_FRAMES; frame++) {
      input.poll();
      screen.render(DT);
    }
    writeCapture(scenario.width(), scenario.height(), scenario.name());
    frameBuffer.end();
    HdpiUtils.setMode(HdpiMode.Logical);
    captured++;
    System.out.printf("OVE-99 %s: braking=%s pose=%s heading=%.0f zoom=%s speed=%.1f%n",
        scenario.name(), session.visualSnapshot().brakingLights(),
        session.visualSnapshot().steeringPose(), session.visualSnapshot().headingDegrees(),
        scenario.zoom(), session.visualSnapshot().speed());
  }

  private void resetScenario(Scenario scenario) {
    keys.clear();
    Astra astra = session.astra();
    var spawn = session.definition().spawn();
    astra.setPosition(spawn.position().x(), spawn.position().y());
    astra.setHeadingDegrees(scenario.headingDegrees());
    astra.setWheelAngles(0f, 0f);
    float speed = scenario.forwardSpeed();
    astra.setVelocity((float) Math.sin(Math.toRadians(scenario.headingDegrees())) * speed,
        (float) Math.cos(Math.toRadians(scenario.headingDegrees())) * speed);
    session.reset();
    if (scenario.poseKey() != 0) {
      keys.hold(scenario.poseKey());
    }
    if (scenario.brakeKey() != 0) {
      keys.hold(scenario.brakeKey());
    }
    screen.cameraDistanceState().resetTo(scenario.zoom());
    screen.worldCamera().zoom = scenario.zoom().zoomFactor();
  }

  private void writeCapture(int width, int height, String name) {
    byte[] pixels = ScreenUtils.getFrameBufferPixels(0, 0, width, height, true);
    Pixmap pixmap = new Pixmap(width, height, Pixmap.Format.RGBA8888);
    try {
      pixmap.getPixels().clear();
      pixmap.getPixels().put(pixels);
      pixmap.getPixels().position(0);
      FileHandle output = new FileHandle(
          OUTPUT_DIRECTORY + "/stage1-brakes-" + name + "-" + width + "x" + height + ".png");
      output.parent().mkdirs();
      PixmapIO.writePNG(output, pixmap);
      System.out.println("OVE-99 wrote " + output.path() + " (" + width + "x" + height + ")");
    } finally {
      pixmap.dispose();
    }
  }

  /** Deterministic held-key state for the real {@link GameInput} translator. */
  private static final class ScriptedKeys implements GameInput.KeyState {
    private final Set<Integer> held = new HashSet<>();

    void hold(int key) {
      held.add(key);
    }

    void clear() {
      held.clear();
    }

    @Override
    public boolean pressed(int key) {
      return held.contains(key);
    }

    @Override
    public boolean justPressed(int key) {
      return false;
    }
  }
}
