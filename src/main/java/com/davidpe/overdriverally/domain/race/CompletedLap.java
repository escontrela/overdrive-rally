package com.davidpe.overdriverally.domain.race;

/** A single immutable, validated finish crossing and its actual sector measurements. */
public record CompletedLap(int number, double seconds, double sector1, double sector2, double sector3) {
  public CompletedLap {
    if (number < 1 || !Double.isFinite(seconds) || seconds <= 0)
      throw new IllegalArgumentException("Invalid lap");
    for (double sector : new double[] {sector1, sector2, sector3})
      if (!Double.isNaN(sector) && (!Double.isFinite(sector) || sector < 0))
        throw new IllegalArgumentException("Invalid sector");
  }
}
