package com.davidpe.overdriverally.infrastructure.gdx.input;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.Input;
import org.junit.jupiter.api.Test;

/** Edge semantics of {@link GameInput}; no LibGDX context or native library is required. */
class GameInputTest {

  /** Simulated keyboard; tests flip keys between frames. */
  private static final class FakeKeys implements GameInput.KeyState {
    private final boolean[] down = new boolean[Input.Keys.MAX_KEYCODE + 1];
    private final boolean[] justPressed = new boolean[Input.Keys.MAX_KEYCODE + 1];

    void hold(int key) {
      down[key] = true;
    }

    void release(int key) {
      down[key] = false;
    }

    /** Press and release entirely between two frames; only the edge remains. */
    void tapBetweenFrames(int key) {
      justPressed[key] = true;
    }

    void clearEdges() {
      for (int i = 0; i < justPressed.length; i++) {
        justPressed[i] = false;
      }
    }

    @Override
    public boolean pressed(int key) {
      return down[key];
    }

    @Override
    public boolean justPressed(int key) {
      return justPressed[key];
    }
  }

  @Test
  void reportsExactlyOneActionPerPress() {
    FakeKeys keys = new FakeKeys();
    GameInput input = new GameInput(keys);

    keys.hold(GameInput.KEY_START);
    input.poll();
    assertTrue(input.justPressed(GameInput.KEY_START), "first frame down must fire");

    // Held key must not repeat on later frames.
    input.poll();
    assertFalse(input.justPressed(GameInput.KEY_START));
    input.poll();
    assertFalse(input.justPressed(GameInput.KEY_START));

    // Only a release + press again produces a new action.
    keys.release(GameInput.KEY_START);
    input.poll();
    assertFalse(input.justPressed(GameInput.KEY_START));
    keys.hold(GameInput.KEY_START);
    input.poll();
    assertTrue(input.justPressed(GameInput.KEY_START));
  }

  @Test
  void trainingRivalKeyFiresOncePerPressAndAcceptsQuickTaps() {
    FakeKeys keys = new FakeKeys();
    GameInput input = new GameInput(keys);

    keys.hold(GameInput.KEY_TRAINING_RIVAL);
    input.poll();
    assertTrue(input.justPressed(GameInput.KEY_TRAINING_RIVAL));
    input.poll();
    assertFalse(input.justPressed(GameInput.KEY_TRAINING_RIVAL));

    keys.release(GameInput.KEY_TRAINING_RIVAL);
    input.poll();
    keys.hold(GameInput.KEY_TRAINING_RIVAL);
    input.poll();
    assertTrue(input.justPressed(GameInput.KEY_TRAINING_RIVAL));

    keys.release(GameInput.KEY_TRAINING_RIVAL);
    input.poll();
    keys.tapBetweenFrames(GameInput.KEY_TRAINING_RIVAL);
    input.poll();
    assertTrue(input.justPressed(GameInput.KEY_TRAINING_RIVAL));
    keys.clearEdges();
    input.poll();
    assertFalse(input.justPressed(GameInput.KEY_TRAINING_RIVAL));
  }

  @Test
  void tracksStartAndExitKeysIndependently() {
    FakeKeys keys = new FakeKeys();
    GameInput input = new GameInput(keys);

    keys.hold(GameInput.KEY_EXIT);
    input.poll();
    assertTrue(input.justPressed(GameInput.KEY_EXIT));
    assertFalse(input.justPressed(GameInput.KEY_START));

    keys.hold(GameInput.KEY_START);
    input.poll();
    assertTrue(input.justPressed(GameInput.KEY_START), "held exit must not mask a new start press");
    assertFalse(input.justPressed(GameInput.KEY_EXIT), "exit already fired once");
  }

  @Test
  void hallOfFameShortcutIsAnEdgeAndNeverADrivingAction() {
    FakeKeys keys = new FakeKeys();
    GameInput input = new GameInput(keys);

    keys.hold(GameInput.KEY_HALL_OF_FAME);
    input.poll();
    assertTrue(input.justPressed(GameInput.KEY_HALL_OF_FAME), "H fires once on Welcome");
    assertEquals(0f, input.drivingActions().throttle(), "H is not a driving key");
    assertEquals(0f, input.drivingActions().brake());
    assertEquals(0f, input.drivingActions().steering());
    assertFalse(input.drivingActions().handbrake());

    input.poll();
    assertFalse(input.justPressed(GameInput.KEY_HALL_OF_FAME), "held H does not repeat");
  }

