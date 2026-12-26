package com.davidpe.overdriverally.domain.race;

/** Latches the first finisher but waits for the player to finish before publishing results. */
public final class DuelScore {
  public static final double COUNTDOWN_SECONDS = RaceStartCountdown.SECONDS;
  private static final double SAME_INSTANT = 1e-9;
  public enum Outcome { PLAYER, RIVAL, TIE, ABANDONED }
  public record Result(Outcome outcome, int targetLaps, int playerLaps, int rivalLaps,
      double elapsedSeconds, double playerFinishSeconds, double rivalFinishSeconds) {}

  private final int target;
  private final RaceStartCountdown countdown = new RaceStartCountdown();
  private Result result;
  private double rivalFinish = Double.NaN;

  public DuelScore(int target) {
    if (target <= 0) throw new IllegalArgumentException("Positive lap target required");
    this.target = target;
  }

  public int target() { return target; }
  public boolean starting() { return countdown.starting(); }
  public int countdownNumber() { return countdown.number(); }
  public StartLightSignal startLightSignal() { return countdown.signal(); }
  public void waitAtStart(double seconds) {
    countdown.waitAtStart(seconds);
  }
  public Result result() { return result; }
  public double rivalFinishSeconds() { return rivalFinish; }

  /** Both trackers must have consumed the same complete fixed step before deciding. */
  public void evaluate(CheckpointLapTracker player, CheckpointLapTracker rival) {
    if (result != null || starting()) return;
    int a = player.timer().completedLaps();
    int b = rival.timer().completedLaps();
    if (!Double.isFinite(rivalFinish) && b >= target) rivalFinish = rival.lastCompletionAt();
    if (a < target) return;
    double ta = player.lastCompletionAt();
    double tb = rivalFinish;
    Outcome outcome = !Double.isFinite(ta) ? Outcome.RIVAL
        : !Double.isFinite(tb) ? Outcome.PLAYER
        : Math.abs(ta - tb) <= SAME_INSTANT ? Outcome.TIE
        : ta < tb ? Outcome.PLAYER : Outcome.RIVAL;
    double elapsed = outcome == Outcome.RIVAL ? tb : ta;
    result = new Result(outcome, target, Math.min(a,target), Math.min(b,target), elapsed, ta, tb);
  }

  public Result abandon(CheckpointLapTracker player, CheckpointLapTracker rival) {
    if (result == null) result = new Result(Outcome.ABANDONED, target,
        Math.min(player.timer().completedLaps(),target), Math.min(rival.timer().completedLaps(),target),
        player.elapsedSessionSeconds(), Double.NaN, rivalFinish);
    return result;
  }

  public void reset() { countdown.reset(); result = null; rivalFinish = Double.NaN; }
}
