package com.davidpe.overdriverally.infrastructure.gdx;

import java.util.Optional;

/** Persistence boundary for the Settings default used when a new Stage 1 session starts. */
public interface CameraDistanceSettingsStore {
  String NAMESPACE = "overdrive-rally.camera";

  Optional<CameraDistance> load();

  void save(CameraDistance distance);
}
