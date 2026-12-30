package com.davidpe.overdriverally.domain.track;

import java.util.ArrayList;
import java.util.List;

/** Reusable street paint derived from the authoritative closed road rather than an alternate
 * racing surface. Creates static, world-space polygons for the normal terrain batch. */
final class UrbanRoadMarkings {
    private static final float DASH_LENGTH=42, DASH_PITCH=100, DASH_WIDTH=2.4f;
    private static final float ZEBRA_LENGTH=45,ZEBRA_PITCH=15,ZEBRA_WIDTH=8;
    private UrbanRoadMarkings(){}

    static List<CircuitLandscape.Cover> plan(PracticeTrack track,FinishLine finish,List<TrackPoint> mappedCrossings){
        var result=new ArrayList<CircuitLandscape.Cover>();
        float length=track.centerlineLength();
        var crossings=mappedCrossings.stream().map(p->track.projectionAt(p.x(),p.y()).progress()).toList();
        var protectedProgress=new ArrayList<Float>();
        protectedProgress.add(track.projectionAt(finish.center().x(),finish.center().y()).progress());
        StartGridLayout.plan(track,finish).ifPresent(grid->{
            var gantry=grid.gantry().centre();
            protectedProgress.add(track.projectionAt(gantry.x(),gantry.y()).progress());
            for(var slot:grid.slots()){
                var c=slot.frame().centre();protectedProgress.add(track.projectionAt(c.x(),c.y()).progress());
            }
        });
        // Use a single phase for the whole loop. Protect existing grid/finish and the zebra bands.
        for(float p=DASH_PITCH/2;p<length-DASH_LENGTH/2;p+=DASH_PITCH){
            if(near(p,protectedProgress,length,StartGridLayout.SLOT_LENGTH/2+DASH_LENGTH/2+12)
                ||near(p,crossings,length,(ZEBRA_LENGTH+DASH_LENGTH)/2+15))continue;
            mark(track,result,track.pointAt(p),track.tangentAt(p),DASH_LENGTH,DASH_WIDTH);
        }
        for(float p:crossings){
            if(near(p,protectedProgress,length,StartGridLayout.SLOT_LENGTH/2+ZEBRA_LENGTH/2+12))continue;
            var centre=track.pointAt(p);var tangent=track.tangentAt(p);
            int sides=Math.max(0,(int)((track.halfWidth()-12)/ZEBRA_PITCH));
            for(int i=-sides;i<=sides;i++){
                float side=i*ZEBRA_PITCH;
                mark(track,result,new TrackPoint(centre.x()-tangent.y()*side,centre.y()+tangent.x()*side),
                        tangent,ZEBRA_LENGTH,ZEBRA_WIDTH);
            }
        }
        return List.copyOf(result);
    }
    private static boolean near(float p,List<Float> centres,float length,float clearance){
        for(float centre:centres){
            float delta=Math.abs(p-centre);
            if(Math.min(delta,length-delta)<clearance)return true;
        }
        return false;
    }
    private static void mark(PracticeTrack track,List<CircuitLandscape.Cover> cover,TrackPoint c,TrackPoint t,float length,float width){
        float ux=t.x()*length/2,uy=t.y()*length/2,vx=-t.y()*width/2,vy=t.x()*width/2;
        var points=List.of(new TrackPoint(c.x()-ux-vx,c.y()-uy-vy),new TrackPoint(c.x()+ux-vx,c.y()+uy-vy),
                new TrackPoint(c.x()+ux+vx,c.y()+uy+vy),new TrackPoint(c.x()-ux+vx,c.y()-uy+vy));
        if(points.stream().allMatch(v->track.isAsphalt(v.x(),v.y())))
            cover.add(new CircuitLandscape.Cover(CircuitLandscape.CoverKind.TRACK_MARKING,points));
    }
}
