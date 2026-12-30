package com.davidpe.overdriverally.infrastructure.gdx.screen;

import static org.junit.jupiter.api.Assertions.*;
import com.davidpe.overdriverally.application.TrackSession;
import com.davidpe.overdriverally.application.ImpactCue;
import com.davidpe.overdriverally.application.garage.TeamLivery;
import com.davidpe.overdriverally.domain.effect.GroundMarkPool;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.AstraSpriteLayout;
import java.util.List;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.TerrainMaterial;
import org.junit.jupiter.api.Test;

class RivalSlideEffectsTest {
  @Test void urbanRivalsUseRubberInsteadOfGrassOnPavedShoulders() {
    var urban=new RivalSlideEffects(TerrainMaterial.GRAVEL_DUST, SurfaceTrailPolicy.URBAN);
    var natural=new RivalSlideEffects(TerrainMaterial.GRAVEL_DUST);
    var moving=new Astra(0,0);moving.setVelocity(0,300);
    var views=List.of(new TrackSession.RivalEffectView("off-track",moving.snapshot(),15,0),
        new TrackSession.RivalEffectView("on-track",moving.snapshot(),0,0));
    urban.update(.02f,views,id->AstraSpriteLayout.measured());
    natural.update(.02f,views,id->AstraSpriteLayout.measured());
    assertEquals(0,urban.grassMotes("off-track"));
    assertEquals(0,urban.grassParticles("off-track"));
    assertEquals(2,urban.groundMarkCount("off-track"));
    assertEquals(GroundMarkPool.Kind.RUBBER,urban.groundMark("off-track",0).kind());
    assertEquals(0,urban.groundMarkCount("on-track"));
    assertTrue(natural.grassMotes("off-track")>0);
    assertTrue(natural.grassParticles("off-track")>0);
    assertEquals(0,natural.groundMarkCount("off-track"));
  }

  @Test void rivalFragmentsUseTheirOwnLiveryAndExistingMarkPool() {
    var effects=new RivalSlideEffects();
    var first=new Astra(0,0);var second=new Astra(0,50);
    effects.update(.01f,List.of(new TrackSession.RivalEffectView("blue",first.snapshot(),0,0),
        new TrackSession.RivalEffectView("red",second.snapshot(),0,0)),id->AstraSpriteLayout.measured());
    var a=new ImpactCue.Source("blue",300,0,200,0);
    var b=new ImpactCue.Source("red",-300,0,-200,0);
    var cue=new ImpactCue(ImpactCue.Kind.CAR,20,20,220,List.of(a,b));
    effects.emitImpactFragments(cue,a,TeamLivery.SUBARU.rgb());
    effects.emitImpactFragments(cue,b,TeamLivery.TOYOTA.rgb());
    assertTrue(effects.groundMarkCount("blue")>0);
    assertTrue(effects.groundMarkCount("red")>0);
    assertEquals(TeamLivery.SUBARU.rgb(),effects.groundMark("blue",0).rgb());
    assertEquals(TeamLivery.TOYOTA.rgb(),effects.groundMark("red",0).rgb());
    assertEquals(GroundMarkPool.Kind.BODYWORK,effects.groundMark("blue",0).kind());
    effects.reset();assertEquals(0,effects.groundMarkCount("blue"));
  }

  @Test void everyRivalUsesConfiguredCircuitDustEvenAfterReset() {
    var effects = new RivalSlideEffects(TerrainMaterial.GRAVEL_DUST);
    var moving = new Astra(0,0);
    moving.setVelocity(0,120);
    var views = List.of(new TrackSession.RivalEffectView("blue",moving.snapshot(),15,15),
        new TrackSession.RivalEffectView("red",moving.snapshot(),15,15));
    effects.update(.01f, views, id->AstraSpriteLayout.measured());
    assertTrue(effects.sandPuffs("blue")>0);
    assertTrue(effects.sandPuffs("red")>0);
    assertEquals(TerrainMaterial.GRAVEL_DUST, effects.sandDustColor("blue"));
    assertEquals(TerrainMaterial.GRAVEL_DUST, effects.sandDustColor("red"));
    effects.reset();
    effects.update(.01f, views, id->AstraSpriteLayout.measured());
    assertEquals(TerrainMaterial.GRAVEL_DUST, effects.sandDustColor("blue"));
    var original = new RivalSlideEffects();
    original.update(.01f, views, id->AstraSpriteLayout.measured());
    assertEquals(TerrainMaterial.SAND_DUST, original.sandDustColor("blue"));
  }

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
