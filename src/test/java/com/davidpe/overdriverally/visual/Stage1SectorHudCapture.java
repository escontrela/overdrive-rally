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
import com.davidpe.overdriverally.domain.race.SectorTiming;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.screen.Stage1Screen;

/**
 * Manual OVE-80 evidence harness. It first drives the real {@link Stage1Session} with a deterministic
 * pure-pursuit autopilot until the second lap has S1/S2 completed with strict improvements and S3 is
 * active. Only then does it build the production {@link Stage1Screen} and read real framebuffer PNGs,
 * so the sector times, colours and HUD layout come from the production renderer and tracker.
 *
 * <p>Run through {@code scripts/capture_ove80_sectors.sh}; this class is not a Surefire test.
 */
public final class Stage1SectorHudCapture extends ApplicationAdapter {
  private static final int AUTOPILOT_FRAMES = 8400;
  private static final int WARMUP_FRAMES = 120;
  private static final int[][] CAPTURES = {{800, 600}, {1280, 720}};
  private static final String OUTPUT_DIRECTORY = "docs/evidence/ove-80";

  private Stage1Screen screen;
  private FrameBuffer frameBuffer;
  private int captureIndex;
  private int framesAtResolution;
  private int captured;

  public static void main(String[] args) {
    Lwjgl3ApplicationConfiguration configuration = new Lwjgl3ApplicationConfiguration();
    configuration.setTitle("Overdrive Rally - OVE-80 sector evidence");
    configuration.setWindowedMode(640, 480);
    configuration.setResizable(false);
    configuration.setInitialVisible(false);
    configuration.setForegroundFPS(60);
    configuration.useVsync(false);
    new Lwjgl3Application(new Stage1SectorHudCapture(), configuration);
  }

  @Override
  public void create() {
    Stage1Session session = new Stage1Session(TrackDefinition.FIRST_CIRCUIT);
    EvidenceAutopilot.drive(session, AUTOPILOT_FRAMES);
    SectorTiming sectors = session.sectorTiming();
    if (session.lapTimer().completedLaps() < 1 || sectors.activeSector() != 2
        || !sectors.improved(0) || !sectors.improved(1)) {
      throw new IllegalStateException("Autopilot did not reach the expected sector evidence state");
    }
    System.out.printf("OVE-80 evidence state: laps=%d last=%.3f best=%.3f S1=%.3f S2=%.3f S3=%.3f%n",
        session.lapTimer().completedLaps(), session.lapTimer().lastSeconds(),
        session.lapTimer().bestSeconds(), sectors.completedSeconds(0),
        sectors.completedSeconds(1), sectors.currentSeconds());

    screen = new Stage1Screen(new GameInput(), request -> {}, new CameraDistanceState(),
        session, delta -> {});
    screen.show();
    beginCapture();
  }

  @Override
  public void render() {
    if (frameBuffer == null) {
      Gdx.app.exit();
      return;
    }
    HdpiUtils.setMode(HdpiMode.Pixels);
    frameBuffer.begin();
    screen.resize(frameBuffer.getWidth(), frameBuffer.getHeight());
    screen.render(1f / 60f);
    framesAtResolution++;
    if (framesAtResolution >= WARMUP_FRAMES) {
      writeCapture(frameBuffer.getWidth(), frameBuffer.getHeight());
      frameBuffer.end();
      HdpiUtils.setMode(HdpiMode.Logical);
      frameBuffer.dispose();
      frameBuffer = null;
      captureIndex++;
      captured++;
      if (captureIndex < CAPTURES.length) {
        beginCapture();
      } else {
        Gdx.app.exit();
      }
      return;
    }
    frameBuffer.end();
    HdpiUtils.setMode(HdpiMode.Logical);
  }

  @Override
  public void dispose() {
    if (screen != null) {
      screen.dispose();
    }
    if (frameBuffer != null) {
      frameBuffer.dispose();
    }
    System.out.println("OVE-80 evidence captures written: " + captured);
  }

  private void beginCapture() {
    int[] size = CAPTURES[captureIndex];
    frameBuffer = new FrameBuffer(Pixmap.Format.RGBA8888, size[0], size[1], false);
    framesAtResolution = 0;
  }

  private static void writeCapture(int width, int height) {
    byte[] pixels = ScreenUtils.getFrameBufferPixels(0, 0, width, height, true);
    Pixmap pixmap = new Pixmap(width, height, Pixmap.Format.RGBA8888);
    try {
      pixmap.getPixels().clear();
      pixmap.getPixels().put(pixels);
      pixmap.getPixels().position(0);
      FileHandle output = new FileHandle(
          OUTPUT_DIRECTORY + "/stage1-sectors-" + width + "x" + height + ".png");
      output.parent().mkdirs();
      PixmapIO.writePNG(output, pixmap);
      System.out.println("OVE-80 wrote " + output.path() + " (" + width + "x" + height + ")");
    } finally {
      pixmap.dispose();
    }
  }
}
