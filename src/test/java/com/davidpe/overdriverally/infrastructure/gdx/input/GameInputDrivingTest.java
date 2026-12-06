package com.davidpe.overdriverally.infrastructure.gdx.input;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.Input;
import org.junit.jupiter.api.Test;

/**
 * OVE-16: held-key -> {@link com.davidpe.overdriverally.domain.player.DrivingActions} translation,
 * alias/priority rules and the neutralization/suspension gate. No LibGDX context or native library.
 */
class GameInputDrivingTest {

  /** Simulated keyboard with only held state; driving keys are held-only (no tap edges needed). */
  private static final class FakeKeys implements GameInput.KeyState {
    private final boolean[] down = new boolean[Input.Keys.MAX_KEYCODE + 1];

    void hold(int... keys) {
      for (int key : keys) {
        down[key] = true;
      }
    }

    void release(int... keys) {
      for (int key : keys) {
        down[key] = false;
      }
    }

    @Override
    public boolean pressed(int key) {
      return down[key];
    }

    @Override
    public boolean justPressed(int key) {
      return false;
    }
  }

  @Test
  void idleProducesNeutralActions() {
    GameInput input = new GameInput(new FakeKeys());
    input.poll();
    assertEquals(0f, input.drivingActions().throttle());
    assertEquals(0f, input.drivingActions().brake());
    assertEquals(0f, input.drivingActions().steering());
    assertFalse(input.drivingActions().handbrake());
  }

  @Test
  void eachAccelerateAliasProducesFullThrottleWithoutDoubling() {
    FakeKeys keys = new FakeKeys();
    GameInput input = new GameInput(keys);

    keys.hold(GameInput.KEY_ACCELERATE_W);
    input.poll();
    assertEquals(1f, input.drivingActions().throttle());

    keys.release(GameInput.KEY_ACCELERATE_W);
    keys.hold(GameInput.KEY_ACCELERATE_UP);
    input.poll();
    assertEquals(1f, input.drivingActions().throttle());

    keys.hold(GameInput.KEY_ACCELERATE_W); // both aliases: OR, intensity never doubled
    input.poll();
    assertEquals(1f, input.drivingActions().throttle());
  }

  @Test
  void eachBrakeAliasProducesFullBrakeWithoutDoubling() {
    FakeKeys keys = new FakeKeys();
    GameInput input = new GameInput(keys);

    keys.hold(GameInput.KEY_BRAKE_S);
    input.poll();
    assertEquals(1f, input.drivingActions().brake());

    keys.release(GameInput.KEY_BRAKE_S);
    keys.hold(GameInput.KEY_BRAKE_DOWN);
    input.poll();
    assertEquals(1f, input.drivingActions().brake());

    keys.hold(GameInput.KEY_BRAKE_S);
    input.poll();
    assertEquals(1f, input.drivingActions().brake());
  }

  @Test
  void steeringAliasesMapToSignedUnit() {
    FakeKeys keys = new FakeKeys();
    GameInput input = new GameInput(keys);

    keys.hold(GameInput.KEY_STEER_LEFT_A);
    input.poll();
    assertEquals(-1f, input.drivingActions().steering());

    keys.release(GameInput.KEY_STEER_LEFT_A);
    keys.hold(GameInput.KEY_STEER_LEFT_ARROW);
    input.poll();
    assertEquals(-1f, input.drivingActions().steering());

    keys.release(GameInput.KEY_STEER_LEFT_ARROW);
    keys.hold(GameInput.KEY_STEER_RIGHT_D);
    input.poll();
    assertEquals(1f, input.drivingActions().steering());

    keys.release(GameInput.KEY_STEER_RIGHT_D);
    keys.hold(GameInput.KEY_STEER_RIGHT_ARROW);
    input.poll();
    assertEquals(1f, input.drivingActions().steering());
  }

  @Test
  void oppositeSteeringKeysAreNeutral() {
    FakeKeys keys = new FakeKeys();
    GameInput input = new GameInput(keys);

    keys.hold(GameInput.KEY_STEER_LEFT_A, GameInput.KEY_STEER_RIGHT_D);
    input.poll();
    assertEquals(0f, input.drivingActions().steering());

    keys.release(GameInput.KEY_STEER_LEFT_A);
    keys.hold(GameInput.KEY_STEER_LEFT_ARROW); // A released, arrow-left + D still neutral
    input.poll();
    assertEquals(0f, input.drivingActions().steering());
  }

  @Test
  void sameSideAliasesDoNotDoubleIntensity() {
    FakeKeys keys = new FakeKeys();
    GameInput input = new GameInput(keys);

    keys.hold(GameInput.KEY_ACCELERATE_W, GameInput.KEY_ACCELERATE_UP);
    keys.hold(GameInput.KEY_STEER_LEFT_A, GameInput.KEY_STEER_LEFT_ARROW);
    input.poll();
    assertEquals(1f, input.drivingActions().throttle());
    assertEquals(-1f, input.drivingActions().steering());
  }

  @Test
  void throttleAndBrakeTogetherKeepBothFlagsForTheDomainPriorityRule() {
    FakeKeys keys = new FakeKeys();
    GameInput input = new GameInput(keys);

    keys.hold(GameInput.KEY_ACCELERATE_W, GameInput.KEY_BRAKE_S);
    input.poll();
    assertEquals(1f, input.drivingActions().throttle(),
        "the domain must see both held controls to refuse R engagement");
    assertEquals(1f, input.drivingActions().brake());
  }

