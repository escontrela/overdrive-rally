package com.davidpe.overdriverally.domain.track;

import com.davidpe.overdriverally.domain.geography.GeoLocation;
import java.util.Objects;

/** Real venue metadata, deliberately separate from simplified game-track geometry. */
public record CircuitVenue(GeoLocation location, int realLengthMetres, String character) {
  public CircuitVenue {
    Objects.requireNonNull(location);
    if (realLengthMetres <= 0 || character == null || character.isBlank())
      throw new IllegalArgumentException("Invalid venue");
  }
}
