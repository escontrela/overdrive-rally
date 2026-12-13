package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.davidpe.overdriverally.infrastructure.gdx.VirtualScreenSize;

/** Compact lower-left dashboard layout in the fixed 800x600 HUD viewport. */
final class Stage1HudLayout {

  static final float LEFT = 20f;
  static final float BOTTOM = 20f;
  static final float WIDTH = 344f;
  static final float HEIGHT = 50f;
  static final float SPEED_X = LEFT + 1f;
  static final float SPEED_VALUE_BASELINE = BOTTOM + 32f;
  static final float SPEED_UNIT_BASELINE = BOTTOM + 12f;
  static final float GEAR_BOX_X = LEFT + 65f;
  static final float GEAR_BOX_Y = BOTTOM + 22f;
  static final float GEAR_BOX_WIDTH = 23f;
  static final float GEAR_BOX_HEIGHT = 21f;
  static final float GEAR_VALUE_BASELINE = GEAR_BOX_Y + GEAR_BOX_HEIGHT / 2f;
  static final float GEAR_MODE_BASELINE = SPEED_UNIT_BASELINE;
  static final float DIVIDER_X = LEFT + 100f;
  static final float DIVIDER_BOTTOM = BOTTOM + 11f;
  static final float DIVIDER_TOP = BOTTOM + HEIGHT - 11f;
  static final float RPM_X = LEFT + 113f;
  static final float RPM_BASELINE = SPEED_VALUE_BASELINE;
  static final float METER_X = RPM_X;
  static final float METER_Y = BOTTOM + 11f;
  static final float METER_WIDTH = 137f;
  static final float METER_HEIGHT = 4f;
  static final float STABILITY_BADGE_X = LEFT + WIDTH - 82f;
  static final float STABILITY_BADGE_Y = BOTTOM + HEIGHT - 20f;
  static final float STABILITY_BADGE_WIDTH = 76f;
  static final float STABILITY_BADGE_HEIGHT = 14f;
  static final float STABILITY_STATUS_CENTER_X = STABILITY_BADGE_X + STABILITY_BADGE_WIDTH / 2f;
  static final float STABILITY_STATUS_CENTER_Y = STABILITY_BADGE_Y + STABILITY_BADGE_HEIGHT / 2f;

  private Stage1HudLayout() {}

  static boolean fitsVirtualScreen() {
    return LEFT >= 0f && BOTTOM >= 0f
        && LEFT + WIDTH <= VirtualScreenSize.WIDTH
        && BOTTOM + HEIGHT <= VirtualScreenSize.HEIGHT;
  }

  static boolean gearBoxFitsPanel() {
    return GEAR_BOX_X >= LEFT && GEAR_BOX_Y >= BOTTOM
        && GEAR_BOX_X + GEAR_BOX_WIDTH <= LEFT + WIDTH
        && GEAR_BOX_Y + GEAR_BOX_HEIGHT <= BOTTOM + HEIGHT;
  }
}
