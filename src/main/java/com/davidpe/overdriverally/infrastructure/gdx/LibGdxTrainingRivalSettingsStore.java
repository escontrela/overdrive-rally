package com.davidpe.overdriverally.infrastructure.gdx;

import com.badlogic.gdx.Gdx;

/** LibGDX preference adapter; missing/corrupt values leave the rival disabled. */
public final class LibGdxTrainingRivalSettingsStore implements TrainingRivalSettingsStore {
  private static final String ENABLED = "training-rival.enabled";

  @Override
  public java.util.Optional<Boolean> loadEnabled() {
    try {
      if (Gdx.app == null) return java.util.Optional.empty();
      var preferences = Gdx.app.getPreferences(NAMESPACE);
      return preferences.contains(ENABLED)
          ? java.util.Optional.of(preferences.getBoolean(ENABLED)) : java.util.Optional.empty();
    } catch (RuntimeException unavailableOrCorrupt) {
      return java.util.Optional.empty();
    }
  }

  @Override
  public void saveEnabled(boolean enabled) {
    if (Gdx.app == null) return;
    Gdx.app.getPreferences(NAMESPACE).putBoolean(ENABLED, enabled).flush();
  }
}
