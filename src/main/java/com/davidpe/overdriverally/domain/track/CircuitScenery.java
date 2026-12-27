package com.davidpe.overdriverally.domain.track;

import com.davidpe.overdriverally.domain.collision.Aabb;
import com.davidpe.overdriverally.domain.collision.TrackObstacle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** Plans small, immutable exterior scenery clusters from circuit-specific requests.
 * The planner depends on authoritative surface and fence geometry, never on a named circuit,
 * render camera, random session state, or vehicle physics.
 */
public final class CircuitScenery {
    public enum ZoneKind { CAMP, PARKING, BAR, SERVICE }
    public static final int PARKING_COLUMNS = 12;
    public static final int PARKING_CAPACITY = 2 * PARKING_COLUMNS;
    private static final float PARKING_SLOT_PITCH = 52f;
    public enum Mode { FREE_TRAINING, ONE_TO_ONE, COMPETITION }

    /** Slots and people are counts, rather than a random occupancy every frame/session. */
    public record Density(int parkedCars, int spectatorsPerZone, int grandstandPercent, int fenceGroups) {
        public Density(int parkedCars, int spectatorsPerZone) {
            this(parkedCars, spectatorsPerZone, 0, 0);
        }
        public Density {
            if (parkedCars < 0 || parkedCars > PARKING_CAPACITY || spectatorsPerZone < 0 || spectatorsPerZone > 6
                    || grandstandPercent < 0 || grandstandPercent > 100 || fenceGroups < 0 || fenceGroups > 64) {
                throw new IllegalArgumentException("Invalid scenery density");
            }
        }
        public static final Density TRAINING = new Density(4, 2);
    }

    public record ZoneRequest(ZoneKind kind, float lapFraction, TrackSide side, int variant) {
        public ZoneRequest {
            Objects.requireNonNull(kind);
            Objects.requireNonNull(side);
            if (!Float.isFinite(lapFraction) || lapFraction < 0f || lapFraction >= 1f
                    || variant < 0 || variant > 3) {
                throw new IllegalArgumentException("Invalid scene request");
            }
        }
    }

    public record Zone(ZoneKind kind, TrackPoint center, float rotation, float width, float height,
            int variant) {
        public Aabb bounds() {
            return new SceneryPlacement(SceneryPlacement.Kind.PARKING, center, rotation,
                    width, height, variant).bounds();
        }
        public TrackPoint point(float x, float y) {
            double a = Math.toRadians(rotation);
            return new TrackPoint(center.x() + (float)(Math.cos(a) * x - Math.sin(a) * y),
                    center.y() + (float)(Math.sin(a) * x + Math.cos(a) * y));
        }
    }

    public record Configuration(List<ZoneRequest> requests, Density training, Density duel,
            Density competition, List<Zone> authoredZones, CircuitLandscape.Configuration landscape) {
        public Configuration(List<ZoneRequest> requests, Density training, Density duel,
                Density competition) {
            this(requests, training, duel, competition, List.of(), CircuitLandscape.Configuration.EMPTY);
        }
        public Configuration {
            authoredZones = List.copyOf(authoredZones);
            Objects.requireNonNull(landscape);
            requests = List.copyOf(requests);
            Objects.requireNonNull(training);
            Objects.requireNonNull(duel);
            Objects.requireNonNull(competition);
        }
        public static final Configuration EMPTY = new Configuration(List.of(),
                Density.TRAINING, Density.TRAINING, Density.TRAINING);
        Density density(Mode mode) {
            return switch (mode) {
                case FREE_TRAINING -> training;
                case ONE_TO_ONE -> duel;
                case COMPETITION -> competition;
            };
        }
    }

    private static final float CLEARANCE = 24f;
    private static final float CAMP_WIDTH = 300f, CAMP_HEIGHT = 178f;
    private static final float PARKING_WIDTH = 680f, PARKING_HEIGHT = 272f;
    private static final float BAR_WIDTH = 340f, BAR_HEIGHT = 236f;
    private static final float SERVICE_WIDTH = 500f, SERVICE_HEIGHT = 236f;
    private static final float MAX_ANCHOR_SHIFT = 1800f;
    private final List<Zone> zones;
    private final Configuration configuration;

