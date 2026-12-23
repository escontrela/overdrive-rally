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
    private static final float STALL_RADIUS = 130f;
    private static final float RESET_RADIUS = 100f;

    private final String vehicleId;
    private final PitStall stall;
    private State state = State.WAITING;
    private double phaseSeconds;
    private double serviceElapsed;

    public PitServiceSession(String vehicleId, PitStall stall) {
        if (vehicleId == null || vehicleId.isBlank()) throw new IllegalArgumentException("vehicleId must not be blank");
        this.vehicleId = vehicleId;
        this.stall = Objects.requireNonNull(stall, "stall");
    }

    /** Advances solely by simulated time and the car's resolved physical pose/velocity. */
    public void step(float dt, float x, float y, float speed, boolean mayStart) {
        if (!Float.isFinite(dt) || dt <= 0f) throw new IllegalArgumentException("dt must be positive and finite");
        if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(speed)) {
            throw new IllegalArgumentException("pose and speed must be finite");
        }
        if (state == State.WAITING) {
            if (mayStart && speed <= STOP_SPEED && distance(x, y) <= STALL_RADIUS) {
                state = State.APPROACHING;
                phaseSeconds = 0f;
            }
            return;
        }
        if (state == State.RELEASED) {
            if (distance(x, y) > RESET_RADIUS) resetForNextVisit();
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

    public String vehicleId() { return vehicleId; }
    public PitStall stall() { return stall; }
    public float distanceToStall(float x, float y) { return distance(x, y); }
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
    private static float clamp(float x) { return Math.max(0f, Math.min(1f, x)); }
}
