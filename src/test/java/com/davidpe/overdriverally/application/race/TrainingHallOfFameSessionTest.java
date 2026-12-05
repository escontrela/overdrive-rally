package com.davidpe.overdriverally.application.race;

import static org.junit.jupiter.api.Assertions.*;

import com.davidpe.overdriverally.domain.race.TrainingHallOfFame;
import com.davidpe.overdriverally.domain.race.TrainingLapRecord;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class TrainingHallOfFameSessionTest {
  @Test
  void onlyCapturesCompletedBestLapAndPersistsOnce() {
    MemoryRepository repo = new MemoryRepository();
    TrainingHallOfFameSession session = new TrainingHallOfFameSession(repo, "practice");
    session.load();
    assertFalse(session.captureBestCompletedLap(0, 15.2));
    assertFalse(session.captureBestCompletedLap(1, Double.NaN));
    assertTrue(session.captureBestCompletedLap(1, 15.2345));
    assertTrue(session.confirm("ABC"));
    assertFalse(session.confirm("ABC"), "a second confirmation has no candidate and must not save again");
    assertEquals(1, repo.saves.get());
    assertEquals(15_235L, session.ranking().entries().get(0).durationMillis());
  }

  @Test
  void saveFailureRetainsCandidateAndRetriesWithoutPublishingEarly() {
    MemoryRepository repo = new MemoryRepository();
    TrainingHallOfFameSession session = new TrainingHallOfFameSession(repo, "practice");
    session.load();
    session.captureBestCompletedLap(1, 12.0);
    repo.fail = true;
    assertFalse(session.confirm("AAA"));
    assertTrue(session.pending().isPresent());
    assertTrue(session.ranking().isEmpty());
    repo.fail = false;
    assertTrue(session.confirm("AAA"));
    assertEquals(1, session.ranking().entries().size());
  }

  private static final class MemoryRepository implements TrainingHallOfFameRepository {
    final AtomicInteger saves = new AtomicInteger();
    boolean fail;
    @Override public LoadResult load(String trackId) { return LoadResult.loaded(TrainingHallOfFame.empty(trackId)); }
    @Override public void save(TrainingHallOfFame ranking) {
      saves.incrementAndGet();
      if (fail) throw new IllegalStateException("unavailable");
    }
  }
}
