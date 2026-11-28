package com.davidpe.overdriverally.infrastructure.gdx.input;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import java.util.HashSet;
import java.util.Set;

/**
 * Shared per-frame keyboard edge detector for every screen.
 *
 * <p>OVE-6 tracks {@link Input.Keys#Y} (start) and {@link Input.Keys#ESCAPE} (exit); OVE-12 adds
 * {@link Input.Keys#PAGE_UP} (camera zoom out, aleja) and {@link Input.Keys#PAGE_DOWN} (camera
 * zoom in, acerca). OVE-32 adds the Settings navigation keys. {@link #poll()} runs once per frame from the composition root; screens only
 * read the snapshot and never touch a physical device. Only Stage 1 consumes the camera keys;
 * Welcome and Hall of Fame never change camera selection.
 *
 * <p>A key produces <b>exactly one action per press</b>: it must be released before it can fire
 * again, and LibGDX key repeat is not a new press. {@link #reset()} on screen replacement clears
 * any pending edge and marks every currently held tracked key as blocked until it is released, so
 * a key held across a transition cannot leak into the replacement screen, while a genuinely new
 * press on the replacement screen still counts.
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
  public static final int KEY_UP = Input.Keys.UP;
  public static final int KEY_DOWN = Input.Keys.DOWN;
  public static final int KEY_CONFIRM = Input.Keys.ENTER;

  private static final int[] TRACKED_KEYS = {
      KEY_START, KEY_EXIT, KEY_CAMERA_ZOOM_OUT, KEY_CAMERA_ZOOM_IN,
      KEY_SETTINGS, KEY_UP, KEY_DOWN, KEY_CONFIRM
  };

  private final KeyState keys;
  private final Set<Integer> down = new HashSet<>();
  private final Set<Integer> justPressed = new HashSet<>();
  private final Set<Integer> blockedUntilReleased = new HashSet<>();

  /** Real keyboard backed by LibGDX; {@link #poll()} must run only after the context exists. */
  public GameInput() {
    this(new GdxKeyState());
  }

  /** Test seam with simulated keyboard state; no LibGDX context or native library is touched. */
  public GameInput(KeyState keys) {
    this.keys = keys;
  }

  /** Reads keyboard state once and recomputes this frame's edges. */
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
  }

  /** True exactly once per press, on the first frame the key is seen down. */
  public boolean justPressed(int key) {
    return justPressed.contains(key);
  }

  /** True while the key is held this frame. */
  public boolean isDown(int key) {
    return down.contains(key);
  }

  /** Clears edges and blocks currently held keys until released; called on screen replacement. */
  public void reset() {
    justPressed.clear();
    blockedUntilReleased.addAll(down);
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
