package com.davidpe.overdriverally.domain.track;

import com.davidpe.overdriverally.domain.collision.Aabb;
import java.util.Arrays;
import java.util.List;
import static com.davidpe.overdriverally.domain.track.UrbanStreetArtwork.*;
import static com.davidpe.overdriverally.domain.track.CircuitLandscape.CoverKind.*;

/** The western roundabout on Figueiroa/Prensa, with the original industrial footprint and
 * the narrower riverside cycle path. All side roads remain visual only. */
final class ArteixoFigueiroaJunction {
    private static final float S=TrackDistanceScale.WORLD_UNITS_PER_METRE;
    private static final float CX=-210,CY=-292.5f;
    private ArteixoFigueiroaJunction(){}
    static boolean replacesRoof(float x,float y){
        for(var r:ArteixoFigueiroaGeography.BUILDINGS)if(Math.abs(r[0]-x)<.1f&&Math.abs(r[1]-y)<.1f)return true;
        return false;
    }
    static boolean replacesStreet(float[] r){
        for(var road:ArteixoFigueiroaGeography.ROADS)
            for(int i=1;i<road.length-2;i+=2)
                if((same(r[0],r[1],road[i],road[i+1])&&same(r[2],r[3],road[i+2],road[i+3]))
                    ||(same(r[2],r[3],road[i],road[i+1])&&same(r[0],r[1],road[i+2],road[i+3])))return true;
        return false;
    }
    private static boolean same(float x,float y,float a,float b){return Math.abs(x-a)<.03f&&Math.abs(y-b)<.03f;}
    static ProgressInterval plainEdges(PracticeTrack t){
        var a=ArteixoCircuit.point(-190,-235);var b=ArteixoCircuit.point(-149,-330);
        return new ProgressInterval(t.projectionAt(a.x(),a.y()).progress(),t.projectionAt(b.x(),b.y()).progress(),t.centerlineLength());
    }
    static void decorate(PracticeTrack track,TrackSurface surface,List<Aabb> blocked,List<SceneryPlacement> furniture,
            List<CircuitScenery.Zone> zones,List<CircuitLandscape.Cover> cover,List<CircuitLandscape.Grove> groves){
        // Industrial forecourts and the large asymmetric blue warehouse, generated from the footprint.
        for(var r:ArteixoFigueiroaGeography.BUILDINGS){
            for(float scale:new float[]{.98f,.90f,.8f,.7f}){
                var p=new SceneryPlacement(SceneryPlacement.Kind.URBAN_INDUSTRIAL_CUSTOM,ArteixoCircuit.point(r[0],r[1]),
                    -r[4],r[2]*S*scale,r[3]*S*scale,(int)r[5]);
                if(clear(p,surface,blocked,furniture,zones)){
                    furniture.add(p);cover.add(new CircuitLandscape.Cover(PAVING,ArteixoScenery.rect(r,scale*1.10f)));break;
                }
            }
        }
        // Open land and greenery towards the existing river. The lighter soil parcel is bounded
        // by the tree-lined mapped cycle path, rather than a lawn all the way to the road.
        cover.add(polygon(GREEN,-188,-309,-132,-335,-116,-311,-94,-262,-79,-222,-92,-177,-138,-178,-172,-199,-184,-244));
        cover.add(polygon(EARTH,-181,-276,-155,-287,-140,-270,-128,-242,-116,-212,-122,-190,-159,-193,-174,-217,-180,-246));
        var bank=polygon(GREEN,-128,-333,-112,-339,-97,-315,-85,-284,-70,-258,-68,-224,-82,-219,-93,-254,-111,-288);
        cover.add(bank);groves.add(new CircuitLandscape.Grove("figueiroa-river-bank",bank.points(),120,226995));
        var west=polygon(GREEN,-310,-299,-267,-288,-245,-278,-253,-246,-291,-230,-315,-253);
        cover.add(west);groves.add(new CircuitLandscape.Grove("figueiroa-industrial-edge",west.points(),140,226996));
        for(var r:ArteixoFigueiroaGeography.PATHS)stroke(cover,SIDEWALK,r[0],path(r));
        // Complete the visible public roundabout and approach roads. The race lane and physical
        // rails are painted above this underlay, leaving only the permitted circuit open.
        for(var r:ArteixoFigueiroaGeography.ROADS)stroke(cover,SIDEWALK,r[0]+3,path(r));
        cover.add(circle(SIDEWALK,-207.2f,-292.2f,15.6f));
        for(var r:ArteixoFigueiroaGeography.ROADS)stroke(cover,STREET,r[0],path(r));
        cover.add(circle(STREET,-207.2f,-292.2f,13.4f));
        // Shift the island slightly west to clear the widened racing lane.
        cover.add(circle(SIDEWALK,CX,CY,4.4f));cover.add(circle(PAVING,CX,CY,3.8f));cover.add(circle(GREEN,CX,CY,2.7f));
        dashes(cover,-215,-323,-239,-405);dashes(cover,-236,-264,-266,-182);
        // White directional arrows on the actual public approaches (behind racing fence).
        laneArrows(cover,-215.2f,-323.2f,-238.7f,-405.9f);
        laneArrows(cover,-236.1f,-264.4f,-249.1f,-235.4f);
        arrow(cover,-215,-284,-216,-292);
        // Individual painted car bays at the street edge and along the workshop forecourt.
        var from=ArteixoCircuit.point(-194,-260);var to=ArteixoCircuit.point(-177,-192);
        float start=track.projectionAt(to.x(),to.y()).progress(),end=track.projectionAt(from.x(),from.y()).progress();
        if(start>end){float swap=start;start=end;end=swap;}
        int slot=0;
        for(float p=start+30;p<end-20;p+=57,slot++){
            var c=track.pointAt(p);var t=track.tangentAt(p);float nx=-t.y(),ny=t.x();
            for(float side:new float[]{-1,1}){
                float x=c.x()+nx*side*240,y=c.y()+ny*side*240;
                float angle=(float)Math.toDegrees(Math.atan2(ny*side,nx*side));
                // Convert to local metres for the same static parking art used elsewhere.
                var r=new float[]{x/S,-y/S,5.6f,3.35f,-angle};
                parking(r,surface,blocked,furniture,zones,cover,slot);
            }
        }
        for(int i=0;i<10;i++){
            float x=-202+i*4.3f,y=-326-i*1.2f;
            parking(new float[]{x,y,5.6f,3.4f,68},surface,blocked,furniture,zones,cover,i);
        }
    }
    private static float[] path(float[] r){return Arrays.copyOfRange(r,1,r.length);}
    private static boolean clear(SceneryPlacement p,TrackSurface surface,List<Aabb> blocked,List<SceneryPlacement> furniture,List<CircuitScenery.Zone> zones){
        return CircuitLandscape.clearOriented(p,surface,blocked,furniture)&&zones.stream().noneMatch(z->z.bounds().expanded(20).intersects(p.bounds()));
    }
    private static void parking(float[] r,TrackSurface surface,List<Aabb> blocked,List<SceneryPlacement> furniture,
            List<CircuitScenery.Zone> zones,List<CircuitLandscape.Cover> cover,int slot){
        var car=new SceneryPlacement(SceneryPlacement.Kind.CAR,ArteixoCircuit.point(r[0],r[1]),-r[4],4.6f*S,2.4f*S,slot%4);
        if(!clear(car,surface,blocked,furniture,zones))return;
        cover.add(new CircuitLandscape.Cover(ROAD_MARKING,ArteixoScenery.rect(r,1)));
        cover.add(new CircuitLandscape.Cover(YARD,ArteixoScenery.rect(r,.90f)));
        if(slot%5!=0)furniture.add(car);
    }
    private static void laneArrows(List<CircuitLandscape.Cover> cover,float ax,float ay,float bx,float by){
        float d=(float)Math.hypot(bx-ax,by-ay),dx=(bx-ax)/d,dy=(by-ay)/d;
        float px=-dy*1.9f,py=dx*1.9f;
        float x=ax+dx*d*.27f,y=ay+dy*d*.27f;
        arrow(cover,x+px,y+py,x+px+dx*10,y+py+dy*10);
        x=ax+dx*d*.70f;y=ay+dy*d*.70f;
        arrow(cover,x-px,y-py,x-px-dx*10,y-py-dy*10);
    }
    private static void arrow(List<CircuitLandscape.Cover> cover,float ax,float ay,float bx,float by){
        float d=(float)Math.hypot(bx-ax,by-ay),dx=(bx-ax)/d,dy=(by-ay)/d;
        float x=ax+dx*3,y=ay+dy*3,ex=x+dx*2.7f,ey=y+dy*2.7f;
        stroke(cover,ROAD_MARKING,.32f,x,y,ex,ey);
        cover.add(polygon(ROAD_MARKING,ex+dx,ey+dy,ex-dx*.4f-dy*.95f,ey-dy*.4f+dx*.95f,
            ex-dx*.4f+dy*.95f,ey-dy*.4f-dx*.95f));
    }
}
