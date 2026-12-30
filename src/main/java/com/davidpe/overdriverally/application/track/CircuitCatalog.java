package com.davidpe.overdriverally.application.track;

import com.davidpe.overdriverally.domain.track.CircuitDescriptor;
import com.davidpe.overdriverally.domain.track.CircuitVenue;
import com.davidpe.overdriverally.domain.geography.Country;
import com.davidpe.overdriverally.domain.geography.GeoLocation;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Injectable, ordered catalog of selectable circuits. It contains product metadata only and never
 * opens files, reads devices or draws. The production catalog registers the circuits offered in free practice and Simple Race; playable definitions live in PlayableCircuit. Tests may inject independent product metadata.
 *
 * <p>The first descriptor is the fallback for an unknown selection. Production constructs the
 * catalog with Monza first, so an unknown id always resolves back to the active Monza layout while
 * preserving {@link TrackDefinition#FIRST_CIRCUIT_ID}.
 */
public final class CircuitCatalog {

  public static final String MONZA_ID = "monza";
  public static final String MONZA_NAME = "MONZA";

  public static CircuitDescriptor spa() {
    return new CircuitDescriptor("spa", "SPA-FRANCORCHAMPS",
        com.davidpe.overdriverally.domain.track.SpaCircuit.ID,
        new CircuitVenue(new GeoLocation(Country.BELGIUM, "Francorchamps", 50.44, 5.97),
            7004, "Fast sweeps and technical corners"));
  }

  public static CircuitDescriptor arteixo() {
    return new CircuitDescriptor("arteixo", "ARTEIXO STREET CIRCUIT",
        com.davidpe.overdriverally.domain.track.ArteixoCircuit.ID,
        new CircuitVenue(new GeoLocation(Country.SPAIN, "Arteixo, Galicia",43.3104,-8.5073),
            com.davidpe.overdriverally.domain.track.ArteixoCircuit.MAPPED_ROUTE_METRES,"Urban streets and tight junctions",false,"© OpenStreetMap contributors"));
  }
  private final List<CircuitDescriptor> circuits;

  public CircuitCatalog(Collection<CircuitDescriptor> circuits) {
    Objects.requireNonNull(circuits, "circuits");
    if (circuits.isEmpty()) throw new IllegalArgumentException("At least one circuit is required");
    Set<String> ids = new HashSet<>();
    Set<String> trackIds = new HashSet<>();
    for (CircuitDescriptor circuit : circuits) {
      Objects.requireNonNull(circuit, "circuit");
      if (!ids.add(circuit.id())) {
        throw new IllegalArgumentException("Duplicate circuit id: " + circuit.id());
      }
      if (!trackIds.add(circuit.trackId())) {
        throw new IllegalArgumentException("Duplicate circuit track id: " + circuit.trackId());
      }
    }
    this.circuits = List.copyOf(circuits);
  }

  /** All current circuits; stable track IDs isolate their records files. */
  public static CircuitCatalog production() {
    return new CircuitCatalog(List.of(monza(), spa(), arteixo()));
  }

  public static CircuitDescriptor monza() {
    return new CircuitDescriptor(MONZA_ID, MONZA_NAME, TrackDefinition.FIRST_CIRCUIT_ID,
        new CircuitVenue(new GeoLocation(Country.ITALY, "Monza", 45.62, 9.28),
            5793, "High speed and heavy braking"));
  }

  public List<CircuitDescriptor> circuits() { return circuits; }

  /** Monza in production; the first injected descriptor for test/alternate catalogs. */
  public CircuitDescriptor defaultCircuit() { return circuits.get(0); }

  /** Resolves a stable catalog id, falling back to the default circuit for unknown/null ids. */
  public CircuitDescriptor resolve(String circuitId) {
    return find(circuitId).orElse(defaultCircuit());
  }

  public Optional<CircuitDescriptor> find(String circuitId) {
    if (circuitId == null) return Optional.empty();
    for (CircuitDescriptor circuit : circuits) {
      if (circuit.id().equals(circuitId)) return Optional.of(circuit);
    }
    return Optional.empty();
  }

  /** Resolves the circuit that owns an authoritative track revision. */
  public Optional<CircuitDescriptor> findByTrackId(String trackId) {
    if (trackId == null) return Optional.empty();
    for (CircuitDescriptor circuit : circuits) {
      if (circuit.trackId().equals(trackId)) return Optional.of(circuit);
    }
    return Optional.empty();
  }
}
