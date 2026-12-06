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
 * nose toward the west, the finish line across the full new width at the arc-length origin, and
 * the OVE-93 empty grandstands on the grass. Spawn sits on asphalt behind the line in the driving
 * direction. See {@link Spawn} for the angular convention.
 */
public record TrackDefinition(String id, PracticeTrack track, Spawn spawn, FinishLine finishLine,
        List<BrakingZone> brakingZones, List<TrackObstacle> obstacles) {
    /**
     * Stable identity of the active Practice Track layout revision (the Monza-like route). This is
     * a layout revision, not the persistence format version: the Hall of Fame file format keeps
     * its own {@code FORMAT_VERSION}.
     *
     * <p>OVE-87 changed the width from 160 to 194. OVE-93 adds solid grass grandstands and then
     * enlarges their footprints, so the recoverable space and therefore the difficulty change
     * again in each revision. The active revision id is {@code practice-track-monza-v5}. Previous
     * files {@code practice-track-monza-v4.hof.tsv}, {@code practice-track-monza-v3.hof.tsv} and
     * {@code practice-track-monza-v2.hof.tsv} are kept untouched and are never read, migrated or
     * compared with new times.
     */
    public static final String FIRST_CIRCUIT_ID = "practice-track-monza-v5";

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

    /** Convenience for circuits/tests without braking signage or obstacles. */
    public TrackDefinition(String id, PracticeTrack track, Spawn spawn, FinishLine finishLine) {
        this(id, track, spawn, finishLine, List.of(), List.of());
    }

    /** Convenience for circuits/tests without obstacles. */
    public TrackDefinition(String id, PracticeTrack track, Spawn spawn, FinishLine finishLine,
            List<BrakingZone> brakingZones) {
        this(id, track, spawn, finishLine, brakingZones, List.of());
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
        brakingZones = List.copyOf(brakingZones);
        obstacles = List.copyOf(obstacles);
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
    }

    /** Empty-compatible convenience for tests and circuits that only need zones. */
    public static TrackDefinition withoutObstacles(String id, PracticeTrack track, Spawn spawn,
            FinishLine finishLine, List<BrakingZone> brakingZones) {
        return new TrackDefinition(id, track, spawn, finishLine, brakingZones, List.of());
    }

    private static TrackDefinition firstCircuit() {
        PracticeTrack track = PracticeTrack.FIRST_CIRCUIT;
        // The OVE-64 contract puts arc length 0 at the finish line.
        FinishLine finishLine = FinishLine.acrossTrack(track, 0f);
        float spawnProgress = track.centerlineLength() - SPAWN_BEHIND_FINISH;
        TrackPoint position = track.pointAt(spawnProgress);
        TrackPoint tangent = track.tangentAt(spawnProgress);
        Spawn spawn = new Spawn(position, headingDegrees(tangent));
        List<TrackObstacle> obstacles = new ArrayList<>(PracticeTrackGrandstands.create(track));
        return new TrackDefinition(FIRST_CIRCUIT_ID, track, spawn, finishLine,
                PracticeTrackBrakingZones.ZONES, obstacles);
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

    /** Heading in degrees clockwise from {@code +Y}, matching {@link Spawn}'s convention. */
    static float headingDegrees(TrackPoint tangent) {
        float degrees = (float) Math.toDegrees(Math.atan2(tangent.x(), tangent.y()));
        degrees %= 360f;
        return degrees < 0f ? degrees + 360f : degrees;
    }
}
