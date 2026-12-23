package com.davidpe.overdriverally.domain.race;

/** Read-only lap progress for the presentation of a session, not a second counter. */
public record LapProgress(int completed, int total) {
  public LapProgress {
    if (completed < 0 || total < completed) {
      throw new IllegalArgumentException("Invalid lap progress");
    }
  }

  /** Open-ended Training deliberately mirrors the number of valid completed laps. */
  public static LapProgress training(int completed) {
    return new LapProgress(completed, completed);
  }

  /** Race uses its configured lap target. The future race controller owns completion rules. */
  public static LapProgress race(int completed, int target) {
    if (target <= 0) throw new IllegalArgumentException("Race target must be positive");
    return new LapProgress(completed, target);
  }
}
