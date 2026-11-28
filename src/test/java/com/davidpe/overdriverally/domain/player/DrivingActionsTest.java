package com.davidpe.overdriverally.domain.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Pure JUnit tests for the immutable {@link DrivingActions} contract (no GL). */
class DrivingActionsTest {

  @Test
  void neutralIsAllZeroAndNoHandbrake() {
    DrivingActions neutral = DrivingActions.neutral();
    assertEquals(0f, neutral.throttle());
    assertEquals(0f, neutral.brake());
    assertEquals(0f, neutral.steering());
    assertFalse(neutral.handbrake());
  }

  @Test
  void preservesInRangeValues() {
    DrivingActions actions = new DrivingActions(0.3f, 0.7f, -0.5f, true);
    assertEquals(0.3f, actions.throttle());
    assertEquals(0.7f, actions.brake());
    assertEquals(-0.5f, actions.steering());
    assertTrue(actions.handbrake());
  }

  @Test
  void saturatesOutOfRangeFiniteInputs() {
    DrivingActions actions = new DrivingActions(2f, -1f, 5f, false);
    assertEquals(1f, actions.throttle());
    assertEquals(0f, actions.brake());
    assertEquals(1f, actions.steering());
    assertFalse(actions.handbrake());

    DrivingActions left = new DrivingActions(0f, 0f, -9f, false);
    assertEquals(-1f, left.steering());
  }

  @Test
  void rejectsNonFiniteInputs() {
    assertThrows(IllegalArgumentException.class, () -> new DrivingActions(Float.NaN, 0f, 0f, false));
    assertThrows(IllegalArgumentException.class,
        () -> new DrivingActions(0f, Float.POSITIVE_INFINITY, 0f, false));
    assertThrows(IllegalArgumentException.class,
        () -> new DrivingActions(0f, 0f, Float.NEGATIVE_INFINITY, false));
  }

  @Test
  void isImmutableValueType() {
    DrivingActions a = new DrivingActions(0.2f, 0.4f, 0.6f, true);
    DrivingActions b = new DrivingActions(0.2f, 0.4f, 0.6f, true);
    assertEquals(a, b);
    assertEquals(a.hashCode(), b.hashCode());
  }
}