    private CircuitScenery(List<Zone> zones, Configuration configuration) {
        this.zones = List.copyOf(zones);
        this.configuration = configuration;
    }

    public static CircuitScenery plan(TrackDefinition circuit, Configuration configuration) {
        if (configuration.requests().isEmpty() && configuration.authoredZones().isEmpty()) return new CircuitScenery(List.of(), configuration);
        List<Zone> zones = new ArrayList<>();
        TrackSurface surface = new TrackSurface(circuit.track(), circuit.runoff().sand(), circuit.pitLane());
        List<Aabb> obstacles = new ArrayList<>();
        for (TrackObstacle obstacle : circuit.obstacles()) {
            if (obstacle instanceof TreePlacement tree) obstacles.add(tree.visualBounds().expanded(CLEARANCE));
            else for (var piece : obstacle.pieces()) obstacles.add(piece.bounds().expanded(CLEARANCE));
        }
        for (var panel : circuit.planBrakingPanels().panels()) {
            float x = panel.position().x(), y = panel.position().y();
            obstacles.add(new Aabb(x - 45, y - 45, x + 45, y + 45));
        }
        for (var cone : circuit.cones()) {
            float x = cone.centerX(), y = cone.centerY();
            obstacles.add(new Aabb(x - 35, y - 35, x + 35, y + 35));
        }
        for (Zone zone : configuration.authoredZones()) {
            if (!clear(zone, surface, obstacles, zones)) {
                throw new IllegalArgumentException("Invalid authored scenery zone: " + zone);
            }
            zones.add(zone);
        }
        // Service precincts must also stay away from landscape authored separately.
        List<Aabb> landscapeBlocked = new ArrayList<>();
        for (var item : configuration.landscape().furniture()) landscapeBlocked.add(item.bounds().expanded(CLEARANCE));
        for (var ground : configuration.landscape().ground()) landscapeBlocked.add(ground.bounds().expanded(CLEARANCE));
        float length = circuit.track().centerlineLength();
        for (ZoneRequest request : configuration.requests()) {
            float target = length * request.lapFraction();
            List<GuardBarrier.Point> candidates = new ArrayList<>();
            for (var run : circuit.runoff().barrier().runs()) {
                if (run.side() == request.side()) candidates.addAll(run.points());
            }
            candidates.sort(Comparator.comparingDouble(p -> distanceAlong(p.progress(), target, length)));
            boolean placed = false;
            for (var fence : candidates) {
                if (distanceAlong(fence.progress(), target, length) > MAX_ANCHOR_SHIFT) break;
                float width = switch (request.kind()) {
                    case CAMP -> CAMP_WIDTH;
                    case PARKING -> PARKING_WIDTH;
                    case BAR -> BAR_WIDTH;
                    case SERVICE -> SERVICE_WIDTH;
                };
                float height = switch (request.kind()) {
                    case CAMP -> CAMP_HEIGHT;
                    case PARKING -> PARKING_HEIGHT;
                    case BAR -> BAR_HEIGHT;
                    case SERVICE -> SERVICE_HEIGHT;
                };
                float rotation = (float)Math.toDegrees(Math.atan2(fence.normalTowardTrackX(),
                        -fence.normalTowardTrackY()));
                // Keep the entire footprint behind the fence, with enough separation for shadows.
                for (int extra = 0; extra <= 170; extra += 34) {
                    float offset = height / 2 + CLEARANCE + extra;
                    TrackPoint center = new TrackPoint(fence.x() - fence.normalTowardTrackX() * offset,
                            fence.y() - fence.normalTowardTrackY() * offset);
                    Zone zone = new Zone(request.kind(), center, rotation, width, height, request.variant());
                    boolean clearLandscape=request.kind()!=ZoneKind.SERVICE ||
                        landscapeBlocked.stream().noneMatch(b->b.intersects(zone.bounds()));
                    if (clearLandscape && clear(zone, surface, obstacles, zones)) {
                        zones.add(zone); placed = true; break;
                    }
                }
                if (placed) break;
            }
        }
        return new CircuitScenery(zones, configuration);
    }

