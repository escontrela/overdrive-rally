package com.davidpe.overdriverally.application.race;

import com.davidpe.overdriverally.domain.race.LapProgress;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LastLapAnnouncementTest {
  @Test void qualifyingWaitsForTimingLineAndNeverRepeats() {
    var cue = new LastLapAnnouncement();
    assertFalse(cue.observe(LapProgress.race(0, 1), false));
    assertTrue(cue.observe(LapProgress.race(0, 1), true));
    assertFalse(cue.observe(LapProgress.race(0, 1), true), "invalid attempt or next frame");
    assertFalse(cue.observe(LapProgress.race(1, 1), true));
  }
  @Test void raceOnlyAnnouncesThePlayersLastLapAndTrainingNeverQualifies() {
    var cue = new LastLapAnnouncement();
    for (int laps = 0; laps < 4; laps++) {
      assertFalse(cue.observe(LapProgress.training(laps), true));
      assertFalse(cue.observe(LapProgress.race(laps, 5), true));
    }
    assertTrue(cue.observe(LapProgress.race(4, 5), true));
    assertFalse(cue.observe(LapProgress.race(4, 5), true));
    assertFalse(cue.observe(LapProgress.race(5, 5), true));
  }
}
