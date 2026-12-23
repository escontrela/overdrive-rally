package com.davidpe.overdriverally.domain.track;

import java.util.Objects;

/** A marked, vehicle-sized service position in the apron of a pit lane. */
public record PitStall(String id, TrackPoint position, float headingDegrees, float apronSideSign,
        float halfLength, float halfWidth, Marking marking) {
    public enum Marking { PLAYER, RIVAL }

    public PitStall(String id, TrackPoint position, float headingDegrees) {
        this(id, position, headingDegrees, 1f, 70f, 55f, Marking.PLAYER);
    }
    public PitStall {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("id must not be blank");
        Objects.requireNonNull(position, "position");
        if (!Float.isFinite(headingDegrees)) throw new IllegalArgumentException("heading must be finite");
        if (apronSideSign != -1f && apronSideSign != 1f) {
            throw new IllegalArgumentException("apronSideSign must be -1 or 1");
        }
        if (!Float.isFinite(halfLength) || halfLength <= 0f
                || !Float.isFinite(halfWidth) || halfWidth <= 0f) {
            throw new IllegalArgumentException("pit stall half extents must be positive and finite");
        }
        Objects.requireNonNull(marking, "marking");
    }
}
