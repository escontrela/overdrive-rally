package com.davidpe.overdriverally.domain.track;

import java.util.Objects;

/**
 * Side of the centreline relative to the driving direction. {@link #LEFT_OF_TRAVEL} has a positive
 * signed lateral distance in {@link PracticeTrack#lateralDistanceAt(float, float)} for the
 * clockwise Practice Track; {@link #RIGHT_OF_TRAVEL} is negative.
 */
public enum TrackSide {
    LEFT_OF_TRAVEL,
    RIGHT_OF_TRAVEL;

    /** The outside of a turn is the opposite side to the direction the car turns toward. */
    public static TrackSide outsideOf(TurnDirection direction) {
        Objects.requireNonNull(direction, "direction");
        return direction == TurnDirection.RIGHT ? LEFT_OF_TRAVEL : RIGHT_OF_TRAVEL;
    }

    /** The inside of a turn. */
    public static TrackSide insideOf(TurnDirection direction) {
        return outsideOf(direction) == LEFT_OF_TRAVEL ? RIGHT_OF_TRAVEL : LEFT_OF_TRAVEL;
    }

    /** Unit lateral sign along the track's left normal: +1 left, -1 right. */
    public float sign() {
        return this == LEFT_OF_TRAVEL ? 1f : -1f;
    }
}
