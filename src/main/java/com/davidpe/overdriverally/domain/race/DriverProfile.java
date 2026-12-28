package com.davidpe.overdriverally.domain.race;

import com.davidpe.overdriverally.domain.geography.Country;
import com.davidpe.overdriverally.domain.geography.GeoLocation;
import java.util.Objects;
import java.util.Optional;

/** Persistent racing identity, independent of car, grid position, controls, art and transport. */
public record DriverProfile(String id, String name, Optional<GeoLocation> origin) {
  public static final String PLAYER_ID = "player";

  public DriverProfile {
    if (id == null || id.isBlank() || name == null || name.isBlank())
      throw new IllegalArgumentException("Invalid driver identity");
    Objects.requireNonNull(origin, "origin");
  }

  public DriverProfile(String id, String name, GeoLocation origin) {
    this(id, name, Optional.of(Objects.requireNonNull(origin)));
  }

  /** A game-world origin, explicitly not derived from the user's location. */
  public static DriverProfile local(String name) {
    return new DriverProfile(PLAYER_ID, name, new GeoLocation(Country.SPAIN, "Madrid", 40.42, -3.70));
  }

  public boolean player() { return PLAYER_ID.equals(id); }
}
