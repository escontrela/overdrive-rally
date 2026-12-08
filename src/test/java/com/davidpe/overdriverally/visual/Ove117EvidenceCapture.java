package com.davidpe.overdriverally.visual;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.graphics.glutils.HdpiMode;
import com.badlogic.gdx.graphics.glutils.HdpiUtils;
import com.badlogic.gdx.utils.ScreenUtils;
import com.davidpe.overdriverally.application.race.HallOfFameQuery;
import com.davidpe.overdriverally.application.race.TrainingHallOfFameRepository;
import com.davidpe.overdriverally.application.track.CircuitCatalog;
import com.davidpe.overdriverally.domain.race.TrainingHallOfFame;
import com.davidpe.overdriverally.domain.race.TrainingLapRecord;
import com.davidpe.overdriverally.domain.track.CircuitDescriptor;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.screen.HallOfFameScreen;
import com.davidpe.overdriverally.infrastructure.gdx.screen.WelcomeScreen;
import com.davidpe.overdriverally.infrastructure.persistence.LocalTrainingHallOfFameRepository;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * OVE-117 real-GL evidence. It renders the production Welcome and Hall of Fame screens with a
 * scripted keyboard and isolated temporary repositories, capturing populated, empty, storage-error
 * and long-selector states at 800x600 and 1280x720. The Hall of Fame has no direct Practice Track or
 * Main Menu action; only Escape returns to Welcome. Only the injected long catalog is test evidence;
 * production still registers exactly Monza.
 */
public final class Ove117EvidenceCapture extends ApplicationAdapter {

  private static final int[][] RESOLUTIONS = {{800, 600}, {1280, 720}};
  private static final float DT = 1f / 60f;
  private static final String OUTPUT_DIRECTORY = "docs/evidence/ove-117";

  private final StringBuilder log = new StringBuilder(24_000);
  private final List<Path> temporaryDirectories = new ArrayList<>();
  private FrameBuffer frameBuffer;
  private int captured;

  public static void main(String[] args) {
    Lwjgl3ApplicationConfiguration configuration = new Lwjgl3ApplicationConfiguration();
    configuration.setTitle("Overdrive Rally - OVE-117 Hall of Fame evidence");
    configuration.setWindowedMode(640, 480);
    configuration.setResizable(false);
    configuration.setInitialVisible(false);
    configuration.setForegroundFPS(60);
    configuration.useVsync(false);
    new Lwjgl3Application(new Ove117EvidenceCapture(), configuration);
  }

  @Override
  public void create() {
    System.out.println("OVE-117 GL_VERSION=" + Gdx.gl.glGetString(GL20.GL_VERSION));
    System.out.println("OVE-117 GL_RENDERER=" + Gdx.gl.glGetString(GL20.GL_RENDERER));
    try {
      for (int[] resolution : RESOLUTIONS) {
        captureWelcome(resolution[0], resolution[1]);
        captureMonzaPopulated(resolution[0], resolution[1]);
        captureMonzaEmpty(resolution[0], resolution[1]);
        captureMonzaError(resolution[0], resolution[1]);
        captureLongSelector(resolution[0], resolution[1]);
      }
      writeLog();
    } catch (IOException | RuntimeException | Error failure) {
      failure.printStackTrace();
      throw new RuntimeException(failure);
    } finally {
      disposeFrameBuffer();
      deleteTemporaryDirectories();
    }
    System.out.println("OVE-117 evidence captures written: " + captured);
    Gdx.app.exit();
  }

  @Override
  public void render() {
    // All captures run from create(); the hidden window only ticks until exit.
  }

  @Override
  public void dispose() {
    disposeFrameBuffer();
  }

  private void captureWelcome(int width, int height) throws IOException {
    ScriptedKeys keys = new ScriptedKeys();
    GameInput input = new GameInput(keys);
    WelcomeScreen screen = new WelcomeScreen(input, request -> {});
    try {
      screen.show();
      screen.resize(width, height);
      render(screen, input, keys, width, height, 3);
      capture(width, height, "welcome-hall-of-fame-option");
      log.append(String.format(
          "OVE-117 %dx%d phase=welcome-hall-of-fame-option options=PRACTICE,HALL_OF_FAME,SETTINGS "
              + "shortcut=H%n", width, height));
    } finally {
      screen.dispose();
    }
  }

