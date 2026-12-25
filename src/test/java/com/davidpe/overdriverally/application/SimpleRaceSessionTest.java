package com.davidpe.overdriverally.application;

import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.application.race.RaceDriver;
import com.davidpe.overdriverally.application.race.LastLapAnnouncement;
import com.davidpe.overdriverally.application.race.RaceRivalCatalog;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.race.RaceScore;
import com.davidpe.overdriverally.domain.race.StartLightSignal;
import com.davidpe.overdriverally.domain.race.TimeOfDay;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import java.util.ArrayList;
import java.util.List;
import java.util.HashSet;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SimpleRaceSessionTest {
  private static List<RaceDriver> drivers() {
    var d = new ArrayList<RaceDriver>();
    d.add(new RaceDriver("player","Player",CarCatalog.astra()));d.addAll(RaceRivalCatalog.production());return d;
  }
  private static TrackSession session(RaceScore.Phase phase,List<String> grid) {
    var s = new TrackSession(TrackDefinition.FIRST_CIRCUIT);
    s.configureRace(phase,drivers(),grid,3,TimeOfDay.NIGHT,true);return s;
  }
  @Test void sixUniqueSlotsAndSixExclusivePitStallsQualifyingAndRace() {
    var grid=drivers().stream().map(RaceDriver::id).toList();
    var s=session(RaceScore.Phase.QUALIFYING,grid);
    assertEquals(5,s.raceRivalViews().size());
    assertEquals(6,s.raceStalls().size());
    assertEquals(6,new HashSet<>(s.raceStalls().stream().map(stall->stall.id()).toList()).size());
    assertEquals(1,s.playerRacePosition());
    assertEquals(StartLightSignal.Aspect.RED,s.startLightSignal().aspect());
    var before=s.raceRivalViews();
    for(int i=0;i<350;i++)s.step(DrivingActions.neutral(),1.0/120);
    assertEquals(before,s.raceRivalViews());
    while(s.raceStarting())s.step(DrivingActions.neutral(),1.0/120);
    assertEquals(StartLightSignal.Aspect.GREEN,s.startLightSignal().aspect());
    for(int i=0;i<120;i++)s.step(new DrivingActions(1,0,0,false,true),1.0/120);
    assertTrue(s.raceRivalViews().stream().anyMatch(r->r.pose().speed()>0));
    assertEquals(0,s.playerLapProgress().completed());
    var order=new ArrayList<>(grid);java.util.Collections.reverse(order);
    var race=session(RaceScore.Phase.RACE,order);
    assertEquals(6,race.playerRacePosition());
    assertEquals(3,race.playerLapProgress().total());
  }
  @Test void actualSixCarQualifyingCompletesAndFeedsARealRace() {
    var grid=drivers().stream().map(RaceDriver::id).toList();
    var q=session(RaceScore.Phase.QUALIFYING,grid);
    assertEquals(List.of(0), drive(q,360), "last lap radio starts on the first timed qualifying lap");
    assertNotNull(q.raceResult());
    var completed=q.raceResult().standings().stream().filter(r->r.status()==RaceScore.Status.FINISHED).count();
    System.out.println("OVE213_QUALIFIED="+completed+" "+q.raceResult().standings());
    assertEquals(6,completed,"all drivers qualify in the deterministic fixture");
    assertTrue(q.raceResult().standings().stream().anyMatch(r->r.id().equals("player")&&r.status()==RaceScore.Status.FINISHED));
    var race=new TrackSession(TrackDefinition.FIRST_CIRCUIT);
    var ranked=q.raceResult().standings().stream().map(RaceScore.Standing::id).toList();
    race.configureRace(RaceScore.Phase.RACE,drivers(),ranked,3,TimeOfDay.DAY,true);
    assertEquals(List.of(2), drive(race,360), "last lap radio starts after two valid laps of three");
    assertNotNull(race.raceResult());
    System.out.println("OVE213_RACE="+race.raceResult().standings());
    assertEquals(6,race.raceResult().standings().stream().filter(r->r.status()==RaceScore.Status.FINISHED).count());
    assertTrue(race.raceResult().standings().stream().allMatch(r->r.completedLaps()==3));
  }
  @Test void simultaneousFuelStopsUseSeparateMarkedStalls() throws ReflectiveOperationException {
    var car=CarCatalog.trainingRival();
    var compact=new com.davidpe.overdriverally.domain.player.FuelTank.Spec(6,5.5,.004,.060);
    var npc=new com.davidpe.overdriverally.application.garage.CarDescriptor(car.id(),car.label(),car.variantNote(),
        car.frontPath(),car.sidePath(),car.drivingArt(),null,null,null,null,null,car.livery(),compact);
    var drivers=List.of(new RaceDriver("player","Player",CarCatalog.astra()),new RaceDriver("b","Driver B",npc),new RaceDriver("c","Driver C",npc));
    var s=new TrackSession(TrackDefinition.FIRST_CIRCUIT);
    s.configureRace(RaceScore.Phase.RACE,drivers,List.of("player","b","c"),10,TimeOfDay.DAY,false);
    while(s.raceStarting())s.step(DrivingActions.neutral(),1.0/120);
    var raceField=TrackSession.class.getDeclaredField("raceRivals");raceField.setAccessible(true);
    var rivals=(List<?>)raceField.get(s);
    var t=s.definition().track();
    var fork=s.definition().pitLane().forkProgress();
    var services=new ArrayList<PitServiceSession>();
    var cars=new ArrayList<com.davidpe.overdriverally.domain.player.Astra>();
    for(int i=0;i<rivals.size();i++) {
      Object participant=rivals.get(i);
      var pitField=participant.getClass().getDeclaredField("pit");pitField.setAccessible(true);
      services.add((PitServiceSession)pitField.get(participant));
      var vField=participant.getClass().getDeclaredField("vehicle");vField.setAccessible(true);
      Object vehicle=vField.get(participant);
      var aField=vehicle.getClass().getDeclaredField("astra");aField.setAccessible(true);
      var a=(com.davidpe.overdriverally.domain.player.Astra)aField.get(vehicle);cars.add(a);
      float progress=fork-130-i*100;
      var point=t.pointAt(progress);var tangent=t.tangentAt(progress);
      a.setPosition(point.x(),point.y());
      a.setHeadingDegrees((float)Math.toDegrees(Math.atan2(tangent.x(),tangent.y())));
      a.setVelocity(tangent.x()*125f,tangent.y()*125f);
    }
    s.astra().setPosition(100000,100000);s.pause();
    boolean[] serviced={false,false},refilled={false,false};
    for(int tick=0;tick<24000;tick++){
      s.step(DrivingActions.neutral(),1.0/120);
      for(int i=0;i<2;i++){
        var pit=services.get(i);var pose=cars.get(i).snapshot();
        if(pit.state()==PitServiceSession.State.SERVICE){
          assertTrue(pit.isParkedInBay(pose.x(),pose.y(),pose.headingDegrees()));
          assertFalse(services.get(1-i).isParkedInBay(pose.x(),pose.y(),pose.headingDegrees()));
          serviced[i]=true;
        }
        if(serviced[i] && pit.state()==PitServiceSession.State.RETIRING){
          assertEquals(compact.capacity(),cars.get(i).fuelSnapshot().litres(),.01);
          refilled[i]=true;
        }
      }
      if(refilled[0]&&refilled[1])break;
    }
    System.out.println("OVE213_PITS="+java.util.Arrays.toString(serviced)+" states="+services.stream().map(PitServiceSession::state).toList());
    assertTrue(serviced[0]&&serviced[1]&&refilled[0]&&refilled[1],"both low-fuel rivals must reach their own bays and refuel");
  }
  private static List<Integer> drive(TrackSession session,int simulatedSeconds) {
    var driver=new TrainingRivalPilot();
    var announcement = new LastLapAnnouncement();
    var announcements = new ArrayList<Integer>();
    for(int tick=0;tick<(simulatedSeconds+4)*120&&session.raceResult()==null;tick++) {
      var traffic=session.raceRivalViews().stream().map(v->TrainingTrafficDecision.VehicleView.from(v.pose())).toList();
      var actions=driver.actions(session.astra().snapshot(),session.definition().track(),traffic,session.definition().obstacles(),session.playerSlipstream());
      session.step(actions,1.0/120);
      if (announcement.observe(session.playerLapProgress(), session.lapTimer().running() && !session.raceStarting())) {
        assertTrue(session.lapTimer().currentSeconds() < 0.02, "arrival at the timing line, not in mid-lap");
        announcements.add(session.playerLapProgress().completed());
      }
      if(tick>0&&tick%12000==0)System.out.println("OVE213_TIME="+tick/120+" "+session.raceStandings().stream().map(r->r.id()+":"+r.status()+"/"+r.completedLaps()).toList());
    }
    return announcements;
  }
}
