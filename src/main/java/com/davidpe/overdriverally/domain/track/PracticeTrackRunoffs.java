package com.davidpe.overdriverally.domain.track;

import java.util.List;
import java.util.Objects;

/**
 * Active Practice Track runoff configuration (OVE-132): derives the reserved pit straight from
 * the finish-line straight itself and plans sand plus guard barrier with the default tuning.
 *
 * <p>The reserved interval is the whole straight containing the finish line: starting at arc
 * progress 0 it walks forward and backward along the centreline while the heading stays within
 * {@link #PIT_STRAIGHT_MAX_DEVIATION_DEGREES} of the finish tangent. Both sides of that interval
 * are excluded from sand and barrier (the future boxes corridor); sand tapers back in smoothly
 * outside both ends through {@link RunoffConfig#pitTransitionLength()}. The derivation is a pure
 * function of the authoritative centreline, so the documented interval follows the route instead
 * of hard-coding Monza progress literals in the generic planner.
 */
public final class PracticeTrackRunoffs {

    /** Heading deviation from the finish tangent that still counts as "the finish straight". */
    public static final float PIT_STRAIGHT_MAX_DEVIATION_DEGREES = 6f;

    /** Arc step of the straightness walk, world units. */
    public static final float PIT_STRAIGHT_SCAN_STEP = 20f;

    private PracticeTrackRunoffs() {
    }

    /** Builds the validated sand runoff and guard barrier of the active Practice Track. */
    public static RunoffLayout create(PracticeTrack track, List<? extends Grandstand> grandstands,
            List<ConePlacement> cones, List<BrakingPanel> panels) {
        Objects.requireNonNull(track, "track");
        return RunoffPlanner.plan(track, grandstands, cones, panels,
                metaStraightInterval(track), RunoffConfig.DEFAULT);
    }

    /**
     * The finish straight as a wrap-aware interval: progress 0 (the finish) lies strictly
     * inside, and each end is the first centreline point whose heading has turned more than
     * {@link #PIT_STRAIGHT_MAX_DEVIATION_DEGREES} away from the finish tangent.
     */
    public static ProgressInterval metaStraightInterval(PracticeTrack track) {
        Objects.requireNonNull(track, "track");
        float length = track.centerlineLength();
        TrackPoint finishTangent = track.tangentAt(0f);
        float forward = walkStraight(track, finishTangent, 1f);
        float backward = walkStraight(track, finishTangent, -1f);
        if (forward + backward >= length * 0.9f) {
            throw new IllegalStateException("finish straight spans nearly the whole circuit");
        }
        float start = -backward % length;
        if (start < 0f) {
            start += length;
        }
        return new ProgressInterval(start, forward, length);
    }

    /** Distance from progress 0 in {@code direction} until the heading leaves the straight. */
    private static float walkStraight(PracticeTrack track, TrackPoint finishTangent,
            float direction) {
        float length = track.centerlineLength();
        float travelled = 0f;
        while (travelled < length * 0.45f) {
            float next = travelled + PIT_STRAIGHT_SCAN_STEP;
            TrackPoint tangent = track.tangentAt(wrap(direction * next, length));
            float deviation = Math.abs(shortestArcDegrees(
                    headingDegrees(tangent) - headingDegrees(finishTangent)));
            if (deviation > PIT_STRAIGHT_MAX_DEVIATION_DEGREES) {
                return travelled;
            }
            travelled = next;
        }
        return travelled;
    }

    private static float wrap(float progress, float length) {
        float wrapped = progress % length;
        return wrapped < 0f ? wrapped + length : wrapped;
    }

    private static float headingDegrees(TrackPoint tangent) {
        float degrees = (float) Math.toDegrees(Math.atan2(tangent.x(), tangent.y()));
        degrees %= 360f;
        return degrees < 0f ? degrees + 360f : degrees;
    }

    private static float shortestArcDegrees(float degrees) {
        float value = degrees % 360f;
        if (value > 180f) {
            value -= 360f;
        }
        if (value <= -180f) {
            value += 360f;
        }
        return value;
    }
}
