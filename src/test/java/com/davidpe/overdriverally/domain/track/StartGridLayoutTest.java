package com.davidpe.overdriverally.domain.track;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class StartGridLayoutTest {
  @Test void monzaHasSixStaggeredAsphaltPositionsBehindFinishAndSupportsBeyondKerbs() {
    var definition = TrackDefinition.FIRST_CIRCUIT;
    var track = definition.track();
    var grid = definition.startGrid().orElseThrow();
    assertEquals(6, grid.slots().size());
    float length = track.centerlineLength();
    float beamProgress = track.progressAt(grid.gantry().centre().x(), grid.gantry().centre().y());
    assertEquals(48f, length - beamProgress, 1f);
    assertEquals(0f, track.lateralDistanceAt(grid.gantry().centre().x(), grid.gantry().centre().y()), 1f);
    for (int side : new int[]{-1, 1}) {
      var support = grid.gantry().point(0, side * grid.supportHalfSpan());
      assertTrue(Math.abs(track.lateralDistanceAt(support.x(), support.y()))
          > track.halfWidth() + TrackSurface.KERB_WIDTH + 8f);
      assertFalse(definition.pitLane().isDrivable(support.x(), support.y()));
    }
    for (int i = 0; i < grid.slots().size(); i++) {
      var slot = grid.slots().get(i);
      assertEquals(i + 1, slot.position());
      var centre = slot.frame().centre();
      assertEquals(128f + i * 90f, length - track.progressAt(centre.x(), centre.y()), 1f);
      assertEquals((i % 2 == 0 ? 1f : -1f) * track.halfWidth() / 2f,
          track.lateralDistanceAt(centre.x(), centre.y()), 1f);
      for (float a : new float[]{-StartGridLayout.SLOT_LENGTH / 2, StartGridLayout.SLOT_LENGTH / 2}) {
        for (float d : new float[]{-StartGridLayout.SLOT_WIDTH / 2, StartGridLayout.SLOT_WIDTH / 2}) {
          var p = slot.frame().point(a, d);
          assertTrue(track.isAsphalt(p.x(), p.y()), "all paint stays within asphalt");
        }
      }
    }
    assertEquals("practice-track-monza-v9", definition.id());
  }

  @Test void refusesAGridAcrossACurvedFinishRatherThanPaintingOutsideTheRoad() {
    var track = TrackDefinition.FIRST_CIRCUIT.track();
    // Find a genuinely curved segment and place a hypothetical finish across it.
    boolean rejected = false;
    for (float p = 1000; p < track.centerlineLength(); p += 500f) {
      if (StartGridLayout.plan(track, FinishLine.acrossTrack(track, p)).isEmpty()) {
        rejected = true;
        break;
      }
    }
    assertTrue(rejected);
  }
}
