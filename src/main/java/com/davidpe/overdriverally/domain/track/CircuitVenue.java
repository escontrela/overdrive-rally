package com.davidpe.overdriverally.domain.track;

import com.davidpe.overdriverally.domain.geography.GeoLocation;
import java.util.Objects;

/** Real venue metadata, deliberately separate from simplified game-track geometry. */
public record CircuitVenue(GeoLocation location, int realLengthMetres, String character, boolean officialGrandPrix, String attribution) {
  public CircuitVenue(GeoLocation location,int realLengthMetres,String character) { this(location,realLengthMetres,character,true,""); }
  public CircuitVenue {
    Objects.requireNonNull(location);
    Objects.requireNonNull(attribution);
    if (realLengthMetres <= 0 || character == null || character.isBlank())
      throw new IllegalArgumentException("Invalid venue");
  }
}
