package com.davidpe.overdriverally.domain.track;

import java.util.Objects;

/**
 * Single immutable authoritative configuration for a track: stable identity, geometry
 * ({@link OvalTrack}), player {@link Spawn} and {@link FinishLine}. One instance feeds drawing,
 * surface queries, spawn and meta; constants are defined exactly once. No physics, race state,
 * results, persistence, interfaces, repositories or event bus are added here.
 *
 * <p>{@link #FIRST_CIRCUIT} is Stage 1: {@link OvalTrack#FIRST_CIRCUIT} (1800 × 450 × 160),
 * Astra spawning at {@code (450, -80)} nose {@code +Y}, and the finish line across the right
 * straight at {@code (370, 0)-(530, 0)} crossing {@code +Y}. Spawn sits on asphalt, on the
 * right straight, behind the finish line. See {@link Spawn} for the angular convention.
 */
public record TrackDefinition(String id, OvalTrack track, Spawn spawn, FinishLine finishLine) {
    /** Stable identity of Stage 1's first circuit. */
    public static final String FIRST_CIRCUIT_ID = "first-circuit";

    /** Stage 1 authoritative configuration. */
    public static final TrackDefinition FIRST_CIRCUIT = firstCircuit();

    public TrackDefinition {
        Objects.requireNonNull(id, "id");
        if (id.isBlank()) {
            throw new IllegalArgumentException("TrackDefinition requires a non-blank id");
        }
        Objects.requireNonNull(track, "track");
        Objects.requireNonNull(spawn, "spawn");
        Objects.requireNonNull(finishLine, "finishLine");
    }

    private static TrackDefinition firstCircuit() {
        OvalTrack track = OvalTrack.FIRST_CIRCUIT;
        Spawn spawn = new Spawn(new TrackPoint(track.rightStraightX(), -track.halfWidth()), Spawn.NOSE_TOWARD_POSITIVE_Y);
        FinishLine finishLine = FinishLine.acrossRightStraight(track);
        return new TrackDefinition(FIRST_CIRCUIT_ID, track, spawn, finishLine);
    }
}
