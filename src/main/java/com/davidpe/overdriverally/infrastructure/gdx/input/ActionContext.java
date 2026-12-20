package com.davidpe.overdriverally.infrastructure.gdx.input;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * Screen context that decides which rally actions must stay on distinct physical buttons
 * (adapted from Cosmic Aces for OVE-184/186).
 *
 * <p>A button can be reused by actions that never act in the same context: the menu confirm and
 * the driving accelerator may share a button because no menu and no driving frame are active at
 * the same time, and the neutral gate after a transition keeps a held confirm from leaking into
 * driving. Inside one context, two incompatible actions sharing a button would execute together
 * from a single press, so Settings rejects that combination.
 */
public enum ActionContext {

  /** Stage 1 driving actions consumed together while racing. */
  DRIVING(EnumSet.of(InputAction.ACCELERATE, InputAction.BRAKE, InputAction.HANDBRAKE,
      InputAction.CAMERA_ZOOM_OUT, InputAction.CAMERA_ZOOM_IN, InputAction.STABILITY_TOGGLE,
      InputAction.BACK)),

  /** Welcome, Settings, Controls, Workshop and Hall of Fame navigation. */
  MENU(EnumSet.of(InputAction.CONFIRM, InputAction.BACK));

  private final Set<InputAction> actions;

  ActionContext(Set<InputAction> actions) {
    this.actions = Collections.unmodifiableSet(actions);
  }

  public Set<InputAction> actions() {
    return actions;
  }

  public boolean contains(InputAction action) {
    return actions.contains(action);
  }
}
