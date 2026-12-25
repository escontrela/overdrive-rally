package com.davidpe.overdriverally.domain.track;

import com.davidpe.overdriverally.domain.collision.TrackObstacle;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Single immutable authoritative configuration for a track: stable identity, geometry
 * ({@link PracticeTrack}), player {@link Spawn}, {@link FinishLine}, the pure braking-zone
 * definitions and the static obstacles used by the generic collision solver. One instance feeds
 * drawing, surface queries, spawn, meta, world signage and collisions; constants are defined
 * exactly once. No physics, race state, results, persistence, interfaces, repositories or event
 * bus are added here.
 *
 * <p>{@link #FIRST_CIRCUIT} is Stage 1: {@link PracticeTrack#FIRST_CIRCUIT} (asphalt width 194,
 * widened by one car in OVE-87), Astra spawning behind the finish line on the bottom straight,
 * nose toward the west, the finish line across the full new width at the arc-length origin, the
 * OVE-93 empty grandstands on the grass, the OVE-104 dynamic cones on minor-curve shoulders and,
 * since OVE-132, the sand runoff bands with the guard barrier derived by
 * {@link PracticeTrackRunoffs} (both sides of the reserved pit straight excluded); OVE-138 adds
 * decorative trees in deep green-grass clearings, outside sand, barrier and the finish-straight
 * boxes corridor; OVE-160–OVE-164 add the twin elevated oval control towers (solid placements
 * on the outside grass of the reserved straight, clear of asphalt, kerb, pit band, sand and
 * barrier, so no valid route or record changes); OVE-165 adds the knockable centerline cone row
 * on the S08 straight before the S09 U-turn, with a full-car-width lane on both sides, so no
 * valid route or record changes either. Spawn sits on asphalt behind the line in the
 * driving direction. See {@link Spawn} for the angular convention.
 */
