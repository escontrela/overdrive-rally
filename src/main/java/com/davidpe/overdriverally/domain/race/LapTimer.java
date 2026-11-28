package com.davidpe.overdriverally.domain.race;

/** Reusable simulation-time stopwatch. Crossing/checkpoint rules belong to its caller. */
public final class LapTimer {
  private boolean running;
  private double current;
  private double last = Double.NaN;
  private double best = Double.NaN;
  private int completed;

  public void advance(double seconds) {
    if (!Double.isFinite(seconds) || seconds < 0) throw new IllegalArgumentException("Invalid duration");
    if (running) current += seconds;
  }

  /** First crossing starts timing; subsequent validated crossings complete a lap. */
  public void crossStartFinish() {
    if (!running) { running = true; return; }
    if (current <= 0) return;
    last = current;
    if (Double.isNaN(best) || last < best) best = last;
    completed++;
    current = 0;
  }

  public boolean running() { return running; }
  public double currentSeconds() { return current; }
  public double lastSeconds() { return last; }
  public double bestSeconds() { return best; }
  public int completedLaps() { return completed; }
}
