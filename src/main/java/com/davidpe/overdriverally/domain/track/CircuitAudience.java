package com.davidpe.overdriverally.domain.track;

import com.davidpe.overdriverally.domain.collision.Aabb;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/** Visual-only event audience. Stable per circuit/profile and independent from simulation and camera. */
public final class CircuitAudience {
    private static final float SEAT_PITCH = 9f, SEAT_MARGIN = 9f, AISLE_HALF = 9.5f;
    private static final float STANDING_SIZE = 20f, STANDING_PITCH = 16f;
    private static final int COLUMNS = 10, ROWS = 4;

    public record Cluster(GuardBarrier.Point anchor, TrackSide side, List<SceneryPlacement> people) {
        public Cluster { people = List.copyOf(people); }
    }
    public record Plan(List<SceneryPlacement> seated, int seatCapacity, List<Cluster> clusters) {
        public Plan {
            seated = List.copyOf(seated);
            clusters = List.copyOf(clusters);
        }
        public List<SceneryPlacement> placements() {
            var result = new ArrayList<>(seated);
            clusters.forEach(g -> result.addAll(g.people()));
            return List.copyOf(result);
        }
    }

    private CircuitAudience() {}

    public static Plan plan(TrackDefinition circuit, CircuitScenery scenery, CircuitLandscape landscape,
            CircuitScenery.Mode mode) {
        var density = scenery.density(mode);
        if (density.grandstandPercent() == 0 && density.fenceGroups() == 0)
            return new Plan(List.of(), 0, List.of());
        var seats = new ArrayList<SceneryPlacement>();
        var random = new Random(217_003L);
        for (var stand : circuit.grandstands()) {
            if (stand instanceof StraightGrandstand straight) straightSeats(seats, straight, circuit.track(), random);
            else if (stand instanceof CurvedGrandstand curved) curvedSeats(seats, curved, random);
        }
        for (var item : landscape.furniture())
            if (item.kind() == SceneryPlacement.Kind.GRANDSTAND) landscapeSeats(seats, item, circuit.track(), random);
        int capacity = seats.size();
        // Shuffle deterministically then take exactly the configured percentage, without holes by row.
        java.util.Collections.shuffle(seats, random);
        var occupied = List.copyOf(seats.subList(0, capacity * density.grandstandPercent() / 100));
        var clusters = fenceClusters(circuit, scenery, landscape, density.fenceGroups(), random);
        return new Plan(occupied, capacity, clusters);
    }

    private static void straightSeats(List<SceneryPlacement> out, StraightGrandstand s,
            PracticeTrack track, Random random) {
        double heading = Math.toRadians(s.headingDegrees());
        float ax = (float)Math.sin(heading), ay = (float)Math.cos(heading);
        float rx = ay, ry = -ax;
        TrackPoint road = track.pointAt(s.progress());
        float facing = rotation(road.x()-s.centerX(), road.y()-s.centerY());
        float rowDepth = (s.depth()-6f)/s.rows();
        for (int row=0; row<s.rows(); row++) {
            float d = -s.depth()/2f+3f+(row+.5f)*rowDepth;
            int columns = Math.max(1,(int)((s.length()-2*SEAT_MARGIN)/SEAT_PITCH));
            for (int j=0; j<columns; j++) {
                float along=(j-(columns-1)/2f)*SEAT_PITCH;
                if (inAisle(along,s.length(),s.aisles())) continue;
                seat(out,s.centerX()+ax*along+rx*d,s.centerY()+ay*along+ry*d,
                        facing,Math.min(14f,rowDepth*.95f),random);
            }
        }
    }

    private static void curvedSeats(List<SceneryPlacement> out, CurvedGrandstand s, Random random) {
        float middle=(s.innerRadius()+s.outerRadius())/2;
        float sweep=(float)Math.toRadians(s.sweepDegrees()), start=(float)Math.toRadians(s.startDegrees());
        float rowDepth=(s.depth()-6f)/s.rows();
        for(int row=0; row<s.rows(); row++) {
            float radius=s.innerRadius()+3f+(row+.5f)*rowDepth;
            float length=Math.abs(sweep)*radius;
            int columns=Math.max(1,(int)((length-2*SEAT_MARGIN)/SEAT_PITCH));
            for(int j=0;j<columns;j++){
                float along=(j-(columns-1)/2f)*SEAT_PITCH;
                if(inAisle(along/radius*middle,Math.abs(sweep)*middle,s.aisles()))continue;
                float angle=start+sweep/2+Math.signum(sweep)*along/radius;
                float x=(float)Math.cos(angle), y=(float)Math.sin(angle);
                seat(out,s.centerX()+radius*x,s.centerY()+radius*y,rotation(-x,-y),
                        Math.min(14f,rowDepth*.95f),random);
            }
        }
    }

