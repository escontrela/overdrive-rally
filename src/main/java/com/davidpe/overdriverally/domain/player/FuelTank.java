package com.davidpe.overdriverally.domain.player;

import java.util.Objects;

/** Independent vehicle fuel inventory. All durations are simulated seconds, never wall time. */
public final class FuelTank {
  /** Game-balanced common powertrain until the garage has separate physics per model. */
  public static final Spec TRAINING = new Spec(32.0, 6.0, 0.004, 0.060);

  public record Spec(double capacity, double reserve, double idleLitresPerSecond,
      double fullLoadLitresPerSecond) {
    public Spec {
      if (!Double.isFinite(capacity) || capacity <= 0
          || !Double.isFinite(reserve) || reserve < 0 || reserve >= capacity
          || !Double.isFinite(idleLitresPerSecond) || idleLitresPerSecond < 0
          || !Double.isFinite(fullLoadLitresPerSecond)
          || fullLoadLitresPerSecond < idleLitresPerSecond)
        throw new IllegalArgumentException("Invalid fuel specification");
    }
  }

  public record Snapshot(Spec spec, double litres, boolean infinite) {
    public boolean empty() { return !infinite && litres <= 0.0; }
    public boolean inReserve() { return !infinite && !empty() && litres <= spec.reserve(); }
    public double fraction() { return infinite ? 1.0 : litres / spec.capacity(); }
    /** Worst-case fuel budget for a conservative planned route. */
    public double budget(double seconds) {
      return Math.max(0, seconds) * spec.fullLoadLitresPerSecond();
    }
  }

  private final Spec spec;
  private final boolean infinite;
  private double litres;

  public FuelTank(Spec spec, boolean infinite) {
    this.spec = Objects.requireNonNull(spec);
    this.infinite = infinite;
    this.litres = spec.capacity();
  }

  public boolean hasFuel() { return infinite || litres > 0.0; }

  /** Consume idle plus engine load. A depleted motor consumes nothing. */
  public void consume(double seconds, double load) {
    if (!Double.isFinite(seconds) || seconds < 0 || !Double.isFinite(load)
        || load < 0 || load > 1)
      throw new IllegalArgumentException("Invalid fuel consumption input");
    if (infinite || litres <= 0.0) return;
    double rate = spec.idleLitresPerSecond()
        + load * (spec.fullLoadLitresPerSecond() - spec.idleLitresPerSecond());
    litres = Math.max(0.0, litres - seconds * rate);
  }

  public void refill() { litres = spec.capacity(); }
  public Snapshot snapshot() { return new Snapshot(spec, litres, infinite); }
}
