package com.davidpe.overdriverally.domain.player;

import com.davidpe.overdriverally.domain.track.TrackDistanceScale;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SlipstreamTest {
  private static final float DT=1f/120f;
  private static final float SPEED=DrivingTuning.MAX_ENGINE_SPEED;
  private static final DrivingActions GAS=new DrivingActions(1,0,0,false,true);

  private static Slipstream.Vehicle vehicle(float x,float y,float heading,float speed,boolean road) {
    var car=new Astra(x,y);car.setHeadingDegrees(heading);
    car.setVelocity(car.forwardX()*speed,car.forwardY()*speed);
    return new Slipstream.Vehicle(car.snapshot(),road);
  }
  private static Slipstream.Vehicle follower(){return vehicle(0,0,0,SPEED,true);}
  private static Slipstream.Vehicle leader(){return vehicle(0,TrackDistanceScale.metresToWorldUnits(12),0,SPEED,true);}

  @Test void buildsProgressivelyWithoutStackingAndLosesBonusGraduallyWhenPullingOut() {
    var d=new Slipstream();var a=follower();var b=leader();
    for(int i=0;i<108;i++)d.step(a,List.of(b),DT);
    assertTrue(d.snapshot().inWake());
    assertEquals(.5,d.charge(),.01);
    assertEquals(5,d.snapshot().bonusKmh(),.1);
    // Two aligned cars never double charge or break the cap.
    for(int i=0;i<216;i++)d.step(a,List.of(b,vehicle(0,250,0,SPEED,true)),DT);
    assertEquals(10,d.snapshot().bonusKmh(),0);
    var side=vehicle(50,0,0,SPEED,true);
    d.step(side,List.of(b),DT);
    assertFalse(d.snapshot().inWake());
    assertTrue(d.snapshot().bonusKmh()<10&&d.snapshot().bonusKmh()>9.9);
    for(int i=0;i<720;i++)d.step(side,List.of(b),DT);
    assertEquals(5,d.snapshot().bonusKmh(),.1);
    for(int i=0;i<725;i++)d.step(side,List.of(b),DT);
    assertEquals(Slipstream.Snapshot.NONE,d.snapshot());
  }

  @Test void rejectsBesideBehindTooCloseTooFarMisalignedStoppedOffRoadAndReverse() {
    var d=new Slipstream();var a=follower();
    var invalid=List.of(vehicle(50,150,0,SPEED,true),vehicle(0,-150,0,SPEED,true),
        vehicle(0,55,0,SPEED,true),vehicle(0,400,0,SPEED,true),
        vehicle(0,200,180,SPEED,true),vehicle(0,200,45,SPEED,true),
        vehicle(0,200,0,10,true),vehicle(0,200,0,SPEED,false));
    for(var b:invalid) {
      for(int i=0;i<300;i++)d.step(a,List.of(b),DT);
      assertEquals(Slipstream.Snapshot.NONE,d.snapshot());
    }
    for(int i=0;i<250;i++)d.step(a,List.of(leader()),DT);
    assertEquals(1f,d.charge());
    d.step(vehicle(0,0,0,0,true),List.of(leader()),DT);
    assertEquals(Slipstream.Snapshot.NONE,d.snapshot());
    for(int i=0;i<250;i++)d.step(a,List.of(leader()),DT);
    d.step(vehicle(0,0,0,SPEED,false),List.of(leader()),DT);
    assertEquals(Slipstream.Snapshot.NONE,d.snapshot());
    var reversing=new Astra(0,0);
    for(int i=0;i<48;i++)reversing.advance(new DrivingActions(0,.5f,0,false,true),DT);
    reversing.setVelocity(0,-400);
    assertTrue(reversing.snapshot().reverseEngaged());
    for(int i=0;i<250;i++)d.step(new Slipstream.Vehicle(reversing.snapshot(),true),List.of(leader()),DT);
    assertEquals(Slipstream.Snapshot.NONE,d.snapshot());
  }

  @Test void exposureIsSymmetricAndContactResetDoesNotRetainCharge() {
    var front=leader();var back=follower();
    var a=new Slipstream();var b=new Slipstream();
    for(int i=0;i<240;i++) {
      a.step(front,List.of(back),DT);
      b.step(back,List.of(front),DT);
    }
    assertEquals(0f,a.charge());
    assertEquals(1f,b.charge());
    b.reset();
    assertEquals(Slipstream.Snapshot.NONE,b.snapshot());
  }

  @Test void parameterizedTimingAndZeroTimeStepAreDeterministic() {
    var config=new Slipstream.Config(5,15,2,70,2,4);
    var a=new Slipstream(config);var b=new Slipstream(config);
    var ego=follower();var lead=leader();
    for(int i=0;i<120;i++)a.step(ego,List.of(lead),1f/120);
    for(int i=0;i<60;i++)b.step(ego,List.of(lead),1f/60);
    assertEquals(a.charge(),b.charge(),.00001);
    assertEquals(.5f,a.charge(),.00001);
    a.step(ego,List.of(),0);
    assertTrue(a.snapshot().inWake());
    assertThrows(IllegalArgumentException.class,()->new Slipstream.Config(6,5,1,50,2,4));
    assertThrows(IllegalArgumentException.class,()->new Slipstream.Snapshot(1.1f,true));
  }

  @Test void realPowertrainAchieves210WithFullChargeAndReturnsGraduallyBothModels() {
    for(boolean stable:new boolean[]{false,true}) {
      var normal=new Astra(0,0);var draft=new Astra(0,0);
      normal.setVelocity(0,SPEED);draft.setVelocity(0,SPEED);
      var gas=new DrivingActions(1,0,0,false,stable);
      float before=draft.speed();
      for(int i=0;i<1200;i++) {
        normal.advance(gas,DT,DrivingTuning.ASPHALT_LATERAL_GRIP,DrivingTuning.COAST_RESISTANCE,SPEED);
        draft.advance(gas,DT,DrivingTuning.ASPHALT_LATERAL_GRIP,DrivingTuning.COAST_RESISTANCE,SPEED,1f);
        assertTrue(draft.speed()-before<5f,"no instantaneous gain");
        before=draft.speed();
      }
      assertEquals(200f,normal.speed()*.22f,.01f);
      assertEquals(210f,draft.speed()*.22f,.01f);
      float previous=draft.speed();
      for(int i=0;i<1450;i++) {
        float charge=Math.max(0,1f-i/(12f*120f));
        draft.advance(gas,DT,DrivingTuning.ASPHALT_LATERAL_GRIP,DrivingTuning.COAST_RESISTANCE,SPEED,charge);
        assertTrue(previous-draft.speed()<2f,"no velocity snap on release");
        previous=draft.speed();
      }
      assertEquals(200f,draft.speed()*.22f,.01f);
    }
  }

  @Test void sustainedDraftAllowsARealPassingManoeuvreWithoutTeleportOrExtraControls() {
    var follower=new Astra(0,0);
    var leader=new Astra(0,220);
    follower.setVelocity(0,SPEED);
    leader.setVelocity(0,SPEED);
    var aero=new Slipstream();
    boolean pullingOut=false, passed=false;
    float highest=0;
    for(int i=0;i<1800;i++) {
      aero.step(new Slipstream.Vehicle(follower.snapshot(),true),
          List.of(new Slipstream.Vehicle(leader.snapshot(),true)),DT);
      if(aero.charge()>=.999f)pullingOut=true;
      // Use ordinary steering to move into an adjacent lane. The original powertrain still
      // advances position and heading, rather than a draft routine repositioning the vehicle.
      float targetX=pullingOut?65f:0f;
      float desired=(float)Math.toDegrees(Math.atan2(targetX-follower.x(),450));
      float steer=Math.max(-1f,Math.min(1f,(float)Math.IEEEremainder(desired-follower.headingDegrees(),360.0)/32f));
      var actions=new DrivingActions(1,0,steer,false,true);
      follower.advance(actions,DT,DrivingTuning.ASPHALT_LATERAL_GRIP,
          DrivingTuning.COAST_RESISTANCE,SPEED,aero.charge());
      leader.advance(GAS,DT,DrivingTuning.ASPHALT_LATERAL_GRIP,
          DrivingTuning.COAST_RESISTANCE,SPEED);
      highest=Math.max(highest,aero.charge());
      if(Math.abs(follower.y()-leader.y())<70f)assertTrue(Math.abs(follower.x()-leader.x())>35f,
          "The passing car should occupy a separate lane");
      if(follower.y()-leader.y()>70f)passed=true;
    }
    assertTrue(pullingOut);
    assertTrue(passed,"retained aerodynamic benefit should permit clearing the front car: longitudinal "+(follower.y()-leader.y())+" lateral "+follower.x());
    assertEquals(1f,highest,0.001f);
    assertEquals(Slipstream.Snapshot.NONE,aero.snapshot());
    System.out.printf("OVE212_PASS_CLEARANCE=%.1f world units final separation=%.1f%n",
        follower.y()-leader.y(),follower.x()-leader.x());
  }

  @Test void zeroChargeAndNonAsphaltPreserveExactExistingPhysics() {
    for(boolean stable:new boolean[]{true,false}) {
      var a=new Astra(0,0);var b=new Astra(0,0);
      for(int i=0;i<1200;i++) {
        var input=new DrivingActions(i<750?.8f:0f,i>950?.6f:0f,i%200<100?.08f:-.08f,false,stable);
        a.advance(input,DT,DrivingTuning.ASPHALT_LATERAL_GRIP,DrivingTuning.COAST_RESISTANCE,SPEED);
        b.advance(input,DT,DrivingTuning.ASPHALT_LATERAL_GRIP,DrivingTuning.COAST_RESISTANCE,SPEED,0f);
        assertEquals(a.snapshot(),b.snapshot());
        assertEquals(a.engineSnapshot(),b.engineSnapshot());
      }
      var c=new Astra(0,0);var d=new Astra(0,0);
      var gas=new DrivingActions(1,0,0,false,stable);
      for(int i=0;i<1200;i++) {
        c.advance(gas,DT,DrivingTuning.GRASS_LATERAL_GRIP,DrivingTuning.GRASS_COAST_RESISTANCE,DrivingTuning.GRASS_ENGINE_SPEED_LIMIT);
        d.advance(gas,DT,DrivingTuning.GRASS_LATERAL_GRIP,DrivingTuning.GRASS_COAST_RESISTANCE,DrivingTuning.GRASS_ENGINE_SPEED_LIMIT,1);
        assertEquals(c.snapshot(),d.snapshot());
      }
    }
  }
}
