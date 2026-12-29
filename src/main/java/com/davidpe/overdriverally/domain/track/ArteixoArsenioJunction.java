package com.davidpe.overdriverally.domain.track;

import com.davidpe.overdriverally.domain.collision.Aabb;
import java.util.Arrays;
import java.util.List;
import static com.davidpe.overdriverally.domain.track.UrbanStreetArtwork.*;
import static com.davidpe.overdriverally.domain.track.CircuitLandscape.CoverKind.*;

/** School campus and shopping precinct at the Arsenio Iglesias / Caion / Fisterra approaches.
 * Mapped footprint art only: no new drivable area or changes to the existing race rails. */
final class ArteixoArsenioJunction {
    private static final float S=TrackDistanceScale.WORLD_UNITS_PER_METRE;
    private ArteixoArsenioJunction(){}
    static boolean replacesRoof(float x,float y){return matches(ArteixoArsenioGeography.SCHOOL,x,y)||matches(ArteixoArsenioGeography.COMMERCIAL,x,y);}
    static boolean replacesParking(float[] r){return matches(ArteixoArsenioGeography.PARKING,r[0],r[1]);}
    private static boolean matches(float[][] rectangles,float x,float y){
        for(var r:rectangles)if(Math.abs(r[0]-x)<.1f&&Math.abs(r[1]-y)<.1f)return true;
        return false;
    }
    static boolean replacesStreet(float[] r){
        for(var road:ArteixoArsenioGeography.ROADS)
            for(int i=1;i<road.length-2;i+=2)
                if((same(r[0],r[1],road[i],road[i+1])&&same(r[2],r[3],road[i+2],road[i+3]))
                    ||(same(r[2],r[3],road[i],road[i+1])&&same(r[0],r[1],road[i+2],road[i+3])))return true;
        return false;
    }
    private static boolean same(float x,float y,float a,float b){return Math.abs(x-a)<.03f&&Math.abs(y-b)<.03f;}
    static ProgressInterval plainEdges(PracticeTrack t){
        var from=ArteixoCircuit.point(-132,529);var to=ArteixoCircuit.point(-166,430);
        return new ProgressInterval(t.projectionAt(from.x(),from.y()).progress(),t.projectionAt(to.x(),to.y()).progress(),t.centerlineLength());
    }
    static void decorate(TrackSurface surface,List<Aabb> blocked,List<SceneryPlacement> furniture,
            List<CircuitScenery.Zone> zones,List<CircuitLandscape.Cover> cover,List<CircuitLandscape.Grove> groves){
        // Original school grounds and warm paved courtyards, red recreational court.
        cover.add(polygon(GREEN,ArteixoArsenioGeography.CAMPUS));
        cover.add(polygon(PAVING,-259,395,-203,444,-188,431,-154,389,-120,351,-129,327,-166,308,-181,350,-216,373,-243,350));
        cover.add(polygon(COURT,ArteixoArsenioGeography.COURT));
        var court=ArteixoArsenioGeography.COURT;
        for(int i=0;i<court.length;i+=2){int j=(i+2)%court.length;stroke(cover,ROAD_MARKING,.16f,court[i],court[i+1],court[j],court[j+1]);}
        stroke(cover,ROAD_MARKING,.18f,(court[0]+court[2])/2,(court[1]+court[3])/2,(court[4]+court[6])/2,(court[5]+court[7])/2);
        // Slightly shaded grove between school buildings, outside the widened racing lane.
        var garden=polygon(GREEN,-252,356,-229,371,-218,389,-232,394,-258,374);
        cover.add(garden);groves.add(new CircuitLandscape.Grove("arsenio-school-garden",garden.points(),130,226901));
        for(var r:ArteixoArsenioGeography.SCHOOL)place(surface,blocked,furniture,zones,SceneryPlacement.Kind.URBAN_LANDMARK,r,(int)r[5]);
        for(var r:ArteixoArsenioGeography.COMMERCIAL){
            cover.add(new CircuitLandscape.Cover(PAVING,ArteixoScenery.rect(r,1.15f)));
            place(surface,blocked,furniture,zones,SceneryPlacement.Kind.URBAN_COMMERCIAL,r,(int)r[5]);
        }
        // Three independent mapped parking polygons, not generic event car parks.
        for(var r:ArteixoArsenioGeography.PARKING)cover.add(polygon(YARD,Arrays.copyOfRange(r,5,r.length)));
        for(var r:ArteixoArsenioGeography.ROADS)stroke(cover,SIDEWALK,r[0]+2.5f,path(r));
        for(var r:ArteixoArsenioGeography.ROADS)stroke(cover,STREET,r[0],path(r));
        dashes(cover,-285,402,-218,454);
        dashes(cover,-115,568,-182,611);
        dashes(cover,-50,528,47,466);
        // White striped bays and civilian cars in the supermarket lots, kept out of service lanes.
        for(var r:ArteixoArsenioGeography.PARKING)parking(r,surface,blocked,furniture,zones,cover);
    }
    private static float[] path(float[] r){return Arrays.copyOfRange(r,1,r.length);}
    private static void parking(float[] r,TrackSurface surface,List<Aabb> blocked,List<SceneryPlacement> furniture,
            List<CircuitScenery.Zone> zones,List<CircuitLandscape.Cover> cover){
        var parcel=polygon(YARD,Arrays.copyOfRange(r,5,r.length)).points();
        double angle=Math.toRadians(r[4]),c=Math.cos(angle),s=Math.sin(angle);
        int row=0;
        for(float u=-r[2]/2+4;u<r[2]/2-3;u+=10.5f,row++){
            int col=0;
            for(float v=-r[3]/2+3;v<r[3]/2-2;v+=3.8f,col++){
                float x=r[0]+(float)(u*c-v*s),y=r[1]+(float)(u*s+v*c);
                var slot=new float[]{x,y,5.6f,3.35f,r[4]};
                var bounds=ArteixoScenery.rect(slot,1);
                if(bounds.stream().anyMatch(p->!CircuitLandscape.inside(parcel,p.x(),p.y())))continue;
                if(nearRoad(x,y,2.0f))continue;
                var car=new SceneryPlacement(SceneryPlacement.Kind.CAR,ArteixoCircuit.point(x,y),-r[4],4.7f*S,2.4f*S,(row+col)%4);
                if(!CircuitLandscape.clearOriented(car,surface,blocked,furniture)||zones.stream().anyMatch(z->z.bounds().expanded(20).intersects(car.bounds())))continue;
                // Draw stall outlines once in the static mesh. Leave every fourth bay unoccupied.
                cover.add(new CircuitLandscape.Cover(ROAD_MARKING,bounds));
                cover.add(new CircuitLandscape.Cover(YARD,ArteixoScenery.rect(slot,.91f)));
                if((row*3+col)%4!=0)furniture.add(car);
            }
        }
    }
    private static boolean nearRoad(float x,float y,float margin){
        for(var r:ArteixoArsenioGeography.ROADS)for(int i=1;i<r.length-2;i+=2){
            float dx=r[i+2]-r[i],dy=r[i+3]-r[i+1],len=dx*dx+dy*dy;
            if(len<.01f)continue;
            float t=Math.max(0,Math.min(1,((x-r[i])*dx+(y-r[i+1])*dy)/len));
            if(Math.hypot(x-r[i]-t*dx,y-r[i+1]-t*dy)<r[0]/2+(r[0]>=7?3:margin))return true;
        }
        return false;
    }
    private static void place(TrackSurface surface,List<Aabb> blocked,List<SceneryPlacement> furniture,List<CircuitScenery.Zone> zones,
            SceneryPlacement.Kind kind,float[] r,int variant){
        for(float scale:new float[]{.98f,.90f,.8f,.7f}){
            var p=new SceneryPlacement(kind,ArteixoCircuit.point(r[0],r[1]),-r[4],r[2]*S*scale,r[3]*S*scale,variant);
            if(CircuitLandscape.clearOriented(p,surface,blocked,furniture)&&zones.stream().noneMatch(z->z.bounds().expanded(20).intersects(p.bounds()))){furniture.add(p);return;}
        }
    }
}
