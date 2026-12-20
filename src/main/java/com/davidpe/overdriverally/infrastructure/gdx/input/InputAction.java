package com.davidpe.overdriverally.infrastructure.gdx.input;

/**
 * Device-independent player actions understood by the rally screens (OVE-184/185).
 *
 * <p>The vocabulary maps the existing keyboard behaviour onto the same logical names a Joy-Con can
 * bind: the driving keys (W/S/SPACE and the stick) become held driving actions, the camera zoom and
 * the T stability toggle become edges, and Enter/Escape become the menu confirm/back edges. Keeping
 * the vocabulary here lets the keyboard and gamepad samples be merged without any screen reading a
 * physical device directly.
 *
 * <p>{@code ACCELERATE} and {@code CONFIRM} intentionally share a default button: they act in
 * different {@link ActionContext contexts} (driving vs menus) and the neutral gate after every
 * screen transition keeps a held confirm from accelerating (criterion 3).
 */
public enum InputAction {
  /** Held: throttle. From rest, the domain engages R exactly like the S/Down key. */
  ACCELERATE,

  /** Held: brake, and reverse once the domain's rest timer engages R. */
  BRAKE,

  /** Held: handbrake; drifts like the Space key and never requests R. */
  HANDBRAKE,

  /** Edge: one camera zoom-out level (Page Up). */
  CAMERA_ZOOM_OUT,

  /** Edge: one camera zoom-in level (Page Down). */
  CAMERA_ZOOM_IN,

  /** Edge: stability/traction toggle (T). */
  STABILITY_TOGGLE,

  /** Edge: confirm the focused menu row or save the initials (Enter). */
  CONFIRM,

  /** Edge: back/exit the current screen (Escape). */
  BACK
}
