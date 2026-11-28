package com.davidpe.overdriverally.infrastructure.gdx;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Preferences;
import java.util.Optional;

/** LibGDX Preferences adapter using an Overdrive Rally-only namespace. */
public final class LibGdxVideoSettingsStore implements VideoSettingsStore {
  private static final String FULLSCREEN = "fullscreen";
  private static final String MODE_WIDTH = "mode.width";
  private static final String MODE_HEIGHT = "mode.height";
  private static final String MODE_HZ = "mode.refreshRate";
  private static final String MONITOR = "monitor";
  private static final String WINDOW_WIDTH = "window.width";
  private static final String WINDOW_HEIGHT = "window.height";

  @Override
  public Optional<SavedVideoPreference> load() {
    try {
      if (Gdx.app == null) return Optional.empty();
      Preferences preferences = Gdx.app.getPreferences(NAMESPACE);
      if (!preferences.contains(FULLSCREEN) || !preferences.contains(WINDOW_WIDTH)
          || !preferences.contains(WINDOW_HEIGHT)) {
        return Optional.empty();
      }
      boolean fullscreen = preferences.getBoolean(FULLSCREEN);
      int windowWidth = preferences.getInteger(WINDOW_WIDTH);
      int windowHeight = preferences.getInteger(WINDOW_HEIGHT);
      if (windowWidth < 320 || windowHeight < 240) return Optional.empty();
      VideoDisplaySettings.VideoMode mode = null;
      if (fullscreen) {
        if (!preferences.contains(MODE_WIDTH) || !preferences.contains(MODE_HEIGHT)
            || !preferences.contains(MODE_HZ)) return Optional.empty();
        mode = new VideoDisplaySettings.VideoMode(preferences.getInteger(MODE_WIDTH),
            preferences.getInteger(MODE_HEIGHT), preferences.getInteger(MODE_HZ));
      }
      return Optional.of(new SavedVideoPreference(fullscreen, mode,
          preferences.getString(MONITOR, ""), windowWidth, windowHeight));
    } catch (RuntimeException corruptOrUnavailable) {
      return Optional.empty();
    }
  }

  @Override
  public void save(SavedVideoPreference preference) {
    if (Gdx.app == null || preference == null) return;
    Preferences preferences = Gdx.app.getPreferences(NAMESPACE);
    preferences.clear();
    preferences.putBoolean(FULLSCREEN, preference.fullscreen());
    preferences.putInteger(WINDOW_WIDTH, preference.windowWidth());
    preferences.putInteger(WINDOW_HEIGHT, preference.windowHeight());
    preferences.putString(MONITOR, preference.monitorName() == null ? "" : preference.monitorName());
    VideoDisplaySettings.VideoMode mode = preference.mode();
    if (mode != null) {
      preferences.putInteger(MODE_WIDTH, mode.width());
      preferences.putInteger(MODE_HEIGHT, mode.height());
      preferences.putInteger(MODE_HZ, mode.refreshRate());
    }
    preferences.flush();
  }
}
