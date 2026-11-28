package com.davidpe.overdriverally.domain.track;

/**
 * Vertical stadium oval centered at the world origin. Dimensions are in world units.
 *
 * <p>Single source of truth for track geometry. The track is a "stadium": two straights of
 * {@code straightLength} at {@code x = ±radius} joined by semicircles of {@code radius} centered
 * at {@code (0, ±straightLength/2)}; the asphalt band is {@code width} wide (half on each side of
 * the centerline). All derived values (bounds, radii, curve centers, centerline length) are
 * computed from {@code straightLength}, {@code radius} and {@code width}; nothing is duplicated.
 */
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

    /** Half of {@link #width()}: lateral distance from centerline to each asphalt edge. */
    public float halfWidth() {
        return width / 2f;
    }

    /** Inner (infield) radius of the asphalt edge: {@code radius - width/2}. */
    public float innerRadius() {
        return radius - halfWidth();
    }

    /** Outer radius of the asphalt edge: {@code radius + width/2}. */
    public float outerRadius() {
        return radius + halfWidth();
    }

    /** Half of {@link #straightLength()}: y extent of each straight from the track center. */
    public float straightHalfLength() {
        return straightLength / 2f;
    }

    /** Centerline x of the right straight ({@code +radius}). */
    public float rightStraightX() {
        return radius;
    }

    /** Centerline x of the left straight ({@code -radius}). */
    public float leftStraightX() {
        return -radius;
    }

    /** Center of curvature of the top semicircle: {@code (0, straightLength/2)}. */
    public TrackPoint topCurveCenter() {
        return new TrackPoint(0f, straightHalfLength());
    }

    /** Center of curvature of the bottom semicircle: {@code (0, -straightLength/2)}. */
    public TrackPoint bottomCurveCenter() {
        return new TrackPoint(0f, -straightHalfLength());
    }

    /** Axis-aligned bounding box of the asphalt, derived from outer radius and straight half-length. */
    public TrackBounds bounds() {
        float outer = outerRadius();
        float halfStraight = straightHalfLength();
        return new TrackBounds(-outer, -halfStraight - outer, outer, halfStraight + outer);
    }

    /** Total centerline length: two straights plus a full circle, {@code 2*straightLength + 2*PI*radius}. */
    public float centerlineLength() {
        return 2f * straightLength + 2f * (float) Math.PI * radius;
    }
}
