package com.davidpe.overdriverally.domain.track;

import java.util.Objects;

/** A marked, vehicle-sized service position in the apron of a pit lane. */
public record PitStall(String id, TrackPoint position, float headingDegrees) {
    public PitStall {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("id must not be blank");
        Objects.requireNonNull(position, "position");
        if (!Float.isFinite(headingDegrees)) throw new IllegalArgumentException("heading must be finite");
    }
}
