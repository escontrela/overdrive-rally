package com.davidpe.overdriverally.application.race;

import com.davidpe.overdriverally.application.garage.CarDescriptor;
import com.davidpe.overdriverally.domain.race.DriverProfile;
import java.util.Objects;
import java.util.Optional;

/** A driver profile paired with their chosen car for this event only. */
public record RaceDriver(DriverProfile profile, CarDescriptor car) {
  public static final String PLAYER_ID = DriverProfile.PLAYER_ID;
  public RaceDriver {
    Objects.requireNonNull(profile);
    Objects.requireNonNull(car);
  }

  /** Compatibility for simulations injecting arbitrary drivers without geography. */
  public RaceDriver(String id, String name, CarDescriptor car) {
    this(PLAYER_ID.equals(id) ? DriverProfile.local(name) :
        new DriverProfile(id, name, Optional.empty()), car);
  }

  public static RaceDriver local(CarDescriptor car) {
    return new RaceDriver(DriverProfile.local("PLAYER"), car);
  }

  public String id() { return profile.id(); }
  public String name() { return profile.name(); }
  public boolean player() { return profile.player(); }
}
