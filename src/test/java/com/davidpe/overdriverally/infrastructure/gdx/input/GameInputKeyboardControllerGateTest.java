package com.davidpe.overdriverally.infrastructure.gdx.input;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.Input;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Keyboard regression tests for the OVE-184 gamepad integration: an unavailable backend, no
 * selected device or a disconnected device can never block keyboard gameplay actions or visuals,
 * while a selected Joy-Con held across a transition still gates until it rests neutral.
 *
 * <p>Reproduces the reported Practice regressions: {@code T} (stability/traction) and {@code G}
 * (ghost) are consumed by Stage 1 only while {@code !input.neutralRequired()}, so a permanently
 * pending controller gate used to kill both toggles — and freeze the trainer card, the slip
 * warning and the braking feedback — even with no controller plugged in.
 */
class GameInputKeyboardControllerGateTest {

  private static final class FakeDevice implements GamepadDevice {
    final String id;
    final String name;
    final boolean[] buttons = new boolean[8];
    float x;
    float y;

    FakeDevice(String id, String name) { this.id = id; this.name = name; }
    @Override public String uniqueId() { return id; }
    @Override public String name() { return name; }
    @Override public int buttonCount() { return buttons.length; }
    @Override public int axisCount() { return 2; }
    @Override public ControllerMappingView mapping() { return ControllerMappingView.unknown(); }
    @Override public boolean button(int index) { return buttons[index]; }
    @Override public float axis(int index) { return index == 0 ? x : y; }
  }

  private static final class FakeSource implements GamepadSource {
    final List<GamepadDevice> devices = new ArrayList<>();
    @Override public List<GamepadDevice> devices() { return List.copyOf(devices); }
  }

  private static final class FakeKeys implements GameInput.KeyState {
    private final boolean[] down = new boolean[Input.Keys.MAX_KEYCODE + 1];

    void hold(int... keys) {
      for (int key : keys) down[key] = true;
    }

    void release(int... keys) {
      for (int key : keys) down[key] = false;
    }

    @Override public boolean pressed(int key) { return down[key]; }
    @Override public boolean justPressed(int key) { return false; }
  }

  @Test
  void unselectedBackendNeverBlocksKeyboardTogglesOrDriving() {
    // Production shape after OverdriveRallyGame.create(): the backend is attached, no device is
    // selected (nothing plugged in or the player never chose one).
    FakeSource source = new FakeSource();
    FakeKeys keys = new FakeKeys();
    GameInput input = new GameInput(source, keys);

    input.poll();

    assertTrue(input.controllerAvailable());
    assertEquals(null, input.selectedDevice());
    assertFalse(input.neutralRequired(), "no selected device can never gate keyboard actions");

    // T as consumed by Stage 1: !neutralRequired() && justPressed(T).
    keys.hold(GameInput.KEY_STABILITY_CONTROL_TOGGLE);
    input.poll();
    assertTrue(input.justPressed(GameInput.KEY_STABILITY_CONTROL_TOGGLE), "T edge surfaces");
    assertTrue(!input.neutralRequired() && input.justPressed(GameInput.KEY_STABILITY_CONTROL_TOGGLE),
        "the Stage 1 stability gate accepts a keyboard T press");
    keys.release(GameInput.KEY_STABILITY_CONTROL_TOGGLE);

    // G as consumed by Stage 1.
    keys.hold(GameInput.KEY_PRACTICE_GHOST);
    input.poll();
    assertTrue(input.justPressed(GameInput.KEY_PRACTICE_GHOST), "G edge surfaces");
    assertTrue(!input.neutralRequired() && input.justPressed(GameInput.KEY_PRACTICE_GHOST),
        "the Stage 1 ghost gate accepts a keyboard G press");
    keys.release(GameInput.KEY_PRACTICE_GHOST);

    // Keyboard driving is unaffected too.
    keys.hold(GameInput.KEY_ACCELERATE_W);
    input.poll();
    assertEquals(1f, input.drivingActions().throttle());
  }

