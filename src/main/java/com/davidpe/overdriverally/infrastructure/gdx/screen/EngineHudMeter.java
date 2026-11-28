package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.davidpe.overdriverally.domain.player.EngineTransmission;

/** Pure RPM-to-meter mapping shared by the Stage 1 renderer and its boundary tests. */
final class EngineHudMeter {

  private EngineHudMeter() {}

  static float progress(float rpm) {
    if (!Float.isFinite(rpm)) throw new IllegalArgumentException("rpm must be finite");
    return clamp01((rpm - EngineTransmission.IDLE_RPM)
        / (EngineTransmission.LIMITER_RPM - EngineTransmission.IDLE_RPM));
  }

  static float redlineStart() {
    return progress(EngineTransmission.REDLINE_RPM);
  }

  private static float clamp01(float value) {
    return Math.max(0f, Math.min(1f, value));
  }
}
