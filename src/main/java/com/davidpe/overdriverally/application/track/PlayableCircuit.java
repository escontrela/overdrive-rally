package com.davidpe.overdriverally.application.track;

import com.davidpe.overdriverally.domain.track.CircuitDescriptor;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import java.util.Objects;

/** Selectable timing-capable circuit, independent of competitive mode or screen. */
public record PlayableCircuit(CircuitDescriptor descriptor, TrackDefinition definition) {
  public PlayableCircuit {
    Objects.requireNonNull(descriptor);Objects.requireNonNull(definition);
    if (!descriptor.trackId().equals(definition.id()) || definition.startGrid().isEmpty())
      throw new IllegalArgumentException("Circuit lacks compatible start grid");
  }
}
