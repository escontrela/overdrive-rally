package com.davidpe.overdriverally.domain.race;

import static org.junit.jupiter.api.Assertions.*;
import com.davidpe.overdriverally.domain.collision.CollisionSolver.PathPoint;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import java.util.List;
import org.junit.jupiter.api.Test;

class DuelGapTest {
  private static final TrackDefinition DEFINITION=TrackDefinition.FIRST_CIRCUIT;
  private static final float LENGTH=DEFINITION.track().centerlineLength();
  private static TrackPoint point(float progress){return DEFINITION.track().pointAt(progress);}
  private static List<PathPoint> path(float from,float to){return path(point(from),point(to));}
  private static List<PathPoint> path(TrackPoint from,TrackPoint to){
    return List.of(new PathPoint(from.x(),from.y(),0),new PathPoint(to.x(),to.y(),1));
  }

  @Test void signedTimeAtTheSamePointNotDistanceDividedByCurrentSpeed(){
    var ahead=new DuelGap(DEFINITION,point(100),point(100));
    var behind=new DuelGap(DEFINITION,point(100),point(100));
    assertTrue(Double.isNaN(ahead.seconds()));
    ahead.observe(path(100,120),path(100,110),1,1);
    behind.observe(path(100,110),path(100,120),1,1);
    assertEquals(-0.5,ahead.seconds(),0.002);
    assertEquals(0.5,behind.seconds(),0.002);
    ahead.observe(path(120,120),path(110,110),2,1);
    assertEquals(-1.5,ahead.seconds(),0.002,"stationary cars retain the real crossing timestamp");
    ahead.observe(path(120,120),path(110,120),3,1);
    assertEquals(0,ahead.seconds(),1e-8);
  }

  @Test void unwrapsFinishAcrossLaps(){
    var gap=new DuelGap(DEFINITION,point(LENGTH-10),point(LENGTH-10));
    gap.observe(path(LENGTH-10,10),path(LENGTH-10,0),1,1);
    assertEquals(-0.5,gap.seconds(),0.003);
    gap.observe(path(10,30),path(0,20),2,1);
    assertEquals(-0.5,gap.seconds(),0.003);
  }

  @Test void staggeredGridNeedsAnActualComparableCrossing(){
    var gap=new DuelGap(DEFINITION,point(LENGTH-100),point(LENGTH-200));
    gap.observe(path(LENGTH-100,LENGTH-80),path(LENGTH-200,LENGTH-180),1,1);
    assertTrue(Double.isNaN(gap.seconds()));
    for(int i=1;i<=5;i++)
      gap.observe(path(LENGTH-80+(i-1)*20,LENGTH-80+i*20),
          path(LENGTH-180+(i-1)*20,LENGTH-180+i*20),i+1,1);
    assertEquals(-5.0,gap.seconds(),0.01);
  }

  @Test void reverseInCanonicalForwardDirectionDoesNotRecordGapPassages(){
    var gap=new DuelGap(DEFINITION,point(100),point(100));
    gap.observe(path(100,110),path(100,130),1,1,false);
    assertTrue(Double.isNaN(gap.seconds()));
    gap.observe(path(110,120),path(130,140),2,1,true);
    assertTrue(Double.isNaN(gap.seconds()),"reverse-only progress cannot fabricate a crossing time");
    gap.observe(path(120,135),path(140,150),3,1,true);
    assertEquals(1.5,gap.seconds(),.02,"new D passage after reverse is timed normally");
  }

  @Test void offTrackDoesNotFabricateAPassage(){
    var a=point(100);
    var b=point(120);
    var tangent=DEFINITION.track().tangentAt(120);
    var off=new TrackPoint(b.x()-tangent.y()*300,b.y()+tangent.x()*300);
    var gap=new DuelGap(DEFINITION,a,a);
    gap.observe(path(a,off),path(100,110),1,1);
    assertTrue(Double.isNaN(gap.seconds()));
    gap.observe(path(off,b),path(110,115),2,1);
    assertTrue(Double.isNaN(gap.seconds()),"comparison cannot interpolate across the missing off-track path");
  }
}
