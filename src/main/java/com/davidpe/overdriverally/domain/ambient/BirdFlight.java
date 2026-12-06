package com.davidpe.overdriverally.domain.ambient;

/**
 * Mutable state of the single ambient flight. The flock fills it with deterministic parameters and
 * advances it once per fixed simulation step; it is never rendered directly.
 *
 * <p><b>Live viewport crossing.</b> The flight is a straight camera-relative crossing through a
 * focus that is refreshed with the current car position every fixed step (the follow camera keeps
 * that car inside its safe zone). It therefore crosses the active gameplay viewport even while the
 * camera travels; it is not frozen around the car position captured at launch. A bounded lateral
 * offset keeps the path from always bisecting the same pixel, and a small deterministic height bob
 * adds life without changing the ground shadow. The bird disappears when its configured crossing
 * distance is exhausted.
 */
public final class BirdFlight {

    private static final float TWO_PI = (float) (Math.PI * 2.0);

    private boolean active;
    private float elapsed;
    private float duration;
    private float focusX;
    private float focusY;
    private float directionX;
    private float directionY;
    private float rightX;
    private float rightY;
    private float halfDistance;
    private float lateralOffset;
    private float baseHeight;
    private float speed;
    private float headingDegrees;
    private float flapCyclesPerSecond;
    private float bobAmplitude;
    private float bobCyclesPerSecond;

    public boolean active() {
        return active;
    }

    public float x() {
        return focusX + directionX * alongDistance() + rightX * lateralOffset;
    }

    public float y() {
        return focusY + directionY * alongDistance() + rightY * lateralOffset;
    }

    private float alongDistance() {
        return -halfDistance + speed * elapsed;
    }

    /** Visual altitude including the gentle bob; the ground point stays at {@link #x()}/{@link #y()}. */
    public float visualHeight() {
        float bob = bobAmplitude * (float) Math.sin(TWO_PI * bobCyclesPerSecond * elapsed);
        return Math.max(0f, baseHeight + bob);
    }

    public float headingDegrees() {
        return headingDegrees;
    }

    public float elapsedSeconds() {
        return elapsed;
    }

    public float durationSeconds() {
        return duration;
    }

    /** Subtle perspective scale: higher flights read slightly larger, never dramatic. */
    public float scale() {
        return 1f + visualHeight() * 0.0005f;
    }

    public int wingFrame() {
        return BirdAnimation.wingFrame(elapsed, flapCyclesPerSecond);
    }

    public float wingPhase() {
        return BirdAnimation.wingPhase(elapsed, flapCyclesPerSecond);
    }

    void launch(float focusX, float focusY, float directionDegrees, float lateralOffset,
            float height, float speed, float flightDistance, float flapCyclesPerSecond,
            float bobAmplitude, float bobCyclesPerSecond) {
        if (!Float.isFinite(focusX) || !Float.isFinite(focusY) || !Float.isFinite(height)
                || !Float.isFinite(speed) || speed <= 0f || !Float.isFinite(flightDistance)
                || flightDistance <= 0f) {
            deactivate();
            return;
        }
        float radians = (float) Math.toRadians(directionDegrees);
        this.directionX = (float) Math.sin(radians);
        this.directionY = (float) Math.cos(radians);
        this.rightX = (float) Math.cos(radians);
        this.rightY = -(float) Math.sin(radians);
        this.focusX = focusX;
        this.focusY = focusY;
        this.halfDistance = flightDistance / 2f;
        this.lateralOffset = lateralOffset;
        this.baseHeight = height;
        this.speed = speed;
        this.duration = flightDistance / speed;
        this.headingDegrees = normalizeDegrees(directionDegrees);
        this.flapCyclesPerSecond = flapCyclesPerSecond;
        this.bobAmplitude = bobAmplitude;
        this.bobCyclesPerSecond = bobCyclesPerSecond;
        this.elapsed = 0f;
        this.active = true;
    }

    void advance(float dtSeconds, float focusX, float focusY) {
        if (!active || !Float.isFinite(dtSeconds) || dtSeconds <= 0f) {
            return;
        }
        if (Float.isFinite(focusX) && Float.isFinite(focusY)) {
            this.focusX = focusX;
            this.focusY = focusY;
        }
        elapsed += dtSeconds;
        if (elapsed >= duration) {
            elapsed = duration;
            active = false;
        }
    }

    void deactivate() {
        active = false;
        elapsed = 0f;
        duration = 0f;
        focusX = 0f;
        focusY = 0f;
        halfDistance = 0f;
        lateralOffset = 0f;
        baseHeight = 0f;
        speed = 0f;
        flapCyclesPerSecond = 0f;
        bobAmplitude = 0f;
        bobCyclesPerSecond = 0f;
    }

    void snapshot(BirdSnapshot out) {
        if (!active) {
            out.clear();
            return;
        }
        out.set(x(), y(), visualHeight(), headingDegrees, wingFrame(), wingPhase(), scale());
    }

    private static float normalizeDegrees(float degrees) {
        float wrapped = degrees % 360f;
        return wrapped < 0f ? wrapped + 360f : wrapped;
    }
}
