package com.davidpe.overdriverally.application.race;

import com.davidpe.overdriverally.domain.race.CompletedLap;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;

/** Frozen presentation-neutral report for one finished player training session. */
public record TrainingSessionSummary(String circuit, String car, List<CompletedLap> laps) {
  public TrainingSessionSummary {
    laps = List.copyOf(laps);
  }

  public Optional<CompletedLap> bestLap() {
    return laps.stream().min(Comparator.comparingDouble(CompletedLap::seconds));
  }

  public OptionalDouble averageSeconds() {
    return laps.stream().mapToDouble(CompletedLap::seconds).average();
  }

  /** Positive means an improvement on the first valid lap. */
  public OptionalDouble improvementSeconds() {
    if (laps.isEmpty()) return OptionalDouble.empty();
    return OptionalDouble.of(laps.getFirst().seconds() - bestLap().orElseThrow().seconds());
  }
}
