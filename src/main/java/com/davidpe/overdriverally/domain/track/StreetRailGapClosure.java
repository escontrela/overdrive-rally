package com.davidpe.overdriverally.domain.track;

import com.davidpe.overdriverally.domain.collision.ConvexPolygon;
import com.davidpe.overdriverally.domain.collision.StaticObstacle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Closes short interior-offset seams on enclosed street circuits when a direct rail is safe.
 * The generic planner deliberately rejects folding offset curves; the connector uses the actual
 * endpoints and a perpendicular chord normal, not the folded offset. Pit openings stay intact.
 * Collision and rendering consume exactly the same new rail segments. */
final class StreetRailGapClosure {
    private StreetRailGapClosure(){}
    static RunoffLayout close(RunoffLayout runoff,PitLaneLayout pit){
        var rail=runoff.barrier();var track=pit.track();
        var surface=new TrackSurface(track,runoff.sand(),pit);
        var runs=new ArrayList<>(rail.runs());var solids=new ArrayList<>(rail.obstacles());
        int added=0;
        for(var side:TrackSide.values()){
            var sorted=rail.runs().stream().filter(r->r.side()==side)
                .sorted(Comparator.comparingDouble(r->r.points().getFirst().progress())).toList();
            for(int i=1;i<sorted.size();i++){
                var a=sorted.get(i-1).points().getLast();var b=sorted.get(i).points().getFirst();
                float span=b.progress()-a.progress();
                if(span<=0||span>100||runoff.pitStraightExclusion().contains(a.progress()+span/2))continue;
                float dx=b.x()-a.x(),dy=b.y()-a.y(),d=(float)Math.hypot(dx,dy);
                if(d<.05f||d>100)continue;
                float nx=-dy/d,ny=dx/d;
                var mid=track.pointAt(a.progress()+span/2);
                if(nx*(mid.x()-(a.x()+b.x())/2)+ny*(mid.y()-(a.y()+b.y())/2)<0){nx=-nx;ny=-ny;}
                var start=new GuardBarrier.Point(a.progress(),a.x(),a.y(),nx,ny);
                var end=new GuardBarrier.Point(b.progress(),b.x(),b.y(),nx,ny);
                ConvexPolygon piece;
                try{piece=RunoffPlanner.segmentPiece(start,end,rail.thickness());}
                catch(IllegalArgumentException unsafe){continue;}
                if(!safe(surface,piece))continue;
                runs.add(new GuardBarrier.Run(side,List.of(start,end)));
                solids.add(new StaticObstacle("STREET-RAIL-JOIN-"+(++added),GuardBarrier.MATERIAL,List.of(piece)));
            }
        }
        return new RunoffLayout(runoff.sand(),new GuardBarrier(runs,solids,rail.thickness(),rail.postSpacingSamples()),
            runoff.pitStraightExclusion(),runoff.config());
    }
    private static boolean safe(TrackSurface surface,ConvexPolygon piece){
        for(int i=0;i<piece.vertexCount();i++){
            var a=piece.vertex(i);var b=piece.vertex((i+1)%piece.vertexCount());
            int n=Math.max(1,(int)Math.ceil(Math.hypot(b.x()-a.x(),b.y()-a.y())/3));
            for(int j=0;j<=n;j++){
                float t=j/(float)n,x=a.x()+(b.x()-a.x())*t,y=a.y()+(b.y()-a.y())*t;
                if(surface.isDrivableAsphalt(x,y))return false;
            }
        }
        return !surface.isDrivableAsphalt(piece.centroid().x(),piece.centroid().y());
    }
}
