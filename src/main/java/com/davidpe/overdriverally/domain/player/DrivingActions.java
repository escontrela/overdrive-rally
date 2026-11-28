package com.davidpe.overdriverally.domain.player;

/**
 * One immutable sample of the player's driving intent, independent of any device or screen.
 *
 * <p><b>OVE-15 contract.</b> Values are normalized on construction with a documented policy:
 * non-finite inputs (NaN / infinity) are <b>rejected</b>; finite inputs are <b>saturated</b> into
 * range. {@code throttle} and {@code brake} are {@code [0, 1]}, {@code steering} is {@code [-1, 1]}
 * (positive steers right), and {@code handbrake} is a held boolean. This type carries no
 * LibGDX/Gdx.input dependency: keyboard translation and priority rules belong to later issues.
 */
public record DrivingActions(float throttle, float brake, float steering, boolean handbrake) {

  /** All inputs neutral: no throttle, no brake, straight steering, no handbrake. */
  public static DrivingActions neutral() {
    return new DrivingActions(0f, 0f, 0f, false);
  }

  public DrivingActions {
    throttle = clampUnit(throttle, "throttle");
    brake = clampUnit(brake, "brake");
    steering = clampSignedUnit(steering, "steering");
  }

  /** Rejects non-finite input and saturates into {@code [0, 1]}. */
  private static float clampUnit(float value, String name) {
    if (!Float.isFinite(value)) {
      throw new IllegalArgumentException(name + " must be finite");
    }
    return Math.max(0f, Math.min(1f, value));
  }

  /** Rejects non-finite input and saturates into {@code [-1, 1]}. */
  private static float clampSignedUnit(float value, String name) {
    if (!Float.isFinite(value)) {
      throw new IllegalArgumentException(name + " must be finite");
    }
    return Math.max(-1f, Math.min(1f, value));
  }
}
