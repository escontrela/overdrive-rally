package com.davidpe.overdriverally.domain.track;

import java.util.List;
import java.util.Objects;
import java.util.TreeSet;

/**
 * Pure, immutable definition of one braking approach: a stable id, the curve entry measured as
 * arc-length progress from the finish line, the turn direction, an optional side override and the
 * metric panel distances that should be attempted. It contains no LibGDX, texture, camera or
 * rendering concern; another circuit can supply its own list.
 *
 * <p>{@code sideOverride == null} means "outside of the next turn". A circuit may override it when
 * the outside would collide with another part of the track; the planner still validates the real
 * footprint and falls back deterministically.
 */
public record BrakingZone(
        String id,
        float entryProgress,
        TurnDirection turnDirection,
        TrackSide sideOverride,
        List<Integer> distancesMetres) {

    /** Conventional 150/100/50 m group. */
    public static final List<Integer> DEFAULT_DISTANCES_METRES = List.of(150, 100, 50);

    public BrakingZone {
        Objects.requireNonNull(id, "id");
        if (id.isBlank()) {
            throw new IllegalArgumentException("BrakingZone requires a non-blank id");
        }
        if (!Float.isFinite(entryProgress) || entryProgress < 0f) {
            throw new IllegalArgumentException("entryProgress must be finite and non-negative");
        }
        Objects.requireNonNull(turnDirection, "turnDirection");
        Objects.requireNonNull(distancesMetres, "distancesMetres");
        TreeSet<Integer> unique = new TreeSet<>(java.util.Comparator.reverseOrder());
        for (Integer distance : distancesMetres) {
            Objects.requireNonNull(distance, "distance");
            if (distance <= 0) {
                throw new IllegalArgumentException("panel distances must be positive metres");
            }
            if (!unique.add(distance)) {
                throw new IllegalArgumentException("duplicate panel distance: " + distance);
            }
        }
        if (unique.isEmpty()) {
            throw new IllegalArgumentException("at least one panel distance is required");
        }
        distancesMetres = List.copyOf(unique);
    }

    /** Side to try first: the explicit override, otherwise the outside of the turn. */
    public TrackSide preferredSide() {
        return sideOverride != null ? sideOverride : TrackSide.outsideOf(turnDirection);
    }
}
