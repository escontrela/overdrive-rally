package com.davidpe.overdriverally.domain.track;

import java.util.ArrayList;
import java.util.List;

/** Shared cached street artwork primitives, in Arteixo local east/south metres. */
final class UrbanStreetArtwork {
    private UrbanStreetArtwork(){}
    static CircuitLandscape.Cover polygon(CircuitLandscape.CoverKind kind,float... points){
        var p=new ArrayList<TrackPoint>();
        for(int i=0;i<points.length;i+=2)p.add(ArteixoCircuit.point(points[i],points[i+1]));
        return new CircuitLandscape.Cover(kind,p);
    }
    static CircuitLandscape.Cover circle(CircuitLandscape.CoverKind kind,float x,float y,float radius){
        var p=new ArrayList<TrackPoint>();
        for(int i=0;i<32;i++){double a=i*Math.PI/16;p.add(ArteixoCircuit.point(x+radius*(float)Math.cos(a),y+radius*(float)Math.sin(a)));}
        return new CircuitLandscape.Cover(kind,p);
    }
    static void stroke(List<CircuitLandscape.Cover> out,CircuitLandscape.CoverKind kind,float width,float... points){
        float r=width/2;
        for(int i=0;i<points.length-2;i+=2){
            float ax=points[i],ay=points[i+1],bx=points[i+2],by=points[i+3];
            float dx=bx-ax,dy=by-ay,d=(float)Math.hypot(dx,dy);if(d<.01f)continue;
            float sx=-dy*r/d,sy=dx*r/d;
            out.add(polygon(kind,ax+sx,ay+sy,bx+sx,by+sy,bx-sx,by-sy,ax-sx,ay-sy));
        }
        if(kind!=CircuitLandscape.CoverKind.ROAD_MARKING)
            for(int i=0;i<points.length;i+=2)out.add(circle(kind,points[i],points[i+1],r));
    }
    /** The shared urban paint generator applied to the mapped local-metres road polylines. */
    static void paintRoads(List<CircuitLandscape.Cover> out,float[][] roads){
        for(var r:roads){
            var points=new ArrayList<TrackPoint>();
            for(int i=1;i<r.length;i+=2)points.add(ArteixoCircuit.point(r[i],r[i+1]));
            for(var dash:UrbanRoadMarkings.secondaryDashes(points,TrackDistanceScale.metresToWorldUnits(r[0])))
                out.add(dash.cover());
        }
    }
}
