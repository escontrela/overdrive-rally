package com.davidpe.overdriverally.domain.track;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Pure selector of minor curves from the authoritative centerline. It measures signed heading
 * change over a short arc window, derives an approximate radius and returns local minima ordered
 * from tightest to widest. No Monza progress value, screen coordinate or rendered pixel is used:
 * any {@link PracticeTrack} can be scanned.
 */
public final class ConeCurveSelector {

    /** Arc window on each side of a sample used to estimate heading change, world units. */
    static final float SAMPLE_HALF_WINDOW = 30f;
    /** Arc spacing of the curvature scan, world units. */
    static final float SCAN_STEP = 20f;
    /** Curves below this radius are treated as the sharpest chicanes, still valid candidates. */
    static final float MIN_RADIUS = 250f;
    /** Wider bends are not considered "minor" for cone placement. */
    static final float MAX_RADIUS = 1_150f;
    /** Minimum progress distance between two selected groups on the same route, world units. */
    static final float MIN_GROUP_SEPARATION = 2_000f;
    static final int MAX_GROUPS = 3;

    private ConeCurveSelector() {
    }

    /** One local curvature minimum with its outer side and driving heading. */
    public record MinorCurve(float progress, float radius, float outsideSign,
            float headingDegrees) {

        public MinorCurve {
            if (!Float.isFinite(progress) || !Float.isFinite(radius)
                    || !Float.isFinite(outsideSign) || !Float.isFinite(headingDegrees)) {
                throw new IllegalArgumentException("MinorCurve values must be finite");
            }
            if (radius <= 0f) {
                throw new IllegalArgumentException("MinorCurve radius must be positive");
            }
            if (outsideSign != 1f && outsideSign != -1f) {
                throw new IllegalArgumentException("MinorCurve outsideSign must be +1 or -1");
            }
        }
    }

    /** All detected local minima, tightest first, without separation filtering. */
    public static List<MinorCurve> candidates(PracticeTrack track) {
        Objects.requireNonNull(track, "track");
        List<MinorCurve> candidates = scan(track);
        candidates.sort(Comparator
                .comparingDouble(MinorCurve::radius)
                .thenComparingDouble(MinorCurve::progress));
        return List.copyOf(candidates);
    }

    /** Selects up to {@link #MAX_GROUPS} separated minor curves, tightest first. */
    public static List<MinorCurve> select(PracticeTrack track) {
        Objects.requireNonNull(track, "track");
        List<MinorCurve> candidates = candidates(track);
        List<MinorCurve> selected = new ArrayList<>(MAX_GROUPS);
        for (MinorCurve candidate : candidates) {
            boolean separated = true;
            for (MinorCurve chosen : selected) {
                float distance = Math.abs(wrapDelta(candidate.progress() - chosen.progress(),
                        track.centerlineLength()));
                distance = Math.min(distance, track.centerlineLength() - distance);
                if (distance < MIN_GROUP_SEPARATION) {
                    separated = false;
                    break;
                }
            }
            if (separated) {
                selected.add(candidate);
                if (selected.size() == MAX_GROUPS) {
                    break;
                }
            }
        }
        return List.copyOf(selected);
    }

    private static List<MinorCurve> scan(PracticeTrack track) {
        int count = Math.max(8,
                (int) Math.ceil(track.centerlineLength() / SCAN_STEP));
        float[] radii = new float[count];
        float[] signs = new float[count];
        float[] headings = new float[count];
        for (int index = 0; index < count; index++) {
            float progress = track.centerlineLength() * index / count;
            TrackPoint before = track.tangentAt(wrap(progress - SAMPLE_HALF_WINDOW,
                    track.centerlineLength()));
            TrackPoint after = track.tangentAt(wrap(progress + SAMPLE_HALF_WINDOW,
                    track.centerlineLength()));
            float beforeHeading = headingDegrees(before);
            float afterHeading = headingDegrees(after);
            float delta = shortestArcDegrees(beforeHeading, afterHeading);
            float arc = 2f * SAMPLE_HALF_WINDOW;
            float curvature = (float) Math.abs(Math.toRadians(delta)) / arc;
            radii[index] = curvature < 1e-8f ? Float.POSITIVE_INFINITY : 1f / curvature;
            signs[index] = delta >= 0f ? 1f : -1f;
            headings[index] = headingDegrees(track.tangentAt(progress));
        }

        List<MinorCurve> minima = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            float radius = radii[index];
            if (!Float.isFinite(radius) || radius < MIN_RADIUS || radius > MAX_RADIUS) {
                continue;
            }
            float previous = radii[(index + count - 1) % count];
            float next = radii[(index + 1) % count];
            if (radius <= previous && radius <= next) {
                float progress = track.centerlineLength() * index / count;
                minima.add(new MinorCurve(progress, radius, signs[index], headings[index]));
            }
        }
        return minima;
    }

    private static float headingDegrees(TrackPoint tangent) {
        float degrees = (float) Math.toDegrees(Math.atan2(tangent.x(), tangent.y()));
        degrees %= 360f;
        return degrees < 0f ? degrees + 360f : degrees;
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

    private static float wrap(float progress, float length) {
        float wrapped = progress % length;
        return wrapped < 0f ? wrapped + length : wrapped;
    }

    private static float wrapDelta(float delta, float length) {
        float wrapped = delta % length;
        return wrapped < 0f ? wrapped + length : wrapped;
    }
}
