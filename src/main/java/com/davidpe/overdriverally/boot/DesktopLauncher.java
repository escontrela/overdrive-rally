package com.davidpe.overdriverally.boot;

import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.davidpe.overdriverally.application.OverdriveRallyGame;

/** Desktop entry point for Overdrive Rally. */
public final class DesktopLauncher {
  private DesktopLauncher() {}

  public static void main(String[] args) {
    new Lwjgl3Application(new OverdriveRallyGame(), DesktopConfiguration.getInstance().createConfiguration());
  }
}
