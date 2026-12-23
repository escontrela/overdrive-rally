package com.davidpe.overdriverally.domain.race;

import java.util.Objects;

/** Immutable presentation of a five-lamp start panel. A session controller owns its sequence. */
public record StartLightSignal(Aspect aspect, int litCount) {
  public static final int LAMP_COUNT = 5;
  public static final StartLightSignal DARK = new StartLightSignal(Aspect.DARK, 0);
  public static final StartLightSignal TRAINING_AMBER = new StartLightSignal(Aspect.AMBER, LAMP_COUNT);

  public enum Aspect { DARK, AMBER, RED, GREEN }

  public StartLightSignal {
    Objects.requireNonNull(aspect, "aspect");
    if (litCount < 0 || litCount > LAMP_COUNT
        || (aspect == Aspect.DARK) != (litCount == 0)) {
      throw new IllegalArgumentException("Invalid start light aspect/count");
    }
  }
}
