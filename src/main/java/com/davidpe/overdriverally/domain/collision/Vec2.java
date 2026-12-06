package com.davidpe.overdriverally.domain.collision;

/**
 * Immutable 2D vector in world units. Pure domain value: no LibGDX, camera or screen dependency.
 * Every component must be finite; NaN and infinities fail fast instead of propagating into the
 * collision solver.
 */
public record Vec2(float x, float y) {

    public Vec2 {
        requireFinite(x, "x");
        requireFinite(y, "y");
    }

    public static Vec2 of(float x, float y) {
        return new Vec2(x, y);
    }

    public Vec2 add(Vec2 other) {
        return new Vec2(x + other.x, y + other.y);
    }

    public Vec2 subtract(Vec2 other) {
        return new Vec2(x - other.x, y - other.y);
    }

    public Vec2 scale(float factor) {
        requireFinite(factor, "factor");
        return new Vec2(x * factor, y * factor);
    }

    public Vec2 negate() {
        return new Vec2(-x, -y);
    }

    public float dot(Vec2 other) {
        return x * other.x + y * other.y;
    }

    /** 2D cross product {@code this × other} (z component). */
    public float cross(Vec2 other) {
        return x * other.y - y * other.x;
    }

    public float lengthSquared() {
        return x * x + y * y;
    }

    public float length() {
        return (float) Math.hypot(x, y);
    }

    /** Unit vector in the same direction; a zero-length vector is invalid. */
    public Vec2 normalized() {
        float length = length();
        if (!(length > 1e-8f) || !Float.isFinite(length)) {
            throw new IllegalArgumentException("Cannot normalize a zero-length vector");
        }
        return new Vec2(x / length, y / length);
    }

    /** Unit normal 90° counter-clockwise (left of the direction) in a y-up frame. */
    public Vec2 leftNormal() {
        return new Vec2(-y, x);
    }

    /** Unit normal 90° clockwise (right of the direction) in a y-up frame. */
    public Vec2 rightNormal() {
        return new Vec2(y, -x);
    }

    public Vec2 rotateRadians(float radians) {
        requireFinite(radians, "radians");
        float cos = (float) Math.cos(radians);
        float sin = (float) Math.sin(radians);
        return new Vec2(x * cos - y * sin, x * sin + y * cos);
    }

    private static void requireFinite(float value, String name) {
        if (!Float.isFinite(value)) {
            throw new IllegalArgumentException(name + " must be finite");
        }
    }
}
