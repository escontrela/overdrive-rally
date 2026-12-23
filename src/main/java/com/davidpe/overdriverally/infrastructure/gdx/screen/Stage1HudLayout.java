package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.davidpe.overdriverally.infrastructure.gdx.VirtualScreenSize;

/** Circular lower-right instrument layout in the fixed 800x600 HUD viewport. */
final class Stage1HudLayout {
  static final float BOTTOM = 22f;
  static final float DIAMETER = 116f;
  static final float LEFT = VirtualScreenSize.WIDTH - 22f - DIAMETER;
  static final float WIDTH = DIAMETER;
  static final float HEIGHT = DIAMETER;
  static final float CENTER_X = LEFT + DIAMETER / 2f;
  static final float CENTER_Y = BOTTOM + DIAMETER / 2f;
  static final float SPEED_BASELINE = CENTER_Y + 3.17f;
  static final float UNIT_BASELINE = CENTER_Y - 14.32f;
  static final float RPM_BASELINE = BOTTOM + 20.66f;
  static final float FUEL_BASELINE = BOTTOM + 31f;
  static final float GEAR_X = LEFT + 85.82f;
  static final float GEAR_BASELINE = BOTTOM + 91.35f;
  static final float MODE_BASELINE = BOTTOM + 78.66f;
  static final float STABILITY_X = LEFT + 34.98f;
  static final float GHOST_X = LEFT + 53f;
  static final float STABILITY_BASELINE = BOTTOM + 86.64f;
  static final float HANDBRAKE_X = LEFT + 85.82f;
  static final float HANDBRAKE_BASELINE = BOTTOM + 36.52f;
  static final float ARC_CX = CENTER_X;
  static final float ARC_CY = CENTER_Y;
  static final float ARC_RADIUS = 52.47f;
  static final float ARC_START_DEGREES = 228f;
  static final float ARC_SWEEP_DEGREES = -110f;

  private Stage1HudLayout() {}

  static boolean fitsVirtualScreen() {
    return LEFT >= 0f && BOTTOM >= 0f
        && LEFT + WIDTH <= VirtualScreenSize.WIDTH
        && BOTTOM + HEIGHT <= VirtualScreenSize.HEIGHT;
  }
}
