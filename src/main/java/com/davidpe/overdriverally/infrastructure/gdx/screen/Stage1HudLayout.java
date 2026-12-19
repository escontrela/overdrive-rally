package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.davidpe.overdriverally.infrastructure.gdx.VirtualScreenSize;

/** Circular lower-left instrument layout in the fixed 800x600 HUD viewport. */
final class Stage1HudLayout {
  static final float LEFT = 22f;
  static final float BOTTOM = 22f;
  static final float DIAMETER = 146f;
  static final float WIDTH = DIAMETER;
  static final float HEIGHT = DIAMETER;
  static final float CENTER_X = LEFT + DIAMETER / 2f;
  static final float CENTER_Y = BOTTOM + DIAMETER / 2f;
  static final float SPEED_BASELINE = CENTER_Y + 4f;
  static final float UNIT_BASELINE = CENTER_Y - 18f;
  static final float RPM_BASELINE = BOTTOM + 26f;
  static final float GEAR_X = LEFT + 108f;
  static final float GEAR_BASELINE = BOTTOM + 115f;
  static final float MODE_BASELINE = BOTTOM + 99f;
  static final float STABILITY_X = LEFT + 44f;
  static final float STABILITY_BASELINE = BOTTOM + 109f;
  static final float HANDBRAKE_X = LEFT + 108f;
  static final float HANDBRAKE_BASELINE = BOTTOM + 46f;
  static final float ARC_CX = CENTER_X;
  static final float ARC_CY = CENTER_Y;
  static final float ARC_RADIUS = 66f;
  static final float ARC_START_DEGREES = 228f;
  static final float ARC_SWEEP_DEGREES = -110f;

  private Stage1HudLayout() {}

  static boolean fitsVirtualScreen() {
    return LEFT >= 0f && BOTTOM >= 0f
        && LEFT + WIDTH <= VirtualScreenSize.WIDTH
        && BOTTOM + HEIGHT <= VirtualScreenSize.HEIGHT;
  }
}
