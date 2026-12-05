package com.davidpe.overdriverally.domain.race;

/** Reusable simulation-time stopwatch. Crossing/checkpoint rules belong to its caller. */
public final class LapTimer {
  private boolean running;
  private double current;
  private double last = Double.NaN;
  private double best = Double.NaN;
  private int completed;
  private boolean lastLapInvalid;

  public void advance(double seconds) {
    if (!Double.isFinite(seconds) || seconds < 0) throw new IllegalArgumentException("Invalid duration");
    if (running) current += seconds;
  }

  /** First crossing starts timing; subsequent validated crossings complete a valid lap. */
  public void crossStartFinish() {
    if (!running) { running = true; return; }
    if (current <= 0) return;
    last = current;
    if (Double.isNaN(best) || last < best) best = last;
    completed++;
    current = 0;
    lastLapInvalid = false;
  }

  /**
   * Rejects the current lap at a forward finish crossing without touching LAST or BEST. The timer
   * keeps running from zero so the next lap starts immediately, and the HUD can present ERROR.
   */
  public void invalidateLap() {
    if (!running) return;
    lastLapInvalid = true;
    current = 0;
  }

  public boolean running() { return running; }
  public double currentSeconds() { return current; }
  public double lastSeconds() { return last; }
  public double bestSeconds() { return best; }
  public int completedLaps() { return completed; }
  public boolean lastLapInvalid() { return lastLapInvalid; }
}
