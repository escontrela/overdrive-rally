package com.davidpe.overdriverally.domain.track;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CircuitLightingTest {
  @Test void monzaHasDeterministicRoadPitAndVisitorLightingWithClearPoleBases() {
    var d=TrackDefinition.FIRST_CIRCUIT;
    var scenery=d.scenery();
    var landscape=d.landscape();
    var lights=CircuitLighting.plan(d,scenery.zones(),landscape.furniture());
    assertEquals(lights,CircuitLighting.plan(d,scenery.zones(),landscape.furniture()));
    assertEquals(CircuitLighting.Profile.STANDARD,d.lightingProfile());
    long roads=lights.stream().filter(l->l.kind()==CircuitLighting.Kind.ROAD).count();
    assertTrue(roads>100);
    assertEquals(d.pitBuildings().size(),lights.stream().filter(l->l.kind()==CircuitLighting.Kind.PIT).count());
    assertTrue(lights.stream().anyMatch(l->l.kind()==CircuitLighting.Kind.VISITOR));
    assertEquals(6,lights.stream().filter(l->l.kind()==CircuitLighting.Kind.BUILDING).count());
    var surface=new TrackSurface(d.track(),d.runoff().sand(),d.pitLane());
    for(var l:lights) if(l.hasPole()) {
      assertFalse(surface.isAsphaltLike(l.poleBase().x(),l.poleBase().y()));
      assertFalse(surface.isPitLane(l.poleBase().x(),l.poleBase().y()));
    }
    assertThrows(UnsupportedOperationException.class,lights::clear);
  }

  @Test void circuitWithoutPitsOrSceneryUsesGenericTrackLightsAndConfigurableDensity() {
    var d=TrackDefinition.FIRST_CIRCUIT;
    var simple=new TrackDefinition("alternate-lighting",d.track(),d.spawn(),d.finishLine(),
        List.of(), List.of(), List.of(),RunoffLayout.empty(d.track()),PitLaneLayout.empty(d.track()),
        CircuitScenery.Configuration.EMPTY,new CircuitLighting.Profile(600,280,200,130));
    var sparse=CircuitLighting.plan(simple,List.of(),List.of());
    assertTrue(sparse.stream().allMatch(l->l.kind()==CircuitLighting.Kind.ROAD));
    assertEquals((int)Math.ceil(d.track().centerlineLength()/600),sparse.size());
    assertThrows(IllegalArgumentException.class,()->new CircuitLighting.Profile(0,2,3,4));
  }
}
