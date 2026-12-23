package com.davidpe.overdriverally.infrastructure.gdx;

import com.badlogic.gdx.Gdx;
import com.davidpe.overdriverally.domain.race.LapCoverageRequirement;

/** Persists the Training lap coverage percentage in the existing game preferences. */
public final class LapCoverageSettingsStore {
  static final String KEY = "training.lap.coverage.percent";

  public LapCoverageRequirement load() {
    try {
      if (Gdx.app == null) return LapCoverageRequirement.TRAINING_DEFAULT;
      var preferences = Gdx.app.getPreferences(TrainingRivalSettingsStore.NAMESPACE);
      int value = preferences.getInteger(KEY, LapCoverageRequirement.TRAINING_DEFAULT.minimumPercent());
      return new LapCoverageRequirement(value);
    } catch (RuntimeException unavailableOrCorrupt) {
      return LapCoverageRequirement.TRAINING_DEFAULT;
    }
  }

  public void save(LapCoverageRequirement requirement) {
    if (Gdx.app == null) return;
    Gdx.app.getPreferences(TrainingRivalSettingsStore.NAMESPACE)
        .putInteger(KEY, requirement.minimumPercent()).flush();
  }
}
