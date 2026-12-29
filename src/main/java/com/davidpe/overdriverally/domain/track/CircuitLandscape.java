package com.davidpe.overdriverally.domain.track;

import com.davidpe.overdriverally.domain.collision.Aabb;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Random;

/** Circuit-specific landscape art. All its elements are visual-only and excluded from physics. */
public final class CircuitLandscape {
    public enum GroundKind { WATER, ACCESS, PARK, SPORTS_PITCH, PAVED_AREA, RIVER, CITY_STREET }
    public enum GroundTheme { GRASS, PAVED, URBAN }
    /** Textured land parcels, drawn beneath all physical track geometry. Unlike decorative
     * obstacles or scenery, these may cross the road: they never affect collision or grip. */
    public enum CoverKind { GREEN, PAVING, YARD, EARTH, DIRT_TRACK, SIDEWALK, STREET, ROAD_MARKING, COURT, TRACK_MARKING }
    public record Cover(CoverKind kind,List<TrackPoint> points) {
        public Cover {
            Objects.requireNonNull(kind);
            points=List.copyOf(points);
            if(points.size()<3) throw new IllegalArgumentException("Invalid land cover");
        }
    }
    public record Ground(GroundKind kind, List<TrackPoint> points, float width) {
        public Ground {
            Objects.requireNonNull(kind);
            points = List.copyOf(points);
            if (points.size() < ((kind == GroundKind.ACCESS || kind == GroundKind.RIVER || kind == GroundKind.CITY_STREET) ? 2 : 3)
                    || (kind == GroundKind.SPORTS_PITCH && points.size()!=4)
                    || !Float.isFinite(width) || width < 0 || ((kind == GroundKind.ACCESS || kind==GroundKind.RIVER || kind==GroundKind.CITY_STREET) && width == 0))
                throw new IllegalArgumentException("Invalid landscape ground");
        }
        public Aabb bounds() {
            Aabb b = new Aabb(points.getFirst().x(), points.getFirst().y(),
                    points.getFirst().x(), points.getFirst().y());
            for (var p : points) b = b.union(new Aabb(p.x(), p.y(), p.x(), p.y()));
            return b.expanded(width / 2);
        }
    }
    public record Grove(String id, List<TrackPoint> boundary, float spacing, long seed) {
        public Grove {
            Objects.requireNonNull(id);
            boundary = List.copyOf(boundary);
            if (boundary.size() < 3 || !Float.isFinite(spacing) || spacing < 80)
                throw new IllegalArgumentException("Invalid grove");
        }
    }
    public record Configuration(List<Ground> ground, List<Grove> groves,
            List<SceneryPlacement> furniture, GroundTheme theme, List<Cover> cover, List<ProgressInterval> plainKerbSections) {
        public Configuration(List<Ground> ground,List<Grove> groves,List<SceneryPlacement> furniture,GroundTheme theme,List<Cover> cover) {
            this(ground,groves,furniture,theme,cover,List.of());
        }
        public Configuration(List<Ground> ground,List<Grove> groves,List<SceneryPlacement> furniture,GroundTheme theme) {
            this(ground,groves,furniture,theme,List.of());
        }
        public Configuration(List<Ground> ground, List<Grove> groves, List<SceneryPlacement> furniture) {
            this(ground,groves,furniture,GroundTheme.GRASS);
        }
        public Configuration {
            Objects.requireNonNull(theme);
            ground = List.copyOf(ground);
            groves = List.copyOf(groves);
            furniture = List.copyOf(furniture);
            cover = List.copyOf(cover);
            plainKerbSections = List.copyOf(plainKerbSections);
        }
        public static final Configuration EMPTY = new Configuration(List.of(), List.of(), List.of());
    }

    private final List<Ground> ground;
    private final GroundTheme theme;
    private final List<TreePlacement> trees;
    private final List<SceneryPlacement> furniture;

    private CircuitLandscape(List<Ground> ground, List<TreePlacement> trees, List<SceneryPlacement> furniture, GroundTheme theme) {
        this.theme=theme;
        this.ground = List.copyOf(ground);
        this.trees = List.copyOf(trees);
        this.furniture = List.copyOf(furniture);
    }

