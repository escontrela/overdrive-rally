package com.davidpe.overdriverally.domain.track;

import java.util.Objects;

/**
 * Immutable directional checkpoint gate: a straight segment crossed in one direction.
 *
 * <p>The gate spans the drivable track (plus a lateral tolerance) at a point of the route.
 * {@link #crossingDirection()} is the unit driving direction; a crossing only counts when the
 * movement has a positive dot product with it. Used by the ordered lap tracker; no lap state is
 * kept here.
 */
public record TrackGate(String id, TrackPoint start, TrackPoint end, TrackPoint crossingDirection) {

    public TrackGate {
        Objects.requireNonNull(id, "id");
        if (id.isBlank()) {
            throw new IllegalArgumentException("TrackGate requires a non-blank id");
        }
        Objects.requireNonNull(start, "start");
        Objects.requireNonNull(end, "end");
        Objects.requireNonNull(crossingDirection, "crossingDirection");
        if (start.equals(end)) {
            throw new IllegalArgumentException("TrackGate requires distinct endpoints");
        }
        if (crossingDirection.x() == 0f && crossingDirection.y() == 0f) {
            throw new IllegalArgumentException("TrackGate crossing direction must be non-zero");
        }
    }

    /** Midpoint of the gate segment (on the centerline). */
    public TrackPoint center() {
        return new TrackPoint((start.x() + end.x()) / 2f, (start.y() + end.y()) / 2f);
    }

    /** Length of the gate segment (track width plus both lateral tolerances). */
    public float length() {
        return (float) Math.hypot(end.x() - start.x(), end.y() - start.y());
    }
}
