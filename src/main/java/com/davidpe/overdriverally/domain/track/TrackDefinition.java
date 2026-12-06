package com.davidpe.overdriverally.domain.track;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Single immutable authoritative configuration for a track: stable identity, geometry
 * ({@link PracticeTrack}), player {@link Spawn}, {@link FinishLine} and the pure braking-zone
 * definitions. One instance feeds drawing, surface queries, spawn, meta and world signage;
 * constants are defined exactly once. No physics, race state, results, persistence, interfaces,
 * repositories or event bus are added here.
 *
 * <p>{@link #FIRST_CIRCUIT} is Stage 1: {@link PracticeTrack#FIRST_CIRCUIT} (asphalt width 194,
 * widened by one car in OVE-87), Astra spawning behind the finish line on the bottom straight,
 * nose toward the west, and the finish line across the full new width at the arc-length origin.
 * Spawn sits on asphalt behind the line in the driving direction. See {@link Spawn} for the
 * angular convention.
 */
public record TrackDefinition(String id, PracticeTrack track, Spawn spawn, FinishLine finishLine,
        List<BrakingZone> brakingZones) {
    /**
     * Stable identity of the active Practice Track layout revision (the Monza-like route). This is
     * a layout revision, not the persistence format version: the Hall of Fame file format keeps
     * its own {@code FORMAT_VERSION}.
     *
     * <p>OVE-87 changes the width from 160 to 194 (same centerline), which changes difficulty. A
     * new revision id is therefore used. The previous {@code practice-track-monza-v2.hof.tsv}
     * file is kept untouched and is never read or migrated; old times are not comparable.
     */
    public static final String FIRST_CIRCUIT_ID = "practice-track-monza-v3";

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

    /** Convenience for circuits/tests without braking signage. */
    public TrackDefinition(String id, PracticeTrack track, Spawn spawn, FinishLine finishLine) {
        this(id, track, spawn, finishLine, List.of());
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
        brakingZones = List.copyOf(brakingZones);
        Set<String> ids = new HashSet<>();
        for (BrakingZone zone : brakingZones) {
            Objects.requireNonNull(zone, "braking zone");
            if (!ids.add(zone.id())) {
                throw new IllegalArgumentException("Duplicate braking zone id: " + zone.id());
            }
        }
    }

    private static TrackDefinition firstCircuit() {
        PracticeTrack track = PracticeTrack.FIRST_CIRCUIT;
        // The OVE-64 contract puts arc length 0 at the finish line.
        FinishLine finishLine = FinishLine.acrossTrack(track, 0f);
        float spawnProgress = track.centerlineLength() - SPAWN_BEHIND_FINISH;
        TrackPoint position = track.pointAt(spawnProgress);
        TrackPoint tangent = track.tangentAt(spawnProgress);
        Spawn spawn = new Spawn(position, headingDegrees(tangent));
        return new TrackDefinition(FIRST_CIRCUIT_ID, track, spawn, finishLine,
                PracticeTrackBrakingZones.ZONES);
    }

    /** Pre-planned braking panels for this circuit; deterministic and safe to cache per screen. */
    public BrakingPlan planBrakingPanels() {
        return BrakingPanelPlanner.plan(track, brakingZones);
    }

    /** Heading in degrees clockwise from {@code +Y}, matching {@link Spawn}'s convention. */
    static float headingDegrees(TrackPoint tangent) {
        float degrees = (float) Math.toDegrees(Math.atan2(tangent.x(), tangent.y()));
        degrees %= 360f;
        return degrees < 0f ? degrees + 360f : degrees;
    }
}
