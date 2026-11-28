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
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import java.io.File;
import java.util.HashSet;
import java.util.Set;

/**
 * TEMPORARY OVE-29 visual harness, not compiled by Maven. It renders the real Stage1Screen into
 * offscreen FBOs at 4:3 and 16:9. It is not a desktop-window capture.
 */
public final class Ove29HudHarness {

  private static final class Keys implements GameInput.KeyState {
    private final Set<Integer> held = new HashSet<>();
    @Override public boolean pressed(int key) { return held.contains(key); }
    @Override public boolean justPressed(int key) { return false; }
  }

  private static String output;

  public static void main(String[] args) {
    output = args[0];
    new File(output).mkdirs();
    Lwjgl3ApplicationConfiguration config = new Lwjgl3ApplicationConfiguration();
    config.setTitle("ove29-hud-offscreen");
    config.setWindowedMode(64, 64);
    config.setInitialVisible(false);
    config.setHdpiMode(HdpiMode.Pixels);
    new Lwjgl3Application(new ApplicationAdapter() {
      @Override public void create() {
        try {
          capture("hud-4x3-800x600", 800, 600);
          capture("hud-16x9-1280x720", 1280, 720);
          System.out.println("OVE29_HUD_QA_DONE " + output);
        } catch (Throwable failure) {
          failure.printStackTrace();
          System.exit(2);
        } finally {
          Gdx.app.exit();
        }
      }
    }, config);
  }

  private static void capture(String name, int width, int height) {
    Keys keys = new Keys();
    GameInput input = new GameInput(keys);
    Stage1Session session = new Stage1Session(TrackDefinition.FIRST_CIRCUIT);
    Stage1Screen screen = new Stage1Screen(input, request -> {}, new CameraDistanceState(), session,
        delta -> session.step(input.drivingActions(), delta));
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
      Pixmap flipped = flipVertical(pixels);
      pixels.dispose();
      PixmapIO.writePNG(Gdx.files.absolute(output + "/" + name + ".png"), flipped);
      flipped.dispose();
      System.out.println("captured " + name + " viewport=" + screen.worldViewport().getScreenWidth()
          + "x" + screen.worldViewport().getScreenHeight());
    } finally {
      if (begun) fbo.end();
      fbo.dispose();
      screen.dispose();
    }
  }

  private static Pixmap flipVertical(Pixmap source) {
    Pixmap result = new Pixmap(source.getWidth(), source.getHeight(), source.getFormat());
    for (int y = 0; y < source.getHeight(); y++) {
      for (int x = 0; x < source.getWidth(); x++) {
        result.drawPixel(x, source.getHeight() - 1 - y, source.getPixel(x, y));
      }
    }
    return result;
  }
}
