package com.davidpe.overdriverally.application;

import static org.junit.jupiter.api.Assertions.*;

import com.davidpe.overdriverally.domain.ambient.BirdConfig;
import com.davidpe.overdriverally.domain.collision.CollisionSolver;
import com.davidpe.overdriverally.domain.collision.ObstacleMaterial;
import com.davidpe.overdriverally.domain.collision.StaticObstacle;
import com.davidpe.overdriverally.domain.collision.TrackObstacle;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.player.SurfaceSampler;
import com.davidpe.overdriverally.domain.race.CheckpointLapTracker;
import com.davidpe.overdriverally.domain.track.Spawn;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

class TrainingRivalRecoveryTest {
  private static final float DT=1f/120f;
  private static final double STEP=1.0/120.0;
  private static final DrivingActions GO=new DrivingActions(.6f,0f,0f,false,true);
  private static final DrivingActions BRAKE=new DrivingActions(0f,.7f,0f,false,true);
  private static final TrackDefinition MONZA=TrackDefinition.FIRST_CIRCUIT;
  private static final ObstacleMaterial MATERIAL=new ObstacleMaterial(0f,.1f);
  private static final StaticObstacle FRONT=StaticObstacle.rectangle("front",MATERIAL,0,45,90,90,16);
  private static final StaticObstacle REAR=StaticObstacle.rectangle("rear",MATERIAL,0,-80,90,90,16);

  @Test void noRecoveryWithoutPersistentContactAndLowMovement() {
    var car=new Astra(0,0);
    var recovery=new TrainingRivalRecovery();
    for(int i=0;i<240;i++)
      assertEquals(BRAKE,recovery.actions(car.snapshot(),BRAKE,DT,List.of(),List.of(FRONT),List.of()));
    for(int i=0;i<15;i++) {
      recovery.observeContact(true);
      assertEquals(GO,recovery.actions(car.snapshot(),GO,DT,List.of(),List.of(FRONT),List.of()));
    }
    for(int i=0;i<240;i++) {
      var actions=recovery.actions(car.snapshot(),GO,DT,List.of(),List.of(),List.of());
      assertEquals(GO,actions);
      assertEquals(TrainingRivalRecovery.Phase.NORMAL,recovery.phase());
    }
    // A real contact with plenty of forward movement is not a jam.
    car.setVelocity(0,100);
    for(int i=0;i<240;i++) {
      recovery.observeContact(true);
      assertEquals(GO,recovery.actions(car.snapshot(),GO,DT,List.of(),List.of(FRONT),List.of()));
    }
  }

  @Test void blockedRearWaitsThenUsesOrdinaryReverseGearAndReturnsToDrive() {
    var car=new Astra(0,0);
    var recovery=new TrainingRivalRecovery();
    // Deterministic known jam observation. No pose edits during the actual manoeuvre.
    for(int i=0;i<320;i++) {
      recovery.observeContact(true);
      var a=recovery.actions(car.snapshot(),GO,DT,List.of(),List.of(FRONT,REAR),List.of());
      if(recovery.active()) car.advance(a,DT);
    }
    assertEquals(TrainingRivalRecovery.Phase.WAIT_REAR,recovery.phase());
    assertFalse(car.snapshot().reverseEngaged());
    assertEquals(0f,car.y(),1f);
    boolean reverse=false, returned=false;
    float minY=car.y(), maxSpeed=0;
    for(int i=0;i<1000;i++) {
      var a=recovery.actions(car.snapshot(),GO,DT,List.of(),List.of(FRONT),List.of());
      car.advance(a,DT);
      if(car.snapshot().reverseEngaged()) {
        reverse=true; minY=Math.min(minY,car.y()); maxSpeed=Math.max(maxSpeed,-car.snapshot().longitudinalSpeed());
      }
      if(reverse&&!car.snapshot().reverseEngaged()&&recovery.phase()==TrainingRivalRecovery.Phase.NORMAL) {
        returned=true; break;
      }
    }
    assertTrue(reverse,"real ReverseGear must enter R");
    assertTrue(returned,"real ReverseGear must return to D");
    assertTrue(minY<-65f && minY>-95f,"bounded retreat: "+minY);
    assertTrue(maxSpeed<38f,"low reverse speed: "+maxSpeed);
    assertTrue(car.snapshot().longitudinalSpeed()>0);
    System.out.printf("OVE208_RECOVERY_DISTANCE=%.2f MAX_REVERSE_WORLD_SPEED=%.2f%n",-minY,maxSpeed);
  }

