package com.davidpe.overdriverally.application.race;

import com.davidpe.overdriverally.application.garage.CarDescriptor;
import java.util.Objects;

/** Driver identity and vehicle selection frozen when the race event starts. */
public record RaceDriver(String id, String name, CarDescriptor car) {
  public static final String PLAYER_ID = "player";
  public RaceDriver {
    if (id == null || id.isBlank() || name == null || name.isBlank()) throw new IllegalArgumentException("Invalid driver");
    Objects.requireNonNull(car);
  }
  public boolean player() { return PLAYER_ID.equals(id); }
}
