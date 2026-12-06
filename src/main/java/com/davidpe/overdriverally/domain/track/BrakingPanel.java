package com.davidpe.overdriverally.domain.track;

import java.util.Objects;

/**
 * One placed braking panel, fully resolved in world space: which zone and metric distance it
 * represents, its centre on the grass, the track heading at that progress and the side of the
 * centreline. Rendering owns the visual size and typography; this record owns placement only.
 *
 * @param zoneId stable id of the {@link BrakingZone} that produced it
 * @param metres displayed distance (150, 100 or 50)
 * @param progress arc-length progress of the panel centre on the centreline
 * @param position panel centre in world units, already offset onto the grass
 * @param headingDegrees driving heading at {@code progress}, clockwise from {@code +Y}
 * @param side side of the centreline the panel sits on
 */
public record BrakingPanel(
        String zoneId,
        int metres,
        float progress,
        TrackPoint position,
        float headingDegrees,
        TrackSide side) {

    public BrakingPanel {
        Objects.requireNonNull(zoneId, "zoneId");
        if (zoneId.isBlank()) {
            throw new IllegalArgumentException("BrakingPanel requires a non-blank zoneId");
        }
        if (metres <= 0) {
            throw new IllegalArgumentException("metres must be positive");
        }
        if (!Float.isFinite(progress) || progress < 0f) {
            throw new IllegalArgumentException("progress must be finite and non-negative");
        }
        Objects.requireNonNull(position, "position");
        if (!Float.isFinite(headingDegrees)) {
            throw new IllegalArgumentException("headingDegrees must be finite");
        }
        Objects.requireNonNull(side, "side");
    }

    /** Unit forward vector (driving direction) at the panel. */
    public float forwardX() {
        return (float) Math.sin(Math.toRadians(headingDegrees));
    }

    /** Unit forward vector (driving direction) at the panel. */
    public float forwardY() {
        return (float) Math.cos(Math.toRadians(headingDegrees));
    }
}
