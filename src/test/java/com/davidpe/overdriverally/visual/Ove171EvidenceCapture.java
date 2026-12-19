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
import com.davidpe.overdriverally.application.race.TrainingNotificationCoordinator;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.screen.Stage1Screen;
import com.davidpe.overdriverally.infrastructure.gdx.ui.NotificationCardState;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.OptionalLong;

/**
 * OVE-171 real-GL evidence. The production {@link Stage1Screen} renders the generic trainer card
 * at 800x600 and 1280x720: first a message produced by a real autopilot lap through the Training
 * coordinator (never injected lap state), then the session-worst production text and an arbitrary
 * non-lap message through the same widget {@code show/replace} API, captured mid-typing and complete.
 */
public final class Ove171EvidenceCapture extends ApplicationAdapter {

  private static final int[][] RESOLUTIONS = {{800, 600}, {1280, 720}};
  private static final float FRAME = 1f / 60f;
  private static final int LAP_FRAMES = 210;
  private static final int WORST_FRAMES = 240;
  private static final int ARBITRARY_TYPING_FRAMES = 45;
  private static final int ARBITRARY_FULL_FRAMES = 180;

  private static String outputDirectory = "docs/evidence/ove-171";
  private final StringBuilder log = new StringBuilder(8_192);
  private boolean done;
  private int written;

  public static void main(String[] args) {
    if (args.length > 0 && !args[0].isBlank()) {
      outputDirectory = args[0];
    }
    Lwjgl3ApplicationConfiguration configuration = new Lwjgl3ApplicationConfiguration();
    configuration.setTitle("Overdrive Rally - OVE-171 evidence");
    configuration.setWindowedMode(640, 480);
    configuration.setResizable(false);
    configuration.setInitialVisible(false);
    configuration.setForegroundFPS(60);
    configuration.useVsync(false);
    new Lwjgl3Application(new Ove171EvidenceCapture(), configuration);
  }

  @Override
  public void create() {
    System.out.println("OVE-171 GL_VERSION=" + Gdx.gl.glGetString(com.badlogic.gdx.graphics.GL20.GL_VERSION));
    System.out.println("OVE-171 GL_RENDERER=" + Gdx.gl.glGetString(com.badlogic.gdx.graphics.GL20.GL_RENDERER));
  }

  @Override
  public void render() {
    if (done) {
      Gdx.app.exit();
      return;
    }
    done = true;
    try {
      for (int[] resolution : RESOLUTIONS) {
        captureScene(resolution[0], resolution[1]);
      }
      Path logPath = Path.of(outputDirectory, "trainer-card.log");
      Files.createDirectories(logPath.getParent());
      Files.writeString(logPath, log, StandardCharsets.UTF_8);
      System.out.println("OVE-171 wrote " + logPath);
      System.out.println("OVE-171 evidence captures written: " + written + " -> " + outputDirectory);
    } catch (IOException | RuntimeException | Error failure) {
      failure.printStackTrace();
      throw new RuntimeException(failure);
    } finally {
      Gdx.app.exit();
    }
  }

  private void captureScene(int width, int height) {
    // Real lap first: drive the production session until a valid lap completes, then let the
    // Training coordinator classify it against a pre-existing (slow) persisted reference.
    Stage1Session session = new Stage1Session(TrackDefinition.FIRST_CIRCUIT);
    NotificationCardState state = new NotificationCardState();
    TrainingNotificationCoordinator coordinator = new TrainingNotificationCoordinator(
        OptionalLong.of(600_000), state::show);
    EvidenceAutopilot.driveLaps(session, 1, 30_000);
    var announcement = coordinator.observeCompletedLaps(session.lapTimer().completedLaps(),
        session.lapTimer().lastSeconds(), session.lapTimer().lastLapInvalid());
    log.append(String.format(Locale.ROOT,
        "resolution=%dx%d lapMillis=%d announcement=%s message=%s%n",
        width, height, Math.round(session.lapTimer().lastSeconds() * 1000d),
        announcement.map(a -> a.kind().name()).orElse("NONE"),
        announcement.map(a -> a.message()).orElse("")));
    if (announcement.isEmpty() || !state.isVisible()) {
      throw new IllegalStateException("Real lap produced no trainer announcement");
    }

    GameInput input = new GameInput();
    Stage1Screen screen = new Stage1Screen(input, request -> {}, new CameraDistanceState(), session,
        delta -> session.step(DrivingActions.neutral(), delta), () -> false, distance -> {},
        state, coordinator);
    FrameBuffer frameBuffer = new FrameBuffer(Pixmap.Format.RGBA8888, width, height, false);
    try {
      screen.show();
      screen.resize(width, height);
      HdpiUtils.setMode(HdpiMode.Pixels);
      frameBuffer.begin();

      renderFrames(screen, LAP_FRAMES);
      logPhase("lap-triggered", width, height, state);
      writeCapture("lap-triggered-track-record", width, height);

      screen.trainerCard().replace(TrainingNotificationCoordinator.SESSION_WORST_MESSAGE);
      renderFrames(screen, WORST_FRAMES);
      logPhase("session-worst", width, height, state);
      writeCapture("trainer-session-worst", width, height);

      screen.trainerCard().show("One more lap, smooth inputs and patience on the throttle.");
      renderFrames(screen, ARBITRARY_TYPING_FRAMES);
      logPhase("arbitrary-typing", width, height, state);
      writeCapture("trainer-arbitrary-typing", width, height);

      renderFrames(screen, ARBITRARY_FULL_FRAMES);
      logPhase("arbitrary-complete", width, height, state);
      writeCapture("trainer-arbitrary-complete", width, height);

      frameBuffer.end();
      HdpiUtils.setMode(HdpiMode.Logical);
    } finally {
      frameBuffer.dispose();
      screen.dispose();
    }
  }

  private void renderFrames(Stage1Screen screen, int frames) {
    for (int frame = 0; frame < frames; frame++) {
      screen.render(FRAME);
    }
  }

  private void logPhase(String phase, int width, int height, NotificationCardState state) {
    log.append(String.format(Locale.ROOT,
        "  %-22s %dx%d visible=%s codePoints=%d/%d alpha=%.2f message=%s%n",
        phase, width, height, state.isVisible(), state.visibleCodePoints(),
        state.message().codePointCount(0, state.message().length()), state.alpha(), state.message()));
  }

  private void writeCapture(String name, int width, int height) {
    byte[] pixels = ScreenUtils.getFrameBufferPixels(0, 0, width, height, true);
    Pixmap pixmap = new Pixmap(width, height, Pixmap.Format.RGBA8888);
    try {
      pixmap.getPixels().clear();
      pixmap.getPixels().put(pixels);
      PixmapIO.writePNG(new FileHandle(outputDirectory + "/" + name + "-" + width + "x" + height + ".png"),
          pixmap);
      written++;
      System.out.println("OVE-171 wrote " + name + "-" + width + "x" + height + ".png");
    } finally {
      pixmap.dispose();
    }
  }
}
