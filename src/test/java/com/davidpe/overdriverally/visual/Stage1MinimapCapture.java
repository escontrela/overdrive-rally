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
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.screen.Stage1Screen;

/**
 * Manual OVE-75 evidence harness. It renders the real Stage 1 screen with the real minimap into
 * framebuffers of the requested resolutions and writes PNGs, so the captured pixels come from the
 * production renderer rather than a mock.
 *
 * <p>Run through {@code scripts/capture_ove75_minimap.sh}; this class is not a Surefire test.
 */
public final class Stage1MinimapCapture extends ApplicationAdapter {
  private static final int DRIVE_FRAMES_BEFORE_CAPTURE = 90;
  private static final int[][] CAPTURES = {{800, 600}, {1280, 720}};
  private static final String OUTPUT_DIRECTORY = "docs/evidence/ove-75";

  private Stage1Screen screen;
  private Stage1Session session;
  private FrameBuffer frameBuffer;
  private int captureIndex;
  private int framesAtResolution;
  private int captured;

  public static void main(String[] args) {
    Lwjgl3ApplicationConfiguration configuration = new Lwjgl3ApplicationConfiguration();
    configuration.setTitle("Overdrive Rally - OVE-75 evidence");
    configuration.setWindowedMode(640, 480);
    configuration.setResizable(false);
    configuration.setInitialVisible(false);
    configuration.setForegroundFPS(60);
    configuration.useVsync(false);
    new Lwjgl3Application(new Stage1MinimapCapture(), configuration);
  }

  @Override
  public void create() {
    session = new Stage1Session(TrackDefinition.FIRST_CIRCUIT);
    GameInput input = new GameInput();
    DrivingActions evidenceDriving = new DrivingActions(1f, 0f, 0f, false);
    screen = new Stage1Screen(input, request -> {}, new CameraDistanceState(), session,
        delta -> session.step(evidenceDriving, delta));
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
    if (framesAtResolution >= DRIVE_FRAMES_BEFORE_CAPTURE) {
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
    System.out.println("OVE-75 evidence captures written: " + captured);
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
          OUTPUT_DIRECTORY + "/stage1-minimap-" + width + "x" + height + ".png");
      output.parent().mkdirs();
      PixmapIO.writePNG(output, pixmap);
      System.out.println("OVE-75 wrote " + output.path() + " (" + width + "x" + height + ")");
    } finally {
      pixmap.dispose();
    }
  }
}
