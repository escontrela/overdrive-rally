package com.davidpe.overdriverally.application;

import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ImpactCueIntegrationTest {
  private static final double STEP=1d/120;
  @Test void independentRivalCollisionProducesOneCuePerRealPairImpulseAndNoPlayerContact() throws Exception {
    var fixture=RigidContactSessionTest.rivalOnlyFixture();
    var session=fixture.session();
    var events=new ArrayList<ImpactCue>();
    for(int tick=0;tick<120;tick++){
      session.step(DrivingActions.neutral().withStabilityControl(true),STEP);
      events.addAll(session.drainImpactCues());
      assertTrue(session.drainImpactCues().isEmpty(),"cues are consumed exactly once");
    }
    List<ImpactCue> pair=events.stream().filter(e->e.kind()==ImpactCue.Kind.CAR).toList();
    assertFalse(pair.isEmpty());
    assertTrue(pair.size()<=session.carPairImpulseCount());
    assertEquals(0,session.trainingRivalImpulseCount());
    for(var cue:pair){
      assertTrue(Math.hypot(cue.x()-session.astra().x(),cue.y()-session.astra().y())>1000);
      assertEquals(2,cue.sources().size());
      assertEquals(java.util.Set.of("maya-costa","luca-moretti"),
          cue.sources().stream().map(ImpactCue.Source::driverId).collect(java.util.stream.Collectors.toSet()));
      var a=cue.sources().get(0);var b=cue.sources().get(1);
      assertEquals(-a.deltaVelocityX(),b.deltaVelocityX(),.01f);
      assertEquals(-a.deltaVelocityY(),b.deltaVelocityY(),.01f);
    }
  }

  @Test void barrierEventsFollowPhysicalImpulseAndStrongHitIsLouder() {
    assertTrue(barrier(700)>barrier(500));
  }
  private float barrier(float speed) {
    var def=TrackDefinition.FIRST_CIRCUIT;
    var track=def.track();var pos=track.pointAt(30000f);var dir=track.tangentAt(30000f);
    var session=new TrackSession(def);
    var car=session.astra();
    car.setPosition(pos.x()-dir.y()*140,pos.y()+dir.x()*140);
    car.setHeadingDegrees(65);
    car.setVelocity((float)Math.sin(Math.toRadians(65))*speed,
        (float)Math.cos(Math.toRadians(65))*speed);
    session.reset();
    for(int tick=0;tick<60;tick++){
      session.step(DrivingActions.neutral().withStabilityControl(true),STEP);
      var hit=session.drainImpactCues().stream().filter(e->e.kind()==ImpactCue.Kind.SOLID).findFirst();
      if(hit.isPresent()) {
        assertEquals(1,hit.get().sources().size());
        assertEquals("player",hit.get().sources().getFirst().driverId());
        session.pause();
        assertTrue(session.drainImpactCues().isEmpty());return hit.get().strength();
      }
    }
    fail("expected a real barrier impact");
    return 0f;
  }
}
