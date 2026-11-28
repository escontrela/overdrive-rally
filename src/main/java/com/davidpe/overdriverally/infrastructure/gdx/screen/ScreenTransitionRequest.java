package com.davidpe.overdriverally.infrastructure.gdx.screen;

/**
 * Transition requested by a screen; screens never replace themselves, the composition root applies
 * the change at the end of the frame.
 */
public enum ScreenTransitionRequest {

  /** Start key on Welcome or Hall of Fame: open Stage 1. */
  START_STAGE_ONE,

  /** Welcome F1 -> video Settings. */
  OPEN_SETTINGS,

  /** Settings Esc/Back -> Welcome with a fresh attract interval. */
  EXIT_SETTINGS,

  /** Exit key on Stage 1: leave Stage 1. Creates no race results and no records.
   * OVE-7 returns to Hall of Fame with a complete fresh attract interval. */
  EXIT_STAGE_ONE
}
