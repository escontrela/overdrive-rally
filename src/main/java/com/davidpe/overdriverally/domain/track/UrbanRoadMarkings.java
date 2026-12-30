package com.davidpe.overdriverally.domain.track;

import java.util.ArrayList;
import java.util.List;

/** Reusable street paint derived from the authoritative closed road rather than an alternate
 * racing surface. Creates static, world-space polygons for the normal terrain batch. */
public final class UrbanRoadMarkings {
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
    /** One world-space painted segment on a public street, never a racing-road command. */
    public record StreetDash(float x1,float y1,float x2,float y2,float width) {
        CircuitLandscape.Cover cover(){
            float dx=x2-x1,dy=y2-y1,length=(float)Math.hypot(dx,dy);
            float nx=-dy/length*width/2,ny=dx/length*width/2;
            return new CircuitLandscape.Cover(CircuitLandscape.CoverKind.ROAD_MARKING,List.of(
                    new TrackPoint(x1+nx,y1+ny),new TrackPoint(x2+nx,y2+ny),
                    new TrackPoint(x2-nx,y2-ny),new TrackPoint(x1-nx,y1-ny)));
        }
    }

    /** Dashed urban centre line, phase carried through source vertices instead of restarting
     * on every bend. End margins leave the actual intersection and narrow lanes clear. */
    public static List<StreetDash> secondaryDashes(List<TrackPoint> line,float roadWidth){
        float minWidth=TrackDistanceScale.metresToWorldUnits(4.5f);
        if(roadWidth<minWidth||line.size()<2)return List.of();
        float total=0;
        for(int i=1;i<line.size();i++)total+=distance(line.get(i-1),line.get(i));
        float unit=TrackDistanceScale.WORLD_UNITS_PER_METRE;
        float endMargin=1.0f*unit,dash=2.5f*unit,pitch=5.5f*unit,width=.15f*unit;
        if(total<2*endMargin+unit)return List.of();
        var out=new ArrayList<StreetDash>();
        float along=0;
        for(int i=1;i<line.size();i++){
            var a=line.get(i-1);var b=line.get(i);float segment=distance(a,b);
            if(segment<.01f)continue;
            float dx=(b.x()-a.x())/segment,dy=(b.y()-a.y())/segment;
            // Clip each phase-aligned dash to this straight portion of the source polyline.
            int first=Math.max(0,(int)Math.floor((along-endMargin-dash)/pitch));
            for(int j=first;;j++){
                float start=endMargin+j*pitch;
                if(start>=along+segment||start>=total-endMargin)break;
                float lo=Math.max(start,along),hi=Math.min(Math.min(start+dash,along+segment),total-endMargin);
                if(hi-lo<.25f*unit)continue;
                lo-=along;hi-=along;
                out.add(new StreetDash(a.x()+dx*lo,a.y()+dy*lo,a.x()+dx*hi,a.y()+dy*hi,width));
            }
            along+=segment;
        }
        return List.copyOf(out);
    }
    private static float distance(TrackPoint a,TrackPoint b){return (float)Math.hypot(b.x()-a.x(),b.y()-a.y());}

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
