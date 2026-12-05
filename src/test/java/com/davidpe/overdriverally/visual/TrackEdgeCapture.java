package com.davidpe.overdriverally.visual;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.graphics.glutils.HdpiMode;
import com.badlogic.gdx.graphics.glutils.HdpiUtils;
import com.badlogic.gdx.utils.ScreenUtils;
import com.davidpe.overdriverally.application.Stage1Session;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.TerrainMaterial;
import com.davidpe.overdriverally.infrastructure.gdx.screen.Stage1Screen;

/**
 * Manual track-edge evidence harness. It renders the production Stage 1 terrain with the car parked
 * on a straight, a transition and a curve, so the thin white straight edge lines, the red/white
 * curve kerbs and the current terrain material can be inspected on the real track at 800x600 and
 * 1280x720. No mock geometry or hand-drawn image is used.
 *
 * <p>An optional first argument selects the evidence output directory; without it the harness writes
 * to {@code docs/evidence/ove-84}.
 */
public final class TrackEdgeCapture extends ApplicationAdapter {
  private static final int WARMUP_FRAMES = 90;
  private static final int[][] RESOLUTIONS = {{800, 600}, {1280, 720}};
  private static final Scene[] SCENES = {
      new Scene("straight", 0.55f),
      new Scene("transition", 0.108f),
      new Scene("curve", 0.85f)
  };
  private static String outputDirectory = "docs/evidence/ove-84";

  private int sceneIndex;
  private int resolutionIndex;
  private int framesAtResolution;
  private int captured;
  private Stage1Screen screen;
  private FrameBuffer frameBuffer;

  public static void main(String[] args) {
    if (args.length > 0 && !args[0].isBlank()) {
      outputDirectory = args[0];
    }
    Lwjgl3ApplicationConfiguration configuration = new Lwjgl3ApplicationConfiguration();
    configuration.setTitle("Overdrive Rally - track edge evidence");
    configuration.setWindowedMode(640, 480);
    configuration.setResizable(false);
    configuration.setInitialVisible(false);
    configuration.setForegroundFPS(60);
    configuration.useVsync(false);
    new Lwjgl3Application(new TrackEdgeCapture(), configuration);
  }

  @Override
  public void create() {
    createScene();
    logMaterialGlCompatibility();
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
    if (framesAtResolution < WARMUP_FRAMES) {
      frameBuffer.end();
      HdpiUtils.setMode(HdpiMode.Logical);
      return;
    }
    writeCapture(SCENES[sceneIndex].name, frameBuffer.getWidth(), frameBuffer.getHeight());
    frameBuffer.end();
    HdpiUtils.setMode(HdpiMode.Logical);
    frameBuffer.dispose();
    frameBuffer = null;
    resolutionIndex++;
    captured++;
    if (resolutionIndex < RESOLUTIONS.length) {
      beginCapture();
      return;
    }
    screen.dispose();
    screen = null;
    sceneIndex++;
    if (sceneIndex < SCENES.length) {
      createScene();
      beginCapture();
    } else {
      Gdx.app.exit();
    }
  }

  @Override
  public void dispose() {
    if (screen != null) {
      screen.dispose();
    }
    if (frameBuffer != null) {
      frameBuffer.dispose();
    }
    System.out.println("Track edge evidence captures written: " + captured + " -> " + outputDirectory);
  }

  private void createScene() {
    PracticeTrack track = PracticeTrack.FIRST_CIRCUIT;
    float progress = track.centerlineLength() * SCENES[sceneIndex].progressFraction;
    TrackPoint position = track.pointAt(progress);
    TrackPoint tangent = track.tangentAt(progress);
    Stage1Session session = new Stage1Session(TrackDefinition.FIRST_CIRCUIT);
    session.astra().setPosition(position.x(), position.y());
    session.astra().setHeadingDegrees((float) Math.toDegrees(Math.atan2(tangent.x(), tangent.y())));
    session.astra().setVelocity(0f, 0f);
    session.reset();
    screen = new Stage1Screen(new GameInput(), request -> {}, new CameraDistanceState(),
        session, delta -> {});
    screen.show();
    resolutionIndex = 0;
  }

  private void beginCapture() {
    int[] size = RESOLUTIONS[resolutionIndex];
    frameBuffer = new FrameBuffer(Pixmap.Format.RGBA8888, size[0], size[1], false);
    framesAtResolution = 0;
  }

  /**
   * Loads the configured PNGs once more under the real GL context, applies the same Repeat/Linear
   * state and reports dimensions plus glGetError. This is an explicit NPOT compatibility check for
   * the 1254x1254 assets before treating the captures as valid evidence.
   */
  private static void logMaterialGlCompatibility() {
    System.out.println("TERRAIN GL_VERSION=" + Gdx.gl.glGetString(GL20.GL_VERSION));
    System.out.println("TERRAIN GL_RENDERER=" + Gdx.gl.glGetString(GL20.GL_RENDERER));
    checkTexture(TerrainMaterial.RALLY_FINE.grassPath(), "grass");
    checkTexture(TerrainMaterial.RALLY_FINE.asphaltPath(), "asphalt");
  }

  private static void checkTexture(String path, String label) {
    clearGlErrors();
    Texture texture = new Texture(path);
    try {
      texture.setWrap(Texture.TextureWrap.Repeat, Texture.TextureWrap.Repeat);
      texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
      int error = Gdx.gl.glGetError();
      System.out.printf("TERRAIN %s path=%s size=%dx%d wrap=Repeat filter=Linear glError=%d%n",
          label, path, texture.getWidth(), texture.getHeight(), error);
      if (error != GL20.GL_NO_ERROR) {
        throw new IllegalStateException("GL rejected NPOT terrain texture " + path + " error=" + error);
      }
    } finally {
      texture.dispose();
    }
  }

  private static void clearGlErrors() {
    while (Gdx.gl.glGetError() != GL20.GL_NO_ERROR) {
      // drain previous errors so the next check reports only this texture setup
    }
  }

  private static void writeCapture(String scene, int width, int height) {
    byte[] pixels = ScreenUtils.getFrameBufferPixels(0, 0, width, height, true);
    Pixmap pixmap = new Pixmap(width, height, Pixmap.Format.RGBA8888);
    try {
      pixmap.getPixels().clear();
      pixmap.getPixels().put(pixels);
      pixmap.getPixels().position(0);
      FileHandle output = new FileHandle(
          outputDirectory + "/stage1-edges-" + scene + "-" + width + "x" + height + ".png");
      output.parent().mkdirs();
      PixmapIO.writePNG(output, pixmap);
      System.out.println("Track edge wrote " + output.path() + " (" + width + "x" + height + ")");
    } finally {
      pixmap.dispose();
    }
  }

  private record Scene(String name, float progressFraction) {}
}
