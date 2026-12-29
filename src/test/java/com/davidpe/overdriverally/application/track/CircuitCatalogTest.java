package com.davidpe.overdriverally.application.track;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.track.CircuitDescriptor;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import java.util.List;
import org.junit.jupiter.api.Test;

class CircuitCatalogTest {

  @Test
  void productionContainsMonzaSpaArteixoAndPreservesTheActiveTrackRevision() {
    CircuitCatalog catalog = CircuitCatalog.production();
    assertEquals(3, catalog.circuits().size());
    assertEquals("arteixo",catalog.circuits().getLast().id());
    assertEquals("spa",catalog.circuits().get(1).id());
    assertEquals("spa-francorchamps-v1",catalog.circuits().get(1).trackId());
    CircuitDescriptor monza = catalog.circuits().get(0);
    assertEquals(CircuitCatalog.MONZA_ID, monza.id());
    assertEquals("MONZA", monza.displayName());
    assertEquals("practice-track-monza-v9", monza.trackId());
    assertEquals(TrackDefinition.FIRST_CIRCUIT_ID, monza.trackId());
    assertSame(monza, catalog.defaultCircuit());
    assertSame(monza, catalog.resolve("unknown-or-stale"));
    assertSame(monza, catalog.resolve(null));
    assertEquals(monza, catalog.findByTrackId(TrackDefinition.FIRST_CIRCUIT_ID).orElseThrow());
  }

  @Test
  void injectedCatalogsDoNotAddProductionCircuitsOrShareTrackIds() {
    CircuitDescriptor a = new CircuitDescriptor("circuit-a", "ALPHA", "test-track-a");
    CircuitDescriptor b = new CircuitDescriptor("circuit-b", "BETA", "test-track-b");
    CircuitCatalog catalog = new CircuitCatalog(List.of(a, b));
    assertEquals(List.of(a, b), catalog.circuits());
    assertSame(a, catalog.defaultCircuit());
    assertSame(b, catalog.resolve("circuit-b"));
    assertTrue(catalog.find("circuit-a").isPresent());
    assertTrue(catalog.findByTrackId("test-track-b").isPresent());
    assertTrue(catalog.findByTrackId(TrackDefinition.FIRST_CIRCUIT_ID).isEmpty());
  }

  @Test
  void duplicateIdsTrackIdsAndEmptyCatalogAreRejected() {
    CircuitDescriptor a = new CircuitDescriptor("circuit-a", "ALPHA", "test-track-a");
    CircuitDescriptor duplicateId = new CircuitDescriptor("circuit-a", "BETA", "test-track-b");
    CircuitDescriptor duplicateTrack = new CircuitDescriptor("circuit-b", "BETA", "test-track-a");
    assertThrows(IllegalArgumentException.class, () -> new CircuitCatalog(List.of()));
    assertThrows(IllegalArgumentException.class, () -> new CircuitCatalog(List.of(a, duplicateId)));
    assertThrows(IllegalArgumentException.class, () -> new CircuitCatalog(List.of(a, duplicateTrack)));
  }

  @Test
  void descriptorRequiresStableIdentityAndVisibleName() {
    assertThrows(IllegalArgumentException.class,
        () -> new CircuitDescriptor("", "MONZA", "practice-track-monza-v9"));
    assertThrows(IllegalArgumentException.class,
        () -> new CircuitDescriptor("monza", " ", "practice-track-monza-v9"));
    assertThrows(IllegalArgumentException.class,
        () -> new CircuitDescriptor("monza", "MONZA", ""));
  }
}
