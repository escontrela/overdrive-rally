package com.davidpe.overdriverally.application;

import com.davidpe.overdriverally.domain.ambient.BirdConfig;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.player.DrivingTuning;
import com.davidpe.overdriverally.domain.player.FuelTank;
import com.davidpe.overdriverally.domain.player.Slipstream;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SlipstreamSessionTest {
  static final TrackDefinition MONZA=TrackDefinition.FIRST_CIRCUIT;
  static final DrivingActions GAS=new DrivingActions(1,0,0,false,true);

  @Test void sharedClockBuildsOnlyTheTrailingPhysicalCarInBothOrders() {
    for(boolean playerBehind:new boolean[]{true,false}) {
      var session=new TrackSession(MONZA,BirdConfig.defaults(),new SplittableRandom(2));
      session.configureFuel(FuelTank.TRAINING,FuelTank.TRAINING,true);
      // Monza's finish straight; identical world-space positions but role order is swapped.
      float p=38500f,r=38750f;
      if(!playerBehind){float tmp=p;p=r;r=tmp;}
      var track=MONZA.track();
      var a=track.pointAt(p); var b=track.pointAt(r);var tangent=track.tangentAt(p);
      float heading=(float)Math.toDegrees(Math.atan2(tangent.x(),tangent.y()));
      session.astra().setPosition(a.x(),a.y());
      session.astra().setHeadingDegrees(heading);
      session.astra().setVelocity(tangent.x()*DrivingTuning.MAX_ENGINE_SPEED,tangent.y()*DrivingTuning.MAX_ENGINE_SPEED);
      var other=session.addSecondaryVehicle(b.x(),b.y(),heading);
      var otherCar=secondCar(other);otherCar.setVelocity(tangent.x()*DrivingTuning.MAX_ENGINE_SPEED,tangent.y()*DrivingTuning.MAX_ENGINE_SPEED);
      other.setActions(GAS);
      session.pause(); // fixture only: synchronize player authority/visual snapshots and neutralize inputs
      other.setActions(GAS);
      float maxBonus=0;
      for(int i=0;i<275;i++) {
        session.step(GAS,1.0/120);
        var trailing=playerBehind?session.playerSlipstream():session.trainingRivalSlipstream();
        var leading=playerBehind?session.trainingRivalSlipstream():session.playerSlipstream();
        assertEquals(0f,leading.charge());
        maxBonus=Math.max(maxBonus,trailing.bonusKmh());
      }
      var trailingSpeed=playerBehind?session.astra().speed():other.snapshot().speed();
      var leadingSpeed=playerBehind?other.snapshot().speed():session.astra().speed();
      assertEquals(10f,maxBonus,.01f);
      assertTrue(trailingSpeed*.22f>208f,"actual extra speed: "+trailingSpeed*.22f);
      assertEquals(200f,leadingSpeed*.22f,.1f);
      System.out.printf("OVE212_%s_MAX_BONUS=%.2f follower=%.3f leader=%.3f km/h%n",
          playerBehind?"PLAYER":"SECONDARY",maxBonus,trailingSpeed*.22f,leadingSpeed*.22f);
      session.reset();
      assertEquals(Slipstream.Snapshot.NONE,session.playerSlipstream());
      assertEquals(Slipstream.Snapshot.NONE,session.trainingRivalSlipstream());
    }
  }

  @Test void isolatedSessionHasNoAssistAndPitsCannotCreateWake() {
    var session=new TrackSession(MONZA);
    for(int i=0;i<600;i++)session.step(GAS,1.0/120);
    assertEquals(Slipstream.Snapshot.NONE,session.playerSlipstream());
    var lane=MONZA.pitLane();
    int index=lane.sampleCount()/2;
    var tangent=new TrackPoint(lane.tangentXAt(index),lane.tangentYAt(index));
    float heading=(float)Math.toDegrees(Math.atan2(tangent.x(),tangent.y()));
    var pit=new TrackSession(MONZA);
    float x=lane.centreXAt(index),y=lane.centreYAt(index);
    pit.astra().setPosition(x,y);pit.astra().setHeadingDegrees(heading);
    pit.astra().setVelocity(tangent.x()*400,tangent.y()*400);
    var other=pit.addSecondaryVehicle(x+150*tangent.x(),y+150*tangent.y(),heading);
    secondCar(other).setVelocity(tangent.x()*400,tangent.y()*400);
    other.setActions(GAS);
    pit.pause(); other.setActions(GAS);
    for(int i=0;i<100;i++) {
      pit.step(GAS,1.0/120);
      assertEquals(Slipstream.Snapshot.NONE,pit.playerSlipstream());
      assertEquals(Slipstream.Snapshot.NONE,pit.trainingRivalSlipstream());
    }
  }

  @Test void actualDuelPilotCanBuildTheWakeAndSelectAPassingLane() throws ReflectiveOperationException {
    var session=new TrackSession(MONZA,BirdConfig.defaults(),new SplittableRandom(2));
    session.configureFuel(FuelTank.TRAINING,FuelTank.TRAINING,true);
    session.configureDuel(2);
    while(session.duelStarting())session.step(DrivingActions.neutral(),1.0/120);
    var track=MONZA.track();
    var follower=track.pointAt(38000f);
    var leader=track.pointAt(38270f);
    var tangent=track.tangentAt(38000f);
    float heading=(float)Math.toDegrees(Math.atan2(tangent.x(),tangent.y()));
    var f=TrackSession.class.getDeclaredField("secondaryVehicle");f.setAccessible(true);
    var npc=secondCar((TrackSession.SecondaryVehicle)f.get(session));
    npc.setPosition(follower.x(),follower.y());npc.setHeadingDegrees(heading);
    npc.setVelocity(tangent.x()*DrivingTuning.MAX_ENGINE_SPEED,tangent.y()*DrivingTuning.MAX_ENGINE_SPEED);
    session.astra().setPosition(leader.x(),leader.y());session.astra().setHeadingDegrees(heading);
    session.astra().setVelocity(tangent.x()*DrivingTuning.MAX_ENGINE_SPEED,tangent.y()*DrivingTuning.MAX_ENGINE_SPEED);
    session.pause();
    float maximum=0;
    boolean draftMode=false,passMode=false;
    for(int i=0;i<350;i++) {
      session.step(GAS,1.0/120);
      maximum=Math.max(maximum,session.trainingRivalSlipstream().bonusKmh());
      draftMode |= "DRAFT".equals(session.trainingRivalTrafficMode());
      passMode |= "PASS".equals(session.trainingRivalTrafficMode());
    }
    assertTrue(draftMode,"The real pilot should deliberately follow in the wake");
    assertTrue(maximum>=9f,"actual rival bonus: "+maximum);
    assertTrue(passMode,"The charged rival should choose a passing lane");
    assertEquals(0,session.trainingRivalContactCount());
    System.out.printf("OVE212_AI_DRAFT_MAX=%.2f PASS=%s CONTACTS=%d%n",maximum,passMode,session.trainingRivalContactCount());
  }

  private static Astra secondCar(TrackSession.SecondaryVehicle other) {
    try { var f=other.getClass().getDeclaredField("astra");f.setAccessible(true);return (Astra)f.get(other); }
    catch(ReflectiveOperationException e){throw new AssertionError(e);}
  }
}