    /** The visual-only grandstand atlas cell has eight bands and two vertical aisle strips. */
    private static void landscapeSeats(List<SceneryPlacement> out, SceneryPlacement s,
            PracticeTrack track, Random random) {
        double a=Math.toRadians(s.rotationDegrees());
        float ca=(float)Math.cos(a), sa=(float)Math.sin(a);
        float progress=track.progressAt(s.center().x(),s.center().y());
        TrackPoint road=track.pointAt(progress);
        float facing=rotation(road.x()-s.center().x(),road.y()-s.center().y());
        for(int row=0;row<8;row++){
            float y=s.height()*(.32f-row*.10f);
            for(float x=-s.width()*.4f;x<s.width()*.4f;x+=SEAT_PITCH){
                float fraction=x/s.width()+.5f;
                if(fraction>.30f && fraction<.37f || fraction>.63f && fraction<.70f)continue;
                seat(out,s.center().x()+ca*x-sa*y,s.center().y()+sa*x+ca*y,facing,14f,random);
            }
        }
    }

    private static boolean inAisle(float along,float length,int aisles){
        for(int i=1;i<=aisles;i++)
            if(Math.abs(along-(-length/2+length*i/(aisles+1f)))<AISLE_HALF)return true;
        return false;
    }

    private static void seat(List<SceneryPlacement> out,float x,float y,float facing,float size,Random r){
        out.add(new SceneryPlacement(SceneryPlacement.Kind.SPECTATOR,
                new TrackPoint(x+(r.nextFloat()-.5f)*1.8f,y+(r.nextFloat()-.5f)*1.8f),
                facing+(r.nextFloat()-.5f)*24,size,size,r.nextInt(4)));
    }

    // Sprite head points up in its local frame.
    private static float rotation(float x,float y){return (float)Math.toDegrees(Math.atan2(-x,y));}

    private record Candidate(GuardBarrier.Run run,int index){
        GuardBarrier.Point point(){return run.points().get(index);}
    }
    private static List<Cluster> fenceClusters(TrackDefinition circuit,CircuitScenery scenery,
            CircuitLandscape landscape,int target,Random random){
        if(target==0)return List.of();
        var barrier=circuit.runoff().barrier();
        var surface=new TrackSurface(circuit.track(),circuit.runoff().sand(),circuit.pitLane());
        var blocked=new ArrayList<Aabb>();
        for(var obstacle:circuit.obstacles()){
            if(obstacle instanceof TreePlacement tree)blocked.add(tree.visualBounds().expanded(3f));
            else for(var piece:obstacle.pieces())blocked.add(piece.bounds().expanded(3f));
        }
        for(var tree:landscape.trees())blocked.add(tree.visualBounds().expanded(3f));
        for(var zone:scenery.zones())blocked.add(zone.bounds().expanded(6f));
        for(var p:landscape.furniture())blocked.add(p.bounds().expanded(6f));
        for(var panel:circuit.planBrakingPanels().panels()){
            float x=panel.position().x(), y=panel.position().y();
            blocked.add(new Aabb(x-35,y-35,x+35,y+35));
        }
        for(var cone:circuit.cones())blocked.add(cone.bounds().expanded(14));
        var candidates=new ArrayList<Candidate>();
        for(var run:barrier.runs())for(int i=1;i<run.points().size()-1;i++)
            candidates.add(new Candidate(run,i));
        var result=new ArrayList<Cluster>();
        float length=circuit.track().centerlineLength();
        for(int group=0;group<target;group++){
            float desired=(group+.5f)*length/target;
            TrackSide side=TrackSide.values()[group%2];
            candidates.sort(Comparator.comparingDouble(c->circularDistance(c.point().progress(),desired,length)
                    +(c.run().side()==side?0:280)));
            for(var c:candidates){
                var p=c.point();
                if(circularDistance(p.progress(),desired,length)>length/target*.7f)continue;
                if(result.stream().anyMatch(g->Math.hypot(g.anchor().x()-p.x(),g.anchor().y()-p.y())<260))continue;
                var people=cluster(c,barrier.thickness(),surface,blocked,landscape,random);
                if(people.size()<16)continue;
                result.add(new Cluster(p,c.run().side(),people));
                people.forEach(person->blocked.add(person.bounds()));
                break;
            }
        }
        return List.copyOf(result);
    }