  @Test void rearVehicleIsAlsoAnObstruction() {
    var car=new Astra(0,0);
    var recovery=new TrainingRivalRecovery();
    var behind=List.of(new TrainingTrafficDecision.VehicleView(0,-90,0,0,180));
    for(int i=0;i<240;i++) {
      recovery.observeContact(true);
      var a=recovery.actions(car.snapshot(),GO,DT,behind,List.of(FRONT),List.of());
      if(recovery.active()) car.advance(a,DT);
    }
    assertEquals(TrainingRivalRecovery.Phase.WAIT_REAR,recovery.phase());
    assertFalse(car.snapshot().reverseEngaged());
    recovery.reset();
    assertEquals(TrainingRivalRecovery.Phase.NORMAL,recovery.phase());
  }

  @Test void vehicleEnteringRearCorridorDuringReverseStopsTheManoeuvre() {
    var car=new Astra(0,0);
    var recovery=new TrainingRivalRecovery();
    boolean movingReverse=false;
    for(int i=0;i<500;i++) {
      recovery.observeContact(true);
      var a=recovery.actions(car.snapshot(),GO,DT,List.of(),List.of(FRONT),List.of());
      if(recovery.active()) car.advance(a,DT);
      if(car.snapshot().reverseEngaged() && car.snapshot().longitudinalSpeed() < -15f) {
        movingReverse=true; break;
      }
    }
    assertTrue(movingReverse);
    float startingY=car.y();
    var behind=List.of(new TrainingTrafficDecision.VehicleView(0,startingY-95,0,0,0));
    for(int i=0;i<100;i++) {
      var a=recovery.actions(car.snapshot(),GO,DT,behind,List.of(FRONT),List.of());
      car.advance(a,DT);
    }
    assertEquals(TrainingRivalRecovery.Phase.WAIT_REAR,recovery.phase());
    assertTrue(car.speed()<1f,"must stop before the new vehicle");
    assertTrue(startingY-car.y()<18f,"must not reverse blindly into the other footprint");
  }

  @Test void rivalRecoversFromActualStaticContactInFreeTraining() {
    var track=MONZA.track();
    float progress=2000;
    var start=track.pointAt(progress);
    var tangent=track.tangentAt(progress);
    float heading=(float)Math.toDegrees(Math.atan2(tangent.x(),tangent.y()));
    var wall=StaticObstacle.rectangle("ove208-wall",MATERIAL,start.x()+tangent.x()*50,
        start.y()+tangent.y()*50,heading+90,180,12);
    List<TrackObstacle> obstacles=new ArrayList<>(MONZA.obstacles());
    obstacles.add(wall);
    var fixture=new TrackDefinition(MONZA.id(),track,new Spawn(new TrackPoint(100000,100000),heading),
        MONZA.finishLine(),MONZA.brakingZones(),obstacles,MONZA.cones(),MONZA.runoff(),MONZA.pitLane());
    var session=new TrackSession(fixture,BirdConfig.defaults(),new SplittableRandom(2));
    session.setTrainingRivalEnabled(true);
    positionRival(session,start,heading,true);
    assertRecovery(session, false);
    assertTrue(session.trainingRivalStaticContactCount()>0);
  }

  @Test void rivalRecoversFromActualPairContactInDuelAndWaitsForStart() {
    var track=MONZA.track();
    // This is a stationary pair jam immediately in front of a transverse obstacle on the approach to the Parabolica curve
    // (the tangent turns over the next 200 units). The player can leave after the NPC backs off; physics is real after fixture setup.
    float progress=33800;
    var start=track.pointAt(progress);
    var tangent=track.tangentAt(progress);
    float heading=(float)Math.toDegrees(Math.atan2(tangent.x(),tangent.y()));
    var wall=StaticObstacle.rectangle("ove208-player-stop",MATERIAL,start.x()+tangent.x()*113,
        start.y()+tangent.y()*113,heading+90,190,14);
    List<TrackObstacle> obstacles=new ArrayList<>(MONZA.obstacles());
    obstacles.add(wall);
    var fixture=new TrackDefinition(MONZA.id(),track,MONZA.spawn(),MONZA.finishLine(),
        MONZA.brakingZones(),obstacles,MONZA.cones(),MONZA.runoff(),MONZA.pitLane());
    var session=new TrackSession(fixture,BirdConfig.defaults(),new SplittableRandom(2));
    session.configureDuel(2);
    for(int i=0;i<350;i++) {
      session.step(DrivingActions.neutral(),STEP);
      assertEquals("NORMAL",session.trainingRivalRecoveryState());
      assertFalse(session.trainingRivalSnapshot().reverseEngaged());
    }
    while(session.duelStarting()) session.step(DrivingActions.neutral(),STEP);
    positionRival(session,start,heading,false);
    session.astra().setPosition(start.x()+tangent.x()*66,start.y()+tangent.y()*66);
    session.astra().setHeadingDegrees(heading);
    session.astra().setVelocity(0,0);
    synchronize(session);
    assertRecovery(session, true);
    assertTrue(session.trainingRivalContactCount()>0,"must be a real pair collision");
  }