    public static CircuitLandscape plan(TrackDefinition circuit, List<CircuitScenery.Zone> zones) {
        var config = circuit.sceneryConfiguration().landscape();
        if (config.equals(Configuration.EMPTY) && zones.stream().noneMatch(z->z.kind()==CircuitScenery.ZoneKind.SERVICE)) return new CircuitLandscape(List.of(), List.of(), List.of(), config.theme());
        var surface = new TrackSurface(circuit.track(), circuit.runoff().sand(), circuit.pitLane());
        for (var ground : config.ground()) {
            if (!safeGround(ground, surface)) throw new IllegalArgumentException("Landscape ground overlaps racing surface: " + ground.kind());
        }
        List<Aabb> blocked = new ArrayList<>();
        for (var obstacle : circuit.obstacles()) {
            if (obstacle instanceof TreePlacement tree) blocked.add(tree.visualBounds());
            else for (var piece : obstacle.pieces()) blocked.add(piece.bounds());
        }
        for (var zone : zones) blocked.add(zone.bounds().expanded(20));
        List<SceneryPlacement> accepted = new ArrayList<>();
        for (var item : config.furniture()) {
            boolean safe=config.theme()==GroundTheme.URBAN ? clearOriented(item,surface,blocked,accepted)
                    : clear(item.bounds(),surface,blocked);
            if (!safe) throw new IllegalArgumentException("Landscape furniture overlaps track: " + item);
            accepted.add(item);
            if(config.theme()!=GroundTheme.URBAN) blocked.add(item.bounds());
        }
        if(config.theme()==GroundTheme.URBAN) for(var item:accepted) blocked.add(item.bounds());
        List<TreePlacement> trees = new ArrayList<>();
        for (var grove : config.groves()) {
            var b = new Ground(GroundKind.WATER, grove.boundary(), 0).bounds();
            Random random = new Random(grove.seed());
            for (float y=b.minY(); y<=b.maxY(); y+=grove.spacing()) {
                for (float x=b.minX(); x<=b.maxX(); x+=grove.spacing()) {
                    float cx=x+(random.nextFloat()-.5f)*grove.spacing()*.7f;
                    float cy=y+(random.nextFloat()-.5f)*grove.spacing()*.7f;
                    if (!inside(grove.boundary(),cx,cy)) continue;
                    var tree = new TreePlacement("landscape-"+grove.id()+"-"+trees.size(),
                            TreeVariant.values()[random.nextInt(TreeVariant.values().length)], grove.id(),
                            cx,cy,random.nextFloat()*360,120+random.nextFloat()*100);
                    if (clear(tree.visualBounds(),surface,blocked)) trees.add(tree);
                }
            }
        }
        List<Ground> grounds=new ArrayList<>(config.ground());
        int parkIndex=0;
        for(var zone:zones) {
            if(zone.kind()!=CircuitScenery.ZoneKind.SERVICE) continue;
            // Precinct garden uses the reserved far side of the same approved zone;
            // the building/pedestrian plan in CircuitScenery occupies the other side.
            var corners=List.of(zone.point(85,-92),zone.point(225,-92),
                    zone.point(225,92),zone.point(85,92));
            var park=new Ground(GroundKind.PARK,corners,0);
            if(!safeGround(park,surface)) throw new IllegalStateException("Service garden overlaps racing surface");
            grounds.add(park);
            String id="service-garden-"+parkIndex++;
            for(int j=0;j<2;j++) {
                var center=zone.point(155,j==0?-43:43);
                trees.add(new TreePlacement(id+"-"+j,TreeVariant.values()[(zone.variant()+j)%TreeVariant.values().length],
                    id,center.x(),center.y(),zone.rotation(),80));
            }
        }
        return new CircuitLandscape(grounds, trees, config.furniture(), config.theme());
    }

    public static boolean inside(List<TrackPoint> polygon, float x, float y) {
        boolean inside=false;
        for (int i=0,j=polygon.size()-1;i<polygon.size();j=i++) {
            var a=polygon.get(i); var b=polygon.get(j);
            if ((a.y()>y)!=(b.y()>y) && x<(b.x()-a.x())*(y-a.y())/(b.y()-a.y())+a.x()) inside=!inside;
        }
        return inside;
    }

