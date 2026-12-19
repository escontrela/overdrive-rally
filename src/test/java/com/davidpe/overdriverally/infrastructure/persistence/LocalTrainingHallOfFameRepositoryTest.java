package com.davidpe.overdriverally.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.*;

import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.application.race.TrainingHallOfFameRepository.LoadResult;
import com.davidpe.overdriverally.application.race.TrainingHallOfFameSession;
import com.davidpe.overdriverally.domain.race.TrainingHallOfFame;
import com.davidpe.overdriverally.domain.race.TrainingLapRecord;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * OVE-69: layout-revision storage. The active Monza-like track has its own file; the legacy oval
 * file is preserved byte for byte; format version and track revision are independent.
 */
class LocalTrainingHallOfFameRepositoryTest {
  private static final String ACTIVE = TrackDefinition.FIRST_CIRCUIT_ID;
  private static final String LEGACY = TrackDefinition.LEGACY_OVAL_TRACK_ID;

  @TempDir Path directory;

  private LocalTrainingHallOfFameRepository repository() {
    return new LocalTrainingHallOfFameRepository(directory);
  }

  private Path legacyFile() {
    return repository().fileFor(LEGACY);
  }

  private Path activeFile() {
    return repository().fileFor(ACTIVE);
  }

  /** Creates the oval file the old game version would have left behind. */
  private void seedLegacyFile() throws IOException {
    LocalTrainingHallOfFameRepository legacy = repository();
    assertTrue(legacy.load(LEGACY).writable());
    legacy.save(TrainingHallOfFame.empty(LEGACY).register(
        new TrainingLapRecord("old-1", LEGACY, "OLD", 99_000)));
    assertTrue(Files.exists(legacyFile()));
  }

  /**
   * Writes a byte-exact format-v1 file (header version 1, three columns, rows in the given
   * order) exactly as the pre-OVE-177 writer produced it.
   */
  private void seedV1File(Path file, String trackId, Object[][] rows) throws IOException {
    String track = Base64.getUrlEncoder().withoutPadding()
        .encodeToString(trackId.getBytes(StandardCharsets.UTF_8));
    StringBuilder content = new StringBuilder()
        .append("OVERDRIVE_RALLY_HOF\t1\t").append(track).append('\n');
    for (Object[] row : rows) {
      String initials = Base64.getUrlEncoder().withoutPadding()
          .encodeToString(((String) row[1]).getBytes(StandardCharsets.UTF_8));
      content.append(row[0]).append('\t').append(initials).append('\t').append(row[2]).append('\n');
    }
    Files.writeString(file, content.toString(), StandardCharsets.UTF_8);
  }

