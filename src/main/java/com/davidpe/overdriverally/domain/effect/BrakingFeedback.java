package com.davidpe.overdriverally.domain.effect;

import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.player.DrivingTuning;

/** Detects a single, bounded feedback event for sustained service braking or a moving handbrake. */
public final class BrakingFeedback {

  /** Ignore brake effects below this speed so a stopped car cannot trigger them. */
  public static final float MIN_SPEED = 24f;
  /** Keyboard brake is binary today; retain room for analog controllers. */
  public static final float MIN_BRAKE = 0.75f;
  /** Service braking must be held this long before it is considered a strong braking episode. */
  public static final float SERVICE_BRAKE_HOLD_SECONDS = 0.42f;
  /** Prevent rapid stop/restart taps from retriggering the WAV. */
  public static final float SOUND_COOLDOWN_SECONDS = 0.35f;

  private static final float MAX_FRAME_SECONDS = DrivingTuning.MAX_FRAME_DELTA_SECONDS;

  private float brakeHeldSeconds;
  private float cooldownSeconds;
  private boolean soundConsumedForEpisode;
  private boolean active;

  /**
   * Advances the feedback detector. Returns true exactly once when a sound should be started.
   * Sustained service braking activates after its hold threshold; a moving handbrake activates
   * immediately. The held episode stays latched until all braking input is released.
   */
  public boolean update(DrivingActions actions, float speed, float deltaSeconds) {
    return update(actions, speed, deltaSeconds, false);
  }

  /**
   * OVE-111: while R is engaged the same S/Down input is the reverse accelerator, not a service
   * brake, so it must not trigger the forward brake sound or rubber episode. The handbrake remains
   * a real brake in both directions.
   */
  public boolean update(DrivingActions actions, float speed, float deltaSeconds,
      boolean reverseEngaged) {
    if (actions == null || !Float.isFinite(speed) || speed < 0f) {
      throw new IllegalArgumentException("Braking feedback requires valid actions and speed");
    }
    float dt = Float.isFinite(deltaSeconds) && deltaSeconds > 0f
        ? Math.min(deltaSeconds, MAX_FRAME_SECONDS) : 0f;
    cooldownSeconds = Math.max(0f, cooldownSeconds - dt);

    boolean serviceBrake = actions.brake() >= MIN_BRAKE && !reverseEngaged;
    boolean handbrake = actions.handbrake();
    if (!serviceBrake && !handbrake) {
      brakeHeldSeconds = 0f;
      soundConsumedForEpisode = false;
      active = false;
      return false;
    }

    if (speed <= MIN_SPEED) {
      active = false;
      brakeHeldSeconds = 0f;
      return false;
    }

    if (handbrake) {
      active = true;
    } else {
      brakeHeldSeconds += dt;
      active = brakeHeldSeconds >= SERVICE_BRAKE_HOLD_SECONDS;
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

  public boolean isActive() {
    return active;
  }

  /** Resets the detector when Stage 1 is suspended or left. */
  public void reset() {
    brakeHeldSeconds = 0f;
    cooldownSeconds = 0f;
    soundConsumedForEpisode = false;
    active = false;
  }
}
