package com.davidpe.overdriverally.infrastructure.gdx;

import com.badlogic.gdx.Gdx;
import java.util.Optional;

public final class LibGdxFuelSettingsStore implements FuelSettingsStore {
  private static final String KEY = "fuel.infinite";

  @Override public Optional<Boolean> loadInfinite() {
    try {
      if (Gdx.app == null) return Optional.empty();
      var preferences = Gdx.app.getPreferences(TrainingRivalSettingsStore.NAMESPACE);
      return preferences.contains(KEY) ? Optional.of(preferences.getBoolean(KEY)) : Optional.empty();
    } catch (RuntimeException unavailableOrCorrupt) {
      return Optional.empty();
    }
  }

  @Override public void saveInfinite(boolean infinite) {
    if (Gdx.app == null) return;
    Gdx.app.getPreferences(TrainingRivalSettingsStore.NAMESPACE).putBoolean(KEY, infinite).flush();
  }
}
