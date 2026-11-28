package com.davidpe.overdriverally.domain.track;

import java.util.Objects;

/**
 * Immutable spawn for the player car (Astra). No movement integration is performed here.
 *
 * <p><b>World convention.</b> World space is y-up with the track centered at the origin:
 * {@code +Y} is "north", {@code +X} is "east". Orientation is the nose heading in degrees,
 * measured counter-clockwise from {@code +Y}: {@code 0°} = nose toward {@code +Y}
 * ({@code orientationDegrees == 0}), {@code 90°} = nose toward {@code +X}, {@code 180°} =
 * nose toward {@code -Y}, {@code 270°} = nose toward {@code -X}. A Stage 1 car spawns
 * facing {@code +Y} ({@code 0°}).
 */
public record Spawn(TrackPoint position, float orientationDegrees) {
    /** Nose toward {@code +Y}. */
    public static final float NOSE_TOWARD_POSITIVE_Y = 0f;

    public Spawn {
        Objects.requireNonNull(position, "position");
        if (!Float.isFinite(orientationDegrees)) {
            throw new IllegalArgumentException("Spawn orientation must be finite");
        }
    }
}
