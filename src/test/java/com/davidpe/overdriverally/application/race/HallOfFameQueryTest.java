package com.davidpe.overdriverally.application.race;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.application.track.CircuitCatalog;
import com.davidpe.overdriverally.domain.race.TrainingHallOfFame;
import com.davidpe.overdriverally.domain.race.TrainingLapRecord;
import com.davidpe.overdriverally.domain.track.CircuitDescriptor;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.infrastructure.persistence.LocalTrainingHallOfFameRepository;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HallOfFameQueryTest {

  private static final CircuitDescriptor A =
      new CircuitDescriptor("circuit-a", "ALPHA", "test-track-a");
  private static final CircuitDescriptor B =
      new CircuitDescriptor("circuit-b", "BETA", "test-track-b");

  @TempDir Path directory;

  @Test
  void selectingCircuitsKeepsRankingsAndCandidatesIsolatedWithoutSaveOnRead() {
    MemoryRepository repository = new MemoryRepository();
    repository.seed(A.trackId(), new TrainingLapRecord("a-1", A.trackId(), "AAA", 10_000));
    repository.seed(B.trackId(), new TrainingLapRecord("b-1", B.trackId(), "BBB", 20_000));
    HallOfFameQuery query = new HallOfFameQuery(new CircuitCatalog(List.of(A, B)), repository);

    query.enter();
    assertEquals(A, query.selected());
    assertEquals("AAA", query.ranking().entries().get(0).initials());
    query.select(B.id());
    assertEquals("BBB", query.ranking().entries().get(0).initials());
    query.select(A.id());
    assertEquals("AAA", query.ranking().entries().get(0).initials());
    assertEquals(0, repository.saves);

    assertTrue(query.captureBestCompletedLap(A.trackId(), 1, 12.345));
    assertEquals(A, query.pending().orElseThrow().circuit());
    query.select(B.id());
    assertEquals(A, query.pending().orElseThrow().circuit(),
        "navigation must not move the candidate to another circuit");
    assertEquals(0, repository.saves, "query navigation never writes");

    assertTrue(query.confirmPending("NEW"));
    assertEquals(1, repository.saves);
    assertEquals(Set.of(A.trackId()), repository.savedTracks);
    assertEquals("BBB", repository.ranking(B.trackId()).entries().get(0).initials(),
        "the other circuit keeps its own table");

    query.reloadAfterSave();
    query.enter();
    assertEquals(A, query.selected());
    assertEquals(2, query.ranking().entries().size());
    assertTrue(query.ranking().entries().stream().anyMatch(row -> "NEW".equals(row.initials())));
    assertNotEquals(null, query.registeredId());
  }

  @Test
  void bestDurationMillisReturnsEachCircuitsOwnPersistedBestAndRefreshesAfterSave() {
    MemoryRepository repository = new MemoryRepository();
    repository.seed(A.trackId(), new TrainingLapRecord("a-1", A.trackId(), "AAA", 10_000));
    repository.seed(B.trackId(), new TrainingLapRecord("b-1", B.trackId(), "BBB", 20_000));
    HallOfFameQuery query = new HallOfFameQuery(new CircuitCatalog(List.of(A, B)), repository);

    assertEquals(OptionalLong.of(10_000), query.bestDurationMillis(A.trackId()));
    assertEquals(OptionalLong.of(20_000), query.bestDurationMillis(B.trackId()),
        "each circuit keeps its own reference; no fallback mixing");
    assertTrue(query.bestDurationMillis("not-in-catalog").isEmpty());
    assertEquals(0, repository.saves, "reading the reference never writes");

    // Capture + save a faster lap for A: the next reference read must see the persisted file.
    assertTrue(query.captureBestCompletedLap(A.trackId(), 1, 9.0));
    assertTrue(query.confirmPending("ACE"));
    assertEquals(OptionalLong.of(9_000), query.bestDurationMillis(A.trackId()),
        "after a save the reference reloads from the persisted ranking");
    assertEquals(OptionalLong.of(20_000), query.bestDurationMillis(B.trackId()));
  }

  @Test
  void changingQueryCreatesNoCandidateAndUnknownTrackIsRejected() {
    MemoryRepository repository = new MemoryRepository();
    HallOfFameQuery query = new HallOfFameQuery(new CircuitCatalog(List.of(A, B)), repository);
    query.enter();
    query.select(B.id());
    query.select(A.id());
    query.select(B.id());
    assertTrue(query.pending().isEmpty());
    assertEquals(0, repository.saves);

    assertFalse(query.captureBestCompletedLap("not-in-catalog", 1, 10.0));
    assertTrue(query.pending().isEmpty());
    assertEquals(0, repository.saves, "an unknown track must never fall back to another ranking");
  }

  @Test
  void corruptCircuitIsSafeAndNeverBlocksOrWritesAnotherCircuit() {
    MemoryRepository repository = new MemoryRepository();
    repository.seed(A.trackId(), new TrainingLapRecord("a-1", A.trackId(), "AAA", 10_000));
    repository.failing.add(B.trackId());
    HallOfFameQuery query = new HallOfFameQuery(new CircuitCatalog(List.of(A, B)), repository);

    query.enter();
    query.select(B.id());
    assertTrue(query.hasError());
    assertFalse(query.captureBestCompletedLap(B.trackId(), 1, 9.0));
    assertFalse(query.confirmPending("BBB"));
    assertEquals(0, repository.saves, "unavailable storage never enables a write");

    query.select(A.id());
    assertFalse(query.hasError());
    assertEquals("AAA", query.ranking().entries().get(0).initials());
    assertTrue(query.captureBestCompletedLap(A.trackId(), 1, 8.0));
    assertTrue(query.confirmPending("ACE"));
    assertEquals(Set.of(A.trackId()), repository.savedTracks);
  }

  @Test
  void oneLocalRepositoryServesTwoCircuitsWithoutRedirectingTheSave() throws Exception {
    LocalTrainingHallOfFameRepository repository = new LocalTrainingHallOfFameRepository(directory);
    HallOfFameQuery query = new HallOfFameQuery(new CircuitCatalog(List.of(A, B)), repository);
    query.enter();
    query.select(B.id());
    query.select(A.id());
    assertTrue(query.captureBestCompletedLap(A.trackId(), 1, 11.5));
    assertTrue(query.confirmPending("LOC"));

    assertTrue(Files.exists(repository.fileFor(A.trackId())));
    assertFalse(Files.exists(repository.fileFor(B.trackId())),
        "consulting B must not create its records file");
    assertEquals("LOC", repository.load(A.trackId()).ranking().entries().get(0).initials());
    assertEquals(0, repository.load(B.trackId()).ranking().entries().size());
  }

  @Test
  void productionMonzaKeepsItsExistingFileAndRecords() throws Exception {
    LocalTrainingHallOfFameRepository repository = new LocalTrainingHallOfFameRepository(directory);
    String trackId = TrackDefinition.FIRST_CIRCUIT_ID;
    repository.load(trackId);
    repository.save(TrainingHallOfFame.empty(trackId).register(
        new TrainingLapRecord("monza-1", trackId, "MON", 81_234)));
    Path file = repository.fileFor(trackId);
    byte[] before = Files.readAllBytes(file);
    String nameBefore = file.getFileName().toString();

    HallOfFameQuery query = new HallOfFameQuery(CircuitCatalog.production(), repository);
    query.enter();
    assertEquals("MON", query.ranking().entries().get(0).initials());
    query.select(CircuitCatalog.MONZA_ID);
    assertEquals("MON", query.ranking().entries().get(0).initials());
    assertEquals(nameBefore, repository.fileFor(trackId).getFileName().toString());
    assertTrue(java.util.Arrays.equals(before, Files.readAllBytes(file)),
        "read-only queries preserve the current Monza records file byte for byte");
  }

  @Test
  void capturedCarSurvivesCircuitSwitchingConfirmationAndRefresh() throws Exception {
    // OVE-177: capture with the Audi, browse the other circuit, confirm in the origin circuit,
    // then reload after save — the persisted car must still be the Audi.
    LocalTrainingHallOfFameRepository repository = new LocalTrainingHallOfFameRepository(directory);
    repository.load(A.trackId());
    repository.save(TrainingHallOfFame.empty(A.trackId()).register(
        new TrainingLapRecord("legacy", A.trackId(), "OLD", 10_000)));
    HallOfFameQuery query = new HallOfFameQuery(new CircuitCatalog(List.of(A, B)), repository);
    query.enter();
    assertTrue(query.captureBestCompletedLap(A.trackId(), 1, 9.5, "audi-q3-sportback"));
    assertEquals("audi-q3-sportback", query.pending().orElseThrow().record().carId());
    query.select(B.id());
    assertEquals(A, query.pending().orElseThrow().circuit(),
        "candidate stays bound to its origin circuit while browsing");
    assertEquals("audi-q3-sportback", query.pending().orElseThrow().record().carId(),
        "circuit switching does not rewrite the captured car");
    assertTrue(query.confirmPending("AUD"));
    query.reloadAfterSave();
    query.enter();
    assertEquals(A, query.selected());
    TrainingLapRecord saved = query.ranking().entries().stream()
        .filter(row -> "AUD".equals(row.initials())).findFirst().orElseThrow();
    assertEquals("audi-q3-sportback", saved.carId());
    TrainingLapRecord legacy = query.ranking().entries().stream()
        .filter(row -> "OLD".equals(row.initials())).findFirst().orElseThrow();
    assertNull(legacy.carId(), "the legacy row upgraded on save is still unknown-car");
    // Records refresh (a fresh query over the same repository) keeps both cars as persisted.
    HallOfFameQuery refreshed = new HallOfFameQuery(new CircuitCatalog(List.of(A, B)), repository);
    refreshed.enter();
    assertEquals("audi-q3-sportback", refreshed.ranking().entries().get(0).carId());
    assertNull(refreshed.ranking().entries().get(1).carId());
  }

  private static final class MemoryRepository implements TrainingHallOfFameRepository {
    private final Map<String, TrainingHallOfFame> rankings = new HashMap<>();
    private final Set<String> failing = new java.util.HashSet<>();
    private final Set<String> savedTracks = new java.util.HashSet<>();
    private int saves;

    void seed(String trackId, TrainingLapRecord record) {
      rankings.put(trackId, TrainingHallOfFame.empty(trackId).register(record));
    }

    TrainingHallOfFame ranking(String trackId) {
      return rankings.getOrDefault(trackId, TrainingHallOfFame.empty(trackId));
    }

    @Override
    public LoadResult load(String trackId) {
      if (failing.contains(trackId)) {
        return LoadResult.failed(TrainingHallOfFame.empty(trackId), "storage unavailable");
      }
      return LoadResult.loaded(ranking(trackId));
    }

    @Override
    public void save(TrainingHallOfFame ranking) {
      if (failing.contains(ranking.trackId())) throw new IllegalStateException("unavailable");
      saves++;
      savedTracks.add(ranking.trackId());
      rankings.put(ranking.trackId(), ranking);
    }
  }
}
