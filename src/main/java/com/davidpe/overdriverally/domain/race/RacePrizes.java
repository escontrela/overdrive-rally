package com.davidpe.overdriverally.domain.race;

import java.util.List;

/** Virtual game euros only. Position table is independent of screens and persistence. */
public final class RacePrizes {
  public static final List<Long> STANDARD = List.of(1000L, 600L, 400L, 200L, 100L, 0L);
  private final List<Long> prizes;
  public RacePrizes() { this(STANDARD); }
  public RacePrizes(List<Long> prizes) {
    this.prizes = List.copyOf(prizes);
    if (prizes.isEmpty() || prizes.stream().anyMatch(value -> value < 0))
      throw new IllegalArgumentException("Invalid prize schedule");
  }
  public long award(RaceScore.Result result, String driverId) {
    if (result == null || result.abandoned() || result.phase() != RaceScore.Phase.RACE) return 0;
    return result.standings().stream().filter(r -> r.id().equals(driverId)
        && r.status() == RaceScore.Status.FINISHED && r.position() <= prizes.size())
        .mapToLong(r -> prizes.get(r.position() - 1)).findFirst().orElse(0);
  }
}
