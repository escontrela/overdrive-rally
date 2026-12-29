package com.davidpe.overdriverally.domain.track;

import com.davidpe.overdriverally.domain.collision.Aabb;
import java.util.List;
import static com.davidpe.overdriverally.domain.track.UrbanStreetArtwork.*;
import static com.davidpe.overdriverally.domain.track.CircuitLandscape.CoverKind.*;

/** Local interpretation of the Deputacion/Ponte/Enerxia junction (OSM 168432896).
 * Public roads, industrial lots and parked vehicles are scenery, not new race lanes. */
final class ArteixoDeputacionJunction {
    private static final float S=TrackDistanceScale.WORLD_UNITS_PER_METRE;
    // Building rectangles from arteixo-geodata.json, OSM 171833934 and 169206325.
    private static final float[] WHITE={90.23f,-372.47f,99.87f,92.67f,-28.69f};
    private static final float[] ITV={4.81f,-479.29f,50.5f,30.05f,74.32f};
    private ArteixoDeputacionJunction(){}
    static boolean replacesRoof(float x,float y) {
        return near(x,y,WHITE)||near(x,y,ITV);
    }
    private static boolean near(float x,float y,float[] r){return Math.abs(x-r[0])<.1f&&Math.abs(y-r[1])<.1f;}
    // Only the mapped junction approach network is replaced, not unrelated service streets.
    static boolean replacesStreet(float[] r) {
        return matchesStreet(r,ArteixoDeputacionGeography.ROADS)||matchesStreet(r,ArteixoDeputacionGeography.PARKING_ACCESS);
    }
    private static boolean matchesStreet(float[] r,float[][] roads){
        for(var road:roads)
            for(int i=1;i<road.length-2;i+=2)
                if((same(r[0],r[1],road[i],road[i+1])&&same(r[2],r[3],road[i+2],road[i+3]))
                    ||(same(r[2],r[3],road[i],road[i+1])&&same(r[0],r[1],road[i+2],road[i+3])))return true;
        return false;
    }
    private static boolean same(float x,float y,float a,float b){return Math.abs(x-a)<.03f&&Math.abs(y-b)<.03f;}
    static ProgressInterval plainEdges(PracticeTrack t){
        var a=ArteixoCircuit.point(-58,-380);var b=ArteixoCircuit.point(48,-298);
        return new ProgressInterval(t.projectionAt(a.x(),a.y()).progress(),t.projectionAt(b.x(),b.y()).progress(),t.centerlineLength());
    }
    static void decorate(TrackSurface surface,List<Aabb> blocked,List<SceneryPlacement> furniture,
            List<CircuitScenery.Zone> zones,List<CircuitLandscape.Cover> cover,List<CircuitLandscape.Grove> groves){
        // Garden envelope around the distinctive white-roofed complex, with a paved perimeter.
        cover.add(new CircuitLandscape.Cover(GREEN,ArteixoScenery.rect(WHITE,1.18f)));
        cover.add(new CircuitLandscape.Cover(PAVING,ArteixoScenery.rect(WHITE,1.02f)));
        place(surface,blocked,furniture,zones,SceneryPlacement.Kind.URBAN_LANDMARK,WHITE,0);
        // ITV yard, inspection building and parallel queue of parked civilian cars.
        cover.add(polygon(YARD,-20,-506,19,-526,28,-522,65,-450,30,-430,7,-419,-7,-432,-20,-469,-25,-496));
        place(surface,blocked,furniture,zones,SceneryPlacement.Kind.URBAN_LANDMARK,ITV,1);
        for(int i=0;i<9;i++){
            float x=26+i*2.7f,y=-503+i*6.4f;
            place(surface,blocked,furniture,zones,SceneryPlacement.Kind.CAR,new float[]{x,y,4.7f,2.4f,-16},i%4);
        }
        // Truck parking on the north-west parcel with painted loading bays and varied cabs.
        cover.add(polygon(SIDEWALK,-96,-509,-46,-502,-33,-483,-28,-440,-22,-418,-35,-410,-49,-389,-80,-382,-92,-403,-109,-434,-105,-476));
        cover.add(polygon(STREET,-94,-505,-48,-498,-36,-481,-32,-440,-26,-418,-38,-413,-51,-391,-78,-386,-88,-404,-105,-434,-101,-476));
        for(int row=0;row<2;row++)for(int i=0;i<7;i++){
            float x=(row==0?-92:-55)+i*(row==0?1.8f:2.6f),y=-485+i*12.5f;
            float a=row==0?-12:-24;
            var slot=new float[]{x,y,17,4.4f,a};
            cover.add(new CircuitLandscape.Cover(ROAD_MARKING,ArteixoScenery.rect(slot,1.12f)));
            cover.add(new CircuitLandscape.Cover(STREET,ArteixoScenery.rect(slot,1.0f)));
            place(surface,blocked,furniture,zones,SceneryPlacement.Kind.TRUCK,new float[]{x,y,15.2f,3.8f,a},(i+row)%4);
        }
        // Brown earth and wooded river edge in the south-west quadrant.
        cover.add(polygon(EARTH,-63,-365,-41,-370,-22,-376,-9,-370,4,-350,14,-327,30,-292,-6,-277,-33,-309,-59,-325,-85,-337));
        var trees=polygon(GREEN,-104,-341,-81,-333,-65,-312,-63,-281,-91,-274,-111,-293,-119,-321);
        cover.add(trees);
        groves.add(new CircuitLandscape.Grove("deputacion-river-bank",trees.points(),135,226812));
        // North and east public approaches and the original roundabout apron; continuous
        // physical rails and the authoritative street racing mesh above are unchanged.
        for(var r:ArteixoDeputacionGeography.ROADS)stroke(cover,SIDEWALK,r[0]+3,path(r));
        cover.add(circle(SIDEWALK,-6.7f,-402.7f,15.2f));
        for(var r:ArteixoDeputacionGeography.ROADS)stroke(cover,STREET,r[0],path(r));
        cover.add(circle(STREET,-6.7f,-402.7f,13.2f));
        cover.add(circle(SIDEWALK,-6.7f,-404.3f,4.8f));
        cover.add(circle(EARTH,-6.7f,-404.3f,4.05f));
        dashes(cover,5,-410,34,-419);dashes(cover,35,-420,105,-457);
        dashes(cover,-10,-417,-24,-451);dashes(cover,-24,-451,-39,-501);
        addParkingEntrance(cover);
    }
    /** Mapped service entrance into the white complex. The curb cut and ramp are underlay
     * only; the continuous competition guardrail still crosses the mouth, as on a closed street. */
    private static void addParkingEntrance(List<CircuitLandscape.Cover> cover){
        for(var r:ArteixoDeputacionGeography.PARKING_ACCESS)stroke(cover,SIDEWALK,r[0]+2.4f,path(r));
        // Flared curb cut and paved shoulders where the access enters Avenida da Ponte.
        cover.add(polygon(PAVING,42.4f,-316.3f,48.7f,-318.8f,51.9f,-313f,45.9f,-305.2f));
        for(var r:ArteixoDeputacionGeography.PARKING_ACCESS)stroke(cover,STREET,r[0],path(r));
        // Darkened rectangular threshold set into the building's parking ramp; understated
        // concrete edges suggest the access rather than a road continuing through the roof.
        cover.add(polygon(YARD,56.5f,-315.5f,61.0f,-318.0f,58.4f,-322.7f,53.8f,-320.1f));
        stroke(cover,ROAD_MARKING,.17f,49.1f,-318.5f,56.1f,-322.4f);
        stroke(cover,ROAD_MARKING,.17f,51.9f,-313.5f,58.8f,-317.3f);
    }

    private static float[] path(float[] r){return java.util.Arrays.copyOfRange(r,1,r.length);}
    private static void place(TrackSurface surface,List<Aabb> blocked,List<SceneryPlacement> furniture,List<CircuitScenery.Zone> zones,
            SceneryPlacement.Kind kind,float[] r,int variant){
        for(float scale:new float[]{.98f,.90f,.80f,.68f}){
            var p=new SceneryPlacement(kind,ArteixoCircuit.point(r[0],r[1]),-r[4],r[2]*S*scale,r[3]*S*scale,variant);
            if(CircuitLandscape.clearOriented(p,surface,blocked,furniture)&&zones.stream().noneMatch(z->z.bounds().expanded(20).intersects(p.bounds()))){furniture.add(p);return;}
        }
    }
}
