package com.davidpe.overdriverally.domain.track;

import com.davidpe.overdriverally.application.track.PlayableCircuit;
import com.davidpe.overdriverally.domain.race.CheckpointLapTracker;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ArteixoCircuitTest {
    private static final TrackDefinition C=PlayableCircuit.production().stream().filter(c->c.descriptor().id().equals("arteixo")).findFirst().orElseThrow().definition();
    @Test void routePreservesUrbanScaleAndAllGates() {
        assertEquals(ArteixoCircuit.ID,C.id());
        assertEquals(ArteixoCircuit.MAPPED_ROUTE_METRES,C.track().centerlineLength()/TrackDistanceScale.WORLD_UNITS_PER_METRE,40);
        assertEquals(10,C.track().checkpoints().size());
        assertEquals(6,C.startGrid().orElseThrow().slots().size());
        var tracker=new CheckpointLapTracker(C);var track=C.track();var prev=track.pointAt(-60);
        for(float p=-40;p<track.centerlineLength()+80;p+=20){var next=track.pointAt(p);tracker.step(prev.x(),prev.y(),next.x(),next.y(),.02);prev=next;}
        assertEquals(1,tracker.completedLaps().size());
    }
    @Test void parkingPitHasSixIndependentStallsAndSafeFence() {
        var lane=C.pitLane();var track=C.track();var stalls=PracticeTrackPitStalls.createRace(track,lane,6);
        assertEquals(6,stalls.size());
        // In the east-side mapped parking strip of the football field, within the race's local frame.
        for(var stall:stalls){float x=stall.position().x()/TrackDistanceScale.WORLD_UNITS_PER_METRE;float y=-stall.position().y()/TrackDistanceScale.WORLD_UNITS_PER_METRE;
            assertTrue(x>-125 && x<-65);assertTrue(y>-85 && y<70);assertTrue(lane.isDrivable(stall.position().x(),stall.position().y()));}
        assertTrue(C.runoff().barrier().obstacles().stream().anyMatch(o->o.id().startsWith("PIT-PERIMETER")));
        for(var o:C.runoff().barrier().obstacles())for(var piece:o.pieces())for(var v:piece.vertices()){
            assertFalse(track.isAsphalt(v.x(),v.y()),o.id());assertFalse(lane.isDrivable(v.x(),v.y()),o.id());}
        assertTrue(C.runoff().barrier().segmentCount()>2800);
    }
    @Test void mappedLandCoverVariesByUrbanDistrictWithoutChangingPhysics(){
        var cover=C.sceneryConfiguration().landscape().cover();
        assertTrue(cover.size()>100);
        for(var kind:CircuitLandscape.CoverKind.values())
            assertTrue(cover.stream().anyMatch(p->p.kind()==kind),kind.name());
        assertTrue(TrackDefinition.FIRST_CIRCUIT.sceneryConfiguration().landscape().cover().isEmpty());
        assertTrue(SpaCircuit.create().sceneryConfiguration().landscape().cover().isEmpty());
        var pit=C.pitLane();
        for(var stall:PracticeTrackPitStalls.createRace(C.track(),pit,6))
            assertTrue(pit.isDrivable(stall.position().x(),stall.position().y()));
    }
    @Test void realInspiredLandmarksAndNightAudienceStayPresentationOnly(){
        var scene=C.scenery();var land=C.landscape();
        assertEquals(CircuitLandscape.GroundTheme.URBAN,land.theme());
        assertEquals(2,land.ground().stream().filter(g->g.kind()==CircuitLandscape.GroundKind.SPORTS_PITCH).count());
        assertTrue(land.ground().stream().anyMatch(g->g.kind()==CircuitLandscape.GroundKind.RIVER));
        assertTrue(land.ground().stream().filter(g->g.kind()==CircuitLandscape.GroundKind.CITY_STREET).count()>20);
        assertTrue(land.furniture().size()>100);
        assertTrue(land.furniture().stream().anyMatch(x->x.kind()==SceneryPlacement.Kind.INDUSTRIAL_HALL));
        assertTrue(scene.zones().size()>=4);
        assertTrue(CircuitLighting.plan(C,scene.zones(),land.furniture()).size()>100);
        assertTrue(CircuitAudience.plan(C,scene,land,CircuitScenery.Mode.COMPETITION).placements().size()>50);
    }
}
