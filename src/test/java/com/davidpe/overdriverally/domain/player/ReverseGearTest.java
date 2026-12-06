package com.davidpe.overdriverally.domain.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** OVE-112: safe reverse selection, cancellation and never an inferred R from rebound. */
class ReverseGearTest {

  private static final float DT = DrivingTuning.SIMULATION_STEP_SECONDS;
  private static final DrivingActions BRAKE = new DrivingActions(0f, 1f, 0f, false);
  private static final DrivingActions THROTTLE = new DrivingActions(1f, 0f, 0f, false);

  private static void hold(ReverseGear gear, DrivingActions actions, float speed, float seconds) {
    int steps = Math.round(seconds / DT);
    for (int i = 0; i < steps; i++) {
      gear.update(actions, speed, DT);
    }
  }

  @Test
  void requiresTheFullSustainedRequestAtRest() {
    ReverseGear gear = new ReverseGear();
    hold(gear, BRAKE, 0f, DrivingTuning.REVERSE_ENGAGE_SECONDS - 0.02f);
    assertFalse(gear.engaged(), "R must not engage before 0.35 s");

    hold(gear, BRAKE, 0f, 0.03f);
    assertTrue(gear.engaged());
    assertEquals(ReverseGear.DriveMode.REVERSE, gear.mode());
  }

  @Test
  void requestRestartsIfTheControlIsReleasedOrSpeedIsNotAtRest() {
    ReverseGear gear = new ReverseGear();
    hold(gear, BRAKE, 0f, 0.20f);
    gear.update(DrivingActions.neutral(), 0f, DT);
    hold(gear, BRAKE, 0f, 0.20f);
    assertFalse(gear.engaged(), "a released request must restart from zero");

    hold(gear, BRAKE, -20f, 0.40f);
    assertFalse(gear.engaged(), "moving or collision rebound is not a rest request");
  }

  @Test
  void simultaneousThrottleAndBrakeNeverRequestsReverse() {
    ReverseGear gear = new ReverseGear();
    DrivingActions both = new DrivingActions(1f, 1f, 0f, false);
    hold(gear, both, 0f, 5f);
    assertFalse(gear.engaged());
  }

  @Test
  void handbrakeNeverRequestsReverseEvenCombinedWithBrake() {
    ReverseGear gear = new ReverseGear();
    hold(gear, new DrivingActions(0f, 1f, 0f, true), 0f, 5f);
    assertFalse(gear.engaged());
    hold(gear, new DrivingActions(0f, 0f, 0f, true), 0f, 5f);
    assertFalse(gear.engaged());
  }

  @Test
  void throttleBrakesOutOfReverseThenReleasesAfterTheTransition() {
    ReverseGear gear = engage();
    hold(gear, THROTTLE, -40f, 1f);
    assertTrue(gear.engaged(), "moving backward must be braked before forward is restored");

    hold(gear, THROTTLE, 0f, DrivingTuning.REVERSE_TO_FORWARD_SECONDS - 0.02f);
    assertTrue(gear.engaged());
    hold(gear, THROTTLE, 0f, 0.03f);
    assertFalse(gear.engaged());
    assertEquals(ReverseGear.DriveMode.FORWARD, gear.mode());
  }

  @Test
  void pauseCancellationKeepsTheGearButResetReturnsForward() {
    ReverseGear gear = engage();
    gear.cancelTransientRequests();
    assertTrue(gear.engaged(), "pause only discards temporary timers");
    gear.reset();
    assertFalse(gear.engaged());
    assertEquals(0f, gear.requestSeconds(), 0f);
    assertEquals(0f, gear.releaseSeconds(), 0f);
  }

  private static ReverseGear engage() {
    ReverseGear gear = new ReverseGear();
    hold(gear, BRAKE, 0f, DrivingTuning.REVERSE_ENGAGE_SECONDS + 0.02f);
    assertTrue(gear.engaged());
    return gear;
  }
}
