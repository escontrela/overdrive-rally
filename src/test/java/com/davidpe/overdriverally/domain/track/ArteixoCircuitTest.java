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
    @Test void mappedPonteJunctionKeepsTheRacingLaneFencedAndHousesOutside(){
        var track=C.track();var config=C.sceneryConfiguration().landscape();
        var interval=config.plainKerbSections().getFirst();
        assertTrue(interval.span()>1200);
        // Both actual solid guardrail runs span the whole junction without gaps.
        for(var side:TrackSide.values()){
            for(float q=interval.startProgress()+50;q<interval.endProgress()-50;q+=50){
                final float progress=q;
                assertTrue(C.runoff().barrier().runs().stream().filter(r->r.side()==side)
                    .anyMatch(r->r.points().getFirst().progress()<=progress
                        &&r.points().getLast().progress()>=progress),side+" at "+q);
            }
        }
        var houses=C.landscape().furniture().stream().filter(p->p.kind()==SceneryPlacement.Kind.URBAN_HOUSE).toList();
        assertTrue(houses.size()>=17,"mapped local roofs");
        var island=ArteixoCircuit.point(264,274);
        var surface=new TrackSurface(track,C.runoff().sand(),C.pitLane());
        assertFalse(surface.isAsphaltLike(island.x(),island.y()));
        assertTrue(config.cover().stream().filter(p->p.kind()==CircuitLandscape.CoverKind.SIDEWALK)
                .anyMatch(p->CircuitLandscape.inside(p.points(),island.x(),island.y())));
        var dirt=ArteixoCircuit.point(210,245);
        assertTrue(config.cover().stream().filter(p->p.kind()==CircuitLandscape.CoverKind.EARTH)
                .anyMatch(p->CircuitLandscape.inside(p.points(),dirt.x(),dirt.y())));
        var continuation=ArteixoCircuit.point(290,242);
        assertTrue(config.cover().stream().filter(p->p.kind()==CircuitLandscape.CoverKind.STREET)
                .anyMatch(p->CircuitLandscape.inside(p.points(),continuation.x(),continuation.y())));
        assertFalse(surface.isAsphaltLike(continuation.x(),continuation.y()));
    }

    @Test void deputacionHasItsOwnLandmarksAndClosedCompetitionRoute(){
        var track=C.track();var land=C.landscape();var config=C.sceneryConfiguration().landscape();
        var plain=config.plainKerbSections().get(1);
        assertTrue(plain.span()>1000);
        for(var side:TrackSide.values())for(float q=plain.startProgress()+50;q<plain.endProgress()-50;q+=50){
            final float progress=q;
            assertTrue(C.runoff().barrier().runs().stream().filter(r->r.side()==side)
                .anyMatch(r->r.points().getFirst().progress()<=progress&&r.points().getLast().progress()>=progress));
        }
        assertEquals(2,land.furniture().stream().filter(p->p.kind()==SceneryPlacement.Kind.URBAN_LANDMARK && p.center().y()>0).count());
        assertTrue(land.furniture().stream().filter(p->p.kind()==SceneryPlacement.Kind.TRUCK).count()>=10,"truck yard");
        assertTrue(land.trees().stream().anyMatch(p->p.id().contains("deputacion-river-bank")));
        var island=ArteixoCircuit.point(-6.7f,-404.3f);
        assertFalse(track.isAsphalt(island.x(),island.y()));
        var outgoing=ArteixoCircuit.point(48,-425);
        assertFalse(track.isAsphalt(outgoing.x(),outgoing.y()));
        assertTrue(config.cover().stream().filter(p->p.kind()==CircuitLandscape.CoverKind.STREET)
            .anyMatch(p->CircuitLandscape.inside(p.points(),outgoing.x(),outgoing.y())));
    }

    @Test void whiteComplexParkingAccessReachesStreetVisuallyButNotTheRaceLane(){
        var track=C.track();var config=C.sceneryConfiguration().landscape();
        var mouth=ArteixoCircuit.point(41.96f,-310.83f);
        var ramp=ArteixoCircuit.point(53.5f,-317.3f);
        assertTrue(config.cover().stream().filter(p->p.kind()==CircuitLandscape.CoverKind.STREET)
            .anyMatch(p->CircuitLandscape.inside(p.points(),mouth.x(),mouth.y())));
        assertTrue(config.cover().stream().filter(p->p.kind()==CircuitLandscape.CoverKind.STREET)
            .anyMatch(p->CircuitLandscape.inside(p.points(),ramp.x(),ramp.y())));
        assertTrue(track.isAsphalt(mouth.x(),mouth.y()));
        var surface=new TrackSurface(track,C.runoff().sand(),C.pitLane());
        assertFalse(surface.isDrivableAsphalt(ramp.x(),ramp.y()));
        float projection=track.projectionAt(mouth.x(),mouth.y()).progress();
        assertTrue(config.plainKerbSections().get(1).contains(projection));
        for(var side:TrackSide.values())for(float q=projection-100;q<projection+100;q+=5){
            final float progress=q;assertTrue(C.runoff().barrier().runs().stream().filter(r->r.side()==side)
                .anyMatch(r->covers(r,progress,track.centerlineLength())));
        }
    }

    @Test void arsenioSchoolAndCommercialDistrictStayOutsideTheRaceLane(){
        var track=C.track();var land=C.landscape();var config=C.sceneryConfiguration().landscape();
        var plain=config.plainKerbSections().get(2);
        assertTrue(plain.span()>1000);
        for(var side:TrackSide.values())for(float q=plain.startProgress()+50;q<plain.endProgress()-50;q+=50){
            final float progress=q;
            assertTrue(C.runoff().barrier().runs().stream().filter(r->r.side()==side)
                .anyMatch(r->covers(r,progress,track.centerlineLength())),side+" at "+q);
        }
        var shops=land.furniture().stream().filter(p->p.kind()==SceneryPlacement.Kind.URBAN_COMMERCIAL).toList();
        assertEquals(4,shops.size());
        for(int variant=0;variant<4;variant++){
            final int v=variant;assertTrue(shops.stream().anyMatch(p->p.variant()==v));
        }
        assertTrue(land.furniture().stream().filter(p->p.kind()==SceneryPlacement.Kind.URBAN_LANDMARK&&p.center().y()<0).count()>=6);
        assertTrue(land.furniture().stream().filter(p->p.kind()==SceneryPlacement.Kind.CAR&&p.center().y()<-4500).count()>=35,
            "supermarket parking");
        assertTrue(config.cover().stream().anyMatch(p->p.kind()==CircuitLandscape.CoverKind.COURT));
        var sideStreet=ArteixoCircuit.point(-247,433);
        assertFalse(track.isAsphalt(sideStreet.x(),sideStreet.y()));
    }

    @Test void figueiroaRoundaboutAndIndustrialRoofStayOutsideTheRaceLane(){
        var track=C.track();var land=C.landscape();var config=C.sceneryConfiguration().landscape();
        var plain=config.plainKerbSections().get(3);
        assertTrue(plain.span()>1000);
        for(var side:TrackSide.values())for(float q=plain.startProgress()+25;q<plain.endProgress()-25;q+=25){
            final float progress=q;
            assertTrue(C.runoff().barrier().runs().stream().filter(r->r.side()==side)
                .anyMatch(r->covers(r,progress,track.centerlineLength())),side+" at "+q);
        }
        var roofs=land.furniture().stream().filter(p->p.kind()==SceneryPlacement.Kind.URBAN_INDUSTRIAL_CUSTOM).toList();
        assertTrue(roofs.stream().anyMatch(p->p.variant()==0 && p.width()>2500),"asymmetric blue hall");
        assertTrue(roofs.stream().anyMatch(p->p.variant()==1),"workshop");
        assertTrue(land.furniture().stream().filter(p->p.kind()==SceneryPlacement.Kind.CAR&&p.center().x()<-160*TrackDistanceScale.WORLD_UNITS_PER_METRE&&p.center().y()>180*TrackDistanceScale.WORLD_UNITS_PER_METRE).count()>=10,"painted roadside spaces");
        var island=ArteixoCircuit.point(-210,-292.5f);
        assertFalse(track.isAsphalt(island.x(),island.y()));
        assertTrue(config.cover().stream().filter(p->p.kind()==CircuitLandscape.CoverKind.GREEN)
            .anyMatch(p->CircuitLandscape.inside(p.points(),island.x(),island.y())));
        var approach=ArteixoCircuit.point(-230,-370);
        assertFalse(track.isAsphalt(approach.x(),approach.y()));
        assertTrue(config.cover().stream().filter(p->p.kind()==CircuitLandscape.CoverKind.STREET)
            .anyMatch(p->CircuitLandscape.inside(p.points(),approach.x(),approach.y())));
    }

    @Test void southernCrossingsAreRealPaintOnTheAsphaltAndTheCornerIsRecognizable(){
        var track=C.track();var config=C.sceneryConfiguration().landscape();
        var markings=config.cover().stream().filter(p->p.kind()==CircuitLandscape.CoverKind.TRACK_MARKING).toList();
        assertTrue(markings.size()>=90);
        // Marks extend well beyond the restaurant over the mapped river bridge.
        for(var target:new float[][]{{25,480},{112,425},{180,384}}){
            var at=ArteixoCircuit.point(target[0],target[1]);float progress=track.projectionAt(at.x(),at.y()).progress();
            assertTrue(markings.stream().anyMatch(m->Math.abs(track.projectionAt(m.points().getFirst().x(),m.points().getFirst().y()).progress()-progress)<100),"lane paint at "+progress);
        }
        for(var mark:markings)for(var v:mark.points())assertTrue(track.isAsphalt(v.x(),v.y()));
        for(var xy:ArteixoFisterraSouthGeography.CROSSINGS){
            var x=ArteixoCircuit.point(xy[0],xy[1]);float p=track.projectionAt(x.x(),x.y()).progress();
            long stripes=markings.stream().filter(m->Math.abs(track.projectionAt(m.points().getFirst().x(),m.points().getFirst().y()).progress()-p)<70).count();
            assertTrue(stripes>=9,"zebra at "+p+": "+stripes);
        }
        var furniture=C.landscape().furniture();
        assertTrue(furniture.stream().anyMatch(x->x.kind()==SceneryPlacement.Kind.URBAN_CORNER));
        assertTrue(furniture.stream().anyMatch(x->x.kind()==SceneryPlacement.Kind.URBAN_LANDMARK&&Math.abs(x.center().x()+25.5*TrackDistanceScale.WORLD_UNITS_PER_METRE)<1
            && Math.abs(x.center().y()+484.5*TrackDistanceScale.WORLD_UNITS_PER_METRE)<1),"white restaurant");
        var lawn=ArteixoCircuit.point(-179,513);
        assertTrue(config.cover().stream().filter(p->p.kind()==CircuitLandscape.CoverKind.GREEN)
            .anyMatch(p->CircuitLandscape.inside(p.points(),lawn.x(),lawn.y())));
    }

    @Test void urbanLanePaintCoversTheLoopAndGadisCrossingWithoutHidingTheGrid(){
        var track=C.track();var config=C.sceneryConfiguration().landscape();
        var markings=config.cover().stream().filter(p->p.kind()==CircuitLandscape.CoverKind.TRACK_MARKING).toList();
        assertTrue(markings.size()>400,"one set of loop-wide marks");
        var centres=markings.stream().map(m->{
            float x=0,y=0;for(var v:m.points()){x+=v.x();y+=v.y();}
            return track.projectionAt(x/m.points().size(),y/m.points().size()).progress();
        }).toList();
        for(float p=150;p<track.centerlineLength()-740;p+=300){
            final float progress=p;
            assertTrue(centres.stream().anyMatch(q->Math.abs(q-progress)<110),"lane paint at "+p);
        }
        var gadis=ArteixoCircuit.point(-110.31f,353.43f);float crossing=track.projectionAt(gadis.x(),gadis.y()).progress();
        assertTrue(centres.stream().filter(p->Math.abs(p-crossing)<35).count()>=10,"Gadis zebra");
        for(var slot:C.startGrid().orElseThrow().slots()){
            var c=slot.frame().centre();float p=track.projectionAt(c.x(),c.y()).progress();
            assertTrue(centres.stream().noneMatch(q->Math.min(Math.abs(q-p),track.centerlineLength()-Math.abs(q-p))<65));
        }
        assertTrue(TrackDefinition.FIRST_CIRCUIT.sceneryConfiguration().landscape().cover().stream()
            .noneMatch(m->m.kind()==CircuitLandscape.CoverKind.TRACK_MARKING));
        assertTrue(SpaCircuit.create().sceneryConfiguration().landscape().cover().stream()
            .noneMatch(m->m.kind()==CircuitLandscape.CoverKind.TRACK_MARKING));
    }

    @Test void cupolaAccessConnectsToTheMainAvenueVisually(){
        var track=C.track();var config=C.sceneryConfiguration().landscape();
        var ramp=ArteixoCircuit.point(81,430);var mouth=ArteixoCircuit.point(87.66f,441.46f);
        assertTrue(config.cover().stream().filter(p->p.kind()==CircuitLandscape.CoverKind.STREET)
            .anyMatch(p->CircuitLandscape.inside(p.points(),ramp.x(),ramp.y())));
        assertTrue(config.cover().stream().filter(p->p.kind()==CircuitLandscape.CoverKind.STREET)
            .anyMatch(p->CircuitLandscape.inside(p.points(),mouth.x(),mouth.y())));
        assertFalse(new TrackSurface(track,C.runoff().sand(),C.pitLane()).isDrivableAsphalt(ramp.x(),ramp.y()));
        float projection=track.projectionAt(mouth.x(),mouth.y()).progress();
        for(var side:TrackSide.values())for(float q=projection-100;q<projection+100;q+=5){
            final float progress=q;assertTrue(C.runoff().barrier().runs().stream().filter(r->r.side()==side)
                .anyMatch(r->covers(r,progress,track.centerlineLength())));
        }
    }

    @Test void secondaryStreetsAtTheCupolaHaveTheirOwnLanePaint(){
        var config=C.sceneryConfiguration().landscape();
        var local=ArteixoCircuit.point(81,430);
        var paint=config.cover().stream().filter(p->p.kind()==CircuitLandscape.CoverKind.ROAD_MARKING)
            .filter(p->p.points().size()==4)
            .filter(p->p.points().stream().anyMatch(v->Math.hypot(v.x()-local.x(),v.y()-local.y())<210))
            .toList();
        assertTrue(paint.size()>=2,"secondary street paint");
        // Generic CITY_STREET segments use the same generator, not the racing surface.
        assertTrue(C.landscape().ground().stream().filter(g->g.kind()==CircuitLandscape.GroundKind.CITY_STREET)
            .anyMatch(g->!UrbanRoadMarkings.secondaryDashes(g.points(),g.width()).isEmpty()));
    }

    private static boolean covers(GuardBarrier.Run run,float q,float length){
        var points=run.points();
        for(int i=1;i<points.size();i++){
            float a=points.get(i-1).progress(),b=points.get(i).progress();
            if(a<=b ? a<=q&&q<=b : q>=a||q<=b) return true;
        }
        return false;
    }

    @Test void realInspiredLandmarksAndNightAudienceStayPresentationOnly(){
        var scene=C.scenery();var land=C.landscape();
        assertEquals(CircuitLandscape.GroundTheme.URBAN,land.theme());
        assertEquals(2,land.ground().stream().filter(g->g.kind()==CircuitLandscape.GroundKind.SPORTS_PITCH).count());
        assertTrue(land.ground().stream().anyMatch(g->g.kind()==CircuitLandscape.GroundKind.RIVER));
        assertTrue(land.ground().stream().filter(g->g.kind()==CircuitLandscape.GroundKind.CITY_STREET).count()>20);
        assertTrue(land.furniture().size()>100);
        assertTrue(land.furniture().stream().anyMatch(x->x.kind()==SceneryPlacement.Kind.INDUSTRIAL_HALL));
        // The three commercial lots now use their real individual bays rather than generic event zones.
        assertTrue(scene.zones().size()>=2);
        assertTrue(CircuitLighting.plan(C,scene.zones(),land.furniture()).size()>100);
        assertTrue(CircuitAudience.plan(C,scene,land,CircuitScenery.Mode.COMPETITION).placements().size()>50);
    }
}