public record TrackDefinition(String id, PracticeTrack track, Spawn spawn, FinishLine finishLine,
        List<BrakingZone> brakingZones, List<TrackObstacle> obstacles,
        List<ConePlacement> cones, RunoffLayout runoff, PitLaneLayout pitLane,
        CircuitScenery.Configuration sceneryConfiguration, CircuitLighting.Profile lightingProfile) {
    /**
     * Stable identity of the active Practice Track layout revision (the Monza-like route). This is
     * a layout revision, not the persistence format version: the Hall of Fame file format keeps
     * its own {@code FORMAT_VERSION}.
     *
     * <p>OVE-87 changed the width from 160 to 194. OVE-93 added solid grass grandstands and then
     * enlarged their footprints. OVE-104 adds dynamic cones to minor-curve shoulders. OVE-132
     * adds sand runoff surfaces (grip and resistance between asphalt and grass) and a solid guard
     * barrier, which together change what an off-track excursion costs, so the revision id became
     * {@code practice-track-monza-v8}. OVE-138 adds solid tree trunks only in deep green-grass
     * clearings, beyond the authoritative sand runoff and guard barrier and outside the reserved
     * finish-straight corridor; valid laps remain on asphalt/kerbs, so tree placement does not
     * warrant another revision. Earlier files {@code practice-track-monza-v7.hof.tsv} through
     * {@code -v6.hof.tsv} and the rest are kept untouched and are never read, migrated or compared
     * with new times.
     *
     * <p>OVE-139 opens a second valid route — the parallel pit lane on the finish straight
     * ({@link PracticeTrackPitLane}) — whose covered length and achievable lap time differ from
     * the main straight, so the active revision becomes {@code practice-track-monza-v8}. The v7
     * file (sand runoff and barrier, no pit lane) is preserved intact and never mixed or migrated.
     *
     * <p>OVE-149 changes vehicle handling (per-axle grip, load transfer, traction-limited drive),
     * which changes what lap times are achievable on the same geometry, so the active revision
     * becomes {@code practice-track-monza-v9} through the existing identity mechanism. The v8
     * file and every earlier TSV are preserved intact, never read, migrated or compared.
     *
     * <p>OVE-165 adds knockable centerline cones on the S08 straight. Both lanes stay fully
     * drivable without contact, hitting a cone does not invalidate a lap, and no checkpoint,
     * timing or geometry changes, so the active revision deliberately stays
     * {@code practice-track-monza-v9}: existing records remain comparable.
     */
    public static final String FIRST_CIRCUIT_ID = "practice-track-monza-v9";

    /**
     * Legacy identity of the replaced oval layout. Its Hall of Fame file is kept untouched; this
     * id only preserves the old storage path for explicit compatibility, never the active game.
     */
    public static final String LEGACY_OVAL_TRACK_ID = "first-circuit";

    /**
     * Distance from the finish line back to the spawn along the centerline, world units. It is the
     * OVE-64 car-scale 240 units through the same uniform route scale, so the spawn keeps the
     * design-frame position {@code [720, 560]} of the contract.
     */
    public static final float SPAWN_BEHIND_FINISH = 240f * PracticeTrack.ROUTE_SCALE;

    /** Stage 1 authoritative configuration. */
    public static final TrackDefinition FIRST_CIRCUIT = firstCircuit();

    /** Existing decorated definitions use the shared default light layout unless customized. */
    public TrackDefinition(String id, PracticeTrack track, Spawn spawn, FinishLine finishLine,
            List<BrakingZone> brakingZones, List<TrackObstacle> obstacles, List<ConePlacement> cones,
            RunoffLayout runoff, PitLaneLayout pitLane, CircuitScenery.Configuration sceneryConfiguration) {
        this(id, track, spawn, finishLine, brakingZones, obstacles, cones, runoff, pitLane,
                sceneryConfiguration, CircuitLighting.Profile.STANDARD);
    }

    /** Existing circuits opt out of scenery unless they explicitly supply a configuration. */
    public TrackDefinition(String id, PracticeTrack track, Spawn spawn, FinishLine finishLine,
            List<BrakingZone> brakingZones, List<TrackObstacle> obstacles, List<ConePlacement> cones,
            RunoffLayout runoff, PitLaneLayout pitLane) {
        this(id, track, spawn, finishLine, brakingZones, obstacles, cones, runoff, pitLane,
                CircuitScenery.Configuration.EMPTY);
    }

    /** Plan visual-only decorations without mutating the physical circuit. */
    public CircuitScenery scenery() {
        return CircuitScenery.plan(this, sceneryConfiguration);
    }

    /** Pure landscape configuration; not used by the session or collision solver. */
    public CircuitLandscape landscape() {
        return CircuitLandscape.plan(this, scenery().zones());
    }

    /** Convenience for circuits/tests without braking signage, obstacles, cones or runoff. */
    public TrackDefinition(String id, PracticeTrack track, Spawn spawn, FinishLine finishLine) {
        this(id, track, spawn, finishLine, List.of(), List.of(), List.of(), runoffOrEmpty(track),
                pitLaneOrEmpty(track));
    }

    /** Convenience for circuits/tests without obstacles, cones or runoff. */
    public TrackDefinition(String id, PracticeTrack track, Spawn spawn, FinishLine finishLine,
            List<BrakingZone> brakingZones) {
        this(id, track, spawn, finishLine, brakingZones, List.of(), List.of(), runoffOrEmpty(track),
                pitLaneOrEmpty(track));
    }

    /** Convenience for circuits with obstacles but no dynamic cones or runoff. */
    public TrackDefinition(String id, PracticeTrack track, Spawn spawn, FinishLine finishLine,
            List<BrakingZone> brakingZones, List<TrackObstacle> obstacles) {
        this(id, track, spawn, finishLine, brakingZones, obstacles, List.of(), runoffOrEmpty(track),
                pitLaneOrEmpty(track));
    }

    private static RunoffLayout runoffOrEmpty(PracticeTrack track) {
        // Convenience constructors may receive a null track (rejected by the canonical
        // constructor); only build the empty runoff for a real track.
        return track == null ? null : RunoffLayout.empty(track);
    }

    private static PitLaneLayout pitLaneOrEmpty(PracticeTrack track) {
        // Same null-track guard as the runoff: the canonical constructor rejects null tracks.
        return track == null ? null : PitLaneLayout.empty(track);
    }

    public TrackDefinition {
        Objects.requireNonNull(id, "id");
        if (id.isBlank()) {
            throw new IllegalArgumentException("TrackDefinition requires a non-blank id");
        }
        Objects.requireNonNull(track, "track");
        Objects.requireNonNull(spawn, "spawn");
        Objects.requireNonNull(finishLine, "finishLine");
        Objects.requireNonNull(brakingZones, "brakingZones");
        Objects.requireNonNull(obstacles, "obstacles");
        Objects.requireNonNull(cones, "cones");
        Objects.requireNonNull(runoff, "runoff");
        Objects.requireNonNull(pitLane, "pitLane");
        Objects.requireNonNull(sceneryConfiguration, "sceneryConfiguration");
        Objects.requireNonNull(lightingProfile, "lightingProfile");
        if (runoff.sand().track() != track) {
            throw new IllegalArgumentException("runoff sand belongs to a different track");
        }
        if (pitLane.track() != track) {
            throw new IllegalArgumentException("pit lane belongs to a different track");
        }
        brakingZones = List.copyOf(brakingZones);
        obstacles = List.copyOf(obstacles);
        cones = List.copyOf(cones);
        Set<String> zoneIds = new HashSet<>();
        for (BrakingZone zone : brakingZones) {
            Objects.requireNonNull(zone, "braking zone");
            if (!zoneIds.add(zone.id())) {
                throw new IllegalArgumentException("Duplicate braking zone id: " + zone.id());
            }
        }
        Set<String> obstacleIds = new HashSet<>();
        for (TrackObstacle obstacle : obstacles) {
            Objects.requireNonNull(obstacle, "obstacle");
            if (!obstacleIds.add(obstacle.id())) {
                throw new IllegalArgumentException("Duplicate obstacle id: " + obstacle.id());
            }
        }
        Set<String> coneIds = new HashSet<>();
        for (ConePlacement cone : cones) {
            Objects.requireNonNull(cone, "cone");
            if (!coneIds.add(cone.id())) {
                throw new IllegalArgumentException("Duplicate cone id: " + cone.id());
            }
        }
    }

    /** Empty-compatible convenience for tests and circuits that only need zones. */
    public static TrackDefinition withoutObstacles(String id, PracticeTrack track, Spawn spawn,
            FinishLine finishLine, List<BrakingZone> brakingZones) {
        return new TrackDefinition(id, track, spawn, finishLine, brakingZones, List.of(),
                List.of(), runoffOrEmpty(track), pitLaneOrEmpty(track));
    }

    /** Visual grid and gantry derived from this circuit's authoritative finish geometry. */
    public java.util.Optional<StartGridLayout> startGrid() {
        return StartGridLayout.plan(track, finishLine);
    }

    private static TrackDefinition firstCircuit() {
        PracticeTrack track = PracticeTrack.FIRST_CIRCUIT;
        // The OVE-64 contract puts arc length 0 at the finish line.
        FinishLine finishLine = FinishLine.acrossTrack(track, 0f);
        float spawnProgress = track.centerlineLength() - SPAWN_BEHIND_FINISH;
        TrackPoint position = track.pointAt(spawnProgress);
        TrackPoint tangent = track.tangentAt(spawnProgress);
        Spawn spawn = new Spawn(position, headingDegrees(tangent));
        List<Grandstand> grandstands = PracticeTrackGrandstands.create(track);
        List<TrackObstacle> obstacles = new ArrayList<>(grandstands);
        List<BrakingPanel> panels = BrakingPanelPlanner.plan(track,
                PracticeTrackBrakingZones.ZONES).panels();
        List<ConePlacement> cones = PracticeTrackCones.create(track, panels, grandstands,
                spawn, finishLine);
        // OVE-132: sand bands and the solid guard barrier derive from the same track definition
        // after every other piece of furniture exists, so clamps can resolve against all of it.
        RunoffLayout runoff = PracticeTrackRunoffs.create(track, grandstands, cones, panels);
        obstacles.addAll(runoff.barrier().obstacles());
        // OVE-142: the infield pit lane occupies the corridor the runoff already reserved on the
        // finish straight; its buildings and separation blocks join the same obstacle list.
        PitLaneLayout pitLane = PracticeTrackPitLane.create(track);
        obstacles.addAll(pitLane.buildings());
        obstacles.addAll(pitLane.separationBlocks());
        // OVE-160–OVE-164: twin elevated oval control towers on the outside grass of the
        // reserved finish straight (both ends), validated against the pit band; their solid
        // stadium footprints join the same obstacle list as every other building.
        List<ControlTowerPlacement> controlTowers =
                PracticeTrackControlTowers.create(track, pitLane);
        obstacles.addAll(controlTowers);
        // OVE-138: trees are planned against the same authoritative runoff and barrier geometry.
        List<TreePlacement> trees = PracticeTrackTrees.create(track, panels, grandstands, cones,
                spawn, finishLine, runoff, pitLane);
        obstacles.addAll(trees);
        return new TrackDefinition(FIRST_CIRCUIT_ID, track, spawn, finishLine,
                PracticeTrackBrakingZones.ZONES, obstacles, cones, runoff, pitLane,
                PracticeTrackScenery.CONFIGURATION);
    }

    /** Pre-planned braking panels for this circuit; deterministic and safe to cache per screen. */
    public BrakingPlan planBrakingPanels() {
        return BrakingPanelPlanner.plan(track, brakingZones);
    }

    /** Grandstand modules among the static obstacles, in configuration order. */
    public List<Grandstand> grandstands() {
        List<Grandstand> result = new ArrayList<>();
        for (TrackObstacle obstacle : obstacles) {
            if (obstacle instanceof Grandstand grandstand) {
                result.add(grandstand);
            }
        }
        return List.copyOf(result);
    }

    /** Pit building modules among the static obstacles, in configuration order. */
    public List<PitBuilding> pitBuildings() {
        List<PitBuilding> result = new ArrayList<>();
        for (TrackObstacle obstacle : obstacles) {
            if (obstacle instanceof PitBuilding building) {
                result.add(building);
            }
        }
        return List.copyOf(result);
    }

    /** Pit separation blocks among the static obstacles, in configuration order. */
    public List<PitSeparationBlock> pitSeparationBlocks() {
        List<PitSeparationBlock> result = new ArrayList<>();
        for (TrackObstacle obstacle : obstacles) {
            if (obstacle instanceof PitSeparationBlock block) {
                result.add(block);
            }
        }
        return List.copyOf(result);
    }

    /** Elevated oval control towers among the static obstacles, in configuration order. */
    public List<ControlTowerPlacement> controlTowers() {
        List<ControlTowerPlacement> result = new ArrayList<>();
        for (TrackObstacle obstacle : obstacles) {
            if (obstacle instanceof ControlTowerPlacement tower) {
                result.add(tower);
            }
        }
        return List.copyOf(result);
    }

    /** Decorative tree placements among the static obstacles, in configuration order. */
    public List<TreePlacement> trees() {
        List<TreePlacement> result = new ArrayList<>();
        for (TrackObstacle obstacle : obstacles) {
            if (obstacle instanceof TreePlacement tree) {
                result.add(tree);
            }
        }
        return List.copyOf(result);
    }

    /** Heading in degrees clockwise from {@code +Y}, matching {@link Spawn}'s convention. */
    static float headingDegrees(TrackPoint tangent) {
        float degrees = (float) Math.toDegrees(Math.atan2(tangent.x(), tangent.y()));
        degrees %= 360f;
        return degrees < 0f ? degrees + 360f : degrees;
    }
}