  @Test void spunRivalCrossingFinishInReverseDoesNotScoreOnRealSession() {
    var track=MONZA.track();
    float length=track.centerlineLength();
    float beforeProgress=length-.3f;
    var before=track.pointAt(beforeProgress);
    var tangent=track.tangentAt(beforeProgress);
    float forward=(float)Math.toDegrees(Math.atan2(tangent.x(),tangent.y()));
    var fixture=new TrackDefinition(MONZA.id(),track,
        new Spawn(new TrackPoint(100000,100000),0),MONZA.finishLine(),MONZA.brakingZones(),
        MONZA.obstacles(),MONZA.cones(),MONZA.runoff(),MONZA.pitLane());
    var session=new TrackSession(fixture,BirdConfig.defaults(),new SplittableRandom(2));
    session.setTrainingRivalEnabled(true);
    var tracker=(CheckpointLapTracker)field(session,"rivalLaps");
    // Arm and cover the preceding lap in order using the actual track gates.
    var start=track.pointAt(length-10); var end=track.pointAt(10);
    tracker.step(start.x(),start.y(),end.x(),end.y(),.02);
    for(float progress=10;progress+10<length-10;progress+=10) {
      var a=track.pointAt(progress); var b=track.pointAt(progress+10);
      tracker.step(a.x(),a.y(),b.x(),b.y(),.01);
    }
    assertTrue(tracker.timer().running());
    assertEquals(track.checkpoints().size(),field(tracker,"nextGate"));
    positionRival(session,before,forward+180,true);
    var rival=(Astra)field(field(session,"secondaryVehicle"),"astra");
    for(int i=0;i<48;i++) rival.advance(BRAKE,DT);
    assertTrue(rival.snapshot().reverseEngaged());
    // Test fixture only: put the actual R-selected car at the gate with canonical forward motion.
    rival.setPosition(before.x(),before.y());
    rival.setVelocity(tangent.x()*100,tangent.y()*100);
    synchronize(session);
    double timeBefore=tracker.elapsedSessionSeconds();
    double currentBefore=tracker.timer().currentSeconds();
    session.step(DrivingActions.neutral(),STEP);
    var actual=session.trainingRivalSnapshot();
    assertTrue(actual.reverseEngaged());
    assertTrue(track.progressAt(actual.x(),actual.y())<3f,"must cross start/finish while R is engaged");
    assertEquals(0,tracker.timer().completedLaps(),"reverse cannot earn a lap");
    assertEquals(timeBefore+STEP,tracker.elapsedSessionSeconds(),1e-8);
    assertEquals(currentBefore+STEP,tracker.timer().currentSeconds(),1e-8);
    // Reset only the fixture's pose/velocity after the shared gear transition, not the clock.
    rival.setVelocity(0,0);
    for(int i=0;i<40;i++) rival.advance(GO,DT);
    assertFalse(rival.snapshot().reverseEngaged());
    positionRival(session,before,forward,true);
    rival.setVelocity(tangent.x()*100,tangent.y()*100);
    synchronize(session);
    session.step(DrivingActions.neutral(),STEP);
    assertEquals(1,tracker.timer().completedLaps(),"ordinary D crossing resumes scoring");
  }

