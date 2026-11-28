package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.graphics.glutils.HdpiMode;
import com.davidpe.overdriverally.application.Stage1Session;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import java.io.File;

/** OVE-34 renderer-only visual harness. Captures GL FBO frames, not desktop or audio acceptance. */
public final class Ove34HudHarness {

  private static final class Keys implements GameInput.KeyState {
    @Override public boolean pressed(int key) { return false; }
    @Override public boolean justPressed(int key) { return false; }
  }

  private static String output;

  public static void main(String[] args) {
    output = args[0];
    new File(output).mkdirs();
    Lwjgl3ApplicationConfiguration config = new Lwjgl3ApplicationConfiguration();
    config.setTitle("ove34-hud-offscreen");
    config.setWindowedMode(64, 64);
    config.setInitialVisible(false);
    config.setHdpiMode(HdpiMode.Pixels);
    new Lwjgl3Application(new ApplicationAdapter() {
      @Override public void create() {
        try {
          for (CameraDistance distance : CameraDistance.values()) captureDistance(distance);
          System.out.println("OVE34_HUD_QA_DONE " + output);
        } catch (Throwable failure) {
          failure.printStackTrace();
          System.exit(2);
        } finally {
          Gdx.app.exit();
        }
      }
    }, config);
  }

  private static void captureDistance(CameraDistance distance) {
    GameInput input = new GameInput(new Keys());
    Stage1Session session = new Stage1Session(TrackDefinition.FIRST_CIRCUIT);
    DrivingActions[] actions = {DrivingActions.neutral()};
    CameraDistanceState camera = new CameraDistanceState(distance);
    Stage1Screen screen = new Stage1Screen(input, request -> {}, camera, session,
        delta -> session.step(actions[0], delta));
    screen.show();
    try {
      capture(screen, session, distance, "idle");
      actions[0] = new DrivingActions(1f, 0f, 0f, false);
      advanceUntil(session, screen, 4_000f, false);
      capture(screen, session, distance, "accelerating");
      advanceUntil(session, screen, 6_600f, true);
      capture(screen, session, distance, "shift");
      advanceUntil(session, screen, 6_600f, false);
      var spawn = TrackDefinition.FIRST_CIRCUIT.spawn();
      session.astra().setPosition(spawn.position().x(), spawn.position().y());
      session.astra().setHeadingDegrees(spawn.orientationDegrees());
      session.astra().setVelocity(0f, com.davidpe.overdriverally.domain.player.EngineTransmission
          .speedForRpm(7_000f, 6));
      session.reset();
      session.step(DrivingActions.neutral(), 1d / 120d);
      session.step(DrivingActions.neutral(), (1d / 120d) * 0.99d);
      capture(screen, session, distance, "redline");
    } finally {
      screen.dispose();
    }
  }

  private static void advanceUntil(Stage1Session session, Stage1Screen screen, float targetRpm,
      boolean stopOnShift) {
    for (int i = 0; i < 1_200; i++) {
      session.step(new DrivingActions(1f, 0f, 0f, false), 1d / 120d);
      var state = session.engineSnapshot();
      if (stopOnShift ? state.shifting() : state.rpm() >= targetRpm || session.astra().speed() >= 640f) {
        break;
      }
    }
    screen.render(0f);
  }

  private static void capture(Stage1Screen screen, Stage1Session session, CameraDistance distance, String state) {
    for (int[] size : new int[][] {{800, 600}, {1280, 720}, {1280, 800}}) {
      int width = size[0];
      int height = size[1];
      String name = "hud-" + state + "-" + distance.name().toLowerCase() + "-" + width + "x" + height;
      screen.resize(width, height);
      FrameBuffer fbo = new FrameBuffer(Pixmap.Format.RGBA8888, width, height, true);
      boolean begun = false;
      try {
        fbo.begin();
        begun = true;
        Gdx.gl.glViewport(0, 0, width, height);
        Gdx.gl.glClearColor(0f, 0f, 0f, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
        screen.render(0f);
        Pixmap raw = Pixmap.createFromFrameBuffer(0, 0, width, height);
        fbo.end();
        begun = false;
        Pixmap flipped = new Pixmap(width, height, raw.getFormat());
        for (int y = 0; y < height; y++) {
          for (int x = 0; x < width; x++) flipped.drawPixel(x, height - 1 - y, raw.getPixel(x, y));
        }
        raw.dispose();
        PixmapIO.writePNG(Gdx.files.absolute(output + "/" + name + ".png"), flipped);
        flipped.dispose();
        System.out.printf("captured %s rpm=%.0f gear=%d zoom=%.2f%n", name,
            session.engineSnapshot().rpm(), session.engineSnapshot().gear(),
            screen.cameraDistance().zoomFactor());
      } finally {
        if (begun) fbo.end();
        fbo.dispose();
      }
    }
  }

}
