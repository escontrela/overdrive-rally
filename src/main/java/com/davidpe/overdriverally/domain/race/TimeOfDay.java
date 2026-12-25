package com.davidpe.overdriverally.domain.race;

/** Session presentation setting, independent of the driving rules and circuit identity. */
public enum TimeOfDay {
  DAY, NIGHT;

  public TimeOfDay cycle(int direction) {
    return values()[Math.floorMod(ordinal() + direction, values().length)];
  }
}
