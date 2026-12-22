package com.davidpe.overdriverally.infrastructure.gdx;

import java.util.Optional;

/** Persistence boundary for the optional Practice Track training rival. */
public interface TrainingRivalSettingsStore {
  String NAMESPACE = "overdrive-rally.training";
  Optional<Boolean> loadEnabled();
  void saveEnabled(boolean enabled);
}
