package com.davidpe.overdriverally.infrastructure.gdx;

import com.badlogic.gdx.Screen;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.screen.HallOfFameScreen;
import com.davidpe.overdriverally.infrastructure.gdx.screen.ScreenTransitionHandler;
import com.davidpe.overdriverally.infrastructure.gdx.screen.Stage1Screen;
import com.davidpe.overdriverally.infrastructure.gdx.screen.WelcomeScreen;

/** Creates application screens, wiring each to the shared input and transition handler. */
public class ScreenFactory {

  private final GameInput input;
  private final ScreenTransitionHandler transitions;

  public ScreenFactory(GameInput input, ScreenTransitionHandler transitions) {
    this.input = input;
    this.transitions = transitions;
  }

  /** Startup and attract rest screen. */
  public Screen createWelcomeScreen() {
    return new WelcomeScreen(input, transitions);
  }

  /** Empty placeholder Stage 1. */
  public Screen createStage1Screen() {
    return new Stage1Screen(input, transitions);
  }

  /** Empty Hall of Fame. */
  public Screen createHallOfFameScreen() {
    return new HallOfFameScreen(input, transitions);
  }
}
