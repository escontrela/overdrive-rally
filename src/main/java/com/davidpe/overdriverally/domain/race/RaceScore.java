package com.davidpe.overdriverally.domain.race;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Rules for a multi-participant qualifying session or race; only resolved timing observations
 * enter this object. It never advances cars, samples controls, wheels or track geometry. */
public final class RaceScore {
  public enum Phase { QUALIFYING, RACE }
  public enum Status { RUNNING, FINISHED, DNF }
  public record Observation(String id, int completedLaps, double finishSeconds,
      double progress, double bestLap, List<CompletedLap> laps) {
    public Observation {
      Objects.requireNonNull(id);
      if (completedLaps < 0 || !Double.isFinite(progress)) throw new IllegalArgumentException("Invalid progress");
      laps = List.copyOf(laps);
    }
  }
  public record Standing(String id, int position, Status status, int completedLaps,
      double lastCompletionAt, double bestLap, List<CompletedLap> laps) {
    public Standing { laps = List.copyOf(laps); }
  }
  public record Result(Phase phase, int targetLaps, List<Standing> standings, boolean abandoned) {
    public Result { standings = List.copyOf(standings); }
  }
  private final List<String> grid;
  private final Phase phase;
  private final int target;
  private final double timeout;
  private final String requiredFinisher;
  private final Map<String, Observation> latest = new LinkedHashMap<>();
  private final Map<String, Observation> finished = new LinkedHashMap<>();
  private final RaceStartCountdown countdown = new RaceStartCountdown();
  private double elapsed;
  private Result result;

  public RaceScore(Phase phase, List<String> grid, int targetLaps) {
    this(phase, grid, targetLaps, (String)null);
  }
  public RaceScore(Phase phase, List<String> grid, int targetLaps, String requiredFinisher) {
    this(phase, grid, targetLaps, phase == Phase.QUALIFYING ? 360 : Math.max(360, targetLaps * 240.0), requiredFinisher);
  }
  public RaceScore(Phase phase, List<String> grid, int targetLaps, double timeout) {
    this(phase, grid, targetLaps, timeout, null);
  }
  public RaceScore(Phase phase, List<String> grid, int targetLaps, double timeout, String requiredFinisher) {
    this.phase = Objects.requireNonNull(phase);
    this.grid = List.copyOf(grid);
    if (grid.size() < 2 || grid.stream().distinct().count() != grid.size() ||
        grid.stream().anyMatch(String::isBlank) || targetLaps < 1 ||
        !Double.isFinite(timeout) || timeout <= 0 || (requiredFinisher != null && !grid.contains(requiredFinisher))) throw new IllegalArgumentException("Invalid race");
    target = phase == Phase.QUALIFYING ? 1 : targetLaps;
    this.timeout = timeout;
    this.requiredFinisher = requiredFinisher;
    for (int i = 0; i < grid.size(); i++)
      latest.put(grid.get(i), new Observation(grid.get(i), 0, Double.NaN, -i, Double.NaN, List.of()));
  }
  public Phase phase() { return phase; }
  public int target() { return target; }
  public boolean starting() { return countdown.starting(); }
  public int countdownNumber() { return countdown.number(); }
  public StartLightSignal startLightSignal() { return countdown.signal(); }
  public void waitAtStart(double seconds) {
    countdown.waitAtStart(seconds);
  }
  public Result result() { return result; }
  public double elapsedSeconds() { return elapsed; }

  /** Inputs for all participants from the same authoritative step, not UI frame time. */
  public void observe(List<Observation> observations, double seconds) {
    if (starting() || result != null) return;
    requireSeconds(seconds);
    if (observations.size() != grid.size() ||
        observations.stream().map(Observation::id).distinct().count() != grid.size())
      throw new IllegalArgumentException("All participants required once");
    for (Observation o : observations)
      if (!latest.containsKey(o.id())) throw new IllegalArgumentException("Unknown participant");
    elapsed += seconds;
    for (Observation o : observations) {
      latest.put(o.id(), o);
      if (o.completedLaps() >= target && Double.isFinite(o.finishSeconds()) &&
          Double.isFinite(o.bestLap())) finished.putIfAbsent(o.id(), o);
    }
    // A race may time out waiting for other cars, never while the local driver still needs laps.
    if (finished.size() == grid.size() || (elapsed >= timeout
        && (requiredFinisher == null || finished.containsKey(requiredFinisher)))) freeze(false);
  }

  public List<Standing> standings() { return result != null ? result.standings() : classify(false); }
  public Result abandon() {
    if (result == null) freeze(true);
    return result;
  }
  private void freeze(boolean abandoned) {
    result = new Result(phase, target, classify(true), abandoned);
  }
  private List<Standing> classify(boolean terminal) {
    var ordered = new ArrayList<>(grid);
    ordered.sort(Comparator.comparing((String id) -> !finished.containsKey(id))
        .thenComparingDouble(id -> {
          var f = finished.get(id);
          if (f != null) return phase == Phase.QUALIFYING ? f.bestLap() : f.finishSeconds();
          return -latest.get(id).completedLaps();
        }).thenComparingDouble(id -> finished.containsKey(id) ? grid.indexOf(id) : -latest.get(id).progress())
        .thenComparingInt(grid::indexOf));
    var rows = new ArrayList<Standing>();
    for (int i = 0; i < ordered.size(); i++) {
      String id = ordered.get(i);
      boolean done = finished.containsKey(id);
      var o = done ? finished.get(id) : latest.get(id);
      rows.add(new Standing(id, i + 1, done ? Status.FINISHED : terminal ? Status.DNF : Status.RUNNING,
          o.completedLaps(), done ? o.finishSeconds() : Double.NaN, o.bestLap(), o.laps()));
    }
    return List.copyOf(rows);
  }
  private static void requireSeconds(double seconds) {
    if (seconds < 0 || !Double.isFinite(seconds)) throw new IllegalArgumentException("Invalid time");
  }
}
