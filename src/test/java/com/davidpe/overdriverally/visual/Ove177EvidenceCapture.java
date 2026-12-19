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
import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.application.race.HallOfFameQuery;
import com.davidpe.overdriverally.application.track.CircuitCatalog;
import com.davidpe.overdriverally.domain.race.TrainingHallOfFame;
import com.davidpe.overdriverally.domain.race.TrainingLapRecord;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.screen.HallOfFameScreen;
import com.davidpe.overdriverally.infrastructure.persistence.LocalTrainingHallOfFameRepository;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Set;

/**
 * OVE-177 real-GL evidence. Seeds a byte-exact format-v1 Monza file with one legacy record,
 * loads it (unknown car, file unchanged), saves four new records driven with the Porsche,
 * Astra, MINI John Cooper Works (OVE-178) and Audi (upgrading the file to v2), reloads from
 * disk and captures the production {@link HallOfFameScreen} at 800x600 and 1280x720 showing
 * all four cars plus the legacy "Desconocido" row in ranking order.
 */
public final class Ove177EvidenceCapture extends ApplicationAdapter {

  private static final int[][] RESOLUTIONS = {{800, 600}, {1280, 720}};
  private static final float DT = 1f / 60f;
  private static final String OUTPUT_DIRECTORY = "docs/evidence/ove-177";

  private final StringBuilder log = new StringBuilder(24_000);
  private final List<Path> temporaryDirectories = new ArrayList<>();
  private FrameBuffer frameBuffer;
  private int captured;

  public static void main(String[] args) {
    Lwjgl3ApplicationConfiguration configuration = new Lwjgl3ApplicationConfiguration();
    configuration.setTitle("Overdrive Rally - OVE-177 Hall of Fame car evidence");
    configuration.setWindowedMode(640, 480);
    configuration.setResizable(false);
    configuration.setInitialVisible(false);
    configuration.setForegroundFPS(60);
    configuration.useVsync(false);
    new Lwjgl3Application(new Ove177EvidenceCapture(), configuration);
  }

