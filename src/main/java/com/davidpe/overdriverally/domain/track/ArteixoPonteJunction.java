package com.davidpe.overdriverally.domain.track;

import com.davidpe.overdriverally.domain.collision.Aabb;
import java.util.ArrayList;
import java.util.List;

/** Local street dressing at Avenida da Ponte / Avenida de Fisterra. The mapped roundabout
 * and the outgoing public streets are underlay art; the authoritative race lane and the
 * continuous collision rails remain unchanged. The island moves a few metres east to clear
 * the widened game road and its existing rail. */
final class ArteixoPonteJunction {
    private static final float S=TrackDistanceScale.WORLD_UNITS_PER_METRE;
    private static final float ISLAND_X=264,ISLAND_Y=274;
    private ArteixoPonteJunction(){}

    static boolean replacesRoof(float x,float y){return x>271&&x<420&&y>175&&y<355;}
    static boolean replacesStreet(float[] segment){
        // Keep unrelated mapped lanes and service roads. Replace only the matching source edges.
        for(var road:ArteixoPonteGeography.ROADS)for(int i=1;i<road.length-2;i+=2){
            if((same(segment[0],segment[1],road[i],road[i+1])&&same(segment[2],segment[3],road[i+2],road[i+3]))
                    ||(same(segment[2],segment[3],road[i],road[i+1])&&same(segment[0],segment[1],road[i+2],road[i+3])))return true;
        }
        return false;
    }
    private static boolean same(float x,float y,float a,float b){return Math.abs(x-a)<.03f&&Math.abs(y-b)<.03f;}

    static ProgressInterval plainEdges(PracticeTrack track){
        var from=ArteixoCircuit.point(245,222);var to=ArteixoCircuit.point(233,341);
        return new ProgressInterval(track.projectionAt(from.x(),from.y()).progress(),
                track.projectionAt(to.x(),to.y()).progress(),track.centerlineLength());
    }

    static void addHouses(TrackSurface surface,List<Aabb> blocked,List<SceneryPlacement> furniture,
            List<CircuitScenery.Zone> zones,List<CircuitLandscape.Cover> cover){
        for(var r:ArteixoPonteGeography.HOUSES)for(float scale:new float[]{.94f,.82f,.7f}){
            var p=new SceneryPlacement(SceneryPlacement.Kind.URBAN_HOUSE,ArteixoCircuit.point(r[0],r[1]),
                    -r[4],r[2]*S*scale,r[3]*S*scale,(int)r[5]);
            if(CircuitLandscape.clearOriented(p,surface,blocked,furniture)
                    &&zones.stream().noneMatch(z->z.bounds().expanded(20).intersects(p.bounds()))){
                furniture.add(p);
                cover.add(new CircuitLandscape.Cover(CircuitLandscape.CoverKind.PAVING,ArteixoScenery.rect(r,scale*1.12f)));
                break;
            }
        }
    }

    static void addSurfaces(List<CircuitLandscape.Cover> cover){
        // The rough vacant lot on the west side, adapted to the user's aerial reference.
        cover.add(polygon(CircuitLandscape.CoverKind.EARTH,165,184,197,174,225,182,239,216,
                242,243,240,269,232,296,219,315,199,319,184,298,173,273,158,247,153,215));
        // A lighter worn access track across the parcel.
        stroke(cover,CircuitLandscape.CoverKind.DIRT_TRACK,2.4f,170,192,178,212,190,234,196,258,205,284,217,309);
        // Group all sidewalks and then road surfaces so the lane junctions are continuous.
        for(var r:ArteixoPonteGeography.ROADS)stroke(cover,CircuitLandscape.CoverKind.SIDEWALK,r[0]+3f,path(r));
        cover.add(circle(CircuitLandscape.CoverKind.SIDEWALK,259,274,15));
        for(var r:ArteixoPonteGeography.ROADS)stroke(cover,CircuitLandscape.CoverKind.STREET,r[0],path(r));
        cover.add(circle(CircuitLandscape.CoverKind.STREET,259,274,12.8f));
        // Continue the entire road apron across the fenced lane; the race mesh draws over it.
        stroke(cover,CircuitLandscape.CoverKind.STREET,13.2f,246,225,250,249,250,270,251,282,252,297,246,315,233,341);
        // Central low stone island (behind the rail), original curb and darker inset/plinth.
        cover.add(circle(CircuitLandscape.CoverKind.SIDEWALK,ISLAND_X,ISLAND_Y,3.8f));
        cover.add(circle(CircuitLandscape.CoverKind.PAVING,ISLAND_X,ISLAND_Y,3.25f));
        cover.add(circle(CircuitLandscape.CoverKind.YARD,ISLAND_X,ISLAND_Y,1.15f));
        // Paint on the open public roadway, never on top of the racing asphalt.
        dashes(cover,269,272,282,252);dashes(cover,286,246,314,210);dashes(cover,322,198,395,110);
        dashes(cover,257,300,265,285);
        dashes(cover,305,238,394,294);dashes(cover,325,209,420,261);
        // Triangular splitter beside the northbound turn, with short painted hatch lines.
        cover.add(polygon(CircuitLandscape.CoverKind.SIDEWALK,257.7f,247.8f,276,243.3f,263.2f,260.5f));
        for(int i=0;i<5;i++) {
            float y=250+i*1.75f;float x=259+i*.65f;
            stroke(cover,CircuitLandscape.CoverKind.ROAD_MARKING,.22f,x,y,x+5-i*.7f,y-2.5f);
        }
    }

    private static float[] path(float[] row){return java.util.Arrays.copyOfRange(row,1,row.length);}
    private static CircuitLandscape.Cover polygon(CircuitLandscape.CoverKind kind,float... points){
        var p=new ArrayList<TrackPoint>();
        for(int i=0;i<points.length;i+=2)p.add(ArteixoCircuit.point(points[i],points[i+1]));
        return new CircuitLandscape.Cover(kind,p);
    }
    private static CircuitLandscape.Cover circle(CircuitLandscape.CoverKind kind,float x,float y,float radius){
        var p=new ArrayList<TrackPoint>();
        for(int i=0;i<32;i++){double a=i*Math.PI/16;p.add(ArteixoCircuit.point(x+radius*(float)Math.cos(a),y+radius*(float)Math.sin(a)));}
        return new CircuitLandscape.Cover(kind,p);
    }
    private static void stroke(List<CircuitLandscape.Cover> out,CircuitLandscape.CoverKind kind,float width,float... points){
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
    private static void dashes(List<CircuitLandscape.Cover> out,float ax,float ay,float bx,float by){
        float d=(float)Math.hypot(bx-ax,by-ay),dx=(bx-ax)/d,dy=(by-ay)/d;
        for(float t=1;t+2<d;t+=5)stroke(out,CircuitLandscape.CoverKind.ROAD_MARKING,.20f,
                ax+dx*t,ay+dy*t,ax+dx*(t+2),ay+dy*(t+2));
    }
}
