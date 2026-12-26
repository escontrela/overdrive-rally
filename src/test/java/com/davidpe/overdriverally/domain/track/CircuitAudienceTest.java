package com.davidpe.overdriverally.domain.track;

import com.davidpe.overdriverally.application.TrackSession;
import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.application.race.RaceDriver;
import com.davidpe.overdriverally.application.race.RaceRivalCatalog;
import com.davidpe.overdriverally.domain.race.RaceScore;
import com.davidpe.overdriverally.domain.race.TimeOfDay;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.davidpe.overdriverally.domain.track.CircuitScenery.Mode.*;

class CircuitAudienceTest {
    private static final TrackDefinition MONZA=TrackDefinition.FIRST_CIRCUIT;
    private static final CircuitScenery SCENE=MONZA.scenery();
    private static final CircuitLandscape LAND=MONZA.landscape();

    @Test void raceAndQualifyingShareAttendanceAndTrainingStaysQuiet(){
        var free=new TrackSession(MONZA);
        assertEquals(FREE_TRAINING,free.sceneryMode());
        var duel=new TrackSession(MONZA);duel.configureDuel(3,TimeOfDay.NIGHT);
        assertEquals(ONE_TO_ONE,duel.sceneryMode());
        for(var mode:RaceScore.Phase.values()){
            var drivers=new ArrayList<RaceDriver>();drivers.add(new RaceDriver("player","Player",CarCatalog.astra()));
            drivers.addAll(RaceRivalCatalog.production());
            var session=new TrackSession(MONZA);
            session.configureRace(mode,drivers,drivers.stream().map(RaceDriver::id).toList(),3,TimeOfDay.DAY,true);
            assertEquals(COMPETITION,session.sceneryMode());
        }
        assertEquals(SCENE.scene(MONZA,LAND,FREE_TRAINING),SCENE.scene(MONZA,LAND,ONE_TO_ONE));
        assertTrue(CircuitAudience.plan(MONZA,SCENE,LAND,FREE_TRAINING).placements().isEmpty());
        var crowd=CircuitAudience.plan(MONZA,SCENE,LAND,COMPETITION);
        assertEquals(crowd,CircuitAudience.plan(MONZA,SCENE,LAND,COMPETITION));
        assertTrue(crowd.seated().size()>=2000);
        assertEquals(crowd.seatCapacity()*94/100,crowd.seated().size());
        assertTrue(crowd.clusters().size()>=12);
        assertTrue(crowd.clusters().stream().mapToInt(g->g.people().size()).sum()>250);
        assertEquals(crowd.placements().size(),crowd.placements().stream().map(SceneryPlacement::center).distinct().count());
        assertEquals(220,SCENE.placements(COMPETITION).stream().filter(p->
            p.kind()==SceneryPlacement.Kind.CAR||p.kind()==SceneryPlacement.Kind.SUV).count());
    }

    @Test void crowdsStayBehindRealRailsOnGrassAndOutsideObstacleFootprints(){
        var crowd=CircuitAudience.plan(MONZA,SCENE,LAND,COMPETITION);
        var surface=new TrackSurface(MONZA.track(),MONZA.runoff().sand(),MONZA.pitLane());
        for(var g:crowd.clusters()){
            assertTrue(g.people().size()>=16);
            for(var p:g.people()){
                var b=p.bounds();
                // Every sprite stays outside physical/visual obstacles and all nine footprint samples are grass.
                for(var o:MONZA.obstacles()){
                    if(o instanceof TreePlacement tree)assertFalse(b.intersects(tree.visualBounds()));
                    else for(var q:o.pieces())assertFalse(b.intersects(q.bounds()),o.id());
                }
                for(var z:SCENE.zones())assertFalse(b.intersects(z.bounds()));
                for(var tree:LAND.trees())assertFalse(b.intersects(tree.visualBounds()));
                for(float x:new float[]{b.minX(),b.centerX(),b.maxX()})for(float y:new float[]{b.minY(),b.centerY(),b.maxY()}){
                    assertFalse(surface.isAsphaltLike(x,y));
                    assertFalse(surface.isSand(x,y));
                    assertFalse(surface.isPitLane(x,y));
                }
                var cp=p.center();
                var nearest=MONZA.runoff().barrier().runs().stream().filter(r->r.side()==g.side())
                    .flatMap(r->r.points().stream()).min(java.util.Comparator.comparingDouble(q->
                    Math.hypot(q.x()-cp.x(),q.y()-cp.y()))).orElseThrow();
                assertTrue((cp.x()-nearest.x())*nearest.normalTowardTrackX()+
                    (cp.y()-nearest.y())*nearest.normalTowardTrackY() < -8f);
                assertTrue(Math.hypot(cp.x()-nearest.x(),cp.y()-nearest.y())<100f);
            }
        }
        for(var p:crowd.seated()){
            assertFalse(surface.isAsphaltLike(p.center().x(),p.center().y()));
            assertFalse(surface.isPitLane(p.center().x(),p.center().y()));
            assertFalse(surface.isSand(p.center().x(),p.center().y()));
            assertTrue(MONZA.grandstands().stream().anyMatch(s->s.bounds().contains(p.center().x(),p.center().y()))
                    || LAND.furniture().stream().anyMatch(s->s.kind()==SceneryPlacement.Kind.GRANDSTAND
                    && s.bounds().contains(p.center().x(),p.center().y())));
        }
    }

    @Test void alternativeCircuitCanConfigureItsOwnAttendanceWithoutChangingTrackGeometry(){
        var base=MONZA.sceneryConfiguration();
        var config=new CircuitScenery.Configuration(base.requests(),base.training(),base.duel(),
                new CircuitScenery.Density(12,4,50,5),base.authoredZones(),base.landscape());
        var other=new TrackDefinition("alternate-event",MONZA.track(),MONZA.spawn(),MONZA.finishLine(),
                MONZA.brakingZones(),MONZA.obstacles(),MONZA.cones(),MONZA.runoff(),MONZA.pitLane(),config);
        var plan=CircuitAudience.plan(other,other.scenery(),other.landscape(),COMPETITION);
        assertEquals(plan.seatCapacity()/2,plan.seated().size());
        assertTrue(plan.clusters().size()>=3 && plan.clusters().size()<=5);
        assertEquals(MONZA.obstacles(),other.obstacles());
        assertEquals(MONZA.cones(),other.cones());
        assertEquals(MONZA.track(),other.track());
    }

    @Test void otherCircuitCanOptOutOfCrowdsWithoutChangingTrackGeometry(){
        var empty=new TrackDefinition("empty",MONZA.track(),MONZA.spawn(),MONZA.finishLine());
        assertTrue(empty.scenery().scene(empty,empty.landscape(),COMPETITION).isEmpty());
        assertThrows(IllegalArgumentException.class,()->new CircuitScenery.Density(22,6,101,1));
        assertThrows(IllegalArgumentException.class,()->new CircuitScenery.Density(22,6,90,65));
    }
}