  @Override
  public void create() {
    System.out.println("OVE-177 GL_VERSION=" + Gdx.gl.glGetString(GL20.GL_VERSION));
    System.out.println("OVE-177 GL_RENDERER=" + Gdx.gl.glGetString(GL20.GL_RENDERER));
    try {
      for (int[] resolution : RESOLUTIONS) {
        captureHallOfFame(resolution[0], resolution[1]);
      }
      writeLog();
    } catch (IOException | RuntimeException | Error failure) {
      failure.printStackTrace();
      throw new RuntimeException(failure);
    } finally {
      disposeFrameBuffer();
      deleteTemporaryDirectories();
    }
    System.out.println("OVE-177 evidence captures written: " + captured);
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

  private void captureHallOfFame(int width, int height) throws IOException {
    String trackId = TrackDefinition.FIRST_CIRCUIT_ID;
    Path directory = temporaryDirectory("ove177-hof");
    LocalTrainingHallOfFameRepository repository = new LocalTrainingHallOfFameRepository(directory);
    Path file = repository.fileFor(trackId);

    // 1) Byte-exact v1 legacy file: one historical record (1:22.917), no car column.
    writeV1(file, trackId, "legacy-1", "OLD", 82_917);
    byte[] v1Bytes = Files.readAllBytes(file);
    log.append(String.format(
        "OVE-177 %dx%d seed=format-v1 trackId=%s file=%s rows=1 legacyInitials=OLD legacyMillis=82917%n",
        width, height, trackId, file.getFileName()));
    log.append("OVE-177 v1-content=").append(escape(Files.readString(file))).append('\n');

    // 2) Load: legacy row reads as unknown car and the read alone rewrites nothing.
    var loaded = repository.load(trackId);
    TrainingLapRecord legacy = loaded.ranking().entries().get(0);
    require(loaded.writable() && legacy.carId() == null && legacy.durationMillis() == 82_917,
        "v1 legacy row must load writable as unknown-car with its time intact");
    require(java.util.Arrays.equals(v1Bytes, Files.readAllBytes(file)),
        "loading a v1 file must not rewrite it");

    // 3) Save four new records (one per selectable car): this legitimate save upgrades to v2.
    TrainingHallOfFame updated = loaded.ranking()
        .register(new TrainingLapRecord("porsche-1", trackId, "POR", 81_234, CarCatalog.PORSCHE_ID))
        .register(new TrainingLapRecord("astra-1", trackId, "AST", 82_001, CarCatalog.ASTRA_ID))
        .register(new TrainingLapRecord("mini-1", trackId, "MIN", 83_450, CarCatalog.MINI_ID))
        .register(new TrainingLapRecord("audi-1", trackId, "AUD", 83_777, CarCatalog.AUDI_ID));
    repository.save(updated);
    String v2Content = Files.readString(file, StandardCharsets.UTF_8);
    require(v2Content.startsWith("OVERDRIVE_RALLY_HOF\t2\t"), "save must write format v2");
    require(v2Content.contains("legacy-1\t") && v2Content.contains("\t-\n"),
        "the legacy row must survive the upgrade with the unknown-car marker");
    log.append("OVE-177 v2-content=").append(escape(v2Content)).append('\n');

    // 4) Fresh reload + fresh query (restart/refresh): labels are resolved from persisted ids.
    var reloaded = new LocalTrainingHallOfFameRepository(directory).load(trackId);
    require(reloaded.writable() && reloaded.ranking().entries().size() == 5,
        "reload must keep all five records");
    CarCatalog catalog = CarCatalog.production();
    StringBuilder rows = new StringBuilder();
    for (int i = 0; i < reloaded.ranking().entries().size(); i++) {
      TrainingLapRecord row = reloaded.ranking().entries().get(i);
      rows.append(String.format(" [%02d %s %dms carId=%s label=%s]",
          i + 1, row.initials(), row.durationMillis(), row.carId(),
          catalog.labelForRecordCarId(row.carId())));
    }
    log.append(String.format("OVE-177 %dx%d reloaded rows=%s%n", width, height, rows));
    require("Porsche 911 Carrera".equals(catalog.labelForRecordCarId(
        reloaded.ranking().entries().get(0).carId())), "row 1 must be the Porsche");
    require("Astra".equals(catalog.labelForRecordCarId(
        reloaded.ranking().entries().get(1).carId())), "row 2 must be the Astra");
    require("Desconocido".equals(catalog.labelForRecordCarId(
        reloaded.ranking().entries().get(2).carId())),
        "row 3 must be the legacy record, still Desconocido after the upgrade");
    require("MINI John Cooper Works".equals(catalog.labelForRecordCarId(
        reloaded.ranking().entries().get(3).carId())), "row 4 must be the MINI");
    require("Audi Q3 Sportback".equals(catalog.labelForRecordCarId(
        reloaded.ranking().entries().get(4).carId())), "row 5 must be the Audi");

    HallOfFameQuery query = new HallOfFameQuery(CircuitCatalog.production(), repository);
    ScriptedKeys keys = new ScriptedKeys();
    GameInput input = new GameInput(keys);
    HallOfFameScreen screen = new HallOfFameScreen(input, request -> {}, query, catalog);
    try {
      screen.show();
      screen.resize(width, height);
      ensureFrameBuffer(width, height);
      HdpiUtils.setMode(HdpiMode.Pixels);
      frameBuffer.begin();
      for (int frame = 0; frame < 3; frame++) {
        input.poll();
        screen.render(DT);
      }
      writeImage(width, height, "ove177-hall-of-fame-cars");
      frameBuffer.end();
      HdpiUtils.setMode(HdpiMode.Logical);
    } finally {
      screen.dispose();
    }
    log.append(String.format(
        "OVE-177 %dx%d phase=hall-of-fame-cars records=5 cars=Porsche911Carrera,Astra,Desconocido,MINIJohnCooperWorks,AudiQ3Sportback%n",
        width, height));
  }

  private static void writeV1(Path file, String trackId, String id, String initials, long millis)
      throws IOException {
    String track = Base64.getUrlEncoder().withoutPadding()
        .encodeToString(trackId.getBytes(StandardCharsets.UTF_8));
    String encodedInitials = Base64.getUrlEncoder().withoutPadding()
        .encodeToString(initials.getBytes(StandardCharsets.UTF_8));
    Files.writeString(file,
        "OVERDRIVE_RALLY_HOF\t1\t" + track + "\n" + id + "\t" + encodedInitials + "\t" + millis + "\n",
        StandardCharsets.UTF_8);
  }

  private static void require(boolean condition, String message) {
    if (!condition) throw new AssertionError("OVE-177 evidence: " + message);
  }

  private static String escape(String content) {
    return content.replace("\t", "\\t").replace("\n", "\\n");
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
      FileHandle output = new FileHandle(
          OUTPUT_DIRECTORY + "/" + name + "-" + width + "x" + height + ".png");
      output.parent().mkdirs();
      PixmapIO.writePNG(output, pixmap);
      System.out.println("OVE-177 wrote " + output.path() + " (" + width + "x" + height + ")");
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
    Path output = Path.of(OUTPUT_DIRECTORY, "OVE-177-EVIDENCE.log");
    Files.createDirectories(output.getParent());
    Files.writeString(output, log.toString(), StandardCharsets.UTF_8);
    System.out.println("OVE-177 log " + output);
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

  private static final class ScriptedKeys implements GameInput.KeyState {
    private final Set<Integer> held = new java.util.HashSet<>();

    @Override public boolean pressed(int key) { return held.contains(key); }
    @Override public boolean justPressed(int key) { return held.contains(key); }
  }
}
