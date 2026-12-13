package com.davidpe.overdriverally.domain.track;

import java.util.Objects;

/**
 * Immutable runoff layout of a circuit: the sand bands, the guard barrier, the reserved pit
 * straight interval and the tuning that produced them (OVE-132). One instance is built once per
 * circuit by {@link RunoffPlanner} and shared by the surface sampler, the collision solver and
 * the terrain/barrier renderers, so the three can never disagree about a boundary.
 *
 * @param sand authoritative sand geometry (inner edge on the outer kerb edge)
 * @param barrier guard barrier runs and their collision chunks
 * @param pitStraightExclusion arc interval reserved for future boxes: no sand and no barrier
 *        on either side, with smooth sand tapers outside both ends
 * @param config tuning the layout was planned with
 */
public record RunoffLayout(SandRunoff sand, GuardBarrier barrier,
        ProgressInterval pitStraightExclusion, RunoffConfig config) {

    public RunoffLayout {
        Objects.requireNonNull(sand, "sand");
        Objects.requireNonNull(barrier, "barrier");
        Objects.requireNonNull(pitStraightExclusion, "pitStraightExclusion");
        Objects.requireNonNull(config, "config");
    }

    /** Layout with no sand and no barrier on {@code track}, for circuits/tests that opt out. */
    public static RunoffLayout empty(PracticeTrack track) {
        Objects.requireNonNull(track, "track");
        return new RunoffLayout(SandRunoff.empty(track), GuardBarrier.empty(),
                ProgressInterval.empty(track.centerlineLength()), RunoffConfig.DEFAULT);
    }
}
