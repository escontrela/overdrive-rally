package com.davidpe.overdriverally.boot;

import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3WindowListener;
import com.davidpe.overdriverally.infrastructure.gdx.VirtualScreenSize;

/** Creates the desktop window configuration. */
public final class DesktopConfiguration {
  private static final DesktopConfiguration INSTANCE = new DesktopConfiguration();
  private DesktopConfiguration() {}

  public static DesktopConfiguration getInstance() { return INSTANCE; }

  public Lwjgl3ApplicationConfiguration createConfiguration(Lwjgl3WindowListener windowListener) {
    Lwjgl3ApplicationConfiguration config = new Lwjgl3ApplicationConfiguration();
    config.setTitle("Overdrive Rally");
    config.setWindowedMode((int) VirtualScreenSize.WIDTH, (int) VirtualScreenSize.HEIGHT);
    config.setResizable(true);
    config.setMaximized(true);
    config.useVsync(true);
    config.setForegroundFPS(60);
    if (windowListener != null) {
      config.setWindowListener(windowListener);
    }
    return config;
  }
}
