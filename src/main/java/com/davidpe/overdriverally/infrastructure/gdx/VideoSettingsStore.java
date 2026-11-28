package com.davidpe.overdriverally.infrastructure.gdx;

import java.util.Optional;

/** Persistence boundary for Overdrive Rally video preferences only. */
public interface VideoSettingsStore {
  String NAMESPACE = "overdrive-rally.video";

  record SavedVideoPreference(boolean fullscreen, VideoDisplaySettings.VideoMode mode,
      String monitorName, int windowWidth, int windowHeight) {}

  Optional<SavedVideoPreference> load();

  void save(SavedVideoPreference preference);
}
