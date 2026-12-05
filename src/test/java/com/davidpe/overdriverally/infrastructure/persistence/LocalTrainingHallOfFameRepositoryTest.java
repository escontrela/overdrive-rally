package com.davidpe.overdriverally.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.*;

import com.davidpe.overdriverally.application.race.TrainingHallOfFameRepository.LoadResult;
import com.davidpe.overdriverally.domain.race.TrainingHallOfFame;
import com.davidpe.overdriverally.domain.race.TrainingLapRecord;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LocalTrainingHallOfFameRepositoryTest {
  @TempDir Path directory;

  @Test
  void roundTripsAndUsesAtomicSnapshotPath() {
    LocalTrainingHallOfFameRepository writer = new LocalTrainingHallOfFameRepository(directory);
    assertTrue(writer.load("practice").writable());
    writer.save(TrainingHallOfFame.empty("practice").register(
        new TrainingLapRecord("id-1", "practice", "ABC", 12_345)));
    LocalTrainingHallOfFameRepository reader = new LocalTrainingHallOfFameRepository(directory);
    LoadResult result = reader.load("practice");
    assertTrue(result.writable());
    assertEquals("ABC", result.ranking().entries().get(0).initials());
    assertEquals(12_345L, result.ranking().entries().get(0).durationMillis());
  }

  @Test
  void corruptFileIsReadOnlyAndNeverOverwritten() throws Exception {
    Path file = directory.resolve("practice-track-v1.tsv");
    Files.writeString(file, "invalid\n");
    LocalTrainingHallOfFameRepository repository = new LocalTrainingHallOfFameRepository(directory);
    LoadResult result = repository.load("practice");
    assertFalse(result.writable());
    assertThrows(IllegalStateException.class, () -> repository.save(result.ranking()));
    assertEquals("invalid\n", Files.readString(file));
  }
}
