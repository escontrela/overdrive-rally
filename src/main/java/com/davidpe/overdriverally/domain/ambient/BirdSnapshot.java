package com.davidpe.overdriverally.domain.ambient;

/**
 * Reusable read-only view of the single ambient bird for rendering.
 *
 * <p>The flock owns one instance and mutates it each fixed step; the renderer only reads it. The
 * ground projection is {@code (x, y)}, while {@code height} raises the sprite on screen and drives
 * the generic projected shadow. No object is allocated per frame.
 */
public final class BirdSnapshot {

    private boolean active;
    private float x;
    private float y;
    private float height;
    private float headingDegrees;
    private int wingFrame;
    private float wingPhase;
    private float scale;

    public boolean active() {
        return active;
    }

    public float x() {
        return x;
    }

    public float y() {
        return y;
    }

    /** Visual altitude above the ground plane in world units. */
    public float height() {
        return height;
    }

    public float headingDegrees() {
        return headingDegrees;
    }

    /** Pose index selected from simulation time. */
    public int wingFrame() {
        return wingFrame;
    }

    /** Normalized flap phase in {@code [0, 1)}. */
    public float wingPhase() {
        return wingPhase;
    }

    /** Subtle perspective scale, always close to 1. */
    public float scale() {
        return scale;
    }

    void clear() {
        active = false;
        x = 0f;
        y = 0f;
        height = 0f;
        headingDegrees = 0f;
        wingFrame = 0;
        wingPhase = 0f;
        scale = 1f;
    }

    void set(float x, float y, float height, float headingDegrees, int wingFrame,
            float wingPhase, float scale) {
        this.active = true;
        this.x = x;
        this.y = y;
        this.height = height;
        this.headingDegrees = headingDegrees;
        this.wingFrame = wingFrame;
        this.wingPhase = wingPhase;
        this.scale = scale;
    }
}
