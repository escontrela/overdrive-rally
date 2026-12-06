package com.davidpe.overdriverally.visual;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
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
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.AstraSpriteLayout;
import com.davidpe.overdriverally.domain.track.Grandstand;
import com.davidpe.overdriverally.domain.track.StraightGrandstand;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.screen.Stage1Screen;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

/**
 * OVE-111/115 real-GL evidence. Drives the production Stage 1 screen through a scripted keyboard,
 * performs a frontal collision against a real static grandstand, selects reverse, escapes while
 * turning, demonstrates the handbrake priority and returns forward. Captures 800x600 and 1280x720.
 */
public final class Ove111EvidenceCapture extends ApplicationAdapter {

  private static final int[][] RESOLUTIONS = {{800, 600}, {1280, 720}};
  private static final float DT = 1f / 60f;
  private static final float HALF_CAR_LENGTH =
      AstraSpriteLayout.measured().visibleLengthWorld(Astra.SteeringPose.STRAIGHT) / 2f;
  private static final String OUTPUT_DIRECTORY = "docs/evidence/ove-111";

  private final ScriptedKeys keys = new ScriptedKeys();
  private final GameInput input = new GameInput(keys);
  private final StringBuilder log = new StringBuilder(16_000);
  private FrameBuffer frameBuffer;
  private int captured;
  private boolean done;

  public static void main(String[] args) {
    Lwjgl3ApplicationConfiguration configuration = new Lwjgl3ApplicationConfiguration();
    configuration.setTitle("Overdrive Rally - OVE-111 reverse evidence");
    configuration.setWindowedMode(640, 480);
    configuration.setResizable(false);
    configuration.setInitialVisible(false);
    configuration.setForegroundFPS(60);
    configuration.useVsync(false);
    new Lwjgl3Application(new Ove111EvidenceCapture(), configuration);
  }

  @Override
  public void create() {
    System.out.println("OVE-111 GL_VERSION=" + Gdx.gl.glGetString(GL20.GL_VERSION));
    System.out.println("OVE-111 GL_RENDERER=" + Gdx.gl.glGetString(GL20.GL_RENDERER));
    try {
      for (int[] resolution : RESOLUTIONS) {
        runSequence(resolution[0], resolution[1]);
      }
    } finally {
      disposeFrameBuffer();
      writeLog();
    }
    System.out.println("OVE-111 evidence captures written: " + captured);
    Gdx.app.exit();
  }

  @Override
  public void render() {
    // All captures run once from create(); the hidden window still ticks until exit.
  }

  @Override
  public void dispose() {
    disposeFrameBuffer();
  }

  private void runSequence(int width, int height) {
    Stage1Session session = new Stage1Session(TrackDefinition.FIRST_CIRCUIT);
    Stage1Screen screen = new Stage1Screen(input, request -> {},
        new CameraDistanceState(), session, delta -> session.step(input.drivingActions(), delta));
    try {
      screen.show();
      screen.cameraDistanceState().resetTo(CameraDistance.CERCANA);
      screen.worldCamera().zoom = CameraDistance.CERCANA.zoomFactor();
      screen.resize(width, height);

      StraightGrandstand stand = firstStraight();
      placeApproach(session, stand, 130f);
      keys.clear();
      // Warm up the camera and HUD with the car stationary at the approach.
      render(screen, width, height, 8);
      capture(screen, session, width, height, "01-approach", stand);

      keys.hold(GameInput.KEY_ACCELERATE_W);
      render(screen, width, height, 105);
      capture(screen, session, width, height, "02-frontal-collision-stopped", stand);

      keys.clear();
      keys.hold(GameInput.KEY_BRAKE_S);
      render(screen, width, height, 55); // 0.35 s request + visible reverse motion
      capture(screen, session, width, height, "03-reverse-engaged-white-lights", stand);

      keys.hold(GameInput.KEY_STEER_RIGHT_D);
      render(screen, width, height, 75);
      capture(screen, session, width, height, "04-reverse-turn-white-lights", stand);

      keys.clear();
      keys.hold(GameInput.KEY_HANDBRAKE);
      render(screen, width, height, 35);
      capture(screen, session, width, height, "05-handbrake-red-priority", stand);

      keys.clear();
      keys.hold(GameInput.KEY_ACCELERATE_W);
      render(screen, width, height, 80);
      capture(screen, session, width, height, "06-forward-returned", stand);
      keys.clear();
    } finally {
      screen.dispose();
    }
  }

