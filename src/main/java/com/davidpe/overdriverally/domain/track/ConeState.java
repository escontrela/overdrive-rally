package com.davidpe.overdriverally.domain.track;

/**
 * Explicit runtime state of one cone. It is session state, never part of the immutable circuit
 * definition: UPRIGHT is the placed cone, AIRBORNE covers the first launch and fall, TOPPLED is a
 * landed cone before it has been hit again, ROLLING is a second impact in motion and RESTING is a
 * cone with no remaining horizontal speed.
 */
public enum ConeState {
    UPRIGHT,
    AIRBORNE,
    TOPPLED,
    ROLLING,
    RESTING
}
