package com.davidpe.overdriverally.infrastructure.gdx;

import java.util.Optional;

/** Persistent training fuel-mode preference; finite is the safe default. */
public interface FuelSettingsStore {
  Optional<Boolean> loadInfinite();
  void saveInfinite(boolean infinite);
}
