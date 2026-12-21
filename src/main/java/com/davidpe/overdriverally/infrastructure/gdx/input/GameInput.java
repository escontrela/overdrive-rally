package com.davidpe.overdriverally.infrastructure.gdx.input;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Shared per-frame keyboard edge detector and driving translator for every screen.
 *
 * <p>OVE-6 tracks {@link Input.Keys#Y} (start) and {@link Input.Keys#ESCAPE} (exit); OVE-12 adds
 * {@link Input.Keys#PAGE_UP} (camera zoom out, aleja) and {@link Input.Keys#PAGE_DOWN} (camera
 * zoom in, acerca). OVE-32 adds the Settings navigation keys and OVE-117 adds H as a Welcome-only
 * Hall of Fame shortcut. {@link #poll()} runs once per frame from the composition root; screens only
 * read the snapshot and never touch a physical device. Only Stage 1 consumes the camera keys;
 * Welcome and Hall of Fame never change camera selection. Stage 1 additionally persists every
 * effective change through the Settings boundary (OVE-148), keeping Settings and gameplay in sync.
 *
 * <p>A key produces <b>exactly one action per press</b>: it must be released before it can fire
 * again, and LibGDX key repeat is not a new press. {@link #reset()} on screen replacement clears
 * any pending edge and marks every currently held tracked key as blocked until it is released, so
 * a key held across a transition cannot leak into the replacement screen, while a genuinely new
 * press on the replacement screen still counts.
 *
 * <p><b>OVE-16: driving actions.</b> The held driving keys (W/UP accelerate, S/DOWN brake, A/LEFT
 * and D/RIGHT steer, SPACE handbrake) are translated once per frame into an immutable
 * {@link DrivingActions} snapshot ({@link #drivingActions()}); T toggles the stability/traction
 * mode consumed by Stage 1. Inputs are separate from any physics effect.
 * Alias keys combine by OR without doubling intensity; simultaneous left+right is neutral;
 * throttle+brake keeps both flags for the domain, which brakes and never engages R; handbrake and
 * brake combine. Screens
 * read the snapshot and never read hardware or key codes. Driving keys are held-only (no edge), and
 * a neutralization gate suppresses both the held state ({@link #isDown(int)}) and the actions after
 * {@link #reset()} or {@link #suspend()} until a neutral sample is observed.
 *
 * <p><b>OVE-184: individual Joy-Con.</b> After the LibGDX context exists,
 * {@link #initializeControllers()} attaches the gdx-controllers backend through
 * {@link ControllerInput}; a native failure is recorded and the keyboard/mouse keep working. The
 * single per-frame {@link #poll()} then also samples the explicitly selected Joy-Con and merges it
 * with the keyboard: the stick edges and the confirm/back/camera/T actions surface through the same
 * {@code KEY_*} edge queries the screens already use, and the driving sample ORs the gamepad's
 * digital directions and held buttons into {@link #drivingActions()} without ever summing intensity
 * (criterion 2). The gamepad keeps its own neutral gate, so a held button, a noisy stick, a
 * reconnection, a screen change or a focus change never leaks into the new context (criterion 5);
 * {@link #neutralRequired()} reports the combined gate, and icon state queries use
 * {@link #joyConStatus()}. The gamepad side of that combined gate only applies while an individual
 * Joy-Con is explicitly selected <b>and</b> connected: an unavailable backend, no selection or a
 * disconnected device can never block keyboard gameplay actions or visuals. No listener is
 * registered anywhere: replacing screens cannot accumulate callbacks.
 */
public final class GameInput {

  /** Minimal keyboard state needed by the edge detector; simulated in tests. */
  public interface KeyState {

    /** True while the key is physically held this frame. */
    boolean pressed(int key);

    /** True when a key-down event occurred since the last frame. */
    boolean justPressed(int key);
  }

  /** Minimal pointer state needed by mouse-aware screens (Workshop); simulated in tests. */
  public interface MouseState {

    /** Pointer X in raw screen pixels. */
    int x();

    /** Pointer Y in raw screen pixels. */
    int y();

    /** True while the button is physically held this frame. */
    boolean pressed(int button);

    /** True when a button-down event occurred since the last frame. */
    boolean justPressed(int button);
  }

  /** Keys screens react to. */
  public static final int KEY_START = Input.Keys.Y;
  public static final int KEY_EXIT = Input.Keys.ESCAPE;

  /** OVE-12: Page Up aleja un nivel de cámara; sólo Stage 1 consume la acción. */
  public static final int KEY_CAMERA_ZOOM_OUT = Input.Keys.PAGE_UP;
  /** OVE-12: Page Down acerca un nivel de cámara; sólo Stage 1 consume la acción. */
  public static final int KEY_CAMERA_ZOOM_IN = Input.Keys.PAGE_DOWN;
  /** OVE-32: opens Settings from Welcome without changing Y's start action. */
  public static final int KEY_SETTINGS = Input.Keys.F1;
  /** OVE-117: direct Hall of Fame shortcut, consumed only by Welcome. */
  public static final int KEY_HALL_OF_FAME = Input.Keys.H;
  /** OVE-172: direct Workshop shortcut, consumed only by Welcome (same key as the Stage 1 T toggle). */
  public static final int KEY_WORKSHOP = Input.Keys.T;
  /** Primary pointer button used by mouse-aware screens. */
  public static final int BUTTON_LEFT = Input.Buttons.LEFT;
  /** Stage 1 toggle for stability and traction assistance. */
  public static final int KEY_STABILITY_CONTROL_TOGGLE = Input.Keys.T;
  public static final int KEY_PRACTICE_GHOST = Input.Keys.G;
  /** OVE-195: toggle the optional training rival in Practice Track. */
  public static final int KEY_TRAINING_RIVAL = Input.Keys.R;
  public static final int KEY_UP = Input.Keys.UP;
  public static final int KEY_DOWN = Input.Keys.DOWN;
  public static final int KEY_LEFT = Input.Keys.LEFT;
  public static final int KEY_RIGHT = Input.Keys.RIGHT;
  public static final int KEY_CONFIRM = Input.Keys.ENTER;

  /** OVE-16: accelerate (held) — W or arrow up. */
  public static final int KEY_ACCELERATE_W = Input.Keys.W;
  public static final int KEY_ACCELERATE_UP = Input.Keys.UP;
  /** OVE-16: brake (held) — S or arrow down. */
  public static final int KEY_BRAKE_S = Input.Keys.S;
  public static final int KEY_BRAKE_DOWN = Input.Keys.DOWN;
  /** OVE-16: steer left (held) — A or arrow left. */
  public static final int KEY_STEER_LEFT_A = Input.Keys.A;
  public static final int KEY_STEER_LEFT_ARROW = Input.Keys.LEFT;
  /** OVE-16: steer right (held) — D or arrow right. */
  public static final int KEY_STEER_RIGHT_D = Input.Keys.D;
  public static final int KEY_STEER_RIGHT_ARROW = Input.Keys.RIGHT;
  /** OVE-16: handbrake (held). */
  public static final int KEY_HANDBRAKE = Input.Keys.SPACE;

  private static final int[] TRACKED_KEYS = {
      KEY_START, KEY_EXIT, KEY_CAMERA_ZOOM_OUT, KEY_CAMERA_ZOOM_IN,
      KEY_SETTINGS, KEY_HALL_OF_FAME, KEY_WORKSHOP, KEY_STABILITY_CONTROL_TOGGLE,
      KEY_UP, KEY_DOWN, KEY_LEFT, KEY_RIGHT, KEY_CONFIRM, KEY_PRACTICE_GHOST, KEY_TRAINING_RIVAL
  };

  private static final int[] DRIVING_KEYS = {
      KEY_ACCELERATE_W, KEY_ACCELERATE_UP,
      KEY_BRAKE_S, KEY_BRAKE_DOWN,
      KEY_STEER_LEFT_A, KEY_STEER_LEFT_ARROW,
      KEY_STEER_RIGHT_D, KEY_STEER_RIGHT_ARROW,
      KEY_HANDBRAKE,
  };

  private static final MouseState NO_MOUSE = new MouseState() {
    @Override public int x() { return 0; }
    @Override public int y() { return 0; }
    @Override public boolean pressed(int button) { return false; }
    @Override public boolean justPressed(int button) { return false; }
  };

  private final KeyState keys;
  private final MouseState mouse;
  private final Set<Integer> down = new HashSet<>();
  private final Set<Integer> justPressed = new HashSet<>();
  private final Set<Integer> blockedUntilReleased = new HashSet<>();
  private final Set<Integer> drivingDown = new HashSet<>();
  private DrivingActions drivingActions = DrivingActions.neutral();
  private boolean drivingNeutralRequired;
  private boolean stabilityControlEnabled;
  private int mouseX;
  private int mouseY;
  private boolean mouseDown;
  private boolean mouseJustClicked;
  private boolean mouseBlockedUntilReleased;

  /**
   * OVE-184: optional gamepad side of the shared sample. Null until
   * {@link #initializeControllers()} succeeds (production) or after a backend failure; a source
   * supplied through a test seam marks it initialized from the start.
   */
  private ControllerInput controllers;
  private boolean controllersInitialized;
  private String controllerError;
  private ActionSnapshot controllerActions = ActionSnapshot.EMPTY;
  private ControllerSide preferredProfile = ControllerSide.UNKNOWN;
  private String preferredDeviceName = "";
  private boolean profileRestoreAttempted;

  /** Real keyboard and pointer backed by LibGDX; {@link #poll()} needs the context to exist. */
  public GameInput() {
    this(new GdxKeyState(), new GdxMouseState());
  }

  /** Test seam with simulated keyboard state and no pointer. */
  public GameInput(KeyState keys) {
    this(keys, NO_MOUSE);
  }

  /** Test seam with simulated keyboard and pointer state; no LibGDX context is touched. */
  public GameInput(KeyState keys, MouseState mouse) {
    this.keys = keys;
    this.mouse = mouse != null ? mouse : NO_MOUSE;
  }

  /**
   * OVE-184 test seam with a simulated gamepad source: the controller side is wired from the start
   * and no native library is touched. A null source behaves like a backend failure (keyboard only).
   */
  public GameInput(GamepadSource source, KeyState keys) {
    this(keys);
    attachSource(source);
  }

  /** OVE-184 test seam with a simulated gamepad source and pointer state. */
  public GameInput(GamepadSource source, KeyState keys, MouseState mouse) {
    this(keys, mouse);
    attachSource(source);
  }

  private void attachSource(GamepadSource source) {
    if (source == null) {
      controllersInitialized = true;
      controllerError = "backend no disponible";
      return;
    }
    controllers = new ControllerInput(source);
    controllersInitialized = true;
  }

  /** Reads keyboard state once and recomputes this frame's edges and driving actions. */
  public void poll() {
    Set<Integer> nowDown = new HashSet<>();
    for (int key : TRACKED_KEYS) {
      if (keys.pressed(key) || keys.justPressed(key)) {
        nowDown.add(key);
      }
    }
    justPressed.clear();
    for (int key : nowDown) {
      if (!down.contains(key) && !blockedUntilReleased.contains(key)) {
        justPressed.add(key);
      }
    }
    blockedUntilReleased.removeIf(key -> !nowDown.contains(key));
    down.clear();
    down.addAll(nowDown);

    // OVE-172: one sampled pointer position and one click edge per frame, with the same
    // held-across-a-transition blocking as the keys.
    mouseX = mouse.x();
    mouseY = mouse.y();
    boolean nowMouseDown = mouse.pressed(BUTTON_LEFT) || mouse.justPressed(BUTTON_LEFT);
    mouseJustClicked = nowMouseDown && !mouseDown && !mouseBlockedUntilReleased;
    if (!nowMouseDown) {
      mouseBlockedUntilReleased = false;
    }
    mouseDown = nowMouseDown;

    drivingDown.clear();
    if (drivingNeutralRequired) {
      if (!anyDrivingKeyPressed()) {
        drivingNeutralRequired = false;
      }
      drivingActions = DrivingActions.neutral().withStabilityControl(stabilityControlEnabled);
    } else {
      for (int key : DRIVING_KEYS) {
        if (keys.pressed(key)) {
          drivingDown.add(key);
        }
      }
      drivingActions = translate(drivingDown).withStabilityControl(stabilityControlEnabled);
    }
    pollControllers();
  }

  /**
   * OVE-184: samples the selected Joy-Con once and merges it into this frame's keyboard state.
   * The controller's own neutral gate already suppresses held buttons and noisy sticks after a
   * reset, selection, reconnection, screen change or focus change, so the merged keyboard edges
   * and the driving sample stay safe without any per-screen logic.
   */
  private void pollControllers() {
    controllerActions = ActionSnapshot.EMPTY;
    if (controllers == null) {
      return;
    }
    try {
      ControllerSnapshot frame = controllers.poll();
      if (restorePersistedProfile(frame)) {
        frame = controllers.lastSnapshot();
      }
      controllerActions = frame.actions(controllers.bindings());
    } catch (RuntimeException | LinkageError failure) {
      disableControllers(failure);
      controllerActions = ActionSnapshot.EMPTY;
    }
    mergeControllerEdges();
    mergeControllerDriving();
  }

  /**
   * Surfaces the gamepad's logical edges through the same {@code KEY_*} queries the screens
   * already read, so menus, the initials editor and Stage 1 consume one merged sample and never
   * touch a device. Only fresh edges are synthesized: the neutral gate in {@link ControllerInput}
   * already suppresses anything held across a transition.
   */
  private void mergeControllerEdges() {
    if (controllerActions.justPressed(InputAction.CONFIRM)) {
      justPressed.add(KEY_CONFIRM);
    }
    if (controllerActions.justPressed(InputAction.BACK)) {
      justPressed.add(KEY_EXIT);
    }
    if (controllerActions.justPressed(InputAction.CAMERA_ZOOM_OUT)) {
      justPressed.add(KEY_CAMERA_ZOOM_OUT);
    }
    if (controllerActions.justPressed(InputAction.CAMERA_ZOOM_IN)) {
      justPressed.add(KEY_CAMERA_ZOOM_IN);
    }
    if (controllerActions.justPressed(InputAction.STABILITY_TOGGLE)) {
      // Same T edge as the keyboard: Stage 1 toggles stability, Welcome opens the Garage.
      justPressed.add(KEY_STABILITY_CONTROL_TOGGLE);
    }
    if (controllerActions.stickJustPressed().up()) {
      justPressed.add(KEY_UP);
    }
    if (controllerActions.stickJustPressed().down()) {
      justPressed.add(KEY_DOWN);
    }
    if (controllerActions.stickJustPressed().left()) {
      justPressed.add(KEY_LEFT);
    }
    if (controllerActions.stickJustPressed().right()) {
      justPressed.add(KEY_RIGHT);
    }
  }

  /**
   * ORs the gamepad's held driving buttons and digital stick directions into the driving sample.
   * No intensity is ever summed: the stick's left+right is neutral exactly like the keyboard's
   * A+D, throttle+brake keeps both flags for the domain's braking priority, and steering stays a
   * digital -1/0/+1 request so the domain's progressive steering is untouched.
   */
  private void mergeControllerDriving() {
    boolean throttle = drivingActions.throttle() > 0f
        || controllerActions.held(InputAction.ACCELERATE);
    boolean brake = drivingActions.brake() > 0f || controllerActions.held(InputAction.BRAKE);
    boolean handbrake = drivingActions.handbrake()
        || controllerActions.held(InputAction.HANDBRAKE);
    boolean steerLeft = drivingActions.steering() < 0f || controllerActions.stick().left();
    boolean steerRight = drivingActions.steering() > 0f || controllerActions.stick().right();
    float steering = (steerRight ? 1f : 0f) - (steerLeft ? 1f : 0f);
    drivingActions = new DrivingActions(throttle ? 1f : 0f, brake ? 1f : 0f, steering,
        handbrake, stabilityControlEnabled);
  }

  /** True exactly once per press, on the first frame the key is seen down. */
  public boolean justPressed(int key) {
    return justPressed.contains(key);
  }

  /** True while the key is held this frame (edge keys and driving keys). */
  public boolean isDown(int key) {
    return down.contains(key) || drivingDown.contains(key);
  }

  /**
   * True while any menu/navigation key is held or was pressed this frame. The attract loop uses
   * this to restart its full interval while the player is interacting with a rest screen.
   */
  public boolean hasMenuInteraction() {
    return !justPressed.isEmpty() || !down.isEmpty() || mouseJustClicked;
  }

  /** Pointer X in raw screen pixels from this frame's single poll. */
  public int mouseX() { return mouseX; }

  /** Pointer Y in raw screen pixels from this frame's single poll. */
  public int mouseY() { return mouseY; }

  /** True exactly once per left-button press, on the first frame it is seen down. */
  public boolean mouseJustClicked() { return mouseJustClicked; }

  /** True while the left button is held this frame. */
  public boolean mouseDown() { return mouseDown; }

  /**
   * OVE-16: the immutable driving snapshot for this frame, translated from the held keys. Neutral
   * while a {@link #reset()}/{@link #suspend()} neutralization is awaiting a neutral sample.
   */
  public DrivingActions drivingActions() {
    return drivingActions;
  }

  /** Whether Stage 1's calmer traction/stability handling is active. */
  public boolean stabilityControlEnabled() {
    return stabilityControlEnabled;
  }

  /** Toggles the mode and updates this frame's driving snapshot before physics advances. */
  public void toggleStabilityControl() {
    stabilityControlEnabled = !stabilityControlEnabled;
    drivingActions = drivingActions.withStabilityControl(stabilityControlEnabled);
  }

  // ------------------------------------------------------------------ OVE-184 gamepad API

  /**
   * Initializes the real gamepad backend once, after the LibGDX context exists. A native linkage
   * failure is recorded and the game continues with keyboard/mouse instead of aborting the launch;
   * test seams that supplied a simulated source (or no source) are already initialized.
   */
  public void initializeControllers() {
    if (controllersInitialized) {
      return;
    }
    controllersInitialized = true;
    try {
      controllers = new ControllerInput(new GdxGamepadSource());
      controllerError = null;
    } catch (RuntimeException | LinkageError failure) {
      disableControllers(failure);
    }
  }

  /** True while the gamepad backend is available (never after a recorded failure). */
  public boolean controllerAvailable() {
    return controllers != null;
  }

  /** Null while the backend is available; a description of the failure otherwise. */
  public String controllerError() {
    return controllerError;
  }

  /** Connected devices for the settings UI; empty when the backend is unavailable. */
  public List<DeviceView> devices() {
    return controllers == null ? List.of() : controllers.devices();
  }

  /** Presentation view of the explicit selection, or null (also while disconnected). */
  public DeviceView selectedDevice() {
    return controllers == null ? null : controllers.lastSnapshot().selected();
  }

  /**
   * Selects one connected device explicitly. Combined pairs and unknown ids are rejected without
   * changing the current selection.
   */
  public boolean selectDevice(String uniqueId) {
    if (controllers == null) {
      return false;
    }
    try {
      boolean selected = controllers.select(uniqueId);
      if (selected) {
        // An explicit choice always wins over the saved profile.
        profileRestoreAttempted = true;
        DeviceView chosen = controllers.lastSnapshot().selected();
        if (chosen != null) {
          preferredProfile = chosen.side();
          preferredDeviceName = chosen.name();
        }
      }
      return selected;
    } catch (RuntimeException | LinkageError failure) {
      disableControllers(failure);
      return false;
    }
  }

  /** Drops the explicit selection; a later poll may restore the saved profile once. */
  public void clearSelection() {
    if (controllers != null) {
      controllers.clearSelection();
      preferredProfile = ControllerSide.UNKNOWN;
      preferredDeviceName = "";
      profileRestoreAttempted = true;
    }
  }

  /** First physical button edge of the selected device this frame, or -1 (binding capture). */
  public int firstJustPressedButton() {
    if (controllers == null) {
      return -1;
    }
    int first = -1;
    for (Integer button : controllers.lastSnapshot().justPressedButtons()) {
      if (button != null && (first < 0 || button < first)) {
        first = button;
      }
    }
    return first;
  }

  /** Raw selected-device snapshot for diagnostics; empty when the backend is unavailable. */
  public ControllerSnapshot controllerSnapshot() {
    return controllers == null ? ControllerSnapshot.empty() : controllers.lastSnapshot();
  }

  /** Physical button count of the selected connected Joy-Con, or zero. */
  public int selectedButtonCount() {
    return controllers == null ? 0 : controllers.selectedButtonCount();
  }

  /**
   * Applies persisted controller settings (OVE-186). Custom bindings replace the mapping-derived
   * defaults; otherwise the adapter clears them and derives new defaults from the selected device.
   * Stick rules always apply. Both paths reset edge detection and require a neutral sample.
   */
  public void applyControllerSettings(ControllerSettings settings) {
    Objects.requireNonNull(settings, "settings");
    preferredProfile = settings.profile();
    preferredDeviceName = settings.deviceName();
    if (controllers == null) {
      return;
    }
    try {
      controllers.setStickSettings(settings.stickSettings());
      if (settings.bindingsCustomised()) {
        controllers.setBindings(settings.bindings());
      } else {
        controllers.clearBindings();
      }
      // Restore the saved logical profile only when nothing is selected yet.
      profileRestoreAttempted = controllers.selectedUniqueId() != null;
    } catch (RuntimeException | LinkageError failure) {
      disableControllers(failure);
    }
  }

  public ActionBindings bindings() {
    return controllers == null ? ActionBindings.genericDefaults() : controllers.bindings();
  }

  public void setBindings(ActionBindings bindings) {
    if (controllers != null) {
      controllers.setBindings(bindings);
    }
  }

  public StickSettings stickSettings() {
    return controllers == null ? StickSettings.DEFAULTS : controllers.stickSettings();
  }

  public void setStickSettings(StickSettings settings) {
    if (controllers != null) {
      controllers.setStickSettings(settings);
    }
  }

  /**
   * Presentation state of the active-controller icon (criterion 6). Visible only when a device is
   * explicitly selected, connected, the backend is healthy and the Joy-Con has passed its neutral
   * gate; hidden with no selection, while disconnected or waiting for neutral, and after a backend
   * failure. It never depends on the last input gesture: using the keyboard while the Joy-Con stays
   * active does not hide it.
   */
  public JoyConStatus joyConStatus() {
    if (controllers == null) {
      return JoyConStatus.HIDDEN;
    }
    DeviceView selected = controllers.lastSnapshot().selected();
    if (selected == null || !selected.connected() || !selected.individualJoyCon()
        || controllers.neutralRequired()) {
      return JoyConStatus.HIDDEN;
    }
    return new JoyConStatus(true, selected.side());
  }

  /** Icon-ready summary of the selected controller. */
  public record JoyConStatus(boolean visible, ControllerSide side) {
    public static final JoyConStatus HIDDEN = new JoyConStatus(false, ControllerSide.UNKNOWN);
  }

  /**
   * Restores a persisted left/right profile once, and only when exactly one individual Joy-Con of
   * that side is connected. A combined pair, a different side or an ambiguous set is never adopted;
   * after this attempt the player must choose explicitly. This keeps the adapter's no-auto-adoption
   * rule while making the saved selection survive a restart.
   */
  private boolean restorePersistedProfile(ControllerSnapshot frame) {
    if (profileRestoreAttempted || preferredProfile == ControllerSide.UNKNOWN
        || controllers == null || controllers.selectedUniqueId() != null) {
      return false;
    }
    if (frame.devices().isEmpty()) {
      return false;
    }
    DeviceView match = null;
    for (DeviceView device : frame.devices()) {
      if (!device.individualJoyCon() || device.side() != preferredProfile) {
        continue;
      }
      if (!preferredDeviceName.isBlank()
          && !device.name().strip().equalsIgnoreCase(preferredDeviceName.strip())) {
        continue;
      }
      if (match != null) {
        // Two possible devices are ambiguous: wait for an explicit selection.
        profileRestoreAttempted = true;
        return false;
      }
      match = device;
    }
    if (match == null) {
      // Keep waiting for the saved side; never adopt a different or combined device.
      return false;
    }
    profileRestoreAttempted = true;
    return controllers.select(match.uniqueId());
  }

  private static String describe(Throwable failure) {
    String message = failure.getMessage();
    return message == null || message.isBlank()
        ? failure.getClass().getSimpleName()
        : failure.getClass().getSimpleName() + ": " + message;
  }

  private void disableControllers(Throwable failure) {
    controllers = null;
    controllerError = describe(failure);
    controllerActions = ActionSnapshot.EMPTY;
    if (Gdx.app != null) {
      Gdx.app.error("GameInput",
          "No se pudo inicializar el soporte de mandos; se conserva el teclado.", failure);
    }
  }

  /** Clears edges and blocks currently held keys until released; called on screen replacement. */
  public void reset() {
    justPressed.clear();
    blockedUntilReleased.addAll(down);
    mouseJustClicked = false;
    if (mouseDown) {
      mouseBlockedUntilReleased = true;
    }
    neutralizeDriving();
    resetControllers();
  }

  /**
   * OVE-16/OVE-23: explicit suspension (focus loss / pause). Releases driving actions and requires a
   * neutral sample of all held driving keys before they rearm. Unlike {@link #reset()}, it does not
   * block edge keys, so navigation keys (Esc/Y/zoom) keep priority during suspension. OVE-184: the
   * gamepad is reset too, so regaining focus requires one neutral Joy-Con sample before it acts
   * again (criterion 5).
   */
  public void suspend() {
    neutralizeDriving();
    resetControllers();
  }

  /**
   * True while driving input is neutralized and awaiting a neutral sample. The keyboard gate is
   * armed by {@link #reset()}/{@link #suspend()} and clears on a neutral keyboard sample; the
   * gamepad gate only participates while an individual Joy-Con is explicitly selected and
   * connected, so an unavailable backend, an absent selection or a disconnected device can never
   * block keyboard gameplay actions or visuals.
   */
  public boolean neutralRequired() {
    return drivingNeutralRequired || controllerNeutralRequired();
  }

  private boolean controllerNeutralRequired() {
    if (controllers == null) {
      return false;
    }
    DeviceView selected = controllers.lastSnapshot().selected();
    return selected != null && selected.connected() && controllers.neutralRequired();
  }

  /** OVE-184: drops every gamepad edge and requires a neutral sample before it acts again. */
  private void resetControllers() {
    if (controllers != null) {
      controllers.reset();
      controllerActions = ActionSnapshot.EMPTY;
    }
  }

  private void neutralizeDriving() {
    drivingNeutralRequired = true;
    drivingDown.clear();
    drivingActions = DrivingActions.neutral().withStabilityControl(stabilityControlEnabled);
  }

  private boolean anyDrivingKeyPressed() {
    for (int key : DRIVING_KEYS) {
      if (keys.pressed(key)) {
        return true;
      }
    }
    return false;
  }

  /** Translates the held driving keys into an immutable {@link DrivingActions} sample. */
  private static DrivingActions translate(Set<Integer> held) {
    boolean throttle = held.contains(KEY_ACCELERATE_W) || held.contains(KEY_ACCELERATE_UP);
    boolean brake = held.contains(KEY_BRAKE_S) || held.contains(KEY_BRAKE_DOWN);
    boolean left = held.contains(KEY_STEER_LEFT_A) || held.contains(KEY_STEER_LEFT_ARROW);
    boolean right = held.contains(KEY_STEER_RIGHT_D) || held.contains(KEY_STEER_RIGHT_ARROW);
    boolean handbrake = held.contains(KEY_HANDBRAKE);
    // OVE-111: keep both held flags so the domain can distinguish "brake only" from simultaneous
    // W+S. Astra already gives brake priority and never requests R while both are held.
    float steering = (right ? 1f : 0f) - (left ? 1f : 0f);
    return new DrivingActions(throttle ? 1f : 0f, brake ? 1f : 0f, steering, handbrake);
  }

  /** The only adapter touching {@link Gdx}. */
  private static final class GdxKeyState implements KeyState {
    @Override
    public boolean pressed(int key) {
      return Gdx.input != null && Gdx.input.isKeyPressed(key);
    }

    @Override
    public boolean justPressed(int key) {
      return Gdx.input != null && Gdx.input.isKeyJustPressed(key);
    }
  }

  /** Pointer side of the only {@link Gdx}-touching adapter. */
  private static final class GdxMouseState implements MouseState {
    @Override
    public int x() {
      return Gdx.input != null ? Gdx.input.getX() : 0;
    }

    @Override
    public int y() {
      return Gdx.input != null ? Gdx.input.getY() : 0;
    }

    @Override
    public boolean pressed(int button) {
      return Gdx.input != null && Gdx.input.isButtonPressed(button);
    }

    @Override
    public boolean justPressed(int button) {
      return Gdx.input != null && Gdx.input.isButtonJustPressed(button);
    }
  }
}
