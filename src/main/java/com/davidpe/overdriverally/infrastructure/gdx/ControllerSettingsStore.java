package com.davidpe.overdriverally.infrastructure.gdx;

import com.davidpe.overdriverally.infrastructure.gdx.input.ControllerSettings;

/** Persistence boundary for Joy-Con settings, isolated from other Rally preferences. */
public interface ControllerSettingsStore {
  ControllerSettings load();
  void save(ControllerSettings settings);
}
