package com.davidpe.overdriverally.domain.ambient;

/**
 * Immutable tuning for the occasional ambient bird.
 *
 * <p>The flock is presentation-only: it never collides, moves the car, advances timing or touches
 * the track. Every field is a plain value so a test, a capture harness or a future circuit can
 * change frequency, height, speed and animation without editing the renderer.
 *
 * <p>{@link #defaults()} keeps the bird ambient and occasional in a normal training session: the
 * first flight starts after 5–10 s of simulation and later flights are separated by an 18–30 s gap
 * measured after the previous flight ends. A flight crosses 850 world units at 280–340 units/s
 * through the live car/camera focus, so most of the crossing is inside the active viewport. Only
 * one bird exists at a time. {@link #disabled()} keeps the exact zero-cost baseline used by
 * gameplay regression tests.
 */
public record BirdConfig(
        boolean enabled,
        long seed,
        float firstDelayMinSeconds,
        float firstDelayMaxSeconds,
        float intervalMinSeconds,
        float intervalMaxSeconds,
        float minHeight,
        float maxHeight,
        float minSpeed,
        float maxSpeed,
        float flightDistance,
        float flapCyclesPerSecond,
        float lateralSpread,
        float bobAmplitude,
        float bobCyclesPerSecond) {

    public BirdConfig {
        if (!Float.isFinite(firstDelayMinSeconds) || firstDelayMinSeconds < 0f
                || !Float.isFinite(firstDelayMaxSeconds)
                || firstDelayMaxSeconds < firstDelayMinSeconds) {
            throw new IllegalArgumentException("Bird first-delay range must be finite and ordered");
        }
        if (!Float.isFinite(intervalMinSeconds) || intervalMinSeconds < 0f
                || !Float.isFinite(intervalMaxSeconds)
                || intervalMaxSeconds < intervalMinSeconds) {
            throw new IllegalArgumentException("Bird interval range must be finite and ordered");
        }
        if (!Float.isFinite(minHeight) || minHeight < 0f
                || !Float.isFinite(maxHeight) || maxHeight < minHeight) {
            throw new IllegalArgumentException("Bird height range must be finite and ordered");
        }
        if (!Float.isFinite(minSpeed) || minSpeed <= 0f
                || !Float.isFinite(maxSpeed) || maxSpeed < minSpeed) {
            throw new IllegalArgumentException("Bird speed range must be positive and ordered");
        }
        requirePositive(flightDistance, "flightDistance");
        requirePositive(flapCyclesPerSecond, "flapCyclesPerSecond");
        requireNonNegative(lateralSpread, "lateralSpread");
        requireNonNegative(bobAmplitude, "bobAmplitude");
        requireNonNegative(bobCyclesPerSecond, "bobCyclesPerSecond");
    }

    /** Production default: occasional enough not to distract, one at a time and above Astra. */
    public static BirdConfig defaults() {
        return new BirdConfig(
                true,
                0x0B1A5EEDL,
                5f, 10f,
                18f, 30f,
                140f, 180f,
                280f, 340f,
                850f,
                1.6f,
                120f,
                5f,
                0.45f);
    }

    /** Zero-cost baseline: the flock still exists but never launches. */
    public static BirdConfig disabled() {
        BirdConfig defaults = defaults();
        return new BirdConfig(false, defaults.seed(), defaults.firstDelayMinSeconds(),
                defaults.firstDelayMaxSeconds(), defaults.intervalMinSeconds(),
                defaults.intervalMaxSeconds(), defaults.minHeight(), defaults.maxHeight(),
                defaults.minSpeed(), defaults.maxSpeed(), defaults.flightDistance(),
                defaults.flapCyclesPerSecond(), defaults.lateralSpread(),
                defaults.bobAmplitude(), defaults.bobCyclesPerSecond());
    }

    private static void requirePositive(float value, String name) {
        if (!Float.isFinite(value) || value <= 0f) {
            throw new IllegalArgumentException(name + " must be finite and positive");
        }
    }

    private static void requireNonNegative(float value, String name) {
        if (!Float.isFinite(value) || value < 0f) {
            throw new IllegalArgumentException(name + " must be finite and non-negative");
        }
    }
}
