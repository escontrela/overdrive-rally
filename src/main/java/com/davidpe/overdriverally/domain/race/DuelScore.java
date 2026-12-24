package com.davidpe.overdriverally.domain.race;

/** A single start and first-finish decision, independent of the order cars are stepped. */
public final class DuelScore {
  public static final double COUNTDOWN_SECONDS = 3.0;
  private static final double SAME_INSTANT = 1e-9;
  public enum Outcome { PLAYER, RIVAL, TIE, ABANDONED }
  public record Result(Outcome outcome, int targetLaps, int playerLaps, int rivalLaps,
      double elapsedSeconds, double playerFinishSeconds, double rivalFinishSeconds) {}

  private final int target;
  private double countdown = COUNTDOWN_SECONDS;
  private Result result;

  public DuelScore(int target) {
    if (target <= 0) throw new IllegalArgumentException("Positive lap target required");
    this.target = target;
  }

  public int target() { return target; }
  public boolean starting() { return countdown > SAME_INSTANT; }
  public int countdownNumber() { return (int) Math.ceil(countdown - SAME_INSTANT); }
  public void waitAtStart(double seconds) {
    if (!Double.isFinite(seconds) || seconds < 0) throw new IllegalArgumentException("Invalid time");
    countdown = Math.max(0, countdown - seconds);
  }
  public Result result() { return result; }

  /** Both trackers must have consumed the same complete fixed step before deciding. */
  public void evaluate(CheckpointLapTracker player, CheckpointLapTracker rival) {
    if (result != null || starting()) return;
    int a = player.timer().completedLaps();
    int b = rival.timer().completedLaps();
    if (a < target && b < target) return;
    double ta = a >= target ? player.lastCompletionAt() : Double.NaN;
    double tb = b >= target ? rival.lastCompletionAt() : Double.NaN;
    Outcome outcome = !Double.isFinite(ta) ? Outcome.RIVAL
        : !Double.isFinite(tb) ? Outcome.PLAYER
        : Math.abs(ta - tb) <= SAME_INSTANT ? Outcome.TIE
        : ta < tb ? Outcome.PLAYER : Outcome.RIVAL;
    double elapsed = outcome == Outcome.RIVAL ? tb : ta;
    result = new Result(outcome, target, a, b, elapsed, ta, tb);
  }

  public Result abandon(CheckpointLapTracker player, CheckpointLapTracker rival) {
    if (result == null) result = new Result(Outcome.ABANDONED, target,
        player.timer().completedLaps(), rival.timer().completedLaps(),
        player.elapsedSessionSeconds(), Double.NaN, Double.NaN);
    return result;
  }

  public void reset() { countdown = COUNTDOWN_SECONDS; result = null; }
}
