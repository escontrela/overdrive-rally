package com.davidpe.overdriverally.domain.effect;

import com.davidpe.overdriverally.domain.player.DrivingTuning;

/**
 * OVE-157 pure detector for sustained tire slip (wheelspin or drift). It reuses the approved
 * brake-squeal voice through {@code AstraBrakingAudio}: no new WAV is introduced and the single
 * guarded voice prevents duplicated transients. Emission requires real motion and sustained slip
 * with hysteresis; a key press alone or a stopped car never triggers it.
 */
public final class TireSlipFeedback {

  /** Longitudinal slip ratio that starts a slip episode. */
  public static final float SLIP_RATIO_ON = 0.12f;

  /** Longitudinal slip ratio that ends the episode (hysteresis below {@link #SLIP_RATIO_ON}). */
  public static final float SLIP_RATIO_OFF = 0.06f;

  /** Slip angle that starts a drift episode, degrees. */
  public static final float SLIP_ANGLE_ON_DEGREES = 10f;

  /** Slip angle that ends the episode, degrees (hysteresis). */
  public static final float SLIP_ANGLE_OFF_DEGREES = 6f;

  /** Slip must persist this long before the cue fires (gradual onset, no key taps). */
  public static final float SLIP_HOLD_SECONDS = 0.25f;

  /** Minimum retrigger gap, mirroring the brake cue cooldown. */
  public static final float SOUND_COOLDOWN_SECONDS = 0.35f;

  private static final float MAX_FRAME_SECONDS = DrivingTuning.MAX_FRAME_DELTA_SECONDS;

  private float slipHeldSeconds;
  private float cooldownSeconds;
  private boolean soundConsumedForEpisode;
  private boolean active;

  /** True while the current slip metrics describe an active episode (with hysteresis). */
  public boolean isActive() {
    return active;
  }

  /** Stateless episode test for effects (smoke/rubber) without consuming the audio cue. */
  public static boolean isSlipping(float slipRatio, float slipAngleDegrees, float speed) {
    return Float.isFinite(slipRatio) && Float.isFinite(slipAngleDegrees) && Float.isFinite(speed)
        && speed > BrakingFeedback.MIN_SPEED
        && (Math.abs(slipRatio) >= SLIP_RATIO_ON
            || Math.abs(slipAngleDegrees) >= SLIP_ANGLE_ON_DEGREES);
  }

  /**
   * Advances the detector. Returns true exactly once per sustained slip episode, after
   * {@link #SLIP_HOLD_SECONDS}, subject to the cooldown. The episode latches until both slip
   * metrics fall below their off thresholds.
   */
  public boolean update(float slipRatio, float slipAngleDegrees, float speed, float deltaSeconds) {
    if (!Float.isFinite(slipRatio) || !Float.isFinite(slipAngleDegrees)
        || !Float.isFinite(speed) || speed < 0f) {
      throw new IllegalArgumentException("Tire slip feedback requires finite slip metrics");
    }
    float dt = Float.isFinite(deltaSeconds) && deltaSeconds > 0f
        ? Math.min(deltaSeconds, MAX_FRAME_SECONDS) : 0f;
    cooldownSeconds = Math.max(0f, cooldownSeconds - dt);

    boolean on = isSlipping(slipRatio, slipAngleDegrees, speed);
    boolean off = speed <= BrakingFeedback.MIN_SPEED
        || (Math.abs(slipRatio) < SLIP_RATIO_OFF
            && Math.abs(slipAngleDegrees) < SLIP_ANGLE_OFF_DEGREES);
    if (off && !on) {
      slipHeldSeconds = 0f;
      soundConsumedForEpisode = false;
      active = false;
      return false;
    }
    if (on) {
      slipHeldSeconds += dt;
      active = slipHeldSeconds >= SLIP_HOLD_SECONDS;
    } else {
      // Hysteresis band: episode stays latched but does not accumulate further hold time.
      slipHeldSeconds = 0f;
    }

    if (!active || soundConsumedForEpisode) {
      return false;
    }
    soundConsumedForEpisode = true;
    if (cooldownSeconds > 0f) {
      return false;
    }
    cooldownSeconds = SOUND_COOLDOWN_SECONDS;
    return true;
  }

  /** Resets the detector when Stage 1 is suspended or left. */
  public void reset() {
    slipHeldSeconds = 0f;
    cooldownSeconds = 0f;
    soundConsumedForEpisode = false;
    active = false;
  }
}