    private static float distanceAlong(float a, float b, float length) {
        float d = Math.abs(a - b) % length;
        return Math.min(d, length - d);
    }

    private static boolean clear(Zone zone, TrackSurface surface, List<Aabb> obstacles, List<Zone> zones) {
        Aabb bounds = zone.bounds();
        for (Aabb obstacle : obstacles) {
            if (bounds.intersects(obstacle) &&
                    (zone.kind()!=ZoneKind.SERVICE || overlapsOriented(zone,obstacle))) return false;
        }
        for (Zone other : zones) if (bounds.expanded(72).intersects(other.bounds())) return false;
        // Sample both edges and interior of the rotated footprint, including the margin.
        int nx = (int)Math.ceil((zone.width() + 2 * CLEARANCE) / 20);
        int ny = (int)Math.ceil((zone.height() + 2 * CLEARANCE) / 20);
        for (int i = 0; i <= nx; i++) for (int j = 0; j <= ny; j++) {
            TrackPoint p = zone.point((zone.width() + 2 * CLEARANCE) * (i / (float)nx - .5f),
                    (zone.height() + 2 * CLEARANCE) * (j / (float)ny - .5f));
            if (surface.isAsphaltLike(p.x(), p.y()) || surface.isSand(p.x(), p.y())
                    || surface.isPitLane(p.x(), p.y())) return false;
        }
        return true;
    }

    /** Exact rectangle-vs-AABB separating axes: keep large rotated visitor precincts close to
     * the fence without falsely rejecting their empty AABB corners. Physical bounds remain
     * conservative; road/sand clearance is independently sampled below. */
    private static boolean overlapsOriented(Zone zone,Aabb box) {
        double angle=Math.toRadians(zone.rotation());
        float ux=(float)Math.cos(angle),uy=(float)Math.sin(angle);
        float dx=box.centerX()-zone.center().x(),dy=box.centerY()-zone.center().y();
        float hx=box.width()/2,hy=box.height()/2;
        return Math.abs(dx*ux+dy*uy)<=zone.width()/2+hx*Math.abs(ux)+hy*Math.abs(uy)
            && Math.abs(-dx*uy+dy*ux)<=zone.height()/2+hx*Math.abs(uy)+hy*Math.abs(ux);
    }

    public List<Zone> zones() { return zones; }

    public Density density(Mode mode) { return configuration.density(Objects.requireNonNull(mode)); }

    /** The same immutable visual plan is consumed by gameplay and panoramas. */
    public List<SceneryPlacement> scene(TrackDefinition circuit, CircuitLandscape landscape, Mode mode) {
        var result = new ArrayList<>(placements(mode));
        result.addAll(landscape.furniture());
        result.addAll(CircuitAudience.plan(circuit, this, landscape, mode).placements());
        return List.copyOf(result);
    }

    /** World positions and variants are stable; only populated slots vary with the mode profile. */
    public List<SceneryPlacement> placements(Mode mode) {
        Density density = configuration.density(Objects.requireNonNull(mode));
        List<SceneryPlacement> out = new ArrayList<>();
        for (Zone zone : zones) {
            if (zone.kind() == ZoneKind.PARKING) {
                add(out, zone, SceneryPlacement.Kind.PARKING, 0, 0, 0, zone.width(), zone.height(), 0);
                int[] order = {1, 16, 8, 21, 5, 12, 10, 19, 0, 14, 3, 23,
                        6, 17, 11, 20, 2, 13, 4, 15, 7, 18, 9, 22};
                for (int i = 0; i < density.parkedCars(); i++) {
                    int slot = order[i];
                    add(out, zone, i % 3 == 1 ? SceneryPlacement.Kind.SUV : SceneryPlacement.Kind.CAR,
                            PARKING_SLOT_PITCH * (slot % PARKING_COLUMNS - (PARKING_COLUMNS - 1) / 2f),
                            slot < PARKING_COLUMNS ? -82 : 82,
                            slot < PARKING_COLUMNS ? 0 : 180, 34, 65, (zone.variant() + i) % 4);
                }
            } else if (zone.kind() == ZoneKind.BAR) {
                addBar(out, zone, density);
            } else if (zone.kind() == ZoneKind.SERVICE) {
                addService(out, zone, density);
            } else {
                add(out, zone, SceneryPlacement.Kind.CARAVAN, -82, -39, 0, 112, 52, zone.variant());
                add(out, zone, SceneryPlacement.Kind.AWNING, -82, 13, 0, 95, 50, zone.variant());
                add(out, zone, SceneryPlacement.Kind.VAN, 71, 35, 180, 94, 46, (zone.variant()+1)%4);
                add(out, zone, SceneryPlacement.Kind.TABLE, 65, -38, 12, 33, 24, 0);
                float[][] points = {{-13,-67},{12,-50},{24,59},{120,-24},{-138,50},{-16,40}};
                for (int i = 0; i < density.spectatorsPerZone(); i++) {
                    add(out, zone, SceneryPlacement.Kind.SPECTATOR, points[i][0], points[i][1],
                            25 + i * 57, 17, 18, (zone.variant()+i)%4);
                }
            }
        }
        return List.copyOf(out);
    }

