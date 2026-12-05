package com.davidpe.overdriverally.infrastructure.gdx.screen;

/** Presentation-only conversion from the simulation speed units to the HUD's arcade km/h scale. */
final class Stage1HudReadout {

  /** Calibrated display scale: the OVE-74 asphalt limit of 909.1 world-unit/s reads as 200 km/h. */
  static final float KMH_PER_WORLD_UNIT_PER_SECOND = 0.22f;

  private Stage1HudReadout() {}

  static int speedKmh(float worldUnitsPerSecond) {
    if (!Float.isFinite(worldUnitsPerSecond)) {
      throw new IllegalArgumentException("speed must be finite");
    }
    return Math.round(Math.max(0f, worldUnitsPerSecond) * KMH_PER_WORLD_UNIT_PER_SECOND);
  }
}
