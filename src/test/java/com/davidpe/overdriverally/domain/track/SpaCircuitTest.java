package com.davidpe.overdriverally.domain.track;

import com.davidpe.overdriverally.application.track.PlayableCircuit;
import com.davidpe.overdriverally.domain.race.CheckpointLapTracker;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SpaCircuitTest {
    @Test void raceCatalogHasTwoIndependentPlayableCircuits() {
        var entries=PlayableCircuit.simpleRaceProduction();
        assertEquals(2,entries.size());
        assertSame(TrackDefinition.FIRST_CIRCUIT,entries.getFirst().definition());
        var spa=entries.getLast().definition();
        assertEquals(SpaCircuit.ID,spa.id());
        assertNotSame(entries.getFirst().definition().track(),spa.track());
        assertEquals(6,spa.startGrid().orElseThrow().slots().size());
        assertEquals(6,spa.pitBuildings().size());
        assertTrue(spa.track().centerlineLength()>TrackDefinition.FIRST_CIRCUIT.track().centerlineLength());
        assertEquals(12,spa.track().checkpoints().size());
        assertDoesNotThrow(()->new CheckpointLapTracker(spa));
    }
    @Test void spaTimingUsesOwnSectorBoundariesAndRejectsShortcuts() {
        var spa=PlayableCircuit.simpleRaceProduction().getLast().definition();
        var track=spa.track(); var tracker=new CheckpointLapTracker(spa);
        float len=track.centerlineLength();var previous=track.pointAt(-60);
        for(float p=-40;p<len+80;p+=20) {
            var next=track.pointAt(p);
            tracker.step(previous.x(),previous.y(),next.x(),next.y(),.02);
            previous=next;
        }
        assertEquals(1,tracker.completedLaps().size());
        var lap=tracker.completedLaps().getFirst();
        assertTrue(lap.sector1()>0 && lap.sector2()>0 && lap.sector3()>0);
        assertEquals(lap.seconds(),lap.sector1()+lap.sector2()+lap.sector3(),.00001);
        var shortcut=new CheckpointLapTracker(spa);
        var before=track.pointAt(-50);var after=track.pointAt(50);
        shortcut.step(before.x(),before.y(),after.x(),after.y(),1);
        shortcut.step(after.x(),after.y(),before.x(),before.y(),1);
        shortcut.step(before.x(),before.y(),after.x(),after.y(),1);
        assertTrue(shortcut.completedLaps().isEmpty());
        assertEquals(6,PracticeTrackPitStalls.createRace(track,spa.pitLane(),6).size());
    }

    @Test void spaHasIndependentSafeLandscapeAndAttendance() {
        var spa=PlayableCircuit.simpleRaceProduction().getLast().definition();
        var scene=spa.scenery();var land=spa.landscape();
        assertEquals(CircuitLandscape.GroundTheme.PAVED,land.theme());
        assertEquals(CircuitLandscape.GroundTheme.GRASS,TrackDefinition.FIRST_CIRCUIT.landscape().theme());
        long services=scene.zones().stream().filter(z->z.kind()==CircuitScenery.ZoneKind.SERVICE).count();
        assertTrue(services>=20);
        assertTrue(scene.zones().stream().filter(z->z.kind()==CircuitScenery.ZoneKind.SERVICE)
            .filter(z->Math.abs(spa.track().lateralDistanceAt(z.center().x(),z.center().y()))<450).count()>=15);
        assertEquals(7+services,land.ground().stream().filter(g->g.kind()==CircuitLandscape.GroundKind.PARK).count());
        assertTrue(land.trees().size()<120);
        var props=scene.scene(spa,land,CircuitScenery.Mode.COMPETITION);
        assertTrue(props.stream().filter(p->p.kind()==SceneryPlacement.Kind.BUILDING).count()>=25);
        assertTrue(TrackDefinition.FIRST_CIRCUIT.scenery().zones().stream().noneMatch(z->z.kind()==CircuitScenery.ZoneKind.SERVICE));
        assertTrue(scene.zones().size()>=12);
        var event=CircuitAudience.plan(spa,scene,land,CircuitScenery.Mode.COMPETITION);
        assertTrue(event.seated().size()>2000);assertTrue(event.clusters().size()>20);
        assertEquals(event.seatCapacity()*94/100,event.seated().size());
        assertTrue(CircuitAudience.plan(spa,scene,land,CircuitScenery.Mode.FREE_TRAINING).placements().isEmpty());
        assertTrue(CircuitLighting.plan(spa,scene.zones(),land.furniture()).size()>100);
    }
}