  @Test
  void disconnectedSelectionNeverBlocksKeyboardToggles() {
    FakeSource source = new FakeSource();
    FakeDevice left = new FakeDevice("l-1", "Joy-Con (L)");
    source.devices.add(left);
    FakeKeys keys = new FakeKeys();
    GameInput input = new GameInput(source, keys);
    input.poll();
    assertTrue(input.selectDevice("l-1"));
    input.poll(); // neutral sample rearms the selection

    source.devices.clear(); // the selected Joy-Con disconnects mid-game
    input.poll();

    assertFalse(input.joyConStatus().visible(), "disconnected selection hides the icon");
    assertFalse(input.neutralRequired(), "a disconnected device can never gate keyboard actions");

    keys.hold(GameInput.KEY_STABILITY_CONTROL_TOGGLE, GameInput.KEY_PRACTICE_GHOST);
    input.poll();
    assertTrue(!input.neutralRequired() && input.justPressed(GameInput.KEY_STABILITY_CONTROL_TOGGLE),
        "keyboard T works while the Joy-Con is disconnected");
    assertTrue(!input.neutralRequired() && input.justPressed(GameInput.KEY_PRACTICE_GHOST),
        "keyboard G works while the Joy-Con is disconnected");
    keys.release(GameInput.KEY_STABILITY_CONTROL_TOGGLE, GameInput.KEY_PRACTICE_GHOST);

    // Keyboard driving is unaffected while the gamepad side is gone.
    keys.hold(GameInput.KEY_ACCELERATE_W);
    input.poll();
    assertEquals(1f, input.drivingActions().throttle());
  }

  @Test
  void failedBackendKeepsKeyboardTogglesUsable() {
    FakeKeys keys = new FakeKeys();
    GameInput input = new GameInput(null, keys); // backend failure seam

    input.poll();

    assertFalse(input.controllerAvailable());
    assertFalse(input.neutralRequired(), "a failed backend can never gate keyboard actions");
    keys.hold(GameInput.KEY_STABILITY_CONTROL_TOGGLE, GameInput.KEY_PRACTICE_GHOST);
    input.poll();
    assertTrue(input.justPressed(GameInput.KEY_STABILITY_CONTROL_TOGGLE));
    assertTrue(input.justPressed(GameInput.KEY_PRACTICE_GHOST));
  }

  @Test
  void heldJoyConAcrossResetStillGatesUntilNeutral() {
    // The held-input transition protection must survive the fix: a selected, connected Joy-Con
    // held across a screen change keeps the combined gate pending until it rests neutral.
    FakeSource source = new FakeSource();
    FakeDevice left = new FakeDevice("l-1", "Joy-Con (L)");
    source.devices.add(left);
    FakeKeys keys = new FakeKeys();
    GameInput input = new GameInput(source, keys);
    input.poll();
    assertTrue(input.selectDevice("l-1"));
    input.poll(); // neutral sample rearms the selection

    left.buttons[0] = true; // hold accelerate on the Joy-Con across a screen transition
    input.reset();
    input.poll();

    assertTrue(input.neutralRequired(), "held Joy-Con keeps the gate pending after a transition");
    assertEquals(0f, input.drivingActions().throttle(), "held Joy-Con input cannot leak");

    left.buttons[0] = false;
    input.poll(); // full neutral sample
    assertFalse(input.neutralRequired(), "the gate clears once the Joy-Con rests neutral");

    left.buttons[0] = true;
    input.poll();
    assertEquals(1f, input.drivingActions().throttle(), "the Joy-Con drives again after neutral");
  }

  @Test
  void keyboardNeutralGateStillAppliesWithBackendAttached() {
    // The keyboard-side protection is unchanged when the backend exists but nothing is selected.
    FakeSource source = new FakeSource();
    FakeKeys keys = new FakeKeys();
    GameInput input = new GameInput(source, keys);

    keys.hold(GameInput.KEY_ACCELERATE_W);
    input.poll();
    assertEquals(1f, input.drivingActions().throttle());

    input.reset(); // screen replacement while W is still held
    assertTrue(input.neutralRequired());
    input.poll();
    assertEquals(0f, input.drivingActions().throttle(), "held W suppressed after reset");
    assertTrue(input.neutralRequired(), "still requires a neutral keyboard sample while W held");

    keys.release(GameInput.KEY_ACCELERATE_W);
    input.poll();
    assertFalse(input.neutralRequired(), "keyboard gate re-arms after the neutral sample");
  }
}
