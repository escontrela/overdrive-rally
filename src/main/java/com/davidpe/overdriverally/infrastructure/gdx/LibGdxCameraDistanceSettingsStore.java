package com.davidpe.overdriverally.infrastructure.gdx;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Preferences;
import java.util.Optional;

/** LibGDX Preferences adapter for the persisted Stage 1 camera default. */
public final class LibGdxCameraDistanceSettingsStore implements CameraDistanceSettingsStore {
  private static final String DEFAULT_DISTANCE = "default.distance";

  @Override
  public Optional<CameraDistance> load() {
    try {
      if (Gdx.app == null) return Optional.empty();
      Preferences preferences = Gdx.app.getPreferences(NAMESPACE);
      if (!preferences.contains(DEFAULT_DISTANCE)) return Optional.empty();
      return Optional.of(CameraDistance.valueOf(preferences.getString(DEFAULT_DISTANCE)));
    } catch (RuntimeException invalidOrUnavailable) {
      return Optional.empty();
    }
  }

  @Override
  public void save(CameraDistance distance) {
    if (distance == null || Gdx.app == null) return;
    try {
      Preferences preferences = Gdx.app.getPreferences(NAMESPACE);
      preferences.putString(DEFAULT_DISTANCE, distance.name());
      preferences.flush();
    } catch (RuntimeException ignored) {
      // Settings remains usable if the platform preference backend is unavailable.
    }
  }
}