  private void render(Stage1Screen screen, int width, int height, int frames) {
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

  private void capture(Stage1Screen screen, Stage1Session session, int width, int height,
      String name, Grandstand stand) {
    ensureFrameBuffer(width, height);
    HdpiUtils.setMode(HdpiMode.Pixels);
    frameBuffer.begin();
    // Re-render the current state so the FBO contains exactly this phase.
    input.poll();
    screen.render(0f);
    writeImage(width, height, name);
    frameBuffer.end();
    HdpiUtils.setMode(HdpiMode.Logical);

    Astra.Snapshot snapshot = session.visualSnapshot();
    Astra astra = session.astra();
    var engine = session.engineSnapshot();
    float distance = distance(astra, stand);
    log.append(String.format(
        "OVE-111 %dx%d phase=%s x=%.2f y=%.2f heading=%.2f vLong=%.2f kmh=%.1f "
            + "reverse=%s gear=%s engineReverse=%s lights=%s handbrake=%s standDistance=%.2f%n",
        width, height, name, snapshot.x(), snapshot.y(), snapshot.headingDegrees(),
        snapshot.longitudinalSpeed(), Math.abs(snapshot.speed()) * 0.22f,
        astra.reverseEngaged(), engine.reverse() ? "R" : Integer.toString(engine.gear()),
        engine.reverse(), snapshot.lightState(), snapshot.handbrakeHeld(), distance));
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
      FileHandle output = new FileHandle(OUTPUT_DIRECTORY + "/ove111-" + name
          + "-" + width + "x" + height + ".png");
      output.parent().mkdirs();
      PixmapIO.writePNG(output, pixmap);
      System.out.println("OVE-111 wrote " + output.path() + " (" + width + "x" + height + ")");
      captured++;
    } finally {
      pixmap.dispose();
    }
  }

  private void writeLog() {
    Path output = Path.of(OUTPUT_DIRECTORY, "OVE-111-EVIDENCE.log");
    try {
      Files.createDirectories(output.getParent());
      Files.writeString(output, log.toString(), StandardCharsets.UTF_8);
      System.out.println("OVE-111 log " + output);
    } catch (IOException failure) {
      System.err.println("OVE-111 could not write log: " + failure.getMessage());
    }
  }

  private static StraightGrandstand firstStraight() {
    for (Grandstand stand : TrackDefinition.FIRST_CIRCUIT.grandstands()) {
      if (stand instanceof StraightGrandstand straight) {
        return straight;
      }
    }
    throw new IllegalStateException("Practice Track has no straight grandstand");
  }

  private static void placeApproach(Stage1Session session, StraightGrandstand stand, float gap) {
    float heading = stand.headingDegrees() + 90f;
    float fx = (float) Math.sin(Math.toRadians(heading));
    float fy = (float) Math.cos(Math.toRadians(heading));
    float distance = stand.depth() / 2f + HALF_CAR_LENGTH + gap;
    Astra astra = session.astra();
    astra.setPosition(stand.centerX() - fx * distance, stand.centerY() - fy * distance);
    astra.setHeadingDegrees(heading);
    astra.setWheelAngles(0f, 0f);
    astra.setVelocity(0f, 0f);
    session.pause();
  }

  private static float distance(Astra astra, Grandstand stand) {
    StraightGrandstand straight = (StraightGrandstand) stand;
    return (float) Math.hypot(astra.x() - straight.centerX(),
        astra.y() - straight.centerY());
  }

  private void disposeFrameBuffer() {
    if (frameBuffer != null) {
      frameBuffer.dispose();
      frameBuffer = null;
    }
  }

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
