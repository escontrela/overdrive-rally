package com.davidpe.overdriverally.infrastructure.gdx.screen;

/**
 * Transition requested by a screen; screens never replace themselves, the composition root applies
 * the change at the end of the frame.
 */
public enum ScreenTransitionRequest {

  /** Open the practice car/circuit selector before creating a session. */
  OPEN_PRACTICE_SETUP,

  /** Confirm the selector and enter free practice. */
  START_STAGE_ONE,
  EXIT_PRACTICE_SETUP,

  /** Welcome F1 -> video Settings. */
  OPEN_SETTINGS,

  /** Welcome menu/T -> Workshop (OVE-172), retaining the confirmed car selection. */
  OPEN_WORKSHOP,

  /** Workshop Esc/Back button -> Welcome; an unconfirmed explored tab changes nothing. */
  EXIT_WORKSHOP,

  /** Welcome menu/H -> Hall of Fame, retaining the last consulted circuit in memory. */
  OPEN_HALL_OF_FAME,

  /** Settings Esc/Back -> Welcome with a fresh attract interval. */
  EXIT_SETTINGS,

  /** Hall of Fame -> Welcome. */
  EXIT_HALL_OF_FAME,

  /** Initials were saved; reopen the table and re-arm the attract interval. */
  HALL_OF_FAME_ENTRY_SAVED,

  /** Exit key on Stage 1: capture an eligible completed lap and show the Training summary. */
  EXIT_STAGE_ONE,

  /** Continue from the frozen training report to the existing records flow. */
  EXIT_TRAINING_SUMMARY,
  OPEN_DUEL_SETUP, OPEN_DUEL_BRIEFING, CANCEL_DUEL_BRIEFING, START_DUEL, SHOW_DUEL_RESULT, EXIT_DUEL,
  OPEN_SIMPLE_RACE_SETUP, OPEN_RACE_BRIEFING, CANCEL_RACE_BRIEFING, START_QUALIFYING, START_SIMPLE_RACE, SHOW_SIMPLE_RACE_RESULT, EXIT_SIMPLE_RACE
}