    private static float circularDistance(float a,float b,float length){
        float d=Math.abs(a-b)%length;return Math.min(d,length-d);
    }

    private static List<SceneryPlacement> cluster(Candidate c,float thickness,TrackSurface surface,
            List<Aabb> blocked,CircuitLandscape landscape,Random random){
        var p=c.point();
        var people=new ArrayList<SceneryPlacement>();
        // Tangent from the normal; each row follows the same local rail, with a shorter third row.
        for(int row=0;row<ROWS;row++)for(int col=0;col<COLUMNS;col++){
            // Taper at the sides and leave small irregular openings in the crowd.
            if (row>=2 && (col==0 || col==COLUMNS-1)
                    || row==3 && (col==1 || col==COLUMNS-2)
                    || random.nextInt(10)==0) continue;
            float along=(col-(COLUMNS-1)/2f)*STANDING_PITCH+(row%2)*7f+(random.nextFloat()-.5f)*6f;
            float back=thickness/2+19f+row*STANDING_PITCH+(random.nextFloat()-.5f)*6f;
            var rail=sampleAlong(c,along);
            if(rail==null)continue;
            float nx=rail.normalTowardTrackX(),ny=rail.normalTowardTrackY();
            float x=rail.x()-nx*back,y=rail.y()-ny*back;
            var item=new SceneryPlacement(SceneryPlacement.Kind.SPECTATOR,new TrackPoint(x,y),
                    rotation(nx,ny)+(random.nextFloat()-.5f)*38f,STANDING_SIZE,STANDING_SIZE,random.nextInt(4));
            if(clear(item,surface,blocked,landscape) && people.stream().noneMatch(q->
                    Math.hypot(q.center().x()-x,q.center().y()-y)<13f))people.add(item);
        }
        return List.copyOf(people);
    }

    /** Follow segments of this actual run, never extrapolate across its end or a gap. */
    private static GuardBarrier.Point sampleAlong(Candidate c,float along){
        var points=c.run().points();int index=c.index();int dir=along>=0?1:-1;float remaining=Math.abs(along);
        while(index+dir>=0 && index+dir<points.size()){
            var a=points.get(index);var b=points.get(index+dir);
            float d=(float)Math.hypot(b.x()-a.x(),b.y()-a.y());
            if(d>0 && remaining<=d){
                float t=remaining/d,nx=a.normalTowardTrackX()+(b.normalTowardTrackX()-a.normalTowardTrackX())*t,
                        ny=a.normalTowardTrackY()+(b.normalTowardTrackY()-a.normalTowardTrackY())*t;
                float n=(float)Math.hypot(nx,ny);if(n<.5f)return null;
                return new GuardBarrier.Point(a.progress(),a.x()+(b.x()-a.x())*t,
                        a.y()+(b.y()-a.y())*t,nx/n,ny/n);
            }
            remaining-=d;index+=dir;
        }
        return null;
    }

    private static boolean clear(SceneryPlacement p,TrackSurface s,List<Aabb> blocked,CircuitLandscape landscape){
        var b=p.bounds();
        for(var box:blocked)if(b.intersects(box))return false;
        for(float x:new float[]{b.minX(),b.centerX(),b.maxX()})for(float y:new float[]{b.minY(),b.centerY(),b.maxY()}){
            if(s.isAsphaltLike(x,y)||s.isSand(x,y)||s.isPitLane(x,y))return false;
            for(var ground:landscape.ground()){
                if(!ground.bounds().expanded(3).contains(x,y))continue;
                if(ground.kind()==CircuitLandscape.GroundKind.WATER){
                    if(CircuitLandscape.inside(ground.points(),x,y))return false;
                }else for(int i=1;i<ground.points().size();i++){
                    var a=ground.points().get(i-1);var z=ground.points().get(i);
                    float dx=z.x()-a.x(),dy=z.y()-a.y();
                    float t=Math.max(0,Math.min(1,((x-a.x())*dx+(y-a.y())*dy)/Math.max(1e-6f,dx*dx+dy*dy)));
                    if(Math.hypot(x-a.x()-t*dx,y-a.y()-t*dy)<ground.width()/2+3)return false;
                }
            }
        }
        return true;
    }
}
