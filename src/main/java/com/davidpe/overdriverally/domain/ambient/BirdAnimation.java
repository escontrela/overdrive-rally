package com.davidpe.overdriverally.domain.ambient;

/**
 * Deterministic wing animation math shared by the flight simulation and the renderer.
 *
 * <p>Four original poses are enough to read a full flap at gameplay size: fully extended, mid
 * down-stroke, folded and mid up-stroke. The frame is derived only from simulation time and the
 * configured flap rate, so pause freezes the pose and resuming continues it without randomness.
 */
public final class BirdAnimation {

    /** Number of wing poses in the original atlas. */
    public static final int WING_POSES = 4;

    private BirdAnimation() {
    }

    /** Normalized phase in {@code [0, 1)} for an elapsed simulation time. */
    public static float wingPhase(float elapsedSeconds, float cyclesPerSecond) {
        if (!Float.isFinite(elapsedSeconds) || elapsedSeconds <= 0f
                || !Float.isFinite(cyclesPerSecond) || cyclesPerSecond <= 0f) {
            return 0f;
        }
        float phase = (elapsedSeconds * cyclesPerSecond) % 1f;
        return phase < 0f ? phase + 1f : phase;
    }

    /** Pose index in {@code [0, WING_POSES)}; safe for zero/negative time. */
    public static int wingFrame(float elapsedSeconds, float cyclesPerSecond) {
        float phase = wingPhase(elapsedSeconds, cyclesPerSecond);
        int frame = (int) (phase * WING_POSES);
        return Math.max(0, Math.min(WING_POSES - 1, frame));
    }
}
