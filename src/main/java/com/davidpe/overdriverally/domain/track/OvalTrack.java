package com.davidpe.overdriverally.domain.track;

/** Vertical stadium oval centered at the world origin. Dimensions are in world units. */
public record OvalTrack(float straightLength, float radius, float width) {
    public static final OvalTrack FIRST_CIRCUIT = new OvalTrack(1800f, 450f, 160f);

    public OvalTrack {
        if (!Float.isFinite(straightLength) || straightLength <= 0f
                || !Float.isFinite(radius) || radius <= 0f
                || !Float.isFinite(width) || width <= 0f || width >= radius * 2f) {
            throw new IllegalArgumentException("Track requires positive finite dimensions and width < diameter");
        }
    }

    /** Signed lateral distance from the centerline, negative toward the infield. */
    public float distanceFromCenterline(float x, float y) {
        if (!Float.isFinite(x) || !Float.isFinite(y)) {
            throw new IllegalArgumentException("World coordinates must be finite");
        }
        float nearestY = Math.max(-straightLength / 2f, Math.min(straightLength / 2f, y));
        return (float) Math.hypot(x, y - nearestY) - radius;
    }

    public boolean isAsphalt(float x, float y) {
        return Math.abs(distanceFromCenterline(x, y)) <= width / 2f;
    }
}
