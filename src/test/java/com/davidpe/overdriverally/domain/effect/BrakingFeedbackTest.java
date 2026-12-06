package com.davidpe.overdriverally.domain.effect;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.player.DrivingActions;
import org.junit.jupiter.api.Test;

class BrakingFeedbackTest {

  private static final DrivingActions BRAKE = new DrivingActions(0f, 1f, 0f, false);
  private static final DrivingActions HANDBRAKE = new DrivingActions(0f, 0f, 0f, true);
  private static final DrivingActions NEUTRAL = DrivingActions.neutral();

  @Test
  void sustainedBrakeTriggersOnceAndStaysActiveUntilRelease() {
    BrakingFeedback feedback = new BrakingFeedback();
    for (int frame = 0; frame < 4; frame++) {
      assertFalse(feedback.update(BRAKE, 100f, 0.1f));
      assertFalse(feedback.isActive());
    }
    assertTrue(feedback.update(BRAKE, 100f, 0.02f));
    assertTrue(feedback.isActive());
    for (int frame = 0; frame < 20; frame++) {
      assertFalse(feedback.update(BRAKE, 100f, 1f / 60f));
      assertTrue(feedback.isActive());
    }
    feedback.update(NEUTRAL, 100f, 1f / 60f);
    assertFalse(feedback.isActive());
  }

  @Test
  void shortBrakeAndStationaryBrakeDoNotTrigger() {
    BrakingFeedback feedback = new BrakingFeedback();
    assertFalse(feedback.update(BRAKE, 100f, 0.2f));
    assertFalse(feedback.update(NEUTRAL, 100f, 0.01f));
    for (int frame = 0; frame < 10; frame++) {
      assertFalse(feedback.update(BRAKE, 0f, 0.1f));
    }
    assertFalse(feedback.isActive());
  }

  @Test
  void handbrakeTriggersImmediatelyOnlyAboveMinimumSpeed() {
    BrakingFeedback stopped = new BrakingFeedback();
    assertFalse(stopped.update(HANDBRAKE, BrakingFeedback.MIN_SPEED, 1f / 60f));
    assertFalse(stopped.isActive());

    BrakingFeedback moving = new BrakingFeedback();
    assertTrue(moving.update(HANDBRAKE, BrakingFeedback.MIN_SPEED + 1f, 1f / 60f));
    assertTrue(moving.isActive());
  }

  @Test
  void cooldownSuppressesRapidNewEpisodesButReleaseRearmsDetector() {
    BrakingFeedback feedback = new BrakingFeedback();
    assertTrue(feedback.update(HANDBRAKE, 100f, 1f / 60f));
    feedback.update(NEUTRAL, 100f, 0.1f);
    assertFalse(feedback.update(HANDBRAKE, 100f, 1f / 60f));
    for (int frame = 0; frame < 4; frame++) feedback.update(NEUTRAL, 100f, 0.1f);
    assertTrue(feedback.update(HANDBRAKE, 100f, 1f / 60f));
  }

  @Test
  void reverseThrustDoesNotTriggerTheForwardBrakeCueButHandbrakeStillDoes() {
    BrakingFeedback reverse = new BrakingFeedback();
    for (int frame = 0; frame < 30; frame++) {
      assertFalse(reverse.update(BRAKE, 80f, 0.1f, true));
      assertFalse(reverse.isActive());
    }

    BrakingFeedback reverseHandbrake = new BrakingFeedback();
    assertTrue(reverseHandbrake.update(HANDBRAKE, 80f, 1f / 60f, true));
    assertTrue(reverseHandbrake.isActive());
  }

  @Test
  void resetClearsActiveEpisodeAndCooldown() {
    BrakingFeedback feedback = new BrakingFeedback();
    assertTrue(feedback.update(HANDBRAKE, 100f, 1f / 60f));
    feedback.reset();
    assertFalse(feedback.isActive());
    assertTrue(feedback.update(HANDBRAKE, 100f, 1f / 60f));
  }

  @Test
  void rejectsMissingActionsOrInvalidSpeed() {
    BrakingFeedback feedback = new BrakingFeedback();
    assertThrows(IllegalArgumentException.class, () -> feedback.update(null, 10f, 0.1f));
    assertThrows(IllegalArgumentException.class, () -> feedback.update(BRAKE, Float.NaN, 0.1f));
    assertThrows(IllegalArgumentException.class, () -> feedback.update(BRAKE, -1f, 0.1f));
  }
}
