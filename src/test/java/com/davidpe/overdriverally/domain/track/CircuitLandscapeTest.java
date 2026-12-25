package com.davidpe.overdriverally.domain.track;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CircuitLandscapeTest {
    @Test void monzaHasItsAuthoredTerrainAndReproducibleVisualOnlyForests() {
        var circuit=TrackDefinition.FIRST_CIRCUIT;
        var landscape=circuit.landscape();
        assertEquals(1,landscape.ground().stream().filter(g->g.kind()==CircuitLandscape.GroundKind.WATER).count());
        assertEquals(4,landscape.ground().stream().filter(g->g.kind()==CircuitLandscape.GroundKind.ACCESS).count());
        assertEquals(4,landscape.furniture().stream().filter(p->p.kind()==SceneryPlacement.Kind.BUILDING).count());
        assertEquals(2,landscape.furniture().stream().filter(p->p.kind()==SceneryPlacement.Kind.GRANDSTAND).count());
        assertTrue(landscape.trees().size()>200);
        assertEquals(landscape.trees(),circuit.landscape().trees());
        var surface=new TrackSurface(circuit.track(),circuit.runoff().sand(),circuit.pitLane());
        for(var ground:landscape.ground()) assertTrue(CircuitLandscape.safeGround(ground,surface));
        for(var tree:landscape.trees()) {
            assertFalse(circuit.obstacles().contains(tree),"Visual grove must not affect collisions");
            assertFalse(surface.isAsphaltLike(tree.centerX(),tree.centerY()));
        }
        assertEquals(18,circuit.trees().size()); // The actual collision trees remain intact.
    }

    @Test void otherCircuitCanOptOutOrProvideItsOwnLandscape() {
        var original=TrackDefinition.FIRST_CIRCUIT;
        var empty=new TrackDefinition("alternate",original.track(),original.spawn(),original.finishLine());
        assertTrue(empty.landscape().ground().isEmpty());
        assertTrue(empty.landscape().trees().isEmpty());
        assertTrue(empty.landscape().furniture().isEmpty());
        var d=CircuitScenery.Density.TRAINING;
        var layout=new CircuitLandscape.Configuration(List.of(original.landscape().ground().getFirst()),List.of(),List.of());
        var config=new CircuitScenery.Configuration(List.of(),d,d,d,List.of(),layout);
        var other=new TrackDefinition("custom",original.track(),original.spawn(),original.finishLine(),original.brakingZones(),original.obstacles(),original.cones(),original.runoff(),original.pitLane(),config);
        assertEquals(layout.ground(),other.landscape().ground());
        assertTrue(other.landscape().trees().isEmpty());
        assertEquals(original.obstacles(),other.obstacles());
    }
}
