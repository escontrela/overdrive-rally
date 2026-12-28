package com.davidpe.overdriverally.domain.geography;

import java.util.Objects;

/** Public geographic reference for a venue or fictional pilot origin, not live positioning. */
public record GeoLocation(Country country, String city, double latitude, double longitude) {
  public GeoLocation {
    Objects.requireNonNull(country, "country");
    if (city == null || city.isBlank() || !Double.isFinite(latitude) || !Double.isFinite(longitude)
        || Math.abs(latitude) > 90 || Math.abs(longitude) > 180)
      throw new IllegalArgumentException("Invalid geographic reference");
  }
  public String label() { return city + ", " + country.displayName(); }
}
