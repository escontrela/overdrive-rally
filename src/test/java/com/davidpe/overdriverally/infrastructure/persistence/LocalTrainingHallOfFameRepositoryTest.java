package com.davidpe.overdriverally.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.*;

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
    assertEquals("practice-track-monza-v6.hof.tsv", activeFile().getFileName().toString(),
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
}
