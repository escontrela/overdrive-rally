package com.davidpe.overdriverally.domain.track;

import com.davidpe.overdriverally.domain.collision.Aabb;
import java.util.List;
import static com.davidpe.overdriverally.domain.track.UrbanStreetArtwork.*;
import static com.davidpe.overdriverally.domain.track.CircuitLandscape.CoverKind.*;

/** Southern urban corner at Caion/Fisterra: mapped residences, paved restaurant precinct and
 * actual zebra crossing nodes represented as painted, nonphysical surface art. */
final class ArteixoFisterraSouthJunction {
    private static final float S=TrackDistanceScale.WORLD_UNITS_PER_METRE;
    private ArteixoFisterraSouthJunction(){}
    static boolean replacesRoof(float x,float y){
        if(matches(ArteixoFisterraSouthGeography.CORNER,x,y))return true;
        for(var r:ArteixoFisterraSouthGeography.HOUSES)if(matches(r,x,y))return true;
        return false;
    }
    private static boolean matches(float[] r,float x,float y){return Math.abs(r[0]-x)<.1f&&Math.abs(r[1]-y)<.1f;}
    static ProgressInterval plainEdges(PracticeTrack t){
        var east=ArteixoFisterraSouthGeography.PAINTED_AVENUE[1];
        var a=ArteixoCircuit.point(east[0],east[1]);var b=ArteixoCircuit.point(-177,488);
        return new ProgressInterval(t.projectionAt(a.x(),a.y()).progress(),t.projectionAt(b.x(),b.y()).progress(),t.centerlineLength());
    }
    static void decorate(PracticeTrack track,TrackSurface surface,List<Aabb> blocked,List<SceneryPlacement> furniture,
            List<CircuitScenery.Zone> zones,List<CircuitLandscape.Cover> cover){
        // Green triangular lot bounded by Rua Nicaragua and the Eroski approach.
        cover.add(polygon(GREEN,-215,468,-204,475,-189,489,-173,506,-155,524,-150,532,-198,537,-210,522));
        stroke(cover,SIDEWALK,2.1f,-214,470,-210,522,-198,537,-150,532);
        // Distinct corner footprint first, then the neighboring orange tile roofs and gray house.
        placeCorner(track,surface,blocked,furniture,zones,cover);
        for(var r:ArteixoFisterraSouthGeography.HOUSES)
            place(surface,blocked,furniture,zones,cover,SceneryPlacement.Kind.URBAN_HOUSE,r,(int)r[5]);
        cover.add(polygon(PAVING,-48,458,-16,459,5,479,-8,504,-49,514,-56,485));
        place(surface,blocked,furniture,zones,cover,SceneryPlacement.Kind.URBAN_LANDMARK,ArteixoFisterraSouthGeography.RESTAURANT,2);
        // Underlay diagonal hatching on the Eroski forecourt splitter, outside the race fence.
        for(int i=0;i<8;i++)stroke(cover,ROAD_MARKING,.32f,-103+i*1.1f,529+i*.65f,-99+i*1.1f,526+i*.65f);
        // Actual crossing nodes are projected onto the widened local game lane; overlays are
        // rendered after asphalt, not hidden by it. No change to traction, timing or collisions.
        for(var xy:ArteixoFisterraSouthGeography.CROSSINGS)zebra(track,cover,xy[0],xy[1]);
        var west=ArteixoFisterraSouthGeography.PAINTED_AVENUE[0];var east=ArteixoFisterraSouthGeography.PAINTED_AVENUE[1];
        var a=ArteixoCircuit.point(west[0],west[1]);var b=ArteixoCircuit.point(east[0],east[1]);
        float start=track.projectionAt(a.x(),a.y()).progress(),end=track.projectionAt(b.x(),b.y()).progress();
        if(start>end){float swap=start;start=end;end=swap;}
        for(float p=start+65;p<end-40;p+=100){
            final float progress=p;
            boolean crossing=false;
            for(var xy:ArteixoFisterraSouthGeography.CROSSINGS){
                var c=ArteixoCircuit.point(xy[0],xy[1]);
                if(Math.abs(track.projectionAt(c.x(),c.y()).progress()-progress)<70){crossing=true;break;}
            }
            if(crossing)continue;
            var c=track.pointAt(p);var t=track.tangentAt(p);
            mark(track,cover,c,t,42,2.4f);
        }
    }
    private static void zebra(PracticeTrack track,List<CircuitLandscape.Cover> cover,float x,float y){
        var at=ArteixoCircuit.point(x,y);float p=track.projectionAt(at.x(),at.y()).progress();var c=track.pointAt(p);var t=track.tangentAt(p);
        for(int i=-5;i<=5;i++){
            float side=i*15.0f;
            mark(track,cover,new TrackPoint(c.x()-t.y()*side,c.y()+t.x()*side),t,45,8.0f);
        }
    }
    private static void mark(PracticeTrack track,List<CircuitLandscape.Cover> cover,TrackPoint c,TrackPoint t,float length,float width){
        float ux=t.x()*length/2,uy=t.y()*length/2,vx=-t.y()*width/2,vy=t.x()*width/2;
        var points=List.of(new TrackPoint(c.x()-ux-vx,c.y()-uy-vy),new TrackPoint(c.x()+ux-vx,c.y()+uy-vy),
                new TrackPoint(c.x()+ux+vx,c.y()+uy+vy),new TrackPoint(c.x()-ux+vx,c.y()-uy+vy));
        if(points.stream().allMatch(v->track.isAsphalt(v.x(),v.y())))cover.add(new CircuitLandscape.Cover(TRACK_MARKING,points));
    }
    private static void placeCorner(PracticeTrack track,TrackSurface surface,List<Aabb> blocked,
            List<SceneryPlacement> furniture,List<CircuitScenery.Zone> zones,List<CircuitLandscape.Cover> cover){
        var r=ArteixoFisterraSouthGeography.CORNER;
        var mapped=ArteixoCircuit.point(r[0],r[1]);var projection=track.projectionAt(mapped.x(),mapped.y());
        var t=track.tangentAt(projection.progress());float sign=Math.signum(projection.lateralDistance());
        // The game road is wider than the mapped street. If needed, move only this decorative
        // footprint a few metres away from the rail, retaining its angle and silhouette.
        for(float offset:new float[]{0,2.5f,4.5f,7f}){
            float[] adapted=r.clone();adapted[0]-=t.y()*sign*offset;adapted[1]-=t.x()*sign*offset;
            if(place(surface,blocked,furniture,zones,cover,SceneryPlacement.Kind.URBAN_CORNER,adapted,0))return;
        }
    }
    private static boolean place(TrackSurface surface,List<Aabb> blocked,List<SceneryPlacement> furniture,List<CircuitScenery.Zone> zones,
            List<CircuitLandscape.Cover> cover,SceneryPlacement.Kind kind,float[] r,int variant){
        for(float scale:new float[]{.98f,.90f,.8f,.7f}){
            var p=new SceneryPlacement(kind,ArteixoCircuit.point(r[0],r[1]),-r[4],r[2]*S*scale,r[3]*S*scale,variant);
            if(CircuitLandscape.clearOriented(p,surface,blocked,furniture)&&zones.stream().noneMatch(z->z.bounds().expanded(20).intersects(p.bounds()))){
                furniture.add(p);cover.add(new CircuitLandscape.Cover(PAVING,ArteixoScenery.rect(r,scale*1.07f)));return true;
            }
        }
        return false;
    }
}
