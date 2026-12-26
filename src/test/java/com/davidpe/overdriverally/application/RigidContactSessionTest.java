package com.davidpe.overdriverally.application;

import static org.junit.jupiter.api.Assertions.*;
import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.application.race.RaceDriver;
import com.davidpe.overdriverally.application.race.RaceRivalCatalog;
import com.davidpe.overdriverally.domain.collision.CollisionSolver;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.race.RaceScore;
import com.davidpe.overdriverally.domain.race.TimeOfDay;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

class RigidContactSessionTest {
  private static final double STEP=1d/120;
  private static final float PROGRESS=29_000f;
  private static final CollisionSolver GEOMETRY=new CollisionSolver();

  record Fixture(TrackSession session,List<Astra> cars) {}

  // Real race state, with a reproducible parallel/oblique incident on the asphalt. No
  // position, yaw or velocity is injected after the fixture's starting state.
  static Fixture fixture(int cars) throws ReflectiveOperationException {
    var drivers=new ArrayList<RaceDriver>();drivers.add(new RaceDriver("player","Player",CarCatalog.astra()));
    drivers.addAll(RaceRivalCatalog.production().subList(0,cars-1));
    var session=new TrackSession(TrackDefinition.FIRST_CIRCUIT,
        com.davidpe.overdriverally.domain.ambient.BirdConfig.defaults(),new SplittableRandom(2));
    session.configureRace(RaceScore.Phase.RACE,drivers,drivers.stream().map(RaceDriver::id).toList(),
        3,TimeOfDay.DAY,true);
    while(session.raceStarting())session.step(DrivingActions.neutral(),STEP);
    var field=TrackSession.class.getDeclaredField("raceRivals");field.setAccessible(true);
    List<Astra> all=new ArrayList<>();all.add(session.astra());
    for(Object participant:(List<?>)field.get(session)) {
      var v=participant.getClass().getDeclaredField("vehicle");v.setAccessible(true);
      var vehicle=v.get(participant);
      var a=vehicle.getClass().getDeclaredField("astra");a.setAccessible(true);
      all.add((Astra)a.get(vehicle));
    }
    PracticeTrack t=session.definition().track();
    var centre=t.pointAt(PROGRESS);var tangent=t.tangentAt(PROGRESS);
    float h=(float)Math.toDegrees(Math.atan2(tangent.x(),tangent.y()));
    float fx=tangent.x(),fy=tangent.y(),rx=fy,ry=-fx;
    // Player moving laterally into the rear quarter of the adjacent car at speed.
    place(all.get(0),centre.x()+rx*-41,centre.y()+ry*-41,h,fx*720+rx*180,fy*720+ry*180);
    place(all.get(1),centre.x()+fx*19,centre.y()+fy*19,h,fx*680,fy*680);
    if(cars>2)place(all.get(2),centre.x()+rx*38+fx*35,centre.y()+ry*38+fy*35,h,fx*660-rx*45,fy*660-ry*45);
    for(int i=3;i<cars;i++) {
      float lane=(i-4)*55,along=-140;
      place(all.get(i),centre.x()+rx*lane+fx*along,centre.y()+ry*lane+fy*along,h,fx*620,fy*620);
    }
    session.pause();
    return new Fixture(session,List.copyOf(all));
  }
  static Fixture strongFixture() throws ReflectiveOperationException {
    Fixture f=fixture(2);
    var t=f.session.definition().track();var c=t.pointAt(PROGRESS);var tangent=t.tangentAt(PROGRESS);
    float h=(float)Math.toDegrees(Math.atan2(tangent.x(),tangent.y()));
    float fx=tangent.x(),fy=tangent.y(),rx=fy,ry=-fx;
    // Strong rear-quarter impact at a substantial closing lateral velocity, close to
    // racing speed. A and B have explicitly different headings and velocities.
    place(f.cars.get(0),c.x()-fx*40-rx*60,c.y()-fy*40-ry*60,h+25,
        fx*800+rx*450,fy*800+ry*450);
    place(f.cars.get(1),c.x(),c.y(),h,fx*600,fy*600);
    f.session.pause();
    return f;
  }

  @Test void strongQuarterImpactProducesMoreYawAndSeparationThanLightRoce() throws Exception {
    var light=run(120,2);
    var strong=run(120,strongFixture());
    assertTrue(strong.maxYaw>1.8f && strong.maxYaw>light.maxYaw+.2f,
        "stronger offset impact should turn more, not merely stop");
    assertTrue(strong.maxRivalYaw>.9f && strong.maxRivalYaw>light.maxRivalYaw+.2f,
        "the other car also physically rotates");
    // Previously measured at 55.64 u and 38 contacts within 1 s. The same fixture
    // must separate perceptibly rather than sticking, without synthetic nudges.
    assertTrue(strong.separation>75, "at least two car widths of separation within a second");
    assertTrue(strong.impulses<=5, "avoid a train of repetitive micro-contacts");
    assertTrue(strong.playerTravel>60&&strong.rivalTravel>60);
    assertTrue(strong.separation>35);
    assertFrameEquivalent(strong,run(30,strongFixture()));
  }

