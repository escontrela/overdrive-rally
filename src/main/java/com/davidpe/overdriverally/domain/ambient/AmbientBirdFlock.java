package com.davidpe.overdriverally.domain.ambient;

import java.util.Objects;

/**
 * Deterministic scheduler and state for the occasional ambient bird.
 *
 * <p><b>Policy.</b> At most one bird is active. The first flight starts after a short bounded delay
 * and every later flight waits for a bounded gap after the previous one ends, so bursts and groups
 * are impossible. The splitmix64 sequence is seeded only from {@link BirdConfig#seed()}; the same
 * configuration always yields the same launches regardless of frame rate because the session calls
 * {@link #step(float, float, float)} once per fixed 1/120 s step. The schedule is measured in
 * simulation time, so it does not depend on track length, progress or how far the focus travels.
 *
 * <p>The supplied focus is the live car position. It is refreshed on every step of an active
 * flight, which keeps the crossing anchored to the current follow-camera viewport instead of a
 * stale world point captured at launch.
 *
 * <p><b>Pause/reset.</b> The flock only advances when the session advances, so pause freezes the
 * flight exactly where it is and resume continues it. A real restart calls {@link #reset()}, which
 * discards any active flight and rewinds the deterministic schedule to the initial delay.
 *
 * <p>No collection, snapshot or random object is allocated per step: the flock keeps one flight and
 * one reusable {@link BirdSnapshot}.
 */
public final class AmbientBirdFlock {

    private final BirdConfig config;
    private final BirdFlight flight = new BirdFlight();
    private final BirdSnapshot snapshot = new BirdSnapshot();
    private long randomState;
    private float timer;
    private int launches;

    public AmbientBirdFlock(BirdConfig config) {
        this.config = Objects.requireNonNull(config, "config");
        reset();
    }

    /** Advances the schedule and the active flight by one fixed simulation step. */
    public void step(float dtSeconds, float focusX, float focusY) {
        if (!Float.isFinite(dtSeconds) || dtSeconds <= 0f) {
            return;
        }
        if (!config.enabled()) {
            flight.deactivate();
            snapshot.clear();
            return;
        }
        if (flight.active()) {
            flight.advance(dtSeconds, focusX, focusY);
            if (!flight.active()) {
                timer = nextIntervalSeconds();
            }
        } else {
            timer -= dtSeconds;
            if (timer <= 0f && Float.isFinite(focusX) && Float.isFinite(focusY)) {
                launch(focusX, focusY);
            }
        }
        refreshSnapshot();
    }

    /** Read-only view of the single bird; the same object is reused and never exposed mutably. */
    public BirdSnapshot snapshot() {
        return snapshot;
    }

    public boolean active() {
        return flight.active();
    }

    /** Number of launches since construction/reset; deterministic diagnostics for tests. */
    public int launches() {
        return launches;
    }

    public BirdConfig config() {
        return config;
    }

    /** Seconds left before the next launch while no bird is active, otherwise 0. */
    public float secondsUntilNextLaunch() {
        return flight.active() ? 0f : Math.max(0f, timer);
    }

    /** Discards the active flight and rewinds the deterministic schedule. */
    public void reset() {
        flight.deactivate();
        snapshot.clear();
        randomState = config.seed();
        timer = randomRange(config.firstDelayMinSeconds(), config.firstDelayMaxSeconds());
        launches = 0;
    }

    private void launch(float focusX, float focusY) {
        float directionDegrees = nextFloat() * 360f;
        float lateralOffset = (nextFloat() * 2f - 1f) * config.lateralSpread();
        float height = randomRange(config.minHeight(), config.maxHeight());
        float speed = randomRange(config.minSpeed(), config.maxSpeed());
        flight.launch(focusX, focusY, directionDegrees, lateralOffset, height, speed,
                config.flightDistance(), config.flapCyclesPerSecond(), config.bobAmplitude(),
                config.bobCyclesPerSecond());
        launches++;
    }

    private void refreshSnapshot() {
        flight.snapshot(snapshot);
    }

    private float nextIntervalSeconds() {
        return randomRange(config.intervalMinSeconds(), config.intervalMaxSeconds());
    }

    private float randomRange(float min, float max) {
        if (max <= min) {
            return min;
        }
        return min + nextFloat() * (max - min);
    }

    /** SplitMix64: tiny, allocation-free and stable across JVMs. */
    private float nextFloat() {
        randomState += 0x9E3779B97F4A7C15L;
        long value = randomState;
        value = (value ^ (value >>> 30)) * 0xBF58476D1CE4E5B9L;
        value = (value ^ (value >>> 27)) * 0x94D049BB133111EBL;
        value = value ^ (value >>> 31);
        return (value >>> 40) * 0x1.0p-24f;
    }
}
