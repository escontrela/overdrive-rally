package com.davidpe.overdriverally.infrastructure.gdx.input;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import java.util.HashSet;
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
 */
public final class GameInput {

  /** Minimal keyboard state needed by the edge detector; simulated in tests. */
  public interface KeyState {

    /** True while the key is physically held this frame. */
    boolean pressed(int key);

    /** True when a key-down event occurred since the last frame. */
    boolean justPressed(int key);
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
  /** Stage 1 toggle for stability and traction assistance. */
  public static final int KEY_STABILITY_CONTROL_TOGGLE = Input.Keys.T;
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
      KEY_SETTINGS, KEY_HALL_OF_FAME, KEY_STABILITY_CONTROL_TOGGLE,
      KEY_UP, KEY_DOWN, KEY_LEFT, KEY_RIGHT, KEY_CONFIRM
  };

  private static final int[] DRIVING_KEYS = {
      KEY_ACCELERATE_W, KEY_ACCELERATE_UP,
      KEY_BRAKE_S, KEY_BRAKE_DOWN,
      KEY_STEER_LEFT_A, KEY_STEER_LEFT_ARROW,
      KEY_STEER_RIGHT_D, KEY_STEER_RIGHT_ARROW,
      KEY_HANDBRAKE,
  };

  private final KeyState keys;
  private final Set<Integer> down = new HashSet<>();
  private final Set<Integer> justPressed = new HashSet<>();
  private final Set<Integer> blockedUntilReleased = new HashSet<>();
  private final Set<Integer> drivingDown = new HashSet<>();
  private DrivingActions drivingActions = DrivingActions.neutral();
  private boolean drivingNeutralRequired;
  private boolean stabilityControlEnabled;

  /** Real keyboard backed by LibGDX; {@link #poll()} must run only after the context exists. */
  public GameInput() {
    this(new GdxKeyState());
  }

  /** Test seam with simulated keyboard state; no LibGDX context or native library is touched. */
  public GameInput(KeyState keys) {
    this.keys = keys;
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
    return !justPressed.isEmpty() || !down.isEmpty();
  }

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

  /** Clears edges and blocks currently held keys until released; called on screen replacement. */
  public void reset() {
    justPressed.clear();
    blockedUntilReleased.addAll(down);
    neutralizeDriving();
  }

  /**
   * OVE-16/OVE-23: explicit suspension (focus loss / pause). Releases driving actions and requires a
   * neutral sample of all held driving keys before they rearm. Unlike {@link #reset()}, it does not
   * block edge keys, so navigation keys (Esc/Y/zoom) keep priority during suspension.
   */
  public void suspend() {
    neutralizeDriving();
  }

  /** True while driving input is neutralized and awaiting a neutral sample. */
  public boolean neutralRequired() {
    return drivingNeutralRequired;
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
}
