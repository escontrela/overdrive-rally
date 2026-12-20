package com.davidpe.overdriverally.infrastructure.gdx.input;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.Input;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class JoyConInputTest {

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
    void hold(int key) { down[key] = true; }
    @Override public boolean pressed(int key) { return down[key]; }
    @Override public boolean justPressed(int key) { return false; }
  }

  @Test
  void onlyIndividualJoyConsCanBeSelectedAndIconWaitsForNeutral() {
    FakeSource source = new FakeSource();
    FakeDevice left = new FakeDevice("l-1", "Joy-Con (L)");
    FakeDevice pair = new FakeDevice("pair", "Nintendo Switch Combined Joy-Cons");
    source.devices.add(left);
    source.devices.add(pair);
    GameInput input = new GameInput(source, keyState());

    input.poll();
    assertFalse(input.selectDevice("pair"));
    assertTrue(input.selectDevice("l-1"));
    assertFalse(input.joyConStatus().visible(), "selection needs one neutral sample");
    input.poll();
    assertTrue(input.joyConStatus().visible());
    assertEquals(ControllerSide.LEFT, input.joyConStatus().side());

    input.reset();
    assertFalse(input.joyConStatus().visible(), "screen transitions hide the icon until neutral");
    input.poll();
    assertTrue(input.joyConStatus().visible());
  }

  @Test
  void mergesJoyConDrivingAndMenuEdgesWithoutKeyboardRegression() {
    FakeSource source = new FakeSource();
    FakeDevice left = new FakeDevice("l-1", "Joy-Con (L)");
    source.devices.add(left);
    GameInput input = new GameInput(source, keyState());
    input.poll();
    assertTrue(input.selectDevice("l-1"));
    input.poll(); // neutral gate

    left.buttons[0] = true; // mapping-derived A: accelerate / menu confirm by context
    input.poll();
    assertEquals(1f, input.drivingActions().throttle());
    assertTrue(input.justPressed(GameInput.KEY_CONFIRM));
    input.poll();
    assertFalse(input.justPressed(GameInput.KEY_CONFIRM), "held button does not repeat");

    left.buttons[0] = false;
    input.poll();
    left.buttons[4] = true; // mapping-derived Start: back
    input.poll();
    assertTrue(input.justPressed(GameInput.KEY_EXIT));
    assertEquals(0f, input.drivingActions().throttle());
  }

  @Test
  void stickUsesDeadZoneAndNeutralGateForNavigationAndDriving() {
    FakeSource source = new FakeSource();
    FakeDevice right = new FakeDevice("r-1", "Joy-Con (R)");
    source.devices.add(right);
    GameInput input = new GameInput(source, keyState());
    input.poll();
    assertTrue(input.selectDevice("r-1"));
    right.x = 1f;
    input.poll(); // held at selection does not leak
    assertEquals(0f, input.drivingActions().steering());
    right.x = 0f;
    input.poll(); // neutral sample rearms
    right.x = -1f;
    input.poll();
    assertEquals(-1f, input.drivingActions().steering());
    assertTrue(input.justPressed(GameInput.KEY_LEFT));
    assertEquals(Input.Keys.LEFT, GameInput.KEY_LEFT);
  }

  @Test
  void disconnectReleasesGasAndReconnectionWaitsForNeutral() {
    FakeSource source = new FakeSource();
    FakeDevice left = new FakeDevice("l-1", "Joy-Con (L)");
    source.devices.add(left);
    GameInput input = new GameInput(source, keyState());
    input.poll();
    assertTrue(input.selectDevice("l-1"));
    input.poll(); // neutral gate
    left.buttons[0] = true;
    input.poll();
    assertEquals(1f, input.drivingActions().throttle());

    source.devices.clear();
    input.poll();
    assertEquals(0f, input.drivingActions().throttle(), "disconnect releases gas immediately");
    assertFalse(input.joyConStatus().visible());

    FakeDevice reconnected = new FakeDevice("l-2", "Joy-Con (L)");
    source.devices.add(reconnected);
    reconnected.buttons[0] = true;
    input.poll();
    assertEquals(0f, input.drivingActions().throttle(), "held input cannot leak through reconnect");
    assertFalse(input.joyConStatus().visible());
    reconnected.buttons[0] = false;
    input.poll(); // full neutral sample
    assertTrue(input.joyConStatus().visible());
    reconnected.buttons[0] = true;
    input.poll();
    assertEquals(1f, input.drivingActions().throttle());
  }

  @Test
  void bindingConflictsAreCheckedOnlyInsideTheSameActionContext() {
    ActionBindings defaults = ActionBindings.genericDefaults();
    assertEquals(InputAction.BRAKE, defaults.conflictingAction(InputAction.ACCELERATE, 1));
    assertEquals(null, defaults.conflictingAction(InputAction.CONFIRM,
        defaults.buttonFor(InputAction.ACCELERATE)), "menu confirm may reuse the driving accelerator");
  }

  @Test
  void savedProfileRestoresOnlyOneSideAndNameMatch() {
    FakeSource source = new FakeSource();
    FakeDevice preferred = new FakeDevice("l-1", "Joy-Con (L)");
    FakeDevice other = new FakeDevice("l-2", "Nintendo Switch Joy-Con Left");
    source.devices.add(preferred);
    source.devices.add(other);
    GameInput input = new GameInput(source, keyState());
    input.applyControllerSettings(new ControllerSettings(ControllerSide.LEFT,
        ActionBindings.genericDefaults(), StickSettings.DEFAULTS, false, "Joy-Con (L)"));

    input.poll();

    assertEquals("l-1", input.selectedDevice().uniqueId());
    assertFalse(input.joyConStatus().visible(), "restored selection still requires a neutral sample");
  }

  @Test
  void bothSidesRequireExplicitChoiceWhenNoProfileWasSaved() {
    FakeSource source = new FakeSource();
    source.devices.add(new FakeDevice("l-1", "Joy-Con (L)"));
    source.devices.add(new FakeDevice("r-1", "Joy-Con (R)"));
    GameInput input = new GameInput(source, keyState());

    input.poll();

    assertEquals(null, input.selectedDevice(), "connected L/R devices are not adopted automatically");
    assertTrue(input.selectDevice("r-1"));
    input.poll();
    assertEquals(ControllerSide.RIGHT, input.selectedDevice().side());
  }

  @Test
  void unavailableControllerBackendLeavesKeyboardActionsUsable() {
    FakeKeys keys = new FakeKeys();
    GameInput input = new GameInput(null, keys);
    keys.hold(GameInput.KEY_CONFIRM);

    input.poll();

    assertFalse(input.controllerAvailable());
    assertTrue(input.justPressed(GameInput.KEY_CONFIRM));
  }

  private static GameInput.KeyState keyState() {
    return new GameInput.KeyState() {
      @Override public boolean pressed(int key) { return false; }
      @Override public boolean justPressed(int key) { return false; }
    };
  }
}
