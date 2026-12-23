package com.davidpe.overdriverally.application;

import com.davidpe.overdriverally.domain.track.PitStall;
import java.util.Objects;

/** Fixed-step pit crew process for one vehicle in one physical service stall. */
public final class PitServiceSession {
    public enum State { WAITING, APPROACHING, SERVICE, RETIRING, RELEASED }
    public static final float SERVICE_SECONDS = 30f;
    private static final float APPROACH_SECONDS = 1f;
    private static final float RETIRE_SECONDS = 1f;
    private static final float STOP_SPEED = 2f;
    // Astra's visible footprint is 34 x 64 world units. Require its oriented footprint, not just
    // its centre, to fit inside a compact service rectangle cut from the larger painted apron.
    private static final float VEHICLE_HALF_LENGTH = 32f;
    private static final float VEHICLE_HALF_WIDTH = 17f;
    private static final float PARK_HALF_LENGTH = 70f;
    private static final float PARK_HALF_WIDTH = 55f;
    private static final float ABANDON_HALF_LENGTH = 95f;
    private static final float ABANDON_HALF_WIDTH = 74f;

    private final PitStall stall;
    private final float forwardX, forwardY, rightX, rightY;
    private State state = State.WAITING;
    private double phaseSeconds;
    private double serviceElapsed;

    public PitServiceSession(PitStall stall) {
        this.stall = Objects.requireNonNull(stall, "stall");
        float heading = (float) Math.toRadians(stall.headingDegrees());
        forwardX = (float) Math.sin(heading);
        forwardY = (float) Math.cos(heading);
        rightX = forwardY;
        rightY = -forwardX;
    }

    /** Advances solely by simulated time and the car's resolved physical pose/velocity. */
    public void step(float dt, float x, float y, float headingDegrees, float speed, boolean mayStart) {
        if (!Float.isFinite(dt) || dt <= 0f) throw new IllegalArgumentException("dt must be positive and finite");
        if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(headingDegrees)
                || !Float.isFinite(speed)) {
            throw new IllegalArgumentException("pose and speed must be finite");
        }
        if (state == State.WAITING) {
            if (mayStart && speed <= STOP_SPEED && isParkedInBay(x, y, headingDegrees)) {
                state = State.APPROACHING;
                phaseSeconds = 0f;
            }
            return;
        }
        if (state == State.RELEASED) {
            if (hasAbandonedBay(x, y)) resetForNextVisit();
            return;
        }
        phaseSeconds += dt;
        switch (state) {
            case APPROACHING -> {
                if (phaseSeconds + 1e-6f >= APPROACH_SECONDS) {
                    state = State.SERVICE;
                    phaseSeconds = 0f;
                    serviceElapsed = 0f;
                }
            }
            case SERVICE -> {
                    serviceElapsed = Math.min(SERVICE_SECONDS, serviceElapsed + dt);
                if (serviceElapsed + 1e-9 >= SERVICE_SECONDS) {
                    serviceElapsed = SERVICE_SECONDS;
                    state = State.RETIRING;
                    phaseSeconds = 0f;
                }
            }
            case RETIRING -> {
                if (phaseSeconds + 1e-6f >= RETIRE_SECONDS) {
                    state = State.RELEASED;
                    phaseSeconds = RETIRE_SECONDS;
                }
            }
            default -> { }
        }
    }

    public void reset() {
        state = State.WAITING;
        phaseSeconds = 0f;
        serviceElapsed = 0f;
    }

    public PitStall stall() { return stall; }
    public float distanceToStall(float x, float y) { return distance(x, y); }
    public boolean isParkedInBay(float x, float y, float headingDegrees) {
        float dx = x - stall.position().x(), dy = y - stall.position().y();
        float along = dx * forwardX + dy * forwardY;
        float across = dx * rightX + dy * rightY;
        float angle = (float) Math.toRadians(angularDifference(headingDegrees, stall.headingDegrees()));
        float halfAlong = VEHICLE_HALF_LENGTH * Math.abs((float) Math.cos(angle))
                + VEHICLE_HALF_WIDTH * Math.abs((float) Math.sin(angle));
        float halfAcross = VEHICLE_HALF_LENGTH * Math.abs((float) Math.sin(angle))
                + VEHICLE_HALF_WIDTH * Math.abs((float) Math.cos(angle));
        return Math.abs(along) + halfAlong <= PARK_HALF_LENGTH
                && Math.abs(across) + halfAcross <= PARK_HALF_WIDTH;
    }
    public boolean hasAbandonedBay(float x, float y) {
        float dx = x - stall.position().x(), dy = y - stall.position().y();
        float along = dx * forwardX + dy * forwardY;
        float across = dx * rightX + dy * rightY;
        return Math.abs(along) > ABANDON_HALF_LENGTH || Math.abs(across) > ABANDON_HALF_WIDTH;
    }
    public State state() { return state; }
    public float serviceElapsedSeconds() { return (float) serviceElapsed; }
    public boolean blocksDeparture() {
        return state == State.APPROACHING || state == State.SERVICE || state == State.RETIRING;
    }
    public float phaseProgress() {
        return switch (state) {
            case APPROACHING -> clamp((float) (phaseSeconds / APPROACH_SECONDS));
            case SERVICE -> clamp((float) (serviceElapsed / SERVICE_SECONDS));
            case RETIRING -> clamp((float) (phaseSeconds / RETIRE_SECONDS));
            default -> 0f;
        };
    }

    private void resetForNextVisit() {
        state = State.WAITING;
        phaseSeconds = 0f;
        serviceElapsed = 0f;
    }
    private float distance(float x, float y) {
        return (float) Math.hypot(x - stall.position().x(), y - stall.position().y());
    }
    private static float angularDifference(float a, float b) {
        float difference = (a - b) % 360f;
        if (difference < -180f) difference += 360f;
        if (difference > 180f) difference -= 360f;
        return Math.abs(difference);
    }
    private static float clamp(float x) { return Math.max(0f, Math.min(1f, x)); }
}
