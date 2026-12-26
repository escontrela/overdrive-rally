package com.davidpe.overdriverally.application.race;

import com.davidpe.overdriverally.application.garage.CarDescriptor;
import com.davidpe.overdriverally.application.track.PlayableCircuit;
import com.davidpe.overdriverally.domain.race.TimeOfDay;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Reusable catalog-driven selection, no dependency on UI or the physics tick. */
public final class SimpleRaceSetup {
  public enum Row { CAR, CIRCUIT, TIME_OF_DAY, LAPS, START }
  private static final int[] LAP_OPTIONS = {3, 5, 10};
  public record Selection(CarDescriptor player, PlayableCircuit circuit, TimeOfDay timeOfDay,
      int laps, List<RaceDriver> drivers) {
    public Selection {
      Objects.requireNonNull(player); Objects.requireNonNull(circuit); Objects.requireNonNull(timeOfDay);
      drivers = List.copyOf(drivers);
      if (laps < 1 || drivers.size() < 2 || drivers.stream().map(RaceDriver::id).distinct().count() != drivers.size()
          || drivers.stream().filter(RaceDriver::player).count() != 1
          || drivers.size() > circuit.definition().startGrid().orElseThrow().slots().size())
        throw new IllegalArgumentException("Invalid race selection");
    }
  }
  private final List<CarDescriptor> players;
  private final List<PlayableCircuit> circuits;
  private final List<RaceDriver> rivals;
  private int car, circuit, laps = 1;
  private TimeOfDay time = TimeOfDay.DAY;
  private Row row = Row.CAR;
  public SimpleRaceSetup(List<CarDescriptor> players, String defaultId,
      List<PlayableCircuit> circuits, List<RaceDriver> rivals) {
    this.players = List.copyOf(players); this.circuits = List.copyOf(circuits); this.rivals = List.copyOf(rivals);
    if (players.isEmpty() || circuits.isEmpty() || rivals.isEmpty()) throw new IllegalArgumentException("Empty catalog");
    for (int i = 0; i < players.size(); i++) if (players.get(i).id().equals(defaultId)) car = i;
  }
  public Row row() { return row; }
  public void move(int direction) { row = Row.values()[Math.floorMod(row.ordinal()+direction, Row.values().length)]; }
  public boolean canChange() {
    return switch(row) {
      case CAR -> players.size() > 1;
      case CIRCUIT -> circuits.size() > 1;
      case LAPS, TIME_OF_DAY -> true;
      case START -> false;
    };
  }
  public void change(int direction) {
    switch(row) {
      case CAR -> car = Math.floorMod(car+direction, players.size());
      case CIRCUIT -> circuit = Math.floorMod(circuit+direction, circuits.size());
      case TIME_OF_DAY -> time = time.cycle(direction);
      case LAPS -> laps = Math.floorMod(laps+direction, LAP_OPTIONS.length);
      case START -> { }
    }
  }
  public Selection selection() {
    var drivers = new ArrayList<RaceDriver>();
    drivers.add(new RaceDriver(RaceDriver.PLAYER_ID, "PLAYER", players.get(car)));
    drivers.addAll(rivals);
    return new Selection(players.get(car), circuits.get(circuit), time, LAP_OPTIONS[laps], drivers);
  }
}
