package com.davidpe.overdriverally.domain.track;

import java.util.ArrayList;
import java.util.List;
import static com.davidpe.overdriverally.domain.track.CircuitScenery.ZoneKind.*;
import static com.davidpe.overdriverally.domain.track.TrackSide.*;

/** Monza authoring data, based on the annotated north-up panorama. No runtime camera dependency. */
final class PracticeTrackScenery {
    private PracticeTrackScenery() {}
    // Fixed authoring coordinate frame of the original 2048x1076 panorama mapped to world units.
    private static TrackPoint point(float x,float y) {
        return new TrackPoint(-8423.6875f + x * 18110.3725f/2048f,
                4657.2124f - y * 9519.7661f/1076f);
    }
    private static List<TrackPoint> path(float... xy) {
        List<TrackPoint> points=new ArrayList<>();
        for(int i=0;i<xy.length;i+=2) points.add(point(xy[i],xy[i+1]));
        return List.copyOf(points);
    }
    private static CircuitScenery.Zone zone(CircuitScenery.ZoneKind kind,float x,float y,float angle,int variant) {
        return new CircuitScenery.Zone(kind,point(x,y),angle,kind==PARKING?680:340,kind==PARKING?272:236,variant);
    }
    private static List<CircuitScenery.Zone> zones() {
        List<CircuitScenery.Zone> out=new ArrayList<>();
        for(int i=0;i<4;i++) out.add(zone(PARKING,145,515+87*i,90,i));
        for(int i=0;i<3;i++) for(int j=0;j<2;j++)
            out.add(zone(PARKING,1135+88*j,615+41*i,0,(i+j)%4));
        for(int i=0;i<3;i++) out.add(zone(BAR,265,340+45*i,0,i));
        for(int i=0;i<5;i++) out.add(zone(BAR,1280+48*i,1042,0,i%4));
        return List.copyOf(out);
    }
    private static SceneryPlacement item(SceneryPlacement.Kind kind,float x,float y,float w,float h,int v) {
        return new SceneryPlacement(kind,point(x,y),0,w,h,v);
    }
    private static CircuitLandscape.Configuration landscape() {
        var lake = new CircuitLandscape.Ground(CircuitLandscape.GroundKind.WATER,
                path(367,512, 437,522, 512,534, 565,595, 594,660, 630,700,
                     665,750, 655,788, 594,824, 528,833, 467,850, 421,810,
                     417,770, 425,737, 380,698, 352,653, 351,579),0);
        var access = new CircuitLandscape.Ground(CircuitLandscape.GroundKind.ACCESS,
                path(113,472, 104,600, 110,746, 114,870, 125,960, 155,1003,
                     236,1028, 345,1050, 481,1068, 695,1054, 927,1050, 1115,1058,
                     1245,1065, 1560,1065),75);
        var parkingAccess = new CircuitLandscape.Ground(CircuitLandscape.GroundKind.ACCESS,
                path(1100,610,1100,731, 1310,730, 1310,608),58);
        var groves=List.of(
                new CircuitLandscape.Grove("north-forest",path(634,235,689,201,777,187,902,206,943,236,887,341,966,388,1021,430,1055,478,1020,524,922,548,830,513,766,463,749,396,687,370,628,333),230,2101),
                new CircuitLandscape.Grove("diagonal",path(774,521,811,544,852,573,873,606,845,614,806,586),170,2102),
                new CircuitLandscape.Grove("east-north",path(1735,649,1885,653,1870,737,1730,724),190,2103),
                new CircuitLandscape.Grove("east-outer",path(1907,766,2011,765,2025,1020,1860,1045,1888,935),190,2104),
                new CircuitLandscape.Grove("east-infield",path(1509,821,1709,819,1790,867,1750,923,1560,919),220,2105),
                new CircuitLandscape.Grove("south",path(1710,1020,1800,1020,1820,1063,1690,1063),175,2106));
        var westFeeder = new CircuitLandscape.Ground(CircuitLandscape.GroundKind.ACCESS,
                path(110,600,145,600,145,785),55);
        var southFeeder = new CircuitLandscape.Ground(CircuitLandscape.GroundKind.ACCESS,
                path(1280,1065,1280,1042,1472,1042,1472,1065),58);
        return new CircuitLandscape.Configuration(List.of(lake, access, parkingAccess, westFeeder, southFeeder),groves,List.of(
                item(SceneryPlacement.Kind.BUILDING,820,858,460,220,0),
                item(SceneryPlacement.Kind.BUILDING,884,858,420,230,1),
                item(SceneryPlacement.Kind.BUILDING,951,898,480,250,2),
                item(SceneryPlacement.Kind.BUILDING,1030,858,470,220,3),
                item(SceneryPlacement.Kind.GRANDSTAND,1440,724,660,155,0),
                item(SceneryPlacement.Kind.GRANDSTAND,1650,719,660,155,1)));
    }
    static final CircuitScenery.Configuration CONFIGURATION = new CircuitScenery.Configuration(
            List.of(new CircuitScenery.ZoneRequest(CAMP, .13f, RIGHT_OF_TRAVEL, 0),
                    new CircuitScenery.ZoneRequest(CAMP, .40f, LEFT_OF_TRAVEL, 2),
                    new CircuitScenery.ZoneRequest(CAMP, .57f, LEFT_OF_TRAVEL, 1),
                    new CircuitScenery.ZoneRequest(CAMP, .87f, LEFT_OF_TRAVEL, 3)),
            CircuitScenery.Density.TRAINING, CircuitScenery.Density.TRAINING,
            new CircuitScenery.Density(22, 6, 94, 18), zones(), landscape());
}
