package com.davidpe.overdriverally.domain.effect;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.Collections;
import java.util.IdentityHashMap;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GroundMarkPoolTest {
  @Test void onlyStrongContactsEmitPaintedFragmentsWhichTravelSettleAndFade() {
    var pool=new GroundMarkPool(64);
    assertEquals(0,pool.fragments(0,0,500,0,50,0,90,0xe56b24));
    int n=pool.fragments(0,0,500,0,220,0,250,0xe56b24);
    assertTrue(n>=5);
    assertEquals(n,pool.count());
    var fragment=pool.particle(0);
    float startX=fragment.x(),startY=fragment.y();
    assertEquals(0xe56b24,fragment.rgb());
    assertEquals(GroundMarkPool.Kind.BODYWORK,fragment.kind());
    pool.age(.3f);
    assertTrue(fragment.x()>startX);
    assertTrue(Math.hypot(fragment.x()-startX,fragment.y()-startY)>5f);
    pool.age(.5f);
    float x=fragment.x(),y=fragment.y();
    pool.age(2f);
    assertEquals(x,fragment.x(),0);
    assertEquals(y,fragment.y(),0);
    assertEquals(n,pool.count());
    pool.age(4f);
    assertTrue(fragment.alpha()<.96f);
    pool.age(2f);
    assertEquals(0,pool.count());
  }

  @Test void sharedSlotsBoundRubberAndBodyworkAndCanBeRecycled() {
    var trail=new TireRubberTrail(16,TireRubberTrail.PARTICLE_LIFETIME_SECONDS,
        TireRubberTrail.EMISSION_INTERVAL_SECONDS);
    trail.update(.01f,true,0,0,0,0,100);
    assertEquals(2,trail.particleCount());
    trail.emitFragments(0,0,300,0,140,0,160,0x256bd0);
    assertTrue(trail.particleCount()>2);
    assertEquals(GroundMarkPool.Kind.RUBBER,trail.particle(0).kind());
    assertEquals(GroundMarkPool.Kind.BODYWORK,trail.particle(2).kind());
    Set<GroundMarkPool.Particle> original=Collections.newSetFromMap(new IdentityHashMap<>());
    for(int i=0;i<trail.capacity();i++)original.add(trail.slot(i));
    for(int j=0;j<100;j++){
      trail.update(.01f,true,0,j,0,0,100);
      trail.emitFragments(j,0,300,0,220,0,250,0xe56b24);
    }
    assertEquals(16,trail.particleCount());
    for(int i=0;i<trail.capacity();i++)assertTrue(original.contains(trail.slot(i)));
    trail.clear();assertEquals(0,trail.particleCount());
    assertEquals(384,new TireRubberTrail().capacity());
  }

  @Test void debrisTrajectoryIsConsistentAcrossFrameRates() {
    var a=trajectory(30);var b=trajectory(120);
    assertEquals(a.size(),b.size());
    for(int i=0;i<a.size();i++) {
      assertEquals(a.get(i).x(),b.get(i).x(),.001f);
      assertEquals(a.get(i).y(),b.get(i).y(),.001f);
    }
  }
  private List<GroundMarkPool.Particle> trajectory(int fps){
    var pool=new GroundMarkPool(32);
    pool.fragments(13,10,360,240,-200,70,260,0x176e37);
    for(int i=0;i<fps;i++)pool.age(1f/fps);
    var result=new ArrayList<GroundMarkPool.Particle>();
    for(int i=0;i<pool.count();i++)result.add(pool.particle(i));
    return result;
  }
}