    /** Roadside visitor service/maintenance precinct. Its garden is planned as ground in
     * CircuitLandscape using this same validated zone; only furniture is emitted here. */
    private static void addService(List<SceneryPlacement> out, Zone zone, Density density) {
        int v=zone.variant();
        add(out,zone,SceneryPlacement.Kind.BUILDING,-124,26,0,210,148,v);
        if (v%2==0) add(out,zone,SceneryPlacement.Kind.BUILDING,29,48,0,88,82,(v+1)%4);
        else add(out,zone,SceneryPlacement.Kind.BAR_KIOSK,29,47,0,86,74,(v+1)%4);
        add(out,zone,SceneryPlacement.Kind.VAN,-145,-79,90,88,42,(v+2)%4);
        add(out,zone,SceneryPlacement.Kind.CAR, -43,-80,90,65,34,(v+3)%4);
        add(out,zone,SceneryPlacement.Kind.TABLE,29,-45,10,40,26,v);
        float[][] people={{-195,-54},{-91,-56},{-16,-53},{44,-19},{61,-77},{-238,-55}};
        for(int i=0;i<density.spectatorsPerZone();i++)
            add(out,zone,SceneryPlacement.Kind.SPECTATOR,people[i][0],people[i][1],i*63,17,18,(v+i)%4);
    }

    /** A terrace and its contents share the validated zone and use the same local transform. */
    private static void addBar(List<SceneryPlacement> out, Zone zone, Density density) {
        int v = zone.variant();
        add(out, zone, SceneryPlacement.Kind.TERRACE, 0, 0, 0, 336, 230, v);
        add(out, zone, SceneryPlacement.Kind.BAR_KIOSK, -69, 48, 0, 166, 86, v);
        add(out, zone, SceneryPlacement.Kind.PARASOL, 76, 52, 0, 92, 92, v);
        add(out, zone, SceneryPlacement.Kind.PARASOL, -111, -58, 18, 54, 54, (v + 1) % 4);
        add(out, zone, SceneryPlacement.Kind.PARASOL, 104, -61, -12, 54, 54, (v + 2) % 4);
        add(out, zone, SceneryPlacement.Kind.PATIO_TABLE, -27, -61, 8, 41, 41, v);
        add(out, zone, SceneryPlacement.Kind.PATIO_TABLE, 35, -53, -8, 41, 41, (v + 1) % 4);
        float[][] people = {{-79,-10},{21,7},{-142,4},{136,12},{-48,-99},{91,-16}};
        for (int i = 0; i < density.spectatorsPerZone(); i++) {
            add(out, zone, SceneryPlacement.Kind.SPECTATOR, people[i][0], people[i][1],
                    20 + i * 43, 17, 18, (v + i) % 4);
        }
    }

    private static void add(List<SceneryPlacement> out, Zone zone, SceneryPlacement.Kind kind,
            float x, float y, float angle, float width, float height, int variant) {
        out.add(new SceneryPlacement(kind, zone.point(x,y), zone.rotation()+angle, width,height,variant));
    }
}
