package com.davidpe.overdriverally.domain.race;

/** Training only: a continuously flashing amber panel, without any permission to drive. */
public final class TrainingStartLights {
  public static final double HALF_PERIOD_SECONDS = 0.5;
  private static final double PERIOD_SECONDS = 2 * HALF_PERIOD_SECONDS;
  private static final double EPSILON = 1e-9;
  private double phase;

  public void step(double simulatedSeconds) {
    if (!Double.isFinite(simulatedSeconds) || simulatedSeconds < 0) {
      throw new IllegalArgumentException("Simulated duration must be finite and nonnegative");
    }
    phase = (phase + simulatedSeconds % PERIOD_SECONDS) % PERIOD_SECONDS;
    // The accumulator can land a few ulps before a precise half/full second.
    if (phase + EPSILON >= PERIOD_SECONDS) phase = 0;
  }

  public StartLightSignal signal() {
    return phase + EPSILON < HALF_PERIOD_SECONDS
        ? StartLightSignal.TRAINING_AMBER : StartLightSignal.DARK;
  }

  public void reset() { phase = 0; }
}
