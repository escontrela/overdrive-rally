package com.davidpe.overdriverally.application;

import com.badlogic.gdx.Game;
import com.badlogic.gdx.Screen;
import com.davidpe.overdriverally.infrastructure.gdx.ScreenFactory;

/** LibGDX composition root; owns the active screen lifecycle. */
public final class OverdriveRallyGame extends Game {
  private final ScreenFactory screenFactory = new ScreenFactory();

  @Override
  public void create() {
    setScreen(screenFactory.createInitialScreen());
  }

  @Override
  public void dispose() {
    Screen activeScreen = getScreen();
    super.dispose();
    if (activeScreen != null) activeScreen.dispose();
  }
}
