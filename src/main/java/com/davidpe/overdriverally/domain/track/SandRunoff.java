package com.davidpe.overdriverally.domain.track;

import java.util.Objects;

/**
 * Pure, immutable sand runoff geometry derived from the authoritative {@link PracticeTrack}
 * (OVE-132/OVE-134). It stores, per side and per equally spaced arc-length sample, the absolute
 * lateral distance from the centreline to the outer sand edge; the inner edge is always the outer
 * kerb edge ({@link #innerLateral()}), so sand can never invade asphalt, white line or piano.
 *
 * <p>Classification is geometric, never colour based: {@link #isSand(float, float)} projects the
 * point onto the centreline and compares its lateral distance with the interpolated outer edge
 * on its side. A zero width sample means no sand there (reserved pit straight, an interference
 * clamp or a taper tip). The renderer builds its meshes from these same samples, and
 * {@code SurfaceSampler} reads {@link #isSand} for grip and resistance, so drawing and physics
 * share one boundary.
 */
public final class SandRunoff {

    private final PracticeTrack track;
    private final RunoffConfig config;
    private final float innerLateral;
    private final float[] outerLeft;
    private final float[] outerRight;
    private final float sampleStep;
    private final float maxOuterLateral;

    SandRunoff(PracticeTrack track, RunoffConfig config, float[] outerLeft, float[] outerRight) {
        this.track = Objects.requireNonNull(track, "track");
        this.config = Objects.requireNonNull(config, "config");
        Objects.requireNonNull(outerLeft, "outerLeft");
        Objects.requireNonNull(outerRight, "outerRight");
        if (outerLeft.length != outerRight.length || outerLeft.length < 3) {
            throw new IllegalArgumentException("sand sample arrays must match and hold >= 3 samples");
        }
        this.innerLateral = track.halfWidth() + TrackSurface.KERB_WIDTH;
        this.outerLeft = outerLeft.clone();
        this.outerRight = outerRight.clone();
        float maximum = innerLateral;
        for (int i = 0; i < outerLeft.length; i++) {
            requireOuter(this.outerLeft[i], i, "left");
            requireOuter(this.outerRight[i], i, "right");
            maximum = Math.max(maximum, Math.max(this.outerLeft[i], this.outerRight[i]));
        }
        this.maxOuterLateral = maximum;
        this.sampleStep = track.centerlineLength() / outerLeft.length;
    }

    /** Runoff with no sand anywhere, for circuits and tests that opt out of the surface. */
    public static SandRunoff empty(PracticeTrack track) {
        Objects.requireNonNull(track, "track");
        int count = Math.max(3, Math.round(track.centerlineLength()
                / RunoffConfig.DEFAULT.sampleStep()));
        float inner = track.halfWidth() + TrackSurface.KERB_WIDTH;
        float[] left = new float[count];
        float[] right = new float[count];
        java.util.Arrays.fill(left, inner);
        java.util.Arrays.fill(right, inner);
        return new SandRunoff(track, RunoffConfig.DEFAULT, left, right);
    }

    public PracticeTrack track() {
        return track;
    }

    public RunoffConfig config() {
        return config;
    }

    /** Absolute lateral distance of the inner sand edge: the outer kerb edge, both sides. */
    public float innerLateral() {
        return innerLateral;
    }

    /** Number of equally spaced arc-length samples per side. */
    public int sampleCount() {
        return outerLeft.length;
    }

    /** Actual sample spacing: centreline length divided by {@link #sampleCount()}. */
    public float sampleStep() {
        return sampleStep;
    }

    /** Arc progress of sample {@code index} (index 0 is the finish line). */
    public float sampleProgress(int index) {
        if (index < 0 || index >= sampleCount()) {
            throw new IndexOutOfBoundsException("sand sample index: " + index);
        }
        return index * sampleStep;
    }

    /** Stored absolute outer lateral at a sample, without interpolation. */
    public float outerLateralAtSample(int index, TrackSide side) {
        Objects.requireNonNull(side, "side");
        if (index < 0 || index >= sampleCount()) {
            throw new IndexOutOfBoundsException("sand sample index: " + index);
        }
        return side == TrackSide.LEFT_OF_TRAVEL ? outerLeft[index] : outerRight[index];
    }

    /**
     * Interpolated absolute outer lateral (from the centreline) at {@code progress} on
     * {@code side}; circular interpolation includes the finish seam.
     */
    public float outerLateralAt(float progress, TrackSide side) {
        Objects.requireNonNull(side, "side");
        if (!Float.isFinite(progress)) {
            throw new IllegalArgumentException("progress must be finite");
        }
        float length = track.centerlineLength();
        float wrapped = progress % length;
        if (wrapped < 0f) {
            wrapped += length;
        }
        float position = wrapped / sampleStep;
        int lower = (int) Math.floor(position);
        float fraction = position - lower;
        int count = sampleCount();
        int next = (lower + 1) % count;
        float from = outerLateralAtSample(lower % count, side);
        float to = outerLateralAtSample(next, side);
        return from + (to - from) * fraction;
    }

    /** Sand width beyond the kerb at {@code progress} on {@code side}; zero when absent. */
    public float widthBeyondKerbAt(float progress, TrackSide side) {
        return Math.max(0f, outerLateralAt(progress, side) - innerLateral);
    }

    /** True where sand is present at {@code progress} on {@code side}. */
    public boolean presentAt(float progress, TrackSide side) {
        return widthBeyondKerbAt(progress, side) > 0f;
    }

    /**
     * True if the world point lies in a sand band: beyond the kerb on its nearest centreline
     * arm and inside that arm's interpolated outer edge. Points on a neighbouring arm are
     * classified against that arm, so a band can never leak across the infield.
     */
    public boolean isSand(float x, float y) {
        if (!Float.isFinite(x) || !Float.isFinite(y)) {
            throw new IllegalArgumentException("sand coordinates must be finite");
        }
        // Street circuits have no loose runoff. Avoid the unnecessary route projection entirely.
        if (maxOuterLateral <= innerLateral) return false;
        float lateral = track.lateralDistanceAt(x, y);
        float absolute = Math.abs(lateral);
        if (absolute <= innerLateral || absolute > maxOuterLateral) {
            return false;
        }
        float progress = track.progressAt(x, y);
        TrackSide side = lateral >= 0f ? TrackSide.LEFT_OF_TRAVEL : TrackSide.RIGHT_OF_TRAVEL;
        return absolute <= outerLateralAt(progress, side);
    }

    private void requireOuter(float value, int index, String sideName) {
        if (!Float.isFinite(value) || value < innerLateral) {
            throw new IllegalArgumentException("sand outer lateral (" + sideName + " sample "
                    + index + ") must be finite and >= the kerb edge: " + value);
        }
    }
}