  @Test void spunRivalCannotScoreAnOrderedCheckpointInReverse() {
    var track=MONZA.track();
    var gate=track.checkpoints().getFirst();
    var tangent=gate.crossingDirection(); var center=gate.center();
    var before=new TrackPoint(center.x()-.3f*tangent.x(),center.y()-.3f*tangent.y());
    float forward=(float)Math.toDegrees(Math.atan2(tangent.x(),tangent.y()));
    var fixture=new TrackDefinition(MONZA.id(),track,
        new Spawn(new TrackPoint(100000,100000),0),MONZA.finishLine(),MONZA.brakingZones(),
        MONZA.obstacles(),MONZA.cones(),MONZA.runoff(),MONZA.pitLane());
    var session=new TrackSession(fixture,BirdConfig.defaults(),new SplittableRandom(2));
    session.setTrainingRivalEnabled(true);
    var tracker=(CheckpointLapTracker)field(session,"rivalLaps");
    var a=track.pointAt(track.centerlineLength()-10); var b=track.pointAt(10);
    tracker.step(a.x(),a.y(),b.x(),b.y(),.02);
    positionRival(session,before,forward+180,true);
    var rival=(Astra)field(field(session,"secondaryVehicle"),"astra");
    for(int i=0;i<48;i++) rival.advance(BRAKE,DT);
    rival.setPosition(before.x(),before.y());
    rival.setVelocity(tangent.x()*100,tangent.y()*100);
    synchronize(session);
    session.step(DrivingActions.neutral(),STEP);
    assertTrue(session.trainingRivalSnapshot().reverseEngaged());
    var r=session.trainingRivalSnapshot();
    assertTrue((r.x()-center.x())*tangent.x()+(r.y()-center.y())*tangent.y()>0,
        "fixture crosses the gate in canonical forward direction");
    assertEquals(0,field(tracker,"nextGate"));
    rival.setVelocity(0,0);
    for(int i=0;i<40;i++) rival.advance(GO,DT);
    positionRival(session,before,forward,true);
    rival.setVelocity(tangent.x()*100,tangent.y()*100);
    synchronize(session);
    session.step(DrivingActions.neutral(),STEP);
    assertEquals(1,field(tracker,"nextGate"),"D crossing resumes normal ordered gate credit");
  }

  private static void assertRecovery(TrackSession session, boolean pair) {
    var last=session.trainingRivalSnapshot();
    boolean reverse=false, returned=false;
    float maxSpeed=0;
    var hold=new DrivingActions(0,0,0,true,true);
    String lastPhase=null;
    for(int i=0;i<2000;i++) {
      session.step(pair?hold:DrivingActions.neutral(),STEP);
      var rival=session.trainingRivalSnapshot();
      String phase=session.trainingRivalRecoveryState();
      if(!phase.equals(lastPhase)) {
        System.out.printf("OVE208_%s tick=%d %s speed=%.2f contacts=%d static=%d%n",
            pair?"PAIR":"STATIC",i,phase,rival.speed(),session.trainingRivalContactCount(),session.trainingRivalStaticContactCount());
        lastPhase=phase;
      }
      assertTrue(Math.hypot(rival.x()-last.x(),rival.y()-last.y())<30f,
          "no teleport in a real fixed step");
      if(rival.reverseEngaged()) {
        reverse=true;
        maxSpeed=Math.max(maxSpeed,-rival.longitudinalSpeed());
      }
      if(reverse&&!rival.reverseEngaged()&&phase.equals("NORMAL")) {
        returned=true;
        break;
      }
      last=rival;
    }
    assertTrue(reverse,"real collision must trigger R; final phase "+session.trainingRivalRecoveryState());
    assertTrue(returned,"rival must select D after reverse");
    assertTrue(maxSpeed<45f,"low-speed reverse");
  }

  private static void positionRival(TrackSession session,TrackPoint p,float heading,boolean free) {
    Object secondary=field(session,"secondaryVehicle");
    Astra rival=(Astra)field(secondary,"astra");
    rival.setPosition(p.x(),p.y()); rival.setHeadingDegrees(heading); rival.setVelocity(0,0);
    ((SurfaceSampler)field(secondary,"sampler")).update(rival.x(),rival.y(),heading,0);
    if(free) {
      Object stint=field(session,"rivalStint");
      set(stint,"state",TrainingRivalStint.State.ON_TRACK);
    }
    synchronize(session);
  }
  private static void synchronize(TrackSession session) {
    try { var m=TrackSession.class.getDeclaredMethod("synchroniseInterpolation");m.setAccessible(true);m.invoke(session); }
    catch (ReflectiveOperationException e) {throw new AssertionError(e);}
  }
  private static Object field(Object o,String name) {
    try {Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}
    catch(ReflectiveOperationException e){throw new AssertionError(e);}
  }
  private static void set(Object o,String name,Object value) {
    try {Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);f.set(o,value);}
    catch(ReflectiveOperationException e){throw new AssertionError(e);}
  }
}