  @Test
  void menuInteractionReportsHeldAndEdgeNavigationKeys() {
    FakeKeys keys = new FakeKeys();
    GameInput input = new GameInput(keys);
    assertFalse(input.hasMenuInteraction());

    keys.hold(GameInput.KEY_DOWN);
    input.poll();
    assertTrue(input.hasMenuInteraction(), "held navigation counts as interaction");
    input.poll();
    assertTrue(input.hasMenuInteraction(), "held navigation keeps the attract interval restarted");

    keys.release(GameInput.KEY_DOWN);
    input.poll();
    assertFalse(input.hasMenuInteraction());
  }

  @Test
  void tapReleasedBetweenFramesStillCountsOnce() {
    FakeKeys keys = new FakeKeys();
    GameInput input = new GameInput(keys);

    keys.tapBetweenFrames(GameInput.KEY_START);
    input.poll();
    assertTrue(input.justPressed(GameInput.KEY_START));
    keys.clearEdges();

    input.poll();
    assertFalse(input.justPressed(GameInput.KEY_START));
  }

  @Test
  void noHeldKeyLeakageAcrossScreenReplacement() {
    FakeKeys keys = new FakeKeys();
    GameInput input = new GameInput(keys);

    // Screen A consumes a press...
    keys.hold(GameInput.KEY_EXIT);
    input.poll();
    assertTrue(input.justPressed(GameInput.KEY_EXIT));

    // ...transition resets input; key is still held on the new screen.
    input.reset();
    input.poll();
    assertFalse(input.justPressed(GameInput.KEY_EXIT), "held key must not leak across replacement");
    input.poll();
    assertFalse(input.justPressed(GameInput.KEY_EXIT));

    // Only after release may the key fire again on the new screen.
    keys.release(GameInput.KEY_EXIT);
    input.poll();
    assertFalse(input.justPressed(GameInput.KEY_EXIT));
    keys.hold(GameInput.KEY_EXIT);
    input.poll();
    assertTrue(input.justPressed(GameInput.KEY_EXIT));
  }

  @Test
  void resetClearsPendingEdge() {
    FakeKeys keys = new FakeKeys();
    GameInput input = new GameInput(keys);

    keys.hold(GameInput.KEY_START);
    input.poll();
    assertTrue(input.justPressed(GameInput.KEY_START));

    input.reset();
    // Without another poll, nothing pending survives the reset.
    assertFalse(input.justPressed(GameInput.KEY_START));
  }

  @Test
  void newPressOnReplacementScreenAfterResetStillCounts() {
    FakeKeys keys = new FakeKeys();
    GameInput input = new GameInput(keys);

    // Screen A triggered on exit key.
    keys.hold(GameInput.KEY_EXIT);
    input.poll();
    assertTrue(input.justPressed(GameInput.KEY_EXIT));

    input.reset();

    // Screen B in the same following frame: exit key released, a fresh start key pressed.
    keys.release(GameInput.KEY_EXIT);
    keys.hold(GameInput.KEY_START);
    input.poll();
    assertTrue(input.justPressed(GameInput.KEY_START), "only keys held across reset are blocked");
    assertFalse(input.justPressed(GameInput.KEY_EXIT));
  }



  // ---- OVE-12 Page Up / Page Down camera keys: edge, hold, release/repress, reset, no regression ----

  @Test
  void pageUpAndPageDownTrackedWithSameEdgeSemantics() {
    FakeKeys keys = new FakeKeys();
    GameInput input = new GameInput(keys);

    keys.hold(GameInput.KEY_CAMERA_ZOOM_OUT);
    input.poll();
    assertTrue(input.justPressed(GameInput.KEY_CAMERA_ZOOM_OUT), "Page Up first frame fires");
    assertFalse(input.justPressed(GameInput.KEY_CAMERA_ZOOM_IN));

    // hold: no repeat on later frames
    input.poll();
    assertFalse(input.justPressed(GameInput.KEY_CAMERA_ZOOM_OUT), "held Page Up changes once");

    // release + repress fires again
    keys.release(GameInput.KEY_CAMERA_ZOOM_OUT);
    input.poll();
    assertFalse(input.justPressed(GameInput.KEY_CAMERA_ZOOM_OUT));
    keys.hold(GameInput.KEY_CAMERA_ZOOM_OUT);
    input.poll();
    assertTrue(input.justPressed(GameInput.KEY_CAMERA_ZOOM_OUT), "release/repress fires again");

    // Page Down independent
    keys.hold(GameInput.KEY_CAMERA_ZOOM_IN);
    input.poll();
    assertTrue(input.justPressed(GameInput.KEY_CAMERA_ZOOM_IN), "Page Down independent");
  }

  @Test
  void pageUpKeyIsPageUpAndPageDownKeyIsPageDown() {
    assertEquals(Input.Keys.PAGE_UP, GameInput.KEY_CAMERA_ZOOM_OUT, "PAGE_UP aleja");
    assertEquals(Input.Keys.PAGE_DOWN, GameInput.KEY_CAMERA_ZOOM_IN, "PAGE_DOWN acerca");
  }