  static Fixture rivalOnlyFixture() throws ReflectiveOperationException {
    var f=fixture(3);
    var session=f.session;var cars=f.cars;
    var track=session.definition().track();var c=track.pointAt(PROGRESS);var t=track.tangentAt(PROGRESS);
    float h=(float)Math.toDegrees(Math.atan2(t.x(),t.y()));
    float fx=t.x(),fy=t.y(),rx=fy,ry=-fx;
    var player=track.pointAt(PROGRESS-1800);
    place(cars.get(0),player.x(),player.y(),h,0,0);
    place(cars.get(1),c.x()-fx*40-rx*60,c.y()-fy*40-ry*60,h+25,
        fx*800+rx*450,fy*800+ry*450);
    place(cars.get(2),c.x(),c.y(),h,fx*600,fy*600);
    session.pause();
    return f;
  }

  @Test void rivalsCollideWithEachOtherWhileThePlayerIsFarAway() throws Exception {
    var f=rivalOnlyFixture();
    var session=f.session;var cars=f.cars;
    var player=cars.get(0).snapshot();
    float yawA=0,yawB=0;
    for(int tick=0;tick<120;tick++) {
      session.step(DrivingActions.neutral().withStabilityControl(true),STEP);
      yawA=Math.max(yawA,Math.abs(cars.get(1).yawRateRadPerSecond()));
      yawB=Math.max(yawB,Math.abs(cars.get(2).yawRateRadPerSecond()));
      assertFalse(GEOMETRY.overlaps(pose(cars.get(1)),TrackContactResolver.vehicleFootprint(),
          pose(cars.get(2)),TrackContactResolver.vehicleFootprint()));
    }
    assertTrue(session.carPairImpulseCount()>0,"actual rival-rival impulse");
    assertEquals(0,session.trainingRivalImpulseCount(),"player has no part in this impact");
    assertEquals(player.x(),session.astra().x(),.01);
    assertEquals(player.y(),session.astra().y(),.01);
    assertTrue(yawA>.8f&&yawB>.5f,"both NPCs receive physical angular velocity");
    assertTrue(dist(cars.get(1).snapshot(),cars.get(2).snapshot())>50);
  }

  static void place(Astra car,float x,float y,float h,float vx,float vy) {
    car.setPosition(x,y);car.setHeadingDegrees(h);car.setVelocity(vx,vy);
  }
  static DrivingActions held(){return new DrivingActions(1,0,0,false,true);}

  @Test void sideImpactKeepsMovingBothCarsAndProducesRealYawAtDifferentFrameRates() throws Exception {
    var a=run(30,2);var b=run(60,2);var c=run(120,2);
    assertFrameEquivalent(a,b);assertFrameEquivalent(a,c);
    assertTrue(a.impulses>0);assertTrue(a.maxYaw>.1);
    assertTrue(a.maxRivalYaw>.1);assertTrue(a.playerTravel>60);assertTrue(a.rivalTravel>60);
    assertTrue(a.separation>35,"after the collision the centres separate instead of sticking");
  }
  @Test void crowdedSixCarIncidentRemainsFiniteAndDoesNotOverlapOrAwardLaps() throws Exception {
    var r=run(120,6);
    assertTrue(r.impulses>0);assertTrue(r.separation>35);
    assertEquals(6,r.end.size());
  }

  private static Run run(int fps,int count) throws Exception {
    return run(fps,fixture(count));
  }
  private static Run run(int fps,Fixture f) {
    var s=f.session;int count=f.cars.size();
    var start=f.cars.stream().map(Astra::snapshot).toList();
    float yaw=0,rivalYaw=0;boolean impact=false;
    for(int i=0;i<fps;i++) {
      s.step(held(),1d/fps);
      impact|=s.trainingRivalImpulseCount()>0;
      yaw=Math.max(yaw,Math.abs(s.astra().yawRateRadPerSecond()));
      rivalYaw=Math.max(rivalYaw,Math.abs(f.cars.get(1).yawRateRadPerSecond()));
      for(Astra car:f.cars)assertTrue(Float.isFinite(car.x())&&Float.isFinite(car.y())&&Float.isFinite(car.speed()));
      for(int a=0;a<count;a++)for(int b=a+1;b<count;b++) {
        var aa=f.cars.get(a);var bb=f.cars.get(b);
        assertFalse(GEOMETRY.overlaps(pose(aa),TrackContactResolver.vehicleFootprint(),pose(bb),
            TrackContactResolver.vehicleFootprint()),"overlap at frame "+i+" pair "+a+"/"+b);
      }
    }
    assertTrue(impact,"real collision, not just close traffic");
    assertTrue(s.raceStandings().stream().allMatch(row->row.completedLaps()==0));
    var finish=f.cars.stream().map(Astra::snapshot).toList();
    var a=finish.get(0);var b=finish.get(1);
    return new Run(s.trainingRivalImpulseCount(),yaw,rivalYaw,
        dist(a,start.get(0)),dist(b,start.get(1)),dist(a,b),finish);
  }
  private static CollisionSolver.Pose pose(Astra a){return new CollisionSolver.Pose(a.x(),a.y(),a.headingDegrees());}
  private static float dist(Astra.Snapshot a,Astra.Snapshot b){return (float)Math.hypot(a.x()-b.x(),a.y()-b.y());}
  private static void assertFrameEquivalent(Run a,Run b) {
    assertEquals(a.impulses,b.impulses);
    for(int i=0;i<a.end.size();i++) {
      var p=a.end.get(i);var q=b.end.get(i);
      assertEquals(p.x(),q.x(),.02);assertEquals(p.y(),q.y(),.02);
      assertEquals(p.headingDegrees(),q.headingDegrees(),.02);
      assertEquals(p.speed(),q.speed(),.02);
    }
  }
  private record Run(long impulses,float maxYaw,float maxRivalYaw,float playerTravel,float rivalTravel,
                     float separation,List<Astra.Snapshot> end) {}
}
