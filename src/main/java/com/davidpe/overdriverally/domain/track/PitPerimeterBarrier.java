package com.davidpe.overdriverally.domain.track;

import com.davidpe.overdriverally.domain.collision.ConvexPolygon;
import com.davidpe.overdriverally.domain.collision.StaticObstacle;
import java.util.ArrayList;
import java.util.List;

/** Optional street-circuit fencing around the far side of the pit apron, joining the inside
 * track fence at the fork and merge instead of blocking the ramps. Uses the same rail geometry
 * for collision and rendering. */
final class PitPerimeterBarrier {
    private PitPerimeterBarrier(){}
    static RunoffLayout enclose(RunoffLayout runoff,PitLaneLayout lane) {
        var track=lane.track();var rail=runoff.barrier();var config=runoff.config();
        float base=track.halfWidth()+TrackSurface.KERB_WIDTH+TrackDistanceScale.metresToWorldUnits(config.barrierDistanceMetres());
        var points=new ArrayList<GuardBarrier.Point>();
        for(int i=0;i<lane.sampleCount();i++){
            float p=lane.canonicalAtSample(i);var c=track.pointAt(p);var t=track.tangentAt(p);
            float taper=Math.abs(lane.centreLateralAtSample(i)/lane.config().laneCentreLateral());
            float distance=Math.max(base,Math.abs(lane.edgeLateralAtSample(i,false))+
                    (lane.config().buildingDepthAcross()+32f)*taper+18f);
            float nx=-t.y(),ny=t.x();
            // The nearest-segment classification through a ramp can be wider than its local
            // nominal cross section. Measure the actual shared pit surface before committing rail.
            while(lane.isDrivable(c.x()-nx*(distance-12),c.y()-ny*(distance-12)))distance+=10f;
            points.add(new GuardBarrier.Point(p,c.x()-nx*distance,c.y()-ny*distance,nx,ny));
        }
        List<GuardBarrier.Run> runs=new ArrayList<>(rail.runs());runs.add(new GuardBarrier.Run(TrackSide.RIGHT_OF_TRAVEL,points));
        var solids=new ArrayList<>(rail.obstacles());var pieces=new ArrayList<ConvexPolygon>();int chunk=0;
        for(int i=1;i<points.size();i++){
            pieces.add(RunoffPlanner.segmentPiece(points.get(i-1),points.get(i),rail.thickness()));
            if(pieces.size()==24||i==points.size()-1){solids.add(new StaticObstacle("PIT-PERIMETER-"+(++chunk),GuardBarrier.MATERIAL,pieces));pieces=new ArrayList<>();}
        }
        return new RunoffLayout(runoff.sand(),new GuardBarrier(runs,solids,rail.thickness(),rail.postSpacingSamples()),runoff.pitStraightExclusion(),config);
    }
}
