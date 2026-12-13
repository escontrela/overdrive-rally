package com.davidpe.overdriverally.infrastructure.gdx;

/**
 * OVE-12 single mutable in-memory session state for the world-camera {@link CameraDistance}.
 *
 * <p>Exactly one instance is owned by the composition root ({@code ScreenFactory}) and injected
 * into every {@code Stage1Screen} created during the session. Settings supplies its initial value
 * when a new Stage 1 entry is created; Page Up/Page Down then mutate this session state and the
 * screen saves the new level through the Settings boundary so both stay synchronized (OVE-148).
 * Persistence itself belongs to that boundary, never to this mutable state object.
 *
 * <p>Not thread-safe; LibGDX drives it from the render thread.
 */
public final class CameraDistanceState {

  private CameraDistance current;

  /** Session state starting at {@link CameraDistance#DEFAULT} (Cercana). */
  public CameraDistanceState() {
    this(CameraDistance.DEFAULT);
  }

  /** Session state starting at the given level; {@code null} restores {@link CameraDistance#DEFAULT}. */
  public CameraDistanceState(CameraDistance initial) {
    this.current = initial != null ? initial : CameraDistance.DEFAULT;
  }

  /** Current level this session; never {@code null}. */
  public CameraDistance current() {
    return current;
  }

  /** Starts a new Stage 1 session at {@code level}; null safely falls back to the default. */
  public void resetTo(CameraDistance level) {
    current = level != null ? level : CameraDistance.DEFAULT;
  }

  /** Page Up: aleja un nivel; sin wrap; returns the new current level. */
  public CameraDistance zoomOut() {
    current = current.zoomOut();
    return current;
  }

  /** Page Down: acerca un nivel; sin wrap; returns the new current level. */
  public CameraDistance zoomIn() {
    current = current.zoomIn();
    return current;
  }

  /**
   * Applies one deterministic camera step for a single input frame.
   *
   * <p>Edge-triggered: callers pass rising-edge (just-pressed) flags, not held state; a held key
   * changes once until released and re-pressed. Bounded: no wrap. At most one change per call.
   *
   * <p><b>Deterministic policy when both keys coincide in the same frame:</b> if
   * {@code zoomOutPressed} (Page Up) and {@code zoomInPressed} (Page Down) are both true in the
   * same frame, <b>no change is applied</b>; neither key wins and two changes never occur. When
   * only one is pressed, that single action is applied. Order of arguments is irrelevant to the
   * outcome. (Linear OVE-12 leaves the PO open; this documents the chosen technical policy.)
   *
   * @param zoomOutPressed Page Up rising edge this frame (aleja)
   * @param zoomInPressed Page Down rising edge this frame (acerca)
   * @return the current level after applying the policy
   */
  public CameraDistance applyInput(boolean zoomOutPressed, boolean zoomInPressed) {
    if (zoomOutPressed && zoomInPressed) {
      return current; // deterministic tie-break: cancel; never two changes
    }
    if (zoomOutPressed) {
      return zoomOut();
    }
    if (zoomInPressed) {
      return zoomIn();
    }
    return current;
  }
}
