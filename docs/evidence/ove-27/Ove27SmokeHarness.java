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
import java.util.HashSet;
import java.util.Set;

/**
 * TEMPORARY OVE-27 QA harness (not part of the shipped product; not compiled by Maven). Renders the
 * real {@link Stage1Screen} into an offscreen FBO while a scripted keyboard holds/releases the
 * throttle, and writes PNGs of the smoke sequence. Saved only as evidence.
 */
public final class Ove27SmokeHarness {

  static String outDir;
  static Stage1Screen stage1;
  static GameInput input;
  static Stage1Session session;
  static ScriptedKeys keys;

  static final class ScriptedKeys implements GameInput.KeyState {
    final Set<Integer> down = new HashSet<>();
    final Set<Integer> edge = new HashSet<>();

    void press(int key) {
      if (down.add(key)) {
        edge.add(key);
      }
    }

    void release(int key) {
      down.remove(key);
      edge.remove(key);
    }

    @Override public boolean pressed(int key) { return down.contains(key); }
    @Override public boolean justPressed(int key) { return edge.contains(key); }
  }

  public static void main(String[] args) {
    outDir = args[0];
    new java.io.File(outDir).mkdirs();
    Lwjgl3ApplicationConfiguration config = new Lwjgl3ApplicationConfiguration();
    config.setTitle("ove27-smoke-qa-temp");
    config.setWindowedMode(64, 64);
    config.setInitialVisible(false);
    config.setHdpiMode(HdpiMode.Pixels);
    new Lwjgl3Application(new ApplicationAdapter() {
      @Override public void create() {
        try {
          runScenario();
          System.out.println("OVE27_SMOKE_QA_DONE " + outDir);
        } catch (Throwable t) {
          t.printStackTrace();
          System.exit(2);
        } finally {
          if (stage1 != null) {
            stage1.dispose();
          }
          Gdx.app.exit();
        }
      }
    }, config);
  }

  static void runScenario() {
    keys = new ScriptedKeys();
    input = new GameInput(keys);
    session = new Stage1Session(TrackDefinition.FIRST_CIRCUIT);
    stage1 = new Stage1Screen(input, request -> {}, new CameraDistanceState(), session,
        delta -> session.step(input.drivingActions(), delta));

    capture("smoke-00-rest", 800, 600);

    // Hold throttle and capture the trail growing.
    keys.press(GameInput.KEY_ACCELERATE_W);
    runFrames(15); // 0.25 s
    capture("smoke-01-accel-025s", 800, 600);
    runFrames(15); // 0.50 s
    capture("smoke-02-accel-050s", 800, 600);
    runFrames(24); // 0.90 s
    capture("smoke-03-accel-090s", 800, 600);
    runFrames(18); // 1.20 s
    capture("smoke-04-accel-120s", 800, 600);

    // Release: no new puffs, the existing trail fades.
    keys.release(GameInput.KEY_ACCELERATE_W);
    runFrames(6); // 0.10 s
    capture("smoke-05-release-010s", 800, 600);
    runFrames(24); // 0.50 s
    capture("smoke-06-release-050s", 800, 600);
    runFrames(30); // 1.00 s
    capture("smoke-07-release-100s", 800, 600);

    // Braking from speed must not emit either.
    keys.press(GameInput.KEY_ACCELERATE_W);
    runFrames(30);
    keys.release(GameInput.KEY_ACCELERATE_W);
    keys.press(GameInput.KEY_BRAKE_S);
    runFrames(12);
    capture("smoke-08-braking", 800, 600);
  }

  static void runFrames(int frames) {
    float dt = 1f / 60f;
    for (int i = 0; i < frames; i++) {
      input.poll();
      stage1.render(dt);
    }
  }

  static void capture(String name, int w, int h) {
    stage1.resize(w, h);
    input.poll();
    FrameBuffer fbo = new FrameBuffer(Pixmap.Format.RGBA8888, w, h, true);
    fbo.begin();
    Gdx.gl.glViewport(0, 0, w, h);
    Gdx.gl.glClearColor(0f, 0f, 0f, 1f);
    Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
    stage1.render(1f / 60f);
    Pixmap pm = Pixmap.createFromFrameBuffer(0, 0, w, h);
    fbo.end();
    Pixmap flipped = flipVertical(pm);
    pm.dispose();
    PixmapIO.writePNG(Gdx.files.absolute(outDir + "/" + name + ".png"), flipped);
    flipped.dispose();
    fbo.dispose();
    System.out.println("captured " + name
        + " samples=" + stage1.smokeSampleCount()
        + " emitting=" + stage1.smokeEmitting()
        + " speed=" + String.format("%.1f", session.visualSnapshot().speed()));
  }

  static Pixmap flipVertical(Pixmap src) {
    int w = src.getWidth();
    int h = src.getHeight();
    Pixmap dst = new Pixmap(w, h, src.getFormat());
    for (int y = 0; y < h; y++) {
      for (int x = 0; x < w; x++) {
        dst.drawPixel(x, h - 1 - y, src.getPixel(x, y));
      }
    }
    return dst;
  }
}
