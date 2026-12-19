package com.davidpe.overdriverally.infrastructure.gdx;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Preferences;
import com.davidpe.overdriverally.application.garage.CarSelectionStore;
import java.util.Optional;

/** LibGDX Preferences adapter for the confirmed Workshop car selection. */
public final class LibGdxCarSelectionStore implements CarSelectionStore {
  private static final String SELECTED_CAR = "selected.car.id";

  @Override
  public Optional<String> loadSelectedCarId() {
    try {
      if (Gdx.app == null) return Optional.empty();
      Preferences preferences = Gdx.app.getPreferences(NAMESPACE);
      if (!preferences.contains(SELECTED_CAR)) return Optional.empty();
      return Optional.ofNullable(preferences.getString(SELECTED_CAR));
    } catch (RuntimeException invalidOrUnavailable) {
      return Optional.empty();
    }
  }

  @Override
  public void saveSelectedCarId(String carId) {
    if (carId == null || carId.isBlank()) {
      throw new IllegalArgumentException("car id is required");
    }
    if (Gdx.app == null) throw new IllegalStateException("LibGDX preferences are unavailable");
    Preferences preferences = Gdx.app.getPreferences(NAMESPACE);
    preferences.putString(SELECTED_CAR, carId);
    preferences.flush();
  }
}
