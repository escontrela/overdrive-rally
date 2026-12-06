package com.davidpe.overdriverally.infrastructure.gdx.screen;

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
import com.davidpe.overdriverally.domain.effect.GrassTrail;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.SurfaceSampler;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import com.davidpe.overdriverally.domain.track.TrackSurface;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;

/**
 * TEMPORARY OVE-103 GL offscreen evidence harness. Not a Surefire test.
 *
 * <p>It renders the production {@link Stage1Screen} while a deterministic scripted route keeps all
 * four wheels on grass outside the Practice Track. It is not a physics or desktop smoke test: the
 * route is injected so a long run can exercise TTL expiry and repeated high-water recycling. The
 * first phase uses the real driving speed ceiling (650 U/S); the stress phase uses 1600 U/S to fill
 * the high-water mark and recycle several times within the temporary capture.
 *
 * <p>Run through {@code scripts/capture_ove103_grass_pool.sh}.
 */
public final class GrassPoolCapture extends ApplicationAdapter {

  private static final int WIDTH = 1280;
  private static final int HEIGHT = 720;
  private static final float DT = 1f / 60f;
  private static final float GRASS_OFFSET = PracticeTrack.WIDTH / 2f + 55f;
  private static final Phase[] PHASES = {
      new Phase("normal", 650f, 20f, new int[] {240, 600, 1200}),
      new Phase("stress", 1600f, 12f, new int[] {240, 480, 720})
  };
  private static String outputDirectory = "docs/evidence/ove-103";

  private final PracticeTrack track = PracticeTrack.FIRST_CIRCUIT;
  private Stage1Session session;
  private Stage1Screen screen;
  private Astra astra;
  private SurfaceSampler sampler;
  private FrameBuffer frameBuffer;
  private Phase phase;
  private int phaseIndex;
  private int frame;
  private int nextCapture;
  private int captured;
  private float routeSeconds;
  private float lateralSign;

  public static void main(String[] args) {
    if (args.length > 0 && !args[0].isBlank()) {
      outputDirectory = args[0];
    }
    Lwjgl3ApplicationConfiguration configuration = new Lwjgl3ApplicationConfiguration();
    configuration.setTitle("Overdrive Rally - OVE-103 grass pool evidence");
    configuration.setWindowedMode(640, 480);
    configuration.setResizable(false);
    configuration.setInitialVisible(false);
    configuration.setForegroundFPS(60);
    configuration.useVsync(false);
    new Lwjgl3Application(new GrassPoolCapture(), configuration);
  }

  @Override
  public void create() {
    frameBuffer = new FrameBuffer(Pixmap.Format.RGBA8888, WIDTH, HEIGHT, false);
    beginPhase(0);
  }

  @Override
  public void render() {
    if (frameBuffer == null) {
      Gdx.app.exit();
      return;
    }
    HdpiUtils.setMode(HdpiMode.Pixels);
    frameBuffer.begin();
    screen.resize(WIDTH, HEIGHT);
    screen.render(DT);
    frame++;
    if (nextCapture < phase.captureFrames.length
        && frame == phase.captureFrames[nextCapture]) {
      writeCapture(phase.name + "-t" + (frame / 60) + "s");
      nextCapture++;
    }
    frameBuffer.end();
    HdpiUtils.setMode(HdpiMode.Logical);
    if (frame >= Math.round(phase.durationSeconds / DT)) {
      disposeScreen();
      phaseIndex++;
      if (phaseIndex >= PHASES.length) {
        frameBuffer.dispose();
        frameBuffer = null;
        System.out.println("OVE103_GRASS_QA_DONE " + outputDirectory + " captures=" + captured);
        Gdx.app.exit();
      } else {
        beginPhase(phaseIndex);
      }
    }
  }

  @Override
  public void dispose() {
    disposeScreen();
    if (frameBuffer != null) frameBuffer.dispose();
  }

