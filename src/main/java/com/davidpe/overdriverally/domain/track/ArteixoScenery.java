package com.davidpe.overdriverally.domain.track;

import com.davidpe.overdriverally.domain.collision.Aabb;
import com.davidpe.overdriverally.domain.collision.TrackObstacle;
import java.util.ArrayList;
import java.util.List;

/** Original top-down interpretation of the mapped local building footprints and public spaces.
 * Select safe extents from source geometry, keeping the widened race road and pits unobstructed. */
final class ArteixoScenery {
    private static final float S=TrackDistanceScale.WORLD_UNITS_PER_METRE;
    private ArteixoScenery(){}
    static List<TrackPoint> rect(float[] r,float scale){
        var c=ArteixoCircuit.point(r[0],r[1]);double a=Math.toRadians(-r[4]);
        float w=r[2]*S*scale/2,h=r[3]*S*scale/2;
        var corners=new ArrayList<TrackPoint>();
        for(float[] p:new float[][]{{-w,-h},{w,-h},{w,h},{-w,h}})
            corners.add(new TrackPoint(c.x()+(float)(p[0]*Math.cos(a)-p[1]*Math.sin(a)),c.y()+(float)(p[0]*Math.sin(a)+p[1]*Math.cos(a))));
        return corners;
    }
    private static CircuitLandscape.Ground ground(CircuitLandscape.GroundKind kind,float[] r,float scale){
        return new CircuitLandscape.Ground(kind,rect(r,scale),0);
    }
    static CircuitScenery.Configuration configuration(PracticeTrack track,FinishLine finish,RunoffLayout runoff,
            PitLaneLayout pit,List<TrackObstacle> obstacles){
        var surface=new TrackSurface(track,runoff.sand(),pit);
        var blocked=new ArrayList<Aabb>();for(var o:obstacles)for(var piece:o.pieces())blocked.add(piece.bounds());
        var grounds=new ArrayList<CircuitLandscape.Ground>();
        var cover=new ArrayList<>(ArteixoLandCover.mapped());
        var groves=new ArrayList<CircuitLandscape.Grove>();
        var furniture=new ArrayList<SceneryPlacement>();
        var zones=new ArrayList<CircuitScenery.Zone>();
        // Clearly recognizable municipal football grounds, north court and main marked pitch.
        for(var r:ArteixoGeography.SPORTS) for(float scale:new float[]{.96f,.90f,.82f,.72f}){
            var g=ground(CircuitLandscape.GroundKind.SPORTS_PITCH,r,scale);
            if(CircuitLandscape.safeGround(g,surface)){grounds.add(g);blocked.add(g.bounds());break;}
        }
        // Parks beside the actual river corridor; keep the sports and building footprints separate.
        for(float[] r:new float[][]{{-28,-250,45,95,10},{15,-230,28,110,12},{36,45,21,130,0},{62,225,38,95,-5},{15,395,28,55,18},{-245,-115,40,90,-15}}){
            var g=ground(CircuitLandscape.GroundKind.PARK,r,1);
            if(CircuitLandscape.safeGround(g,surface)){grounds.add(g);groves.add(new CircuitLandscape.Grove("arteixo-garden-"+groves.size(),g.points(),150,2260+groves.size()));}
        }
        // Mapped public lots apart from the football parking assigned to pits.
        for(var r:ArteixoGeography.PARKING){
            if(ArteixoArsenioJunction.replacesParking(r))continue;
            var g=ground(CircuitLandscape.GroundKind.PAVED_AREA,r,.90f);
            if(CircuitLandscape.safeGround(g,surface))grounds.add(g);
            for(int offset=0;offset<2;offset++){
                var c=ArteixoCircuit.point(r[0]+(offset==0?0:18),r[1]);
                var z=new CircuitScenery.Zone(CircuitScenery.ZoneKind.PARKING,c,-r[4],680,272,offset);
                if(CircuitScenery.clear(z,surface,blocked,zones))zones.add(z);
            }
        }
        // Accept a building only if its conservative, rotated drawn bounds are clear. A small
        // adaptation of mapped width/depth accommodates game kerbs and temporary safety fencing.
        for(var r:ArteixoGeography.BUILDINGS){
            if(ArteixoPonteJunction.replacesRoof(r[0],r[1]) || ArteixoDeputacionJunction.replacesRoof(r[0],r[1]) || ArteixoArsenioJunction.replacesRoof(r[0],r[1]) || ArteixoFigueiroaJunction.replacesRoof(r[0],r[1]) || ArteixoFisterraSouthJunction.replacesRoof(r[0],r[1]))continue;
            for(float scale:new float[]{.90f,.78f,.62f}){
                boolean industrial=r[2]*r[3]>1600 && (r[5]>=2 || r[2]*r[3]>5000);
                int variant=industrial?(r[0]>80 && r[1]<-100?1:(int)r[5]):(int)r[5];
                var p=new SceneryPlacement(industrial?SceneryPlacement.Kind.INDUSTRIAL_HALL:SceneryPlacement.Kind.BUILDING,
                    ArteixoCircuit.point(r[0],r[1]),-r[4],r[2]*S*scale,r[3]*S*scale,variant);
                if(CircuitLandscape.clearOriented(p,surface,blocked,furniture)&&zones.stream().noneMatch(z->z.bounds().expanded(20).intersects(p.bounds()))){
                    furniture.add(p);
                    // Adapt the building forecourt as a continuous textured parcel, not a floating
                    // roof surrounded by a lawn. The physical road always draws on top.
                    cover.add(new CircuitLandscape.Cover(industrial?CircuitLandscape.CoverKind.YARD:CircuitLandscape.CoverKind.PAVING,
                            rect(r,scale*(industrial?1.32f:1.55f))));
                    break;
                }
            }
        }
        ArteixoPonteJunction.addHouses(surface,blocked,furniture,zones,cover);
        ArteixoDeputacionJunction.decorate(surface,blocked,furniture,zones,cover,groves);
        ArteixoArsenioJunction.decorate(surface,blocked,furniture,zones,cover,groves);
        ArteixoFigueiroaJunction.decorate(track,surface,blocked,furniture,zones,cover,groves);
        ArteixoFisterraSouthJunction.decorate(track,surface,blocked,furniture,zones,cover);
        ArteixoPonteJunction.addSurfaces(cover);
        // All local public streets share the same line geometry after their underlay is complete.
        UrbanStreetArtwork.paintRoads(cover,ArteixoPonteGeography.ROADS);
        UrbanStreetArtwork.paintRoads(cover,ArteixoDeputacionGeography.ROADS);
        UrbanStreetArtwork.paintRoads(cover,ArteixoArsenioGeography.ROADS);
        UrbanStreetArtwork.paintRoads(cover,ArteixoFigueiroaGeography.ROADS);
        var crossings=new ArrayList<TrackPoint>();
        for(var xy:ArteixoFisterraSouthGeography.CROSSINGS)crossings.add(ArteixoCircuit.point(xy[0],xy[1]));
        for(var xy:ArteixoArsenioGeography.CROSSINGS)crossings.add(ArteixoCircuit.point(xy[0],xy[1]));
        cover.addAll(UrbanRoadMarkings.plan(track,finish,crossings));
        // Original road art on secondary OSM street segments. Keep the raced avenues strictly
        // authoritative: clip at their shoulders, not a second overlapping drivable network.
        for(var r:ArteixoGeography.STREETS){
            if(ArteixoPonteJunction.replacesStreet(r)||ArteixoDeputacionJunction.replacesStreet(r)||ArteixoArsenioJunction.replacesStreet(r)||ArteixoFigueiroaJunction.replacesStreet(r))continue;
            var a=ArteixoCircuit.point(r[0],r[1]);var b=ArteixoCircuit.point(r[2],r[3]);
            float width=r[4]*S;
            var g=new CircuitLandscape.Ground(CircuitLandscape.GroundKind.CITY_STREET,List.of(a,b),width);
            if(CircuitLandscape.safeGround(g,surface))grounds.add(g);
        }
        // River Arteixo from its mapped centreline, with a green riparian strip. Preserve the
        // real bridge crossing by omitting every segment that touches the race road/pit.
        for(int i=1;i<ArteixoGeography.RIVER.length;i++){
            var a=ArteixoGeography.RIVER[i-1];var b=ArteixoGeography.RIVER[i];
            var points=List.of(ArteixoCircuit.point(a[0],a[1]),ArteixoCircuit.point(b[0],b[1]));
            var river=new CircuitLandscape.Ground(CircuitLandscape.GroundKind.RIVER,points,95);
            if(CircuitLandscape.safeGround(river,surface))grounds.add(river);
        }
        // Urban sidewalks run beyond the short runoff/guardrail. Skip the pit apron and any
        // sharp corner where the sampled strip would enter the actual racing surface.
        var junction=ArteixoPonteJunction.plainEdges(track);
        var northJunction=ArteixoDeputacionJunction.plainEdges(track);
        var schoolJunction=ArteixoArsenioJunction.plainEdges(track);
        var westernJunction=ArteixoFigueiroaJunction.plainEdges(track);
        var southernJunction=ArteixoFisterraSouthJunction.plainEdges(track);
        for(float sign:new float[]{-1,1}) for(float p=0;p<track.centerlineLength();p+=400){
            // The mapped roundabout has its own continuous sidewalk and splitter islands.
            if(junction.contains(p)||junction.contains(p+200)||junction.contains(p+400)||northJunction.contains(p)||northJunction.contains(p+200)||northJunction.contains(p+400)||schoolJunction.contains(p)||schoolJunction.contains(p+200)||schoolJunction.contains(p+400)||westernJunction.contains(p)||westernJunction.contains(p+200)||westernJunction.contains(p+400)||southernJunction.contains(p)||southernJunction.contains(p+200)||southernJunction.contains(p+400))continue;
            var points=new ArrayList<TrackPoint>();
            for(float q=p;q<=Math.min(p+400,track.centerlineLength());q+=50){
                var c=track.pointAt(q);var t=track.tangentAt(q);float lateral=sign*183;
                points.add(new TrackPoint(c.x()-t.y()*lateral,c.y()+t.x()*lateral));
            }
            if(points.size()>1){var g=new CircuitLandscape.Ground(CircuitLandscape.GroundKind.ACCESS,points,36);
                if(CircuitLandscape.safeGround(g,surface))grounds.add(g);
            }
        }
        var landscape=new CircuitLandscape.Configuration(grounds,groves,furniture,CircuitLandscape.GroundTheme.URBAN,cover,List.of(junction,northJunction,schoolJunction,westernJunction,southernJunction));
        return new CircuitScenery.Configuration(List.of(),CircuitScenery.Density.TRAINING,
            CircuitScenery.Density.TRAINING,new CircuitScenery.Density(22,5,85,32),zones,landscape);
    }
}
