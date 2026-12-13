package com.davidpe.overdriverally.domain.track;

/**
 * Wrap-aware arc-length interval {@code [startProgress, endProgress)} on a closed track.
 *
 * <p>An interval whose start is greater than its end wraps across progress zero (the finish).
 * {@code start == end} is the empty interval. It is pure arc-length data with no track reference,
 * so the same value can delimit the reserved pit straight for sand and for the guard barrier.
 */
public record ProgressInterval(float startProgress, float endProgress, float length) {

    public ProgressInterval {
        if (!Float.isFinite(length) || length <= 0f) {
            throw new IllegalArgumentException("ProgressInterval length must be positive finite");
        }
        requireWrapped(startProgress, length, "startProgress");
        requireWrapped(endProgress, length, "endProgress");
    }

    /** Empty interval on a track of the given centreline length. */
    public static ProgressInterval empty(float length) {
        return new ProgressInterval(0f, 0f, length);
    }

    /** True if {@code start} is before {@code end} when walking forward (non-wrapping interval). */
    public boolean wraps() {
        return startProgress > endProgress;
    }

    /** Arc length covered by the interval; zero when empty. */
    public float span() {
        if (startProgress == endProgress) {
            return 0f;
        }
        float span = endProgress - startProgress;
        return span < 0f ? span + length : span;
    }

    /** True if the (wrapped) {@code progress} lies inside this interval. */
    public boolean contains(float progress) {
        if (startProgress == endProgress) {
            return false;
        }
        float wrapped = wrap(progress);
        return wraps()
                ? wrapped >= startProgress || wrapped < endProgress
                : wrapped >= startProgress && wrapped < endProgress;
    }

    /**
     * Arc distance from {@code progress} to the interval: zero inside, otherwise the shorter
     * circular distance to the nearer endpoint. Used as the ramp distance for smooth tapers at
     * both ends of an exclusion.
     */
    public float distanceOutside(float progress) {
        if (contains(progress)) {
            return 0f;
        }
        return Math.min(circularDistance(progress, startProgress),
                circularDistance(progress, endProgress));
    }

    private float circularDistance(float a, float b) {
        float distance = Math.abs(wrap(a) - wrap(b));
        return Math.min(distance, length - distance);
    }

    private float wrap(float progress) {
        if (!Float.isFinite(progress)) {
            throw new IllegalArgumentException("progress must be finite");
        }
        float wrapped = progress % length;
        return wrapped < 0f ? wrapped + length : wrapped;
    }

    private static void requireWrapped(float value, float length, String name) {
        if (!Float.isFinite(value) || value < 0f || value >= length) {
            throw new IllegalArgumentException(name + " must be in [0, length): " + value);
        }
    }
}