  private static String sha256(byte[] bytes) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return java.util.HexFormat.of().formatHex(digest.digest(bytes));
    } catch (Exception e) {
      throw new AssertionError(e);
    }
  }

  // ------------------------------------------------------------------ legacy preservation

  @Test
  void withLegacyFileTheNewRankingStartsEmptyWritableAndPersists() throws Exception {
    seedLegacyFile();
    byte[] legacyBytes = Files.readAllBytes(legacyFile());
    String legacyChecksum = sha256(legacyBytes);
    assertNotEquals(legacyFile(), activeFile(), "the new layout uses its own file");

    LocalTrainingHallOfFameRepository repository = repository();
    LoadResult fresh = repository.load(ACTIVE);
    assertTrue(fresh.writable(), "new file is writable even when the legacy file exists");
    assertTrue(fresh.ranking().isEmpty(), "old times are not shown");
    assertEquals(ACTIVE, fresh.ranking().trackId());

    // save through the real Hall of Fame session, then restart
    TrainingHallOfFameSession session = new TrainingHallOfFameSession(repository, ACTIVE);
    session.load();
    assertTrue(session.captureBestCompletedLap(1, 12.345));
    assertTrue(session.confirm("NEW"));

    TrainingHallOfFameSession restarted = new TrainingHallOfFameSession(repository(), ACTIVE);
    restarted.load();
    assertEquals(1, restarted.ranking().entries().size());
    assertEquals("NEW", restarted.ranking().entries().get(0).initials());
    assertEquals(12_345L, restarted.ranking().entries().get(0).durationMillis());
    assertEquals(ACTIVE, restarted.ranking().entries().get(0).trackId());

    assertArrayEquals(legacyBytes, Files.readAllBytes(legacyFile()), "legacy bytes untouched");
    assertEquals(legacyChecksum, sha256(Files.readAllBytes(legacyFile())), "legacy checksum untouched");
  }

  @Test
  void withoutLegacyFileTheNewTrackBehavesTheSame() {
    assertFalse(Files.exists(legacyFile()));
    LocalTrainingHallOfFameRepository repository = repository();
    LoadResult fresh = repository.load(ACTIVE);
    assertTrue(fresh.writable());
    assertTrue(fresh.ranking().isEmpty());
    repository.save(fresh.ranking().register(new TrainingLapRecord("new-1", ACTIVE, "NEW", 11_000)));

    LoadResult reloaded = repository().load(ACTIVE);
    assertEquals("NEW", reloaded.ranking().entries().get(0).initials());
    assertFalse(Files.exists(legacyFile()), "nothing creates the legacy file");
  }

  @Test
  void rankingsAreSeparatedByIdWithoutMixing() throws Exception {
    seedLegacyFile();
    LocalTrainingHallOfFameRepository repository = repository();
    repository.load(ACTIVE);
    repository.save(TrainingHallOfFame.empty(ACTIVE).register(
        new TrainingLapRecord("new-1", ACTIVE, "NEW", 10_000)));

    LoadResult legacy = repository().load(LEGACY);
    assertEquals(1, legacy.ranking().entries().size(), "legacy keeps only its own row");
    assertEquals("OLD", legacy.ranking().entries().get(0).initials());
    assertEquals(LEGACY, legacy.ranking().trackId());

    LoadResult active = repository().load(ACTIVE);
    assertEquals(1, active.ranking().entries().size(), "active keeps only its own row");
    assertEquals("NEW", active.ranking().entries().get(0).initials());
    assertEquals(ACTIVE, active.ranking().trackId());
  }

  // ------------------------------------------------------------------ corruption / failure

  @Test
  void corruptActiveFileIsReadOnlyAndNeverTouchesLegacy() throws Exception {
    seedLegacyFile();
    byte[] legacyBytes = Files.readAllBytes(legacyFile());
    Files.writeString(activeFile(), "invalid\n", StandardCharsets.UTF_8);

    LocalTrainingHallOfFameRepository repository = repository();
    LoadResult result = repository.load(ACTIVE);
    assertFalse(result.writable(), "a corrupt file blocks writes");
    assertFalse(result.message().isBlank());
    assertThrows(IllegalStateException.class, () -> repository.save(result.ranking()));

    assertEquals("invalid\n", Files.readString(activeFile()), "corrupt file not overwritten");
    assertArrayEquals(legacyBytes, Files.readAllBytes(legacyFile()), "legacy untouched");
  }

  @Test
  void fileOfAnotherTrackIsRejectedWithoutMixing() throws Exception {
    seedLegacyFile();
    // copy the legacy content to the active file: valid format, wrong track id
    Files.copy(legacyFile(), activeFile());
    LoadResult result = repository().load(ACTIVE);
    assertFalse(result.writable(), "wrong track id is a corrupt load");
    assertTrue(result.ranking().isEmpty());
  }

  @Test
  void writeFailureIsReportedAndLeavesFilesIntact() throws Exception {
    Assumptions.assumeTrue(
        FileSystems.getDefault().supportedFileAttributeViews().contains("posix"));
    seedLegacyFile();
    byte[] legacyBytes = Files.readAllBytes(legacyFile());
    LocalTrainingHallOfFameRepository repository = repository();
    TrainingHallOfFame ranking = TrainingHallOfFame.empty(ACTIVE).register(
        new TrainingLapRecord("new-1", ACTIVE, "NEW", 10_000));
    repository.load(ACTIVE);

    Set<PosixFilePermission> original = Files.getPosixFilePermissions(directory);
    Files.setPosixFilePermissions(directory, PosixFilePermissions.fromString("r-xr-xr-x"));
    try {
      assertThrows(IllegalStateException.class, () -> repository.save(ranking),
          "a failed write is never reported as success");
    } finally {
      Files.setPosixFilePermissions(directory, original);
    }
    assertFalse(Files.exists(activeFile()), "no partial active file");
    assertArrayEquals(legacyBytes, Files.readAllBytes(legacyFile()), "legacy untouched");
  }

  // ------------------------------------------------------------------ ids and paths

  @Test
  void unsafeTrackIdsAreRejectedByTheAllowlist() {
    LocalTrainingHallOfFameRepository repository = repository();
    String[] unsafe = {"../evil", "..", "a/b", "/absolute", "track.v1", "UPPER", "", " ", "a".repeat(65)};
    for (String id : unsafe) {
      assertThrows(IllegalArgumentException.class, () -> repository.fileFor(id), "fileFor " + id);
      assertThrows(IllegalArgumentException.class, () -> repository.load(id), "load " + id);
    }
    assertThrows(IllegalArgumentException.class, () -> repository.fileFor(null));
    assertFalse(Files.exists(directory.getParent().resolve("evil.hof.tsv")), "no traversal write");
  }

  @Test
  void fileNameSeparatesFormatVersionFromLayoutRevision() {
    assertEquals("practice-track-monza-v9.hof.tsv", activeFile().getFileName().toString(),
        "layout revision only; the format lives in the header");
    assertEquals("practice-track-monza-v5.hof.tsv",
        repository().fileFor("practice-track-monza-v5").getFileName().toString(),
        "previous cone-free revision is preserved under its own name");
    assertEquals("practice-track-monza-v4.hof.tsv",
        repository().fileFor("practice-track-monza-v4").getFileName().toString(),
        "previous grandstand revision is preserved under its own name");
    assertEquals("practice-track-monza-v3.hof.tsv",
        repository().fileFor("practice-track-monza-v3").getFileName().toString(),
        "previous grandstand-free revision is preserved under its own name");
    assertEquals("practice-track-monza-v2.hof.tsv",
        repository().fileFor("practice-track-monza-v2").getFileName().toString(),
        "previous width revision is preserved under its own name");
    assertEquals("practice-track-v1.tsv", legacyFile().getFileName().toString(),
        "legacy name kept for compatibility");
    LocalTrainingHallOfFameRepository repository = repository();
    repository.load(ACTIVE);
    repository.save(TrainingHallOfFame.empty(ACTIVE).register(
        new TrainingLapRecord("new-1", ACTIVE, "NEW", 10_000)));
    try {
      String header = Files.readString(activeFile()).split("\\R")[0];
      assertEquals("OVERDRIVE_RALLY_HOF\t" + LocalTrainingHallOfFameRepository.FORMAT_VERSION + "\t",
          header.substring(0, header.lastIndexOf('\t') + 1),
          "format version stays in the header, independent of the track revision");
    } catch (IOException e) {
      throw new AssertionError(e);
    }
  }

  // ------------------------------------------------------------------ OVE-177 car column

  @Test
  void legacyV1FileLoadsAsUnknownCarWithoutRewritingAndPreservesTimesAndOrder() throws Exception {
    // Rows deliberately stored slowest-first: loading canonicalizes to fastest-first ranking.
    seedV1File(activeFile(), ACTIVE, new Object[][] {
        {"legacy-slow", "OLD", 90_000},
        {"legacy-fast", "ACE", 80_000},
    });
    byte[] before = Files.readAllBytes(activeFile());

    LoadResult result = repository().load(ACTIVE);
    assertTrue(result.writable(), "a v1 file is a valid, writable table");
    assertEquals(List.of("legacy-fast", "legacy-slow"),
        result.ranking().entries().stream().map(TrainingLapRecord::id).toList());
    assertEquals(List.of("ACE", "OLD"),
        result.ranking().entries().stream().map(TrainingLapRecord::initials).toList());
    assertEquals(List.of(80_000L, 90_000L),
        result.ranking().entries().stream().map(TrainingLapRecord::durationMillis).toList());
    assertTrue(result.ranking().entries().stream().allMatch(row -> row.carId() == null),
        "v1 rows have no car and must not gain one");
    assertTrue(result.ranking().entries().stream().allMatch(
        row -> CarCatalog.UNKNOWN_CAR_LABEL.equals(
            CarCatalog.production().labelForRecordCarId(row.carId()))),
        "v1 rows display exactly Desconocido");
    assertArrayEquals(before, Files.readAllBytes(activeFile()),
        "a read never rewrites (upgrades) the v1 file");
  }

  @Test
  void savingAfterLegacyV1LoadUpgradesToV2WithoutLosingOrReattributingLegacyRows() throws Exception {
    seedV1File(activeFile(), ACTIVE, new Object[][] {
        {"legacy-1", "OLD", 85_000},
        {"legacy-2", "ACE", 82_000},
    });
    LocalTrainingHallOfFameRepository repository = repository();
    LoadResult loaded = repository.load(ACTIVE);
    TrainingHallOfFame updated = loaded.ranking()
        .register(new TrainingLapRecord("astra-1", ACTIVE, "AST", 81_000, CarCatalog.ASTRA_ID))
        .register(new TrainingLapRecord("porsche-1", ACTIVE, "POR", 90_000, CarCatalog.PORSCHE_ID));
    repository.save(updated);

    String upgraded = Files.readString(activeFile(), StandardCharsets.UTF_8);
    assertEquals(2, LocalTrainingHallOfFameRepository.FORMAT_VERSION);
    assertTrue(upgraded.startsWith("OVERDRIVE_RALLY_HOF\t2\t"),
        "the legitimate save writes format v2");
    assertTrue(upgraded.contains("legacy-1") && upgraded.contains("legacy-2"),
        "no legacy row is lost during the upgrade write");
    assertTrue(upgraded.contains("\t-\n"), "legacy rows keep the explicit unknown-car marker");

    LoadResult reloaded = repository().load(ACTIVE);
    assertEquals(List.of("astra-1", "legacy-2", "legacy-1", "porsche-1"),
        reloaded.ranking().entries().stream().map(TrainingLapRecord::id).toList(),
        "ranking order is by duration across the upgrade");
    assertEquals(List.of(81_000L, 82_000L, 85_000L, 90_000L),
        reloaded.ranking().entries().stream().map(TrainingLapRecord::durationMillis).toList());
    assertEquals(CarCatalog.ASTRA_ID, reloaded.ranking().entries().get(0).carId());
    assertNull(reloaded.ranking().entries().get(1).carId(),
        "a legacy row upgraded beside an Astra record stays unknown, never Astra");
    assertNull(reloaded.ranking().entries().get(2).carId());
    assertEquals(CarCatalog.PORSCHE_ID, reloaded.ranking().entries().get(3).carId());
  }

  @Test
  void newRecordsForAstraPorscheAndAudiRoundTripTheirStableIdsInRankingOrder() throws Exception {
    LocalTrainingHallOfFameRepository repository = repository();
    repository.save(repository.load(ACTIVE).ranking()
        .register(new TrainingLapRecord("audi-1", ACTIVE, "AUD", 83_000, CarCatalog.AUDI_ID))
        .register(new TrainingLapRecord("astra-1", ACTIVE, "AST", 81_000, CarCatalog.ASTRA_ID))
        .register(new TrainingLapRecord("porsche-1", ACTIVE, "POR", 82_000, CarCatalog.PORSCHE_ID))
        .register(new TrainingLapRecord("legacy-1", ACTIVE, "OLD", 84_000)));

    String written = Files.readString(activeFile(), StandardCharsets.UTF_8);
    assertTrue(written.contains("\t" + CarCatalog.ASTRA_ID + "\n"));
    assertTrue(written.contains("\t" + CarCatalog.PORSCHE_ID + "\n"));
    assertTrue(written.contains("\t" + CarCatalog.AUDI_ID + "\n"));

    LoadResult reloaded = repository().load(ACTIVE);
    assertEquals(
        java.util.Arrays.asList(CarCatalog.ASTRA_ID, CarCatalog.PORSCHE_ID, CarCatalog.AUDI_ID, null),
        reloaded.ranking().entries().stream().map(TrainingLapRecord::carId).toList());
    assertEquals(List.of("Astra", "Porsche 911 Carrera", "Audi Q3 Sportback", "Desconocido"),
        reloaded.ranking().entries().stream()
            .map(row -> CarCatalog.production().labelForRecordCarId(row.carId())).toList());
  }

  @Test
  void unknownCarIdRoundTripsVerbatimAndDisplaysAsDesconocido() throws Exception {
    LocalTrainingHallOfFameRepository repository = repository();
    repository.save(repository.load(ACTIVE).ranking().register(
        new TrainingLapRecord("future-1", ACTIVE, "FUT", 80_000, "future-hover-car")));

    LoadResult reloaded = repository().load(ACTIVE);
    TrainingLapRecord row = reloaded.ranking().entries().get(0);
    assertEquals("future-hover-car", row.carId(),
        "a valid-format id from another catalog version is persisted, not dropped");
    assertEquals("Desconocido",
        CarCatalog.production().labelForRecordCarId(row.carId()),
        "…but it is displayed safely as unknown in this build");
    assertTrue(Files.readString(activeFile(), StandardCharsets.UTF_8)
        .contains("\tfuture-hover-car\n"));
  }

  @Test
  void legacyOvalV1FileAlsoLoadsAsUnknownCar() throws Exception {
    seedV1File(legacyFile(), LEGACY, new Object[][] {{"oval-1", "OVL", 99_000}});
    LoadResult result = repository().load(LEGACY);
    assertTrue(result.writable());
    assertNull(result.ranking().entries().get(0).carId());
    assertEquals(99_000L, result.ranking().entries().get(0).durationMillis());
  }
}
