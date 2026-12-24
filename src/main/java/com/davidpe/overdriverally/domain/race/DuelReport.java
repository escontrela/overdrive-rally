package com.davidpe.overdriverally.domain.race;

import java.util.List;
import java.util.Objects;

/** Frozen result and both participants' actual completed valid laps. Partial laps are absent. */
public record DuelReport(DuelScore.Result result, List<CompletedLap> playerLaps,
                         List<CompletedLap> rivalLaps) {
  public DuelReport {
    Objects.requireNonNull(result);
    playerLaps = List.copyOf(playerLaps);
    rivalLaps = List.copyOf(rivalLaps);
    if (result.playerLaps() != playerLaps.size() || result.rivalLaps() != rivalLaps.size())
      throw new IllegalArgumentException("Lap history must match the frozen result");
  }
  public boolean hasWinner() {
    return result.outcome() == DuelScore.Outcome.PLAYER || result.outcome() == DuelScore.Outcome.RIVAL;
  }
}