  @Test
  void handbrakeCombinesWithBrake() {
    FakeKeys keys = new FakeKeys();
    GameInput input = new GameInput(keys);

    keys.hold(GameInput.KEY_HANDBRAKE);
    input.poll();
    assertTrue(input.drivingActions().handbrake());
    assertEquals(0f, input.drivingActions().throttle());

    keys.hold(GameInput.KEY_BRAKE_S);
    input.poll();
    assertTrue(input.drivingActions().handbrake());
    assertEquals(1f, input.drivingActions().brake());
  }

  @Test
  void heldKeysProduceSustainedActionsAndIsDown() {
    FakeKeys keys = new FakeKeys();
    GameInput input = new GameInput(keys);

    keys.hold(GameInput.KEY_ACCELERATE_W);
    input.poll();
    assertEquals(1f, input.drivingActions().throttle());
    assertTrue(input.isDown(GameInput.KEY_ACCELERATE_W));

    input.poll();
    assertEquals(1f, input.drivingActions().throttle(), "held throttle persists across frames");
    assertTrue(input.isDown(GameInput.KEY_ACCELERATE_W));
  }

  @Test
  void releaseReturnsToNeutral() {
    FakeKeys keys = new FakeKeys();
    GameInput input = new GameInput(keys);

    keys.hold(GameInput.KEY_ACCELERATE_W, GameInput.KEY_STEER_RIGHT_D);
    input.poll();
    assertEquals(1f, input.drivingActions().throttle());
    assertEquals(1f, input.drivingActions().steering());

    keys.release(GameInput.KEY_ACCELERATE_W, GameInput.KEY_STEER_RIGHT_D);
    input.poll();
    assertEquals(0f, input.drivingActions().throttle());
    assertEquals(0f, input.drivingActions().steering());
    assertFalse(input.isDown(GameInput.KEY_ACCELERATE_W));
  }

  @Test
  void resetNeutralizesHeldDrivingUntilNeutralSample() {
    FakeKeys keys = new FakeKeys();
    GameInput input = new GameInput(keys);

    keys.hold(GameInput.KEY_ACCELERATE_W);
    input.poll();
    assertEquals(1f, input.drivingActions().throttle());

    // screen transition/reset while W still held: driving neutralized, isDown suppressed
    input.reset();
    assertTrue(input.neutralRequired());
    input.poll();
    assertEquals(0f, input.drivingActions().throttle(), "held W suppressed after reset");
    assertFalse(input.isDown(GameInput.KEY_ACCELERATE_W));
    assertTrue(input.neutralRequired(), "still requires neutral sample while W held");

    // release -> neutral sample re-arms
    keys.release(GameInput.KEY_ACCELERATE_W);
    input.poll();
    assertFalse(input.neutralRequired(), "re-armed after neutral sample");
    assertEquals(0f, input.drivingActions().throttle());

    // fresh press now drives again
    keys.hold(GameInput.KEY_ACCELERATE_W);
    input.poll();
    assertEquals(1f, input.drivingActions().throttle());
  }

  @Test
  void suspendReleasesActionsAndRequiresNeutralSample() {
    FakeKeys keys = new FakeKeys();
    GameInput input = new GameInput(keys);

    keys.hold(GameInput.KEY_BRAKE_S, GameInput.KEY_STEER_LEFT_A);
    input.poll();
    assertEquals(1f, input.drivingActions().brake());
    assertEquals(-1f, input.drivingActions().steering());

    input.suspend();
    assertTrue(input.neutralRequired());
    // no poll yet: actions already released
    assertEquals(0f, input.drivingActions().brake());
    assertEquals(0f, input.drivingActions().steering());

    input.poll();
    assertEquals(0f, input.drivingActions().brake(), "still neutralized while held");

    keys.release(GameInput.KEY_BRAKE_S, GameInput.KEY_STEER_LEFT_A);
    input.poll();
    assertFalse(input.neutralRequired());
  }

  @Test
  void drivingKeysDoNotRegressStartExitOrZoom() {
    FakeKeys keys = new FakeKeys();
    GameInput input = new GameInput(keys);

    keys.hold(GameInput.KEY_ACCELERATE_W, GameInput.KEY_START);
    input.poll();
    assertTrue(input.justPressed(GameInput.KEY_START), "Y still fires while W held");
    assertEquals(1f, input.drivingActions().throttle());

    keys.release(GameInput.KEY_START);
    keys.hold(GameInput.KEY_CAMERA_ZOOM_OUT);
    input.poll();
    assertTrue(input.justPressed(GameInput.KEY_CAMERA_ZOOM_OUT), "Page Up still fires");
    assertEquals(1f, input.drivingActions().throttle());
  }

  @Test
  void drivingKeysAreHeldNotEdges() {
    FakeKeys keys = new FakeKeys();
    GameInput input = new GameInput(keys);

    keys.hold(GameInput.KEY_ACCELERATE_W);
    input.poll();
    assertFalse(input.justPressed(GameInput.KEY_ACCELERATE_W), "driving keys produce no edge");
    assertTrue(input.isDown(GameInput.KEY_ACCELERATE_W));
  }
}