    /** Sample the authored water polygon or complete path strip, including its rounded joins. */
    static boolean safeGround(Ground ground, TrackSurface surface) {
        if (ground.kind() != GroundKind.ACCESS && ground.kind()!=GroundKind.RIVER && ground.kind()!=GroundKind.CITY_STREET) {
            var b=ground.bounds();
            for(float x=b.minX(); x<=b.maxX(); x+=24)
                for(float y=b.minY(); y<=b.maxY(); y+=24)
                    if (inside(ground.points(),x,y) && !grass(surface,x,y)) return false;
            return true;
        }
        float radius=ground.width()/2;
        for(int i=1;i<ground.points().size();i++) {
            var a=ground.points().get(i-1); var b=ground.points().get(i);
            float dx=b.x()-a.x(),dy=b.y()-a.y();
            int steps=Math.max(1,(int)Math.ceil(Math.hypot(dx,dy)/24));
            for(int j=0;j<=steps;j++) {
                float x=a.x()+dx*j/steps, y=a.y()+dy*j/steps;
                if(!grass(surface,x,y)) return false;
                for(int k=0;k<12;k++) {
                    double angle=k*Math.PI/6;
                    if(!grass(surface,x+radius*(float)Math.cos(angle),y+radius*(float)Math.sin(angle))) return false;
                }
            }
        }
        return true;
    }

    private static boolean grass(TrackSurface surface,float x,float y) {
        return !surface.isAsphaltLike(x,y)&&!surface.isSand(x,y)&&!surface.isPitLane(x,y);
    }

    static boolean clear(Aabb b, TrackSurface surface, List<Aabb> blocked) {
        for (var obstacle : blocked) if (b.intersects(obstacle)) return false;
        int nx=Math.max(1,(int)Math.ceil(b.width()/32)), ny=Math.max(1,(int)Math.ceil(b.height()/32));
        for(int i=0;i<=nx;i++) for(int j=0;j<=ny;j++) {
            float x=b.minX()+b.width()*i/nx, y=b.minY()+b.height()*j/ny;
            if(!grass(surface,x,y)) return false;
        }
        return true;
    }
    /** Exact oriented roof footprint vs obstacle bounds and other roofs, followed by surface
     * samples in its own local axes. Needed for close-packed real urban properties whose AABBs
     * overlap even though the actual rotated buildings do not. */
    static boolean clearOriented(SceneryPlacement item,TrackSurface surface,List<Aabb> blocked,
            List<SceneryPlacement> accepted) {
        for(var box:blocked) if(item.bounds().intersects(box) && overlaps(item.center().x(),item.center().y(),item.width(),item.height(),item.rotationDegrees(),box.centerX(),box.centerY(),box.width(),box.height(),0))return false;
        for(var other:accepted) if(item.bounds().intersects(other.bounds()) && overlaps(item.center().x(),item.center().y(),item.width(),item.height(),item.rotationDegrees(),other.center().x(),other.center().y(),other.width(),other.height(),other.rotationDegrees()))return false;
        double a=Math.toRadians(item.rotationDegrees());float ca=(float)Math.cos(a),sa=(float)Math.sin(a);
        int nx=Math.max(1,(int)Math.ceil(item.width()/28)),ny=Math.max(1,(int)Math.ceil(item.height()/28));
        for(int i=0;i<=nx;i++)for(int j=0;j<=ny;j++){
            float x=item.width()*(i/(float)nx-.5f),y=item.height()*(j/(float)ny-.5f);
            if(!grass(surface,item.center().x()+ca*x-sa*y,item.center().y()+sa*x+ca*y))return false;
        }
        return true;
    }
    private static boolean overlaps(float ax,float ay,float aw,float ah,float ar,float bx,float by,float bw,float bh,float br){
        double a=Math.toRadians(ar),b=Math.toRadians(br);double axx=Math.cos(a),axy=Math.sin(a),bxx=Math.cos(b),bxy=Math.sin(b);
        double dx=bx-ax,dy=by-ay;
        for(double[] axis:new double[][]{{axx,axy},{-axy,axx},{bxx,bxy},{-bxy,bxx}}){
            double x=axis[0],y=axis[1];double ra=(aw*Math.abs(x*axx+y*axy)+ah*Math.abs(-x*axy+y*axx))/2;
            double rb=(bw*Math.abs(x*bxx+y*bxy)+bh*Math.abs(-x*bxy+y*bxx))/2;
            if(Math.abs(x*dx+y*dy)>=ra+rb)return false;
        }return true;
    }
    public GroundTheme theme() { return theme; }
    public List<Ground> ground() { return ground; }
    public List<TreePlacement> trees() { return trees; }
    public List<SceneryPlacement> furniture() { return furniture; }
}
