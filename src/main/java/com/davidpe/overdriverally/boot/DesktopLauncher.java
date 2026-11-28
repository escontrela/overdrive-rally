package com.davidpe.overdriverally.boot;

import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3WindowAdapter;
import com.davidpe.overdriverally.application.OverdriveRallyGame;

/** Desktop entry point for Overdrive Rally. */
public final class DesktopLauncher {
  private DesktopLauncher() {}

  public static void main(String[] args) {
    OverdriveRallyGame game = new OverdriveRallyGame();
    Lwjgl3ApplicationConfiguration config = DesktopConfiguration.getInstance().createConfiguration(
        new Lwjgl3WindowAdapter() {
          @Override public void focusLost() { game.focusLost(); }
          @Override public void focusGained() { game.focusGained(); }
        });
    new Lwjgl3Application(game, config);
  }
}