  private void captureMonzaPopulated(int width, int height) throws IOException {
    Path directory = temporaryDirectory("ove117-populated");
    LocalTrainingHallOfFameRepository repository = new LocalTrainingHallOfFameRepository(directory);
    String trackId = TrackDefinition.FIRST_CIRCUIT_ID;
    repository.load(trackId);
    TrainingHallOfFame ranking = TrainingHallOfFame.empty(trackId);
    String[] drivers = {"MON", "ITA", "LEC", "VER", "HAM", "NOR", "PIA", "RUS", "ALO", "SAI"};
    for (int i = 0; i < drivers.length; i++) {
      ranking = ranking.register(new TrainingLapRecord("monza-" + (i + 1), trackId,
          drivers[i], 81_234 + i * 777L));
    }
    repository.save(ranking);
    HallOfFameQuery query = new HallOfFameQuery(CircuitCatalog.production(), repository);
    captureHallOfFame(query, width, height, "monza-populated", 0, false);
    log.append(String.format(
        "OVE-117 %dx%d phase=monza-populated circuit=MONZA trackId=%s records=%d file=%s "
            + "shortcut=ESC%n",
        width, height, trackId, query.ranking().entries().size(),
        repository.fileFor(trackId).getFileName()));
  }

  private void captureMonzaEmpty(int width, int height) throws IOException {
    Path directory = temporaryDirectory("ove117-empty");
    LocalTrainingHallOfFameRepository repository = new LocalTrainingHallOfFameRepository(directory);
    HallOfFameQuery query = new HallOfFameQuery(CircuitCatalog.production(), repository);
    captureHallOfFame(query, width, height, "monza-empty", 0, false);
    log.append(String.format(
        "OVE-117 %dx%d phase=monza-empty circuit=MONZA records=0 empty=%s error=%s shortcut=ESC%n",
        width, height, query.isEmpty(), query.hasError()));
  }

  private void captureMonzaError(int width, int height) throws IOException {
    TrainingHallOfFameRepository failing = new FailingRepository();
    HallOfFameQuery query = new HallOfFameQuery(CircuitCatalog.production(), failing);
    captureHallOfFame(query, width, height, "monza-error", 0, false);
    log.append(String.format(
        "OVE-117 %dx%d phase=monza-error circuit=MONZA records=0 empty=%s error=%s message=%s "
            + "shortcut=ESC%n",
        width, height, query.isEmpty(), query.hasError(), query.message()));
  }

  private void captureLongSelector(int width, int height) throws IOException {
    Path directory = temporaryDirectory("ove117-long");
    LocalTrainingHallOfFameRepository repository = new LocalTrainingHallOfFameRepository(directory);
    List<CircuitDescriptor> circuits = new ArrayList<>();
    for (int i = 1; i <= 12; i++) {
      String trackId = "test-circuit-" + String.format("%02d", i);
      circuits.add(new CircuitDescriptor(
          "test-circuit-" + String.format("%02d", i),
          "TEST CIRCUIT " + String.format("%02d", i), trackId));
    }
    String firstTrack = circuits.get(0).trackId();
    repository.load(firstTrack);
    repository.save(TrainingHallOfFame.empty(firstTrack).register(
        new TrainingLapRecord("long-1", firstTrack, "TST", 90_000)));
    String focusedTrack = circuits.get(10).trackId();
    repository.load(focusedTrack);
    repository.save(TrainingHallOfFame.empty(focusedTrack).register(
        new TrainingLapRecord("long-11", focusedTrack, "TEN", 95_000)));
    CircuitCatalog catalog = new CircuitCatalog(circuits);
    HallOfFameQuery query = new HallOfFameQuery(catalog, repository);
    captureHallOfFame(query, width, height, "long-selector-sidebar", 10, false);
    log.append(String.format(
        "OVE-117 %dx%d phase=long-selector-sidebar catalog=%d focused=%s selected=%s "
            + "window=%d-%d actions=none shortcut=ESC%n",
        width, height, circuits.size(), "TEST CIRCUIT 11", "TEST CIRCUIT 01", 9, 12));

    captureHallOfFame(query, width, height, "long-selector-confirmed", 10, true);
    log.append(String.format(
        "OVE-117 %dx%d phase=long-selector-confirmed selected=%s records=%d actions=none "
            + "shortcut=ESC%n",
        width, height, "TEST CIRCUIT 11", query.ranking().entries().size()));
  }

