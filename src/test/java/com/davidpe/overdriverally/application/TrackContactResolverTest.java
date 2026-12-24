package com.davidpe.overdriverally.application;

import static org.junit.jupiter.api.Assertions.*;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.SurfaceSampler;
import com.davidpe.overdriverally.domain.race.CheckpointLapTracker;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackSurface;
import java.util.List;
import org.junit.jupiter.api.Test;

class TrackContactResolverTest {
  private static final TrackDefinition DEFINITION=TrackDefinition.FIRST_CIRCUIT;
  private static final double STEP=1.0/120;
  private static final com.davidpe.overdriverally.domain.track.PracticeTrack TRACK=DEFINITION.track();
  private static final TrackSurface SURFACE=new TrackSurface(TRACK,DEFINITION.runoff().sand(),DEFINITION.pitLane());

  @Test void candidateCrossesFinishButTheResolvedPairPathDoesNotArmTheTimer() {
    var track=TRACK;
    var start=track.pointAt(track.centerlineLength()-9f);
    var candidate=track.pointAt(1f);
    var blocked=track.pointAt(55f);
    var forward=track.tangentAt(0f);
    float heading=(float)Math.toDegrees(Math.atan2(forward.x(),forward.y()));
    var a=new Astra(start.x(),start.y());
    var b=new Astra(blocked.x(),blocked.y());
    a.setHeadingDegrees(heading);b.setHeadingDegrees(heading);
    var beforeA=a.snapshot();var beforeB=b.snapshot();
    a.setVelocity(forward.x()*1200f,forward.y()*1200f);
    a.setPosition(candidate.x(),candidate.y());
    var naive=new CheckpointLapTracker(DEFINITION);
    naive.step(start.x(),start.y(),candidate.x(),candidate.y(),STEP);
    assertTrue(naive.timer().running(),"unresolved candidate crosses the finish");
    var resolver=new TrackContactResolver(List.of(),List.of());
    var ma=resolver.resolveStatics(a,new SurfaceSampler(SURFACE),beforeA,(float)STEP);
    var mb=resolver.resolveStatics(b,new SurfaceSampler(SURFACE),beforeB,(float)STEP);
    var pair=resolver.resolvePair(ma,mb,(float)STEP);
    assertTrue(pair.contacted());
    resolver.resolveFinalPair(ma,mb,(float)STEP,pair.contacted());
    assertEquals(a.x(), ma.path.getLast().x(), 0);
    assertEquals(b.x(), mb.path.getLast().x(), 0);
    var ta=new CheckpointLapTracker(DEFINITION);var tb=new CheckpointLapTracker(DEFINITION);
    TrackSession.advanceTiming(ta,ma.path,beforeA,a.snapshot(),null);
    TrackSession.advanceTiming(tb,mb.path,beforeB,b.snapshot(),null);
    assertEquals(STEP,ta.elapsedSessionSeconds(),1e-10);
    assertEquals(STEP,tb.elapsedSessionSeconds(),1e-10);
    assertFalse(ta.timer().running(),"resolved player must not receive the discarded crossing");
    assertFalse(tb.timer().running(),"rival remains beyond the finish");
  }
}
