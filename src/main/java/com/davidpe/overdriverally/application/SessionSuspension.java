package com.davidpe.overdriverally.application;

import java.util.Objects;

/**
 * OVE-23 suspension coordinator: tracks the two independent suspension reasons — window focus loss
 * and lifecycle pause — and fires a single suspend action when the game becomes suspended, so a
 * {@code focusGained} never resumes while still paused (and vice-versa). When the game resumes it
 * flags the next frame's delta to be discarded, so the time spent suspended is never simulated.
 */
public final class SessionSuspension {

  /** Side-effects of entering suspension: neutralize input and empty the session accumulator. */
  @FunctionalInterface
  public interface SuspendAction {
    void suspend();
  }

  private final SuspendAction suspendAction;
  private boolean focusLost;
  private boolean paused;
  private boolean discardNextDelta;

  public SessionSuspension(SuspendAction suspendAction) {
    this.suspendAction = Objects.requireNonNull(suspendAction, "suspendAction");
  }

  public boolean isFocusLost() { return focusLost; }
  public boolean isPaused() { return paused; }
  public boolean isSuspended() { return focusLost || paused; }

  /** Window focus lost: suspends unless already suspended. */
  public void focusLost() {
    boolean was = isSuspended();
    focusLost = true;
    after(was);
  }

  /** Window focus gained: resumes only if not also paused. */
  public void focusGained() {
    boolean was = isSuspended();
    focusLost = false;
    after(was);
  }

  /** Lifecycle pause: suspends unless already suspended. */
  public void pause() {
    boolean was = isSuspended();
    paused = true;
    after(was);
  }

  /** Lifecycle resume: resumes only if not also focus-lost. */
  public void resume() {
    boolean was = isSuspended();
    paused = false;
    after(was);
  }

  /** True once right after a resume; the caller discards that frame's delta and clears the flag. */
  public boolean discardNextDelta() {
    return discardNextDelta;
  }

  /** Consumes the discard flag (call after discarding the delta). */
  public void clearDiscardNextDelta() {
    discardNextDelta = false;
  }

  private void after(boolean wasSuspended) {
    boolean nowSuspended = isSuspended();
    if (!wasSuspended && nowSuspended) {
      discardNextDelta = false; // re-suspended before the resume delta was consumed
      suspendAction.suspend();
    } else if (wasSuspended && !nowSuspended) {
      discardNextDelta = true; // the next frame's delta spans the suspended time
    }
  }
}
