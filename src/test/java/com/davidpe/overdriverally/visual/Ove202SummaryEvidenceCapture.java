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
import com.davidpe.overdriverally.application.race.TrainingSessionSummary;
import com.davidpe.overdriverally.domain.race.CompletedLap;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.screen.TrainingSummaryScreen;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Offscreen production-screen captures with explicit deterministic report data (not manual play). */
public final class Ove202SummaryEvidenceCapture extends ApplicationAdapter {
  private boolean done;
  private static String output = "docs/evidence/ove-202";

  public static void main(String[] args) {
    if (args.length > 0) output = args[0];
    var config = new Lwjgl3ApplicationConfiguration();
    config.setTitle("OVE-202 production summary fixture");
    config.setWindowedMode(640, 480);
    config.setInitialVisible(false);
    config.disableAudio(true);
    new Lwjgl3Application(new Ove202SummaryEvidenceCapture(), config);
  }

  @Override public void render() {
    if (done) return;
    done = true;
    try {
      Files.createDirectories(Path.of(output));
      double[] seconds = {72.352, 69.178, 67.943, 68.701, 65.124, 66.879, 66.011, 67.502};
      List<CompletedLap> laps = new ArrayList<>();
      for (int i = 0; i < seconds.length; i++) {
        laps.add(new CompletedLap(i + 1, seconds[i], 20, 23, seconds[i] - 43));
      }
      for (int[] size : new int[][] {{800, 600}, {1280, 720}}) {
        capture(List.of(), "empty", size, false);
        capture(laps.subList(0, 1), "one-lap", size, false);
        capture(laps, "multiple", size, false);
        capture(laps, "second-page", size, true);
      }
    } catch (Exception failure) {
      throw new IllegalStateException(failure);
    } finally { Gdx.app.exit(); }
  }

  private void capture(List<CompletedLap> laps, String name, int[] size, boolean nextPage) {
    final boolean[] right = {false};
    GameInput input = new GameInput(new GameInput.KeyState() {
      @Override public boolean pressed(int key) { return right[0] && key == GameInput.KEY_RIGHT; }
      @Override public boolean justPressed(int key) { return false; }
    });
    TrainingSummaryScreen screen = new TrainingSummaryScreen(input, request -> {},
        new TrainingSessionSummary("MONZA", "OPEL ASTRA", laps));
    FrameBuffer buffer = new FrameBuffer(Pixmap.Format.RGBA8888, size[0], size[1], false);
    try {
      screen.show();
      screen.resize(size[0], size[1]);
      HdpiUtils.setMode(HdpiMode.Pixels);
      buffer.begin();
      right[0] = nextPage;
      input.poll();
      screen.render(1f / 60f);
      byte[] pixels = ScreenUtils.getFrameBufferPixels(0, 0, size[0], size[1], true);
      Pixmap pixmap = new Pixmap(size[0], size[1], Pixmap.Format.RGBA8888);
      try {
        pixmap.getPixels().put(pixels);
        PixmapIO.writePNG(new FileHandle(output + "/" + name + "-" + size[0] + "x" + size[1] + ".png"),
            pixmap);
      } finally { pixmap.dispose(); }
      buffer.end();
    } finally {
      HdpiUtils.setMode(HdpiMode.Logical);
      buffer.dispose();
      screen.dispose();
    }
  }
}
