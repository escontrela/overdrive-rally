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
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.screen.Stage1Screen;

/**
 * OVE-132 evidence harness: renders the production Stage 1 screen (real terrain, sand, barrier,
 * grandstands, cones and HUD) at 800x600 and 1280x720 for a drive along the whole lap plus a
 * live barrier-contact scene. Parked scenes place the car on the surface being inspected with
 * the production camera; the contact scene drives it into the rail with real throttle through
 * the session's fixed-step simulation during warm-up. No mock geometry is used.
 *
 * <p>An optional first argument selects the output directory (default {@code docs/evidence/ove-132}).
 */
public final class Ove132EvidenceCapture extends ApplicationAdapter {
  private static final int WARMUP_FRAMES = 110;
  private static final int[][] RESOLUTIONS = {{800, 600}, {1280, 720}};
  private static final DrivingActions THROTTLE = new DrivingActions(1f, 0f, 0f, false);
  private static final Scene[] SCENES = {
      new Scene("meta-reserved", 1500f, 0f, Float.NaN, false),
      new Scene("s01-chicane-exterior", 5200f, 145f, Float.NaN, false),
      new Scene("s04-curve-exterior", 16800f, 150f, Float.NaN, false),
      new Scene("s04-curve-interior", 16800f, -140f, Float.NaN, false),
      new Scene("s07-cones", 26130f, -150f, Float.NaN, false),
      new Scene("s08-grandstand", 30500f, 140f, Float.NaN, false),
      new Scene("s09-uturn-exterior", 35000f, 150f, Float.NaN, false),
      new Scene("barrier-contact", 30000f, 120f, 0f, true)
  };
  private static String outputDirectory = "docs/evidence/ove-132";

  private int sceneIndex;
  private int resolutionIndex;
  private int framesAtResolution;
  private int captured;
  private Stage1Screen screen;
  private Stage1Session session;
  private FrameBuffer frameBuffer;

  public static void main(String[] args) {
    if (args.length > 0 && !args[0].isBlank()) {
      outputDirectory = args[0];
    }
    Lwjgl3ApplicationConfiguration configuration = new Lwjgl3ApplicationConfiguration();
    configuration.setTitle("Overdrive Rally - OVE-132 sand and barrier evidence");
    configuration.setWindowedMode(640, 480);
    configuration.setResizable(false);
    configuration.setInitialVisible(false);
    configuration.setForegroundFPS(60);
    configuration.useVsync(false);
    new Lwjgl3Application(new Ove132EvidenceCapture(), configuration);
  }

  @Override
  public void create() {
    createScene();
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
    Scene scene = SCENES[sceneIndex];
    PracticeTrack track = TrackDefinition.FIRST_CIRCUIT.track();
    System.out.printf(
        "OVE-132 %dx%d scene=%s car=(%.0f,%.0f) lateral=%.0f sand=%.2f asphalt=%.2f speed=%.0f%n",
        frameBuffer.getWidth(), frameBuffer.getHeight(), scene.name,
        session.astra().x(), session.astra().y(),
        track.lateralDistanceAt(session.astra().x(), session.astra().y()),
        session.sandFraction(), session.asphaltFraction(), session.astra().speed());
    writeCapture("ove132-" + scene.name, frameBuffer.getWidth(), frameBuffer.getHeight());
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
    System.out.println("OVE-132 evidence captures written: " + captured + " -> " + outputDirectory);
  }

  private void createScene() {
    Scene scene = SCENES[sceneIndex];
    PracticeTrack track = PracticeTrack.FIRST_CIRCUIT;
    TrackPoint center = track.pointAt(scene.progress);
    TrackPoint tangent = track.tangentAt(scene.progress);
    float x = center.x() - tangent.y() * scene.lateral;
    float y = center.y() + tangent.x() * scene.lateral;
    float heading = Float.isNaN(scene.headingOverride)
        ? headingDegrees(tangent) : scene.headingOverride;
    session = new Stage1Session(TrackDefinition.FIRST_CIRCUIT);
    session.astra().setPosition(x, y);
    session.astra().setHeadingDegrees(heading);
    session.astra().setVelocity(0f, 0f);
    session.reset();
    // One neutral fixed step so the surface sampler classifies the placed pose (the parked
    // scenes never drive otherwise); the car does not move at zero speed.
    session.step(DrivingActions.neutral(), 1d / 120d);
    if (screen != null) {
      screen.dispose();
      screen = null;
    }
    screen = new Stage1Screen(new GameInput(), request -> {}, new CameraDistanceState(),
        session, scene.drive ? delta -> session.step(THROTTLE, delta) : delta -> {});
    screen.show();
    resolutionIndex = 0;
    framesAtResolution = 0;
  }

  private void beginCapture() {
    int[] size = RESOLUTIONS[resolutionIndex];
    frameBuffer = new FrameBuffer(Pixmap.Format.RGBA8888, size[0], size[1], false);
    framesAtResolution = 0;
  }

  private static float headingDegrees(TrackPoint tangent) {
    float degrees = (float) Math.toDegrees(Math.atan2(tangent.x(), tangent.y()));
    return degrees < 0f ? degrees + 360f : degrees;
  }

  private void writeCapture(String name, int width, int height) {
    byte[] pixels = ScreenUtils.getFrameBufferPixels(0, 0, width, height, true);
    Pixmap pixmap = new Pixmap(width, height, Pixmap.Format.RGBA8888);
    try {
      pixmap.getPixels().clear();
      pixmap.getPixels().put(pixels);
      pixmap.getPixels().position(0);
      FileHandle output = new FileHandle(outputDirectory + "/" + name + "-" + width + "x" + height + ".png");
      output.parent().mkdirs();
      PixmapIO.writePNG(output, pixmap);
      System.out.println("OVE-132 wrote " + output.path() + " (" + width + "x" + height + ")");
    } finally {
      pixmap.dispose();
    }
  }

  private record Scene(String name, float progress, float lateral, float headingOverride,
      boolean drive) {
  }
}
