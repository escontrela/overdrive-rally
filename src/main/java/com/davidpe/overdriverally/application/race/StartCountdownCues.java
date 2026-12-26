package com.davidpe.overdriverally.application.race;

import com.davidpe.overdriverally.domain.race.StartLightSignal;

/** A single start's edge-triggered cues, using the very same clock and aspect as the HUD/lights. */
public final class StartCountdownCues {
  public enum Cue { NONE, WARNING, GO }
  private int next = 2;

  public Cue observe(int countdownNumber, StartLightSignal.Aspect aspect) {
    if (next < 0 || countdownNumber > next) return Cue.NONE;
    if (countdownNumber == 0 && aspect == StartLightSignal.Aspect.GREEN) {
      next = -1;
      return Cue.GO;
    }
    if (countdownNumber >= 1 && aspect == StartLightSignal.Aspect.RED) {
      next = countdownNumber - 1;
      return Cue.WARNING;
    }
    return Cue.NONE;
  }
}