  private void captureHallOfFame(HallOfFameQuery query, int width, int height, String phase,
      int sidebarDownPresses, boolean confirmFocusedCircuit) {
    ScriptedKeys keys = new ScriptedKeys();
    GameInput input = new GameInput(keys);
    HallOfFameScreen screen = new HallOfFameScreen(input, request -> {}, query);
    try {
      screen.show();
      screen.resize(width, height);
      render(screen, input, keys, width, height, 2);
      for (int i = 0; i < sidebarDownPresses; i++) {
        tap(input, keys, screen, width, height, GameInput.KEY_DOWN);
      }
      if (confirmFocusedCircuit) tap(input, keys, screen, width, height, GameInput.KEY_CONFIRM);
      capture(width, height, phase);
    } finally {
      screen.dispose();
    }
  }

  private void render(Object screen, GameInput input, ScriptedKeys keys, int width, int height,
      int frames) {
    ensureFrameBuffer(width, height);
    HdpiUtils.setMode(HdpiMode.Pixels);
    frameBuffer.begin();
    for (int frame = 0; frame < frames; frame++) {
      input.poll();
      if (screen instanceof WelcomeScreen welcome) welcome.render(DT);
      else if (screen instanceof HallOfFameScreen hallOfFame) hallOfFame.render(DT);
    }
    frameBuffer.end();
    HdpiUtils.setMode(HdpiMode.Logical);
  }

  private void tap(GameInput input, ScriptedKeys keys, Object screen, int width, int height,
      int key) {
    keys.tap(key);
    render(screen, input, keys, width, height, 1);
    keys.clear();
    render(screen, input, keys, width, height, 1);
  }

  private void capture(int width, int height, String phase) {
    ensureFrameBuffer(width, height);
    HdpiUtils.setMode(HdpiMode.Pixels);
    frameBuffer.begin();
    writeImage(width, height, "ove117-" + phase);
    frameBuffer.end();
    HdpiUtils.setMode(HdpiMode.Logical);
  }

  private void ensureFrameBuffer(int width, int height) {
    if (frameBuffer != null && frameBuffer.getWidth() == width
        && frameBuffer.getHeight() == height) {
      return;
    }
    disposeFrameBuffer();
    frameBuffer = new FrameBuffer(Pixmap.Format.RGBA8888, width, height, false);
  }

  private void writeImage(int width, int height, String name) {
    byte[] pixels = ScreenUtils.getFrameBufferPixels(0, 0, width, height, true);
    Pixmap pixmap = new Pixmap(width, height, Pixmap.Format.RGBA8888);
    try {
      pixmap.getPixels().clear();
      pixmap.getPixels().put(pixels);
      pixmap.getPixels().position(0);
      FileHandle output = new FileHandle(OUTPUT_DIRECTORY + "/" + name
          + "-" + width + "x" + height + ".png");
      output.parent().mkdirs();
      PixmapIO.writePNG(output, pixmap);
      System.out.println("OVE-117 wrote " + output.path() + " (" + width + "x" + height + ")");
      captured++;
    } finally {
      pixmap.dispose();
    }
  }

  private Path temporaryDirectory(String prefix) throws IOException {
    Path directory = Files.createTempDirectory(prefix + "-");
    temporaryDirectories.add(directory);
    return directory;
  }

  private void writeLog() throws IOException {
    Path output = Path.of(OUTPUT_DIRECTORY, "OVE-117-EVIDENCE.log");
    Files.createDirectories(output.getParent());
    Files.writeString(output, log.toString(), StandardCharsets.UTF_8);
    System.out.println("OVE-117 log " + output);
  }

  private void deleteTemporaryDirectories() {
    for (Path directory : temporaryDirectories) {
      try (var walk = Files.walk(directory)) {
        walk.sorted(java.util.Comparator.reverseOrder()).forEach(path -> {
          try {
            Files.deleteIfExists(path);
          } catch (IOException ignored) {
            // Evidence fixtures are temporary; a failed cleanup does not affect production data.
          }
        });
      } catch (IOException ignored) {
        // Best-effort cleanup only.
      }
    }
  }

  private void disposeFrameBuffer() {
    if (frameBuffer != null) {
      frameBuffer.dispose();
      frameBuffer = null;
    }
  }

  private static final class FailingRepository implements TrainingHallOfFameRepository {
    @Override
    public LoadResult load(String trackId) {
      return LoadResult.failed(TrainingHallOfFame.empty(trackId),
          "Records unavailable - local file is corrupt");
    }

    @Override
    public void save(TrainingHallOfFame ranking) {
      throw new IllegalStateException("read-only evidence fixture");
    }
  }

  private static final class ScriptedKeys implements GameInput.KeyState {
    private final Set<Integer> held = new HashSet<>();

    void tap(int key) { held.add(key); }

    void clear() { held.clear(); }

    @Override public boolean pressed(int key) { return held.contains(key); }
    @Override public boolean justPressed(int key) { return false; }
  }
}
