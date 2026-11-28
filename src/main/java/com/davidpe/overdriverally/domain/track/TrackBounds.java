package com.davidpe.overdriverally.domain.track;

/** Immutable axis-aligned bounding box in world units. */
public record TrackBounds(float minX, float minY, float maxX, float maxY) {
    public TrackBounds {
        if (!Float.isFinite(minX) || !Float.isFinite(minY)
                || !Float.isFinite(maxX) || !Float.isFinite(maxY)) {
            throw new IllegalArgumentException("Track bounds must be finite");
        }
        if (maxX < minX || maxY < minY) {
            throw new IllegalArgumentException("Track bounds require maxX >= minX and maxY >= minY");
        }
    }

    /** Box width: {@code maxX - minX}. */
    public float width() {
        return maxX - minX;
    }

    /** Box height: {@code maxY - minY}. */
    public float height() {
        return maxY - minY;
    }

    /** Center of the box. */
    public TrackPoint center() {
        return new TrackPoint((minX + maxX) / 2f, (minY + maxY) / 2f);
    }

    /** Lower-left corner {@code (minX, minY)}. */
    public TrackPoint min() {
        return new TrackPoint(minX, minY);
    }

    /** Upper-right corner {@code (maxX, maxY)}. */
    public TrackPoint max() {
        return new TrackPoint(maxX, maxY);
    }
}
