package com.davidpe.overdriverally.infrastructure.gdx.input;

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
