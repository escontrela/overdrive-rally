package com.davidpe.overdriverally.domain.track;

/** Immutable 2D world point (or unit direction) in world units. */
public record TrackPoint(float x, float y) {
    public TrackPoint {
        if (!Float.isFinite(x) || !Float.isFinite(y)) {
            throw new IllegalArgumentException("Track point coordinates must be finite");
        }
    }
}
