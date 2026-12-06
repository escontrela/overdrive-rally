package com.davidpe.overdriverally.domain.player;

import java.util.Objects;

/**
 * OVE-111 pure reverse-gear selection state machine.
 *
 * <p>The brake/reverse control (S/Down) first slows a forward-moving car to rest through the normal
 * service brake. Only after it has been held at rest for {@link
 * DrivingTuning#REVERSE_ENGAGE_SECONDS} does R engage. A negative longitudinal component produced by
 * a collision rebound is never interpreted as a reverse request.
 *
 * <p>Explicit safety rules:
 *
 * <ul>
 *   <li>Simultaneous throttle and brake brake the car and never request R.
 *   <li>The handbrake brakes in both directions and never requests R.
 *   <li>While R is engaged, the throttle brakes reverse motion to rest; after {@link
 *       DrivingTuning#REVERSE_TO_FORWARD_SECONDS} at rest it releases R so forward thrust can
 *       resume. The car never flips velocity in one step.
 *   <li>Releasing the controls coasts to rest in either direction without changing the selected
 *       gear.
 * </ul>
 *
 * <p>This class owns only discrete selection/timers. Astra owns the signed longitudinal
 * integration; renderers, audio and screens never drive it.
 */
public final class ReverseGear {

  /** Longitudinal demand derived from the current actions and selected gear. */
  public enum DriveMode {
    FORWARD,
    REVERSE
  }

  private boolean engaged;
  private float requestSeconds;
  private float releaseSeconds;

  /** Current selected mode; {@code REVERSE} means R is engaged. */
  public DriveMode mode() {
    return engaged ? DriveMode.REVERSE : DriveMode.FORWARD;
  }

  public boolean engaged() {
    return engaged;
  }

  /** Seconds the brake/reverse control has been held at rest, in {@code [0, 0.35)}. */
  public float requestSeconds() {
    return requestSeconds;
  }

  /** Seconds W/Up has been held at rest while R is engaged, in {@code [0, 0.20)}. */
  public float releaseSeconds() {
    return releaseSeconds;
  }

  /**
   * Updates the gear-selection state for one fixed step and returns the signed demand Astra must
   * integrate. {@code longitudinalSpeed} is the chassis-forward component before this step's
   * longitudinal integration; the transition rules use its sign and rest epsilon.
   */
  public DriveMode update(DrivingActions actions, float longitudinalSpeed, float dtSeconds) {
    Objects.requireNonNull(actions, "actions");
    if (!Float.isFinite(longitudinalSpeed) || !Float.isFinite(dtSeconds)) {
      throw new IllegalArgumentException("reverse inputs must be finite");
    }
    if (dtSeconds < 0f) {
      throw new IllegalArgumentException("dtSeconds must be non-negative");
    }
    if (dtSeconds == 0f) {
      return mode();
    }

    boolean throttle = actions.throttle() > 0f;
    boolean brake = actions.brake() > 0f;
    boolean handbrake = actions.handbrake();
    boolean simultaneous = throttle && brake;
    boolean atRest = Math.abs(longitudinalSpeed) <= DrivingTuning.REST_EPSILON;

    if (engaged) {
      requestSeconds = 0f;
      if (throttle && !brake && !handbrake && atRest) {
        releaseSeconds += dtSeconds;
        if (releaseSeconds >= DrivingTuning.REVERSE_TO_FORWARD_SECONDS) {
          engaged = false;
          releaseSeconds = 0f;
          return DriveMode.FORWARD;
        }
      } else {
        releaseSeconds = 0f;
      }
      return DriveMode.REVERSE;
    }

    releaseSeconds = 0f;
    if (brake && !throttle && !handbrake && !simultaneous && atRest) {
      requestSeconds += dtSeconds;
      if (requestSeconds >= DrivingTuning.REVERSE_ENGAGE_SECONDS) {
        engaged = true;
        requestSeconds = 0f;
        return DriveMode.REVERSE;
      }
    } else {
      requestSeconds = 0f;
    }
    return DriveMode.FORWARD;
  }

  /** Cancels a pending R request and any W-to-forward transition; keeps the selected gear. */
  public void cancelTransientRequests() {
    requestSeconds = 0f;
    releaseSeconds = 0f;
  }

  /** Full reset for a real session restart: forward gear, no pending request. */
  public void reset() {
    engaged = false;
    cancelTransientRequests();
  }
}
