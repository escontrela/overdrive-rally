package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.davidpe.overdriverally.domain.race.DuelReport;
import com.davidpe.overdriverally.domain.race.CompletedLap;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/** Comparison chart projection; neither renderer nor graph owns lap timing. */
final class DuelLapChart {
  static final int PAGE_SIZE = 8;
  private final List<CompletedLap> player, rival;
  private final int laps;
  private final double minimum, maximum;

  DuelLapChart(DuelReport report) {
    player = report.playerLaps();
    rival = report.rivalLaps();
    laps = Math.max(player.size(), rival.size());
    var times = Stream.concat(player.stream(), rival.stream()).mapToDouble(CompletedLap::seconds)
        .summaryStatistics();
    // A bar's length represents elapsed time, so every page uses the same zero baseline.
    minimum = 0;
    maximum = laps == 0 ? 5 : Math.max(5, Math.ceil(times.getMax() / 5.0) * 5.0);
  }

  int pages() { return Math.max(1, (laps + PAGE_SIZE - 1) / PAGE_SIZE); }
  int start(int page) { return Math.max(0, Math.min(page, pages() - 1)) * PAGE_SIZE; }
  int count(int page) { return Math.min(PAGE_SIZE, Math.max(0, laps - start(page))); }
  double minimum() { return minimum; }
  double maximum() { return maximum; }
  double time(boolean forPlayer, int index) {
    var values = forPlayer ? player : rival;
    return index >= 0 && index < values.size() ? values.get(index).seconds() : Double.NaN;
  }
  double normalize(double seconds) {
    return Double.isFinite(seconds) ? (seconds - minimum) / (maximum - minimum) : Double.NaN;
  }
  record Bar(float center, float width, double fraction) {}

  /** One slot per participant, kept even when the other participant did not finish this lap. */
  Optional<Bar> bar(int page, int local, boolean forPlayer, float plotWidth) {
    if (local < 0 || local >= count(page) || !(plotWidth > 0) || !Float.isFinite(plotWidth))
      throw new IllegalArgumentException("Invalid bar position");
    double value = time(forPlayer, start(page) + local);
    if (!Double.isFinite(value)) return Optional.empty();
    float groupWidth = plotWidth / count(page);
    float barWidth = Math.min(42f, groupWidth * 0.33f);
    float gap = Math.min(5f, groupWidth * 0.08f);
    float center = (local + 0.5f) * groupWidth + (forPlayer ? -1 : 1) * (barWidth + gap) / 2f;
    return Optional.of(new Bar(center, barWidth, normalize(value)));
  }
}