  @Test
  void heldCameraKeyDoesNotRepeatWithKeyRepeatEdges() {
    FakeKeys keys = new FakeKeys();
    GameInput input = new GameInput(keys);

    keys.hold(GameInput.KEY_CAMERA_ZOOM_OUT);
    input.poll();
    assertTrue(input.justPressed(GameInput.KEY_CAMERA_ZOOM_OUT));
    // LibGDX key-repeat edge while held must not produce a second action
    keys.tapBetweenFrames(GameInput.KEY_CAMERA_ZOOM_OUT);
    input.poll();
    assertFalse(input.justPressed(GameInput.KEY_CAMERA_ZOOM_OUT), "no repeat while held");
    keys.clearEdges();
  }

  @Test
  void cameraKeyBlockedAfterTransitionUntilReleased() {
    FakeKeys keys = new FakeKeys();
    GameInput input = new GameInput(keys);

    keys.hold(GameInput.KEY_CAMERA_ZOOM_OUT);
    input.poll();
    assertTrue(input.justPressed(GameInput.KEY_CAMERA_ZOOM_OUT));

    // screen transition resets; key still held -> blocked until released (no leak, no second change)
    input.reset();
    input.poll();
    assertFalse(input.justPressed(GameInput.KEY_CAMERA_ZOOM_OUT), "held across transition blocked");
    input.poll();
    assertFalse(input.justPressed(GameInput.KEY_CAMERA_ZOOM_OUT));

    keys.release(GameInput.KEY_CAMERA_ZOOM_OUT);
    input.poll();
    assertFalse(input.justPressed(GameInput.KEY_CAMERA_ZOOM_OUT));
    keys.hold(GameInput.KEY_CAMERA_ZOOM_OUT);
    input.poll();
    assertTrue(input.justPressed(GameInput.KEY_CAMERA_ZOOM_OUT), "fresh press after release counts");
  }

  @Test
  void pageDownBlockedAfterTransitionUntilReleased() {
    FakeKeys keys = new FakeKeys();
    GameInput input = new GameInput(keys);

    keys.hold(GameInput.KEY_CAMERA_ZOOM_IN);
    input.poll();
    input.reset();
    assertFalse(input.justPressed(GameInput.KEY_CAMERA_ZOOM_IN));
    input.poll();
    assertFalse(input.justPressed(GameInput.KEY_CAMERA_ZOOM_IN), "held Page Down blocked across transition");
  }

  @Test
  void bothCameraKeysSameFrameBothReported() {
    FakeKeys keys = new FakeKeys();
    GameInput input = new GameInput(keys);

    keys.hold(GameInput.KEY_CAMERA_ZOOM_OUT);
    keys.hold(GameInput.KEY_CAMERA_ZOOM_IN);
    input.poll();
    assertTrue(input.justPressed(GameInput.KEY_CAMERA_ZOOM_OUT), "Page Up edge reported");
    assertTrue(input.justPressed(GameInput.KEY_CAMERA_ZOOM_IN), "Page Down edge reported same frame");
    // deterministic no-change policy is applied by the consumer (CameraDistanceState)
  }

  @Test
  void cameraKeysDoNotRegressStartOrExit() {
    FakeKeys keys = new FakeKeys();
    GameInput input = new GameInput(keys);

    // Y/Esc still work and are not masked by held camera keys
    keys.hold(GameInput.KEY_CAMERA_ZOOM_OUT);
    keys.hold(GameInput.KEY_START);
    input.poll();
    assertTrue(input.justPressed(GameInput.KEY_START), "Y not masked by Page Up");
    assertTrue(input.justPressed(GameInput.KEY_CAMERA_ZOOM_OUT));

    keys.hold(GameInput.KEY_EXIT);
    input.poll();
    assertTrue(input.justPressed(GameInput.KEY_EXIT), "Esc still works");
    assertFalse(input.justPressed(GameInput.KEY_START), "start fired once");
  }

  @Test
  void noPhantomCameraPressWhenIdle() {
    FakeKeys keys = new FakeKeys();
    GameInput input = new GameInput(keys);
    input.poll();
    assertFalse(input.justPressed(GameInput.KEY_CAMERA_ZOOM_OUT));
    assertFalse(input.justPressed(GameInput.KEY_CAMERA_ZOOM_IN));
  }

  @Test
  void noPhantomPressWhenIdle() {
    FakeKeys keys = new FakeKeys();
    GameInput input = new GameInput(keys);

    input.poll();
    assertFalse(input.justPressed(GameInput.KEY_START));
    assertFalse(input.justPressed(GameInput.KEY_EXIT));
    assertFalse(input.isDown(GameInput.KEY_START));
    assertFalse(input.isDown(GameInput.KEY_EXIT));
  }
}
