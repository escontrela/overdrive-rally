package com.davidpe.overdriverally.domain.track;

import java.util.Objects;

/**
 * Reusable read-only view of one cone for rendering. The session fills these objects once and
 * interpolates the previous/current fixed-step states; render never mutates simulation state and
 * no new object is allocated per frame.
 *
 * <p>The visual height is a separate coordinate: {@code height} raises the sprite on screen while
 * the shadow stays at the ground projection {@code (x, y)}. {@code spinDegrees} and
 * {@code tiltDegrees} select the legible rolling/toppled frame.
 */
public final class ConeSnapshot {

    private String id = "";
    private ConeState state = ConeState.UPRIGHT;
    private float x;
    private float y;
    private float height;
    private float headingDegrees;
    private float spinDegrees;
    private float tiltDegrees;

    public String id() {
        return id;
    }

    public ConeState state() {
        return state;
    }

    public float x() {
        return x;
    }

    public float y() {
        return y;
    }

    public float height() {
        return height;
    }

    public float headingDegrees() {
        return headingDegrees;
    }

    public float spinDegrees() {
        return spinDegrees;
    }

    public float tiltDegrees() {
        return tiltDegrees;
    }

    /** Copies one authoritative state; used when the session snapshots a fixed step. */
    public void capture(ConeBody body) {
        Objects.requireNonNull(body, "body");
        this.id = body.placement().id();
        this.state = body.state();
        this.x = body.x();
        this.y = body.y();
        this.height = body.height();
        this.headingDegrees = body.headingDegrees();
        this.spinDegrees = body.spinDegrees();
        this.tiltDegrees = body.tiltDegrees();
    }

    /** Interpolates previous/current fixed-step states without touching either one. */
    public void interpolate(ConeSnapshot previous, ConeSnapshot current, float alpha) {
        Objects.requireNonNull(previous, "previous");
        Objects.requireNonNull(current, "current");
        this.id = current.id;
        this.state = current.state;
        this.x = lerp(previous.x, current.x, alpha);
        this.y = lerp(previous.y, current.y, alpha);
        this.height = lerp(previous.height, current.height, alpha);
        this.headingDegrees = normalize(previous.headingDegrees
                + shortestArcDegrees(previous.headingDegrees, current.headingDegrees) * alpha);
        this.spinDegrees = previous.spinDegrees
                + shortestArcDegrees(previous.spinDegrees, current.spinDegrees) * alpha;
        this.tiltDegrees = lerp(previous.tiltDegrees, current.tiltDegrees, alpha);
    }

    private static float lerp(float a, float b, float alpha) {
        return a + (b - a) * alpha;
    }

    private static float shortestArcDegrees(float from, float to) {
        float delta = (to - from) % 360f;
        if (delta > 180f) {
            delta -= 360f;
        }
        if (delta <= -180f) {
            delta += 360f;
        }
        return delta;
    }

    private static float normalize(float degrees) {
        float value = degrees % 360f;
        return value < 0f ? value + 360f : value;
    }
}
