package com.davidpe.overdriverally.domain.track;
import java.util.ArrayList;
import java.util.List;
import static com.davidpe.overdriverally.domain.track.CircuitScenery.ZoneKind.*;
import static com.davidpe.overdriverally.domain.track.TrackSide.*;
/** Urban, paved spectator precincts with small bounded garden islands. */
final class SpaScenery {
    private SpaScenery() {}
    private static CircuitScenery.ZoneRequest request(CircuitScenery.ZoneKind kind,float p,TrackSide side,int v) {
        return new CircuitScenery.ZoneRequest(kind,p,side,v);
    }
    private static List<TrackPoint> polygon(float x,float y,float w,float h) {
        return List.of(SpaCircuit.point(x-w/2,y-h/2),SpaCircuit.point(x+w/2,y-h/2),
            SpaCircuit.point(x+w/2,y+h/2),SpaCircuit.point(x-w/2,y+h/2));
    }
    private static CircuitLandscape.Ground access(float width,float... xy) {
        var points=new ArrayList<TrackPoint>();
        for(int i=0;i<xy.length;i+=2) points.add(SpaCircuit.point(xy[i],xy[i+1]));
        return new CircuitLandscape.Ground(CircuitLandscape.GroundKind.ACCESS,points,width);
    }
    private static CircuitScenery.Zone zone(CircuitScenery.ZoneKind kind,float p,float lateral,int variant) {
        var t=SpaCircuit.TRACK; var c=t.pointAt(p); var f=t.tangentAt(p);
        var center=new TrackPoint(c.x()-f.y()*lateral,c.y()+f.x()*lateral);
        float angle=(float)Math.toDegrees(Math.atan2(f.y(),f.x()));
        return new CircuitScenery.Zone(kind,center,angle,kind==PARKING?680:340,kind==PARKING?272:236,variant);
    }
    private static SceneryPlacement building(float x,float y,float w,float h,int variant) {
        return new SceneryPlacement(SceneryPlacement.Kind.BUILDING,SpaCircuit.point(x,y),0,w,h,variant);
    }
    static CircuitScenery.Configuration configuration() {
        var parks=new ArrayList<CircuitLandscape.Ground>();
        var groves=new ArrayList<CircuitLandscape.Grove>();
        int i=0;
        for(float[] d:new float[][] {{615,443,25,22},{755,850,25,30},{689,1180,28,30},
                {420,1170,24,20},{470,910,30,30},{345,620,28,22},{960,1075,20,30}}) {
            var poly=polygon(d[0],d[1],d[2],d[3]);
            parks.add(new CircuitLandscape.Ground(CircuitLandscape.GroundKind.PARK,poly,0));
            groves.add(new CircuitLandscape.Grove("spa-garden-"+i,poly,145,22100+i++));
        }
        parks.add(access(140,391,655,370,610,348,566,325,522,304,475));
        parks.add(access(85,391,655,421,632));
        parks.add(access(85,348,566,377,547));
        parks.add(access(125,975,980,985,1070,995,1160,990,1230,975,1270));
        parks.add(access(90,995,1160,950,1176));
        parks.add(access(130,250,1165,245,1240,260,1310,290,1370,330,1410));
        parks.add(access(85,245,1240,273,1264));
        parks.add(access(120,675,800,685,900,676,980));
        var landscape=new CircuitLandscape.Configuration(parks,groves,List.of(
            building(350,651,450,230,0),building(280,510,490,250,1),
            building(1050,1185,440,230,2),building(220,1300,410,220,3),
            building(650,825,420,210,1)),CircuitLandscape.GroundTheme.PAVED);
        var requests=new ArrayList<>(List.of(
            request(PARKING,.11f,LEFT_OF_TRAVEL,0),request(BAR,.115f,LEFT_OF_TRAVEL,1),
            request(PARKING,.22f,LEFT_OF_TRAVEL,2),request(BAR,.245f,RIGHT_OF_TRAVEL,3),
            request(PARKING,.32f,LEFT_OF_TRAVEL,1),request(BAR,.34f,RIGHT_OF_TRAVEL,0),
            request(PARKING,.44f,LEFT_OF_TRAVEL,2),request(BAR,.45f,LEFT_OF_TRAVEL,1),
            request(PARKING,.57f,RIGHT_OF_TRAVEL,3),request(BAR,.59f,LEFT_OF_TRAVEL,2),
            request(PARKING,.73f,LEFT_OF_TRAVEL,0),request(BAR,.77f,RIGHT_OF_TRAVEL,3),
            request(PARKING,.87f,LEFT_OF_TRAVEL,1),request(BAR,.89f,RIGHT_OF_TRAVEL,2)
        ));
        // Service buildings and their garden islands are deliberately visual landmarks
        // spread around the circuit. Alternating the side avoids an unbroken wall of buildings.
        float[] serviceFractions={.062f,.092f,.145f,.185f,.255f,.285f,.345f,.373f,
            .405f,.475f,.505f,.535f,.565f,.615f,.645f,.685f,.715f,.765f,
            .805f,.845f,.905f,.932f,.955f};
        for(int n=0;n<serviceFractions.length;n++)
            requests.add(request(SERVICE,serviceFractions[n],n%2==0?LEFT_OF_TRAVEL:RIGHT_OF_TRAVEL,n%4));
        return new CircuitScenery.Configuration(requests,CircuitScenery.Density.TRAINING,CircuitScenery.Density.TRAINING,
        new CircuitScenery.Density(22,6,94,48),List.of(
            zone(PARKING,-1500,2100,0),zone(BAR,-450,1980,1),
            zone(PARKING,450,2100,2),zone(BAR,1450,1900,3)),landscape);
    }
}
