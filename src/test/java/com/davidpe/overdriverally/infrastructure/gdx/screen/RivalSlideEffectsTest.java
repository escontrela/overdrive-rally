package com.davidpe.overdriverally.infrastructure.gdx.screen;

import static org.junit.jupiter.api.Assertions.*;
import com.davidpe.overdriverally.application.TrackSession;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.AstraSpriteLayout;
import java.util.List;
import org.junit.jupiter.api.Test;

class RivalSlideEffectsTest {
  @Test void onlyActualSlipAndContactSurfacesEmitAndEachCarHasItsOwnTrail() {
    var effects = new RivalSlideEffects();
    var sliding = new Astra(0,0);
    var straight = new Astra(0,100);
    sliding.setVelocity(220,500);
    straight.setVelocity(0,500);
    for (int i=0;i<30;i++) {
      sliding.setPosition(i*6,i*15);
      straight.setPosition(0,100+i*15);
      effects.update(1f/30,List.of(new TrackSession.RivalEffectView("sliding",sliding.snapshot(),15,15),
          new TrackSession.RivalEffectView("straight",straight.snapshot(),0,0)),id->AstraSpriteLayout.measured());
    }
    assertTrue(effects.emitting("sliding"));
    assertTrue(effects.smokeSamples("sliding")>0);
    assertTrue(effects.sandPuffs("sliding")>0);
    assertFalse(effects.emitting("straight"));
    assertEquals(0,effects.smokeSamples("straight"));
    assertEquals(0,effects.sandPuffs("straight"));
    effects.reset();
    assertEquals(0,effects.smokeSamples("sliding"));
  }
}
