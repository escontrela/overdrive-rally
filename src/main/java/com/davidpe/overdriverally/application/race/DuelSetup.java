package com.davidpe.overdriverally.application.race;

import com.davidpe.overdriverally.application.garage.CarDescriptor;
import com.davidpe.overdriverally.domain.track.CircuitDescriptor;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import java.util.List;
import java.util.Objects;

/** Pure menu state; selected descriptors, not names or display indices, determine the session. */
public final class DuelSetup {
  public record CircuitChoice(CircuitDescriptor descriptor, TrackDefinition definition) {
    public CircuitChoice {
      Objects.requireNonNull(descriptor);
      Objects.requireNonNull(definition);
      if (!descriptor.trackId().equals(definition.id()) || definition.startGrid().isEmpty()) {
        throw new IllegalArgumentException("Circuit lacks compatible duel geometry");
      }
    }
  }

  public record Selection(CarDescriptor rival, CircuitChoice circuit, int laps) {
    public Selection {
      Objects.requireNonNull(rival);
      Objects.requireNonNull(circuit);
      if (laps < 1) throw new IllegalArgumentException("Positive target required");
    }
  }

  public enum Row { RIVAL, CIRCUIT, LAPS, START }
  public static final int MAX_LAPS = 99;
  private final List<CarDescriptor> rivals;
  private final List<CircuitChoice> circuits;
  private int rivalIndex;
  private int circuitIndex;
  private int laps = 3;
  private Row row = Row.RIVAL;

  public DuelSetup(List<CarDescriptor> rivals, List<CircuitChoice> circuits) {
    this.rivals = List.copyOf(rivals);
    this.circuits = List.copyOf(circuits);
    if (rivals.isEmpty() || circuits.isEmpty()) throw new IllegalArgumentException("Empty duel catalog");
  }
  public Row row() { return row; }
  public void move(int direction) {
    row = Row.values()[Math.floorMod(row.ordinal() + direction, Row.values().length)];
  }
  public void change(int direction) {
    switch (row) {
      case RIVAL -> rivalIndex = Math.floorMod(rivalIndex + direction, rivals.size());
      case CIRCUIT -> circuitIndex = Math.floorMod(circuitIndex + direction, circuits.size());
      case LAPS -> laps = Math.max(1, Math.min(MAX_LAPS, laps + direction));
      case START -> { }
    }
  }
  public boolean canChange() {
    return switch (row) {
      case RIVAL -> rivals.size() > 1;
      case CIRCUIT -> circuits.size() > 1;
      case LAPS -> true;
      case START -> false;
    };
  }
  public Selection selection() { return new Selection(rivals.get(rivalIndex), circuits.get(circuitIndex), laps); }
}
