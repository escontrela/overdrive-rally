package com.davidpe.overdriverally.application.race;

import com.davidpe.overdriverally.domain.race.LapProgress;

/** One announcement per competitive phase, from the player's authoritative lap progress. */
public final class LastLapAnnouncement {
  private boolean announced;

  public boolean observe(LapProgress progress, boolean timingRunning) {
    if (announced || !timingRunning || progress.total() == 0
        || progress.completed() != progress.total() - 1) return false;
    announced = true;
    return true;
  }
}
