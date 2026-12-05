package com.davidpe.overdriverally.domain.race;

/**
 * In-memory sector timing for one Practice Track session.
 *
 * <p>The tracker advances the active sector with the same simulation intervals used by {@link
 * LapTimer} and completes a sector only after the corresponding ordered gate crossing. Visible
 * completed times and the current sector are cleared at the finish line, while the best valid
 * S1/S2/S3 references stay in this object for the rest of the session. Candidate improvements are
 * committed only when the complete lap is valid; invalid laps discard them. Nothing here touches
 * persistence or the Hall of Fame.
 */
public final class SectorTiming {
  public static final int SECTOR_COUNT = 3;

  private final double[] bestSeconds = new double[SECTOR_COUNT];
  private final double[] completedSeconds = new double[SECTOR_COUNT];
  private final double[] candidateSeconds = new double[SECTOR_COUNT];
  private final boolean[] improved = new boolean[SECTOR_COUNT];

  private int activeSector;
  private double currentSeconds;
  private int completedSectors;
  private boolean lapActive;

  public SectorTiming() {
    for (int sector = 0; sector < SECTOR_COUNT; sector++) {
      bestSeconds[sector] = Double.NaN;
    }
    clearVisible();
  }

  /** Starts a fresh visible lap while keeping the session bests. */
  public void startLap() {
    lapActive = true;
    clearVisible();
  }

  /** Advances the active sector; only a running lap accumulates time. */
  public void advance(double seconds) {
    if (!Double.isFinite(seconds) || seconds < 0.0) {
      throw new IllegalArgumentException("Invalid sector duration");
    }
    if (lapActive && activeSector < SECTOR_COUNT) {
      currentSeconds += seconds;
    }
  }

  /** Completes the active sector and starts the next one at zero. */
  public void completeSector() {
    if (!lapActive || activeSector >= SECTOR_COUNT) {
      return;
    }
    completeActiveSector();
  }

  /**
   * Closes the current attempt at the finish line. A valid lap commits each candidate to its own
   * best reference; an invalid lap discards them. Visible times always restart at S1.
   */
  public void finishLap(boolean valid) {
    if (lapActive && activeSector == SECTOR_COUNT - 1) {
      completeActiveSector();
    }
    if (valid && completedSectors == SECTOR_COUNT) {
      for (int sector = 0; sector < SECTOR_COUNT; sector++) {
        double candidate = candidateSeconds[sector];
        if (Double.isFinite(candidate)
            && (Double.isNaN(bestSeconds[sector]) || candidate < bestSeconds[sector])) {
          bestSeconds[sector] = candidate;
        }
      }
    }
    lapActive = true;
    clearVisible();
  }

  public boolean lapActive() { return lapActive; }
  public int activeSector() { return activeSector; }
  public double currentSeconds() { return currentSeconds; }
  public double bestSeconds(int sector) { return bestSeconds[requireSector(sector)]; }
  public double completedSeconds(int sector) { return completedSeconds[requireSector(sector)]; }
  public boolean improved(int sector) { return improved[requireSector(sector)]; }

  private void completeActiveSector() {
    double time = currentSeconds;
    int sector = activeSector;
    completedSeconds[sector] = time;
    candidateSeconds[sector] = time;
    improved[sector] = isStrictlyBetter(sector, time);
    completedSectors = sector + 1;
    activeSector = sector + 1;
    currentSeconds = 0.0;
  }

  private boolean isStrictlyBetter(int sector, double time) {
    return Double.isFinite(bestSeconds[sector]) && time < bestSeconds[sector];
  }

  private void clearVisible() {
    activeSector = 0;
    currentSeconds = 0.0;
    completedSectors = 0;
    for (int sector = 0; sector < SECTOR_COUNT; sector++) {
      completedSeconds[sector] = Double.NaN;
      candidateSeconds[sector] = Double.NaN;
      improved[sector] = false;
    }
  }

  private static int requireSector(int sector) {
    if (sector < 0 || sector >= SECTOR_COUNT) {
      throw new IndexOutOfBoundsException("Sector index: " + sector);
    }
    return sector;
  }
}
