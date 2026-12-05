package com.davidpe.overdriverally.application.race;

import com.davidpe.overdriverally.domain.race.TrainingHallOfFame;

/** Persistence boundary for a complete local Hall of Fame snapshot. */
public interface TrainingHallOfFameRepository {
  LoadResult load(String trackId);
  void save(TrainingHallOfFame ranking);

  record LoadResult(TrainingHallOfFame ranking, boolean writable, String message) {
    public static LoadResult loaded(TrainingHallOfFame ranking) {
      return new LoadResult(ranking, true, "");
    }
    public static LoadResult failed(TrainingHallOfFame safeRanking, String message) {
      return new LoadResult(safeRanking, false, message == null ? "Records unavailable" : message);
    }
  }
}
