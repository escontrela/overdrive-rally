package com.davidpe.overdriverally.application.race;

import com.davidpe.overdriverally.domain.race.TimeOfDay;
import com.davidpe.overdriverally.domain.track.CircuitDescriptor;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import java.util.List;
import java.util.Objects;

/** Immutable event manifest. A future lobby can supply a roster without depending on a screen. */
public record RaceBriefing(Mode mode, CircuitDescriptor circuit, TrackDefinition definition,
    TimeOfDay timeOfDay, int laps, List<RaceDriver> drivers) {
  public enum Mode { SIMPLE_RACE, DUEL }

  public RaceBriefing {
    Objects.requireNonNull(mode);
    Objects.requireNonNull(circuit);
    Objects.requireNonNull(definition);
    Objects.requireNonNull(timeOfDay);
    drivers = List.copyOf(drivers);
    if (!circuit.trackId().equals(definition.id()) || laps < 1 || drivers.size() < 2
        || drivers.stream().map(RaceDriver::id).distinct().count() != drivers.size()
        || drivers.stream().filter(RaceDriver::player).count() != 1
        || (mode == Mode.DUEL && drivers.size() != 2)
        || drivers.size() > definition.startGrid().orElseThrow().slots().size()) {
      throw new IllegalArgumentException("Invalid event manifest");
    }
  }

  public static RaceBriefing from(SimpleRaceSetup.Selection selected) {
    return new RaceBriefing(Mode.SIMPLE_RACE, selected.circuit().descriptor(), selected.circuit().definition(),
        selected.timeOfDay(), selected.laps(), selected.drivers());
  }

  public static RaceBriefing from(DuelSetup.Selection selected) {
    return new RaceBriefing(Mode.DUEL, selected.circuit().descriptor(), selected.circuit().definition(),
        selected.timeOfDay(), selected.laps(), selected.drivers());
  }
}
