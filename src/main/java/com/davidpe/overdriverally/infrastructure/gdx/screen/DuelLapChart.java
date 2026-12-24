package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.davidpe.overdriverally.domain.race.DuelReport;
import com.davidpe.overdriverally.domain.race.CompletedLap;
import java.util.List;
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
    if (laps == 0) { minimum = 0; maximum = 5; }
    else {
      minimum = Math.max(0, Math.floor(times.getMin() / 5.0) * 5.0);
      maximum = Math.max(minimum + 5.0, Math.ceil(times.getMax() / 5.0) * 5.0);
    }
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
}
