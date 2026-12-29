package com.davidpe.overdriverally.application.track;

import com.davidpe.overdriverally.domain.track.CircuitDescriptor;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import java.util.Objects;

/** Selectable timing-capable circuit, independent of competitive mode or screen. */
public record PlayableCircuit(CircuitDescriptor descriptor, TrackDefinition definition) {
  /** Single registry of production track definitions for practice and race. */
  public static java.util.List<PlayableCircuit> production() { return Registry.CIRCUITS; }
  /** Compatibility name for existing evidence scripts. */
  public static java.util.List<PlayableCircuit> simpleRaceProduction() { return production(); }
  private static final class Registry {
    static final java.util.List<PlayableCircuit> CIRCUITS = java.util.List.of(
        new PlayableCircuit(CircuitCatalog.monza(), TrackDefinition.FIRST_CIRCUIT),
        new PlayableCircuit(CircuitCatalog.spa(), com.davidpe.overdriverally.domain.track.SpaCircuit.create()),
        new PlayableCircuit(CircuitCatalog.arteixo(), com.davidpe.overdriverally.domain.track.ArteixoCircuit.create()));
  }
  public PlayableCircuit {
    Objects.requireNonNull(descriptor);Objects.requireNonNull(definition);
    if (!descriptor.trackId().equals(definition.id()) || definition.startGrid().isEmpty())
      throw new IllegalArgumentException("Circuit lacks compatible start grid");
  }
}
