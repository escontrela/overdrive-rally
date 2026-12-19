package com.davidpe.overdriverally.infrastructure.gdx.input;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import org.junit.jupiter.api.Test;

/** OVE-172 pointer contract: one sampled position and one click edge per press, blocked across
 * a screen reset while held, with the keyboard-only seam keeping a neutral pointer. */
class GameInputMouseTest {

  @Test
  void clickEdgesOncePerPressAndDoesNotRepeatWhileHeld() {
    ScriptedMouse mouse = new ScriptedMouse();
    GameInput input = new GameInput(keys(), mouse);

    input.poll();
    assertFalse(input.mouseJustClicked());
    assertFalse(input.hasMenuInteraction());

    mouse.press(120, 240);
    input.poll();
    assertTrue(input.mouseJustClicked());
    assertTrue(input.mouseDown());
    assertEquals(120, input.mouseX());
    assertEquals(240, input.mouseY());
    assertTrue(input.hasMenuInteraction());

    input.poll();
    assertFalse(input.mouseJustClicked(), "holding must not repeat the click edge");

    mouse.release();
    input.poll();
    assertFalse(input.mouseJustClicked());
    assertFalse(input.mouseDown());

    mouse.press(121, 241);
    input.poll();
    assertTrue(input.mouseJustClicked(), "a fresh press after release clicks again");
  }

  @Test
  void heldClickAcrossResetStaysBlockedUntilReleased() {
    ScriptedMouse mouse = new ScriptedMouse();
    GameInput input = new GameInput(keys(), mouse);

    mouse.press(10, 10);
    input.poll();
    assertTrue(input.mouseJustClicked());

    input.reset();
    input.poll();
    assertFalse(input.mouseJustClicked(), "the press that crossed the transition cannot leak");

    mouse.release();
    input.poll();
    mouse.press(11, 11);
    input.poll();
    assertTrue(input.mouseJustClicked());
  }

  @Test
  void keyboardOnlySeamReportsNeutralPointer() {
    GameInput input = new GameInput(keys());
    input.poll();

    assertEquals(0, input.mouseX());
    assertEquals(0, input.mouseY());
    assertFalse(input.mouseJustClicked());
    assertFalse(input.mouseDown());
  }

  private static GameInput.KeyState keys() {
    return new GameInput.KeyState() {
      @Override public boolean pressed(int key) { return false; }
      @Override public boolean justPressed(int key) { return false; }
    };
  }

  private static final class ScriptedMouse implements GameInput.MouseState {
    private final Set<Integer> held = new java.util.HashSet<>();
    private int x;
    private int y;

    void press(int x, int y) {
      this.x = x;
      this.y = y;
      held.add(GameInput.BUTTON_LEFT);
    }

    void release() { held.clear(); }

    @Override public int x() { return x; }
    @Override public int y() { return y; }
    @Override public boolean pressed(int button) { return held.contains(button); }
    @Override public boolean justPressed(int button) { return false; }
  }
}
