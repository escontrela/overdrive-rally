package com.davidpe.overdriverally.application;

import static org.junit.jupiter.api.Assertions.*;
import com.davidpe.overdriverally.domain.collision.CollisionSolver;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.player.SurfaceSampler;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackSurface;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Regression of the PO's specific geometric response: front-left, then rear,
 * then nose back toward the circuit. Same actual car, solver and Monza solids. */
class BarrierContactSequenceTest {
  private static final TrackDefinition DEF=TrackDefinition.FIRST_CIRCUIT;
  private static final float H=1f/120;
  private static final float HEADING=65f;
  private static final float START_LATERAL=140f;

  record Event(int tick,CollisionSolver.RigidContactEvent impact) {}
  record Sequence(List<Event> impacts,float peakYaw,float endHeading,float endLateral,float maxLateral) {}

  private static Sequence run(float speed) {
    var track=DEF.track();var centre=track.pointAt(30000f);var tangent=track.tangentAt(30000f);
    var car=new Astra(centre.x()-tangent.y()*START_LATERAL,centre.y()+tangent.x()*START_LATERAL);
    car.setHeadingDegrees(HEADING);
    car.setVelocity((float)Math.sin(Math.toRadians(HEADING))*speed,
        (float)Math.cos(Math.toRadians(HEADING))*speed);
    var surface=new SurfaceSampler(new TrackSurface(track,DEF.runoff().sand(),DEF.pitLane()));
    var contacts=new TrackContactResolver(DEF.obstacles(),List.of());
    List<Event> events=new ArrayList<>();
    float peak=0,maxLateral=START_LATERAL;
    for(int tick=0;tick<240;tick++) {
      var before=car.snapshot();
      surface.update(car.x(),car.y(),car.headingDegrees(),H);
      car.advance(DrivingActions.neutral().withStabilityControl(true),H,
          surface.lateralGrip(),surface.coastResistance(),surface.engineSpeedLimit());
      var motion=contacts.resolveStatics(car,surface,before,H);
      for(var impact:motion.staticImpacts) if(impact.normalImpulse()>2000)
        events.add(new Event(tick,impact));
      peak=Math.max(peak,Math.abs(car.yawRateRadPerSecond()));
      maxLateral=Math.max(maxLateral,track.lateralDistanceAt(car.x(),car.y()));
      assertTrue(Float.isFinite(car.headingDegrees()));
      assertTrue(track.lateralDistanceAt(car.x(),car.y())<190.8f,
          "the solid rail remains a physical boundary");
      assertFalse(car.reverseEngaged());
    }
    return new Sequence(List.copyOf(events),peak,car.headingDegrees(),track.lateralDistanceAt(car.x(),car.y()),maxLateral);
  }

  @Test void firstFrontLeftHitSwingsRearIntoTheSameRailAndNoseThenFacesCircuit() {
    var s=run(700);
    assertTrue(s.impacts.size()>=2,"requires actual separated impact events");
    var first=s.impacts.getFirst();
    assertTrue(first.impact.obstacleId().startsWith("BARRIER"));
    assertTrue(first.impact.localForward()>.8f&&first.impact.localRight()<-.8f,
        "the first point is the front-left corner of the actual rectangle");
    assertTrue(first.impact.yawAfter()>4.5f,"front impulse turns the nose clockwise");
    var rear=s.impacts.stream().filter(e->e.tick>first.tick&&e.impact.localForward()<-.8f
        &&e.impact.obstacleId().startsWith("BARRIER")).findFirst().orElseThrow();
    assertTrue(rear.tick-first.tick>=5 && rear.tick-first.tick<=20,"rear contact is a later physical sweep, not duplicate projection");
    assertTrue(rear.impact.yawBefore()>rear.impact.yawAfter(),"rear hit counteracts the initial rotation");
    assertTrue(s.endHeading>100&&s.endHeading<180,"nose turned back toward the track");
    assertTrue(Math.abs(s.endLateral)<97,"car returns to the asphalt");
    System.out.printf("OVE214_WALL front=%d rear=%d yaw=%.2f=>%.2f endHeading=%.1f lateral=%.1f%n",
        first.tick,rear.tick,first.impact.yawAfter(),rear.impact.yawAfter(),s.endHeading,s.endLateral);
  }

  @Test void higherEntrySpeedProducesStrongerActualContactImpulseAndAngularMotion() {
    var slow=run(500);var fast=run(700);var faster=run(900);
    assertTrue(fast.impacts.getFirst().impact.normalImpulse()>slow.impacts.getFirst().impact.normalImpulse());
    assertTrue(faster.impacts.getFirst().impact.normalImpulse()>fast.impacts.getFirst().impact.normalImpulse());
    assertTrue(faster.peakYaw>fast.peakYaw&&fast.peakYaw>slow.peakYaw);
    assertTrue(fast.impacts.getFirst().impact.localRight()<-.8f);
    assertTrue(slow.impacts.getFirst().impact.localRight()<-.8f);
  }

  @Test void actualTrackSessionRepeatsTheRailSequenceAt30_60_120Fps() {
    var a=actualSession(30);var b=actualSession(60);var c=actualSession(120);
    assertTrue(a.headingDegrees()>100&&a.headingDegrees()<180);
    assertTrue(Math.abs(DEF.track().lateralDistanceAt(a.x(),a.y()))<97);
    for(var result:List.of(b,c)) {
      assertEquals(a.x(),result.x(),.02);
      assertEquals(a.y(),result.y(),.02);
      assertEquals(a.headingDegrees(),result.headingDegrees(),.02);
      assertEquals(a.speed(),result.speed(),.02);
    }
  }

  private static Astra.Snapshot actualSession(int fps) {
    var track=DEF.track();var centre=track.pointAt(30000f);var tangent=track.tangentAt(30000f);
    var session=new TrackSession(DEF);var car=session.astra();
    car.setPosition(centre.x()-tangent.y()*START_LATERAL,centre.y()+tangent.x()*START_LATERAL);
    car.setHeadingDegrees(HEADING);
    car.setVelocity((float)Math.sin(Math.toRadians(HEADING))*700,
        (float)Math.cos(Math.toRadians(HEADING))*700);
    session.reset();
    for(int frame=0;frame<fps*2;frame++) {
      session.step(DrivingActions.neutral().withStabilityControl(true),1d/fps);
      assertTrue(track.lateralDistanceAt(car.x(),car.y())<190.8f);
    }
    return car.snapshot();
  }
}
