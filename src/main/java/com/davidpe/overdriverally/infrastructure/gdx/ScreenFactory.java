package com.davidpe.overdriverally.infrastructure.gdx;

import com.badlogic.gdx.Screen;
import com.davidpe.overdriverally.infrastructure.gdx.screen.InitialScreen;

/** Creates application screens. */
public final class ScreenFactory {
  public Screen createInitialScreen() {
    return new InitialScreen();
  }
}