  private void beginPhase(int index) {
    phaseIndex = index;
    phase = PHASES[index];
    frame = 0;
    nextCapture = 0;
    routeSeconds = 0f;
    lateralSign = outsideSign();
    astra = new Astra(track.pointAt(0f).x(), track.pointAt(0f).y());
    sampler = new SurfaceSampler(new TrackSurface(track));
    session = new Stage1Session(astra, sampler);
    session.reset();
    screen = new Stage1Screen(new GameInput(), request -> {}, new CameraDistanceState(),
        session, this::driveRoute, () -> false);
    screen.show();
    System.out.printf("OVE103_PHASE name=%s speed=%.1f duration=%.1f lateralSign=%.0f%n",
        phase.name, phase.speed, phase.durationSeconds, lateralSign);
  }

  private void disposeScreen() {
    if (screen != null) {
      screen.dispose();
      screen = null;
    }
  }

  private void driveRoute(double deltaSeconds) {
    routeSeconds += (float) deltaSeconds;
    float progress = (routeSeconds * phase.speed) % track.centerlineLength();
    TrackPoint point = track.pointAt(progress);
    TrackPoint tangent = track.tangentAt(progress);
    float normalX = tangent.y();
    float normalY = -tangent.x();
    float x = point.x() + normalX * lateralSign * GRASS_OFFSET;
    float y = point.y() + normalY * lateralSign * GRASS_OFFSET;
    float heading = (float) Math.toDegrees(Math.atan2(tangent.x(), tangent.y()));
    astra.setPosition(x, y);
    astra.setHeadingDegrees(heading);
    astra.setVelocity(tangent.x() * phase.speed, tangent.y() * phase.speed);
    // The production sampler is the same one Stage1Session owns; dt=0 refreshes the real mask
    // after the scripted placement without adding physics state.
    sampler.update(x, y, heading, 0f);
    session.reset();
  }

  private float outsideSign() {
    TrackPoint point = track.pointAt(0f);
    TrackPoint tangent = track.tangentAt(0f);
    float probeX = point.x() + tangent.y() * GRASS_OFFSET;
    float probeY = point.y() - tangent.x() * GRASS_OFFSET;
    return track.lateralDistanceAt(probeX, probeY) >= 0f ? 1f : -1f;
  }

  private void writeCapture(String name) {
    byte[] pixels = ScreenUtils.getFrameBufferPixels(0, 0, WIDTH, HEIGHT, true);
    Pixmap pixmap = new Pixmap(WIDTH, HEIGHT, Pixmap.Format.RGBA8888);
    try {
      pixmap.getPixels().clear();
      pixmap.getPixels().put(pixels);
      pixmap.getPixels().position(0);
      FileHandle output = new FileHandle(outputDirectory + "/" + name + ".png");
      output.parent().mkdirs();
      PixmapIO.writePNG(output, pixmap);
      captured++;
      Astra.Snapshot snapshot = session.visualSnapshot();
      int motes = screen.grassMoteCount();
      GrassTrail.Mote oldest = motes > 0 ? screen.grassMote(0) : null;
      GrassTrail.Mote newest = motes > 0 ? screen.grassMote(motes - 1) : null;
      System.out.printf(
          "OVE103_CAPTURE file=%s t=%.2f car=(%.1f,%.1f) speed=%.1f mask=%d asphalt=%.2f "
              + "motes=%d particles=%d oldestAge=%.3f oldestAlpha=%.3f newestAge=%.3f "
              + "newest=(%.1f,%.1f)%n",
          output.path(), routeSeconds, snapshot.x(), snapshot.y(), snapshot.speed(),
          session.grassMask(), session.asphaltFraction(), motes, screen.grassParticleCount(),
          oldest == null ? -1f : oldest.ageSeconds(), oldest == null ? -1f : oldest.alpha(),
          newest == null ? -1f : newest.ageSeconds(),
          newest == null ? 0f : newest.x(), newest == null ? 0f : newest.y());
    } finally {
      pixmap.dispose();
    }
  }

  private record Phase(String name, float speed, float durationSeconds, int[] captureFrames) {}
}
