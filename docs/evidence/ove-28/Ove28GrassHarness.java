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
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import java.io.File;
import java.util.HashSet;
import java.util.Set;

/** TEMPORARY OVE-28 GL offscreen/dynamic harness; no desktop capture and not compiled by Maven. */
public final class Ove28GrassHarness {
  private static final class Keys implements GameInput.KeyState {
    final Set<Integer> held = new HashSet<>();
    @Override public boolean pressed(int key) { return held.contains(key); }
    @Override public boolean justPressed(int key) { return false; }
  }

  private static String output;
  private static Stage1Session session;
  private static Stage1Screen screen;
  private static GameInput input;
  private static Keys keys;

  public static void main(String[] args) {
    output = args[0];
    new File(output).mkdirs();
    Lwjgl3ApplicationConfiguration config = new Lwjgl3ApplicationConfiguration();
    config.setTitle("ove28-grass-offscreen");
    config.setWindowedMode(64, 64);
    config.setInitialVisible(false);
    config.setHdpiMode(HdpiMode.Pixels);
    new Lwjgl3Application(new ApplicationAdapter() {
      @Override public void create() {
        try {
          run();
          System.out.println("OVE28_GRASS_QA_DONE " + output);
        } catch (Throwable failure) {
          failure.printStackTrace();
          System.exit(2);
        } finally {
          if (screen != null) screen.dispose();
          Gdx.app.exit();
        }
      }
    }, config);
  }

  private static void run() {
    for (int fps : new int[] {30, 60, 120}) {
      runAtFps(fps);
    }
  }

  private static void runAtFps(int fps) {
    keys = new Keys();
    input = new GameInput(keys);
    session = new Stage1Session(TrackDefinition.FIRST_CIRCUIT);
    screen = new Stage1Screen(input, request -> {}, new CameraDistanceState(), session,
        delta -> session.step(input.drivingActions(), delta));
    keys.held.add(GameInput.KEY_ACCELERATE_W);
    try {
      place(520f, -80f);
      frames(2 * fps, fps);
      report(fps, "grass-partial");
      if (fps == 60) capture("grass-partial");

      place(800f, -80f);
      frames(2 * fps, fps);
      report(fps, "grass-full");
      if (fps == 60) capture("grass-full");

      place(520f, -80f);
      frames(2 * fps, fps);
      report(fps, "grass-return-partial");
      if (fps == 60) capture("grass-return-partial");
    } finally {
      screen.dispose();
      screen = null;
    }
  }

  private static void place(float x, float y) {
    session.astra().setPosition(x, y);
    session.astra().setVelocity(0f, 650f);
    session.astra().setHeadingDegrees(0f);
    session.reset();
    System.out.println("placed x=" + x + " mask=" + session.grassMask()
        + " asphaltFraction=" + session.asphaltFraction());
  }

  private static void frames(int count, int fps) {
    for (int i = 0; i < count; i++) {
      input.poll();
      screen.render(1f / fps);
    }
  }

  private static void report(int fps, String phase) {
    Astra.Snapshot snapshot = session.visualSnapshot();
    System.out.println("fps=" + fps + " phase=" + phase
        + " x=" + snapshot.x() + " y=" + snapshot.y()
        + " speed=" + snapshot.speed() + " mask=" + session.grassMask()
        + " asphaltFraction=" + session.asphaltFraction()
        + " motes=" + screen.grassMoteCount()
        + " particles=" + screen.grassParticleCount());
  }

  private static void capture(String name) {
    int width = 800;
    int height = 600;
    FrameBuffer fbo = new FrameBuffer(Pixmap.Format.RGBA8888, width, height, true);
    boolean begun = false;
    try {
      screen.resize(width, height);
      input.poll();
      fbo.begin();
      begun = true;
      Gdx.gl.glViewport(0, 0, width, height);
      Gdx.gl.glClearColor(0f, 0f, 0f, 1f);
      Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
      screen.render(1f / 60f);
      Pixmap pixels = Pixmap.createFromFrameBuffer(0, 0, width, height);
      fbo.end();
      begun = false;
      Pixmap flipped = flip(pixels);
      pixels.dispose();
      PixmapIO.writePNG(Gdx.files.absolute(output + "/" + name + ".png"), flipped);
      flipped.dispose();
      System.out.println(name + " speed=" + session.astra().speed()
          + " mask=" + session.grassMask() + " asphaltFraction=" + session.asphaltFraction());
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
}
