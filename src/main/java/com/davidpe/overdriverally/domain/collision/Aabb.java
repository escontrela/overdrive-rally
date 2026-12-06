package com.davidpe.overdriverally.domain.collision;

/**
 * Immutable axis-aligned bounding box in world units. Used for broad-phase filtering and cached
 * culling; it is deliberately independent from LibGDX rectangles and cameras.
 */
public record Aabb(float minX, float minY, float maxX, float maxY) {

    public Aabb {
        requireFinite(minX, "minX");
        requireFinite(minY, "minY");
        requireFinite(maxX, "maxX");
        requireFinite(maxY, "maxY");
        if (minX > maxX || minY > maxY) {
            throw new IllegalArgumentException("Aabb minimum must not exceed maximum");
        }
    }

    public float width() {
        return maxX - minX;
    }

    public float height() {
        return maxY - minY;
    }

    public float centerX() {
        return (minX + maxX) * 0.5f;
    }

    public float centerY() {
        return (minY + maxY) * 0.5f;
    }

    public boolean contains(float x, float y) {
        return x >= minX && x <= maxX && y >= minY && y <= maxY;
    }

    public boolean intersects(Aabb other) {
        return maxX >= other.minX && minX <= other.maxX
                && maxY >= other.minY && minY <= other.maxY;
    }

    public Aabb expanded(float margin) {
        requireFinite(margin, "margin");
        if (margin < 0f) {
            throw new IllegalArgumentException("margin must be non-negative");
        }
        return new Aabb(minX - margin, minY - margin, maxX + margin, maxY + margin);
    }

    public Aabb union(Aabb other) {
        return new Aabb(Math.min(minX, other.minX), Math.min(minY, other.minY),
                Math.max(maxX, other.maxX), Math.max(maxY, other.maxY));
    }

    private static void requireFinite(float value, String name) {
        if (!Float.isFinite(value)) {
            throw new IllegalArgumentException(name + " must be finite");
        }
    }
}
