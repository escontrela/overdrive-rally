package com.davidpe.overdriverally.domain.track;

import java.util.Objects;

/**
 * Immutable start/finish line ("salida/meta"). The line is a straight segment from
 * {@link #start()} to {@link #end()}; {@link #crossingDirection()} is a unit vector giving the
 * intended crossing direction ({@code +Y} for Stage 1: the car crosses travelling north, so it
 * starts behind the line). No crossing validation is performed here.
 *
 * <p>For Stage 1 the line spans the full track width across the right straight at {@code y = 0}:
 * endpoints {@code (innerRadius, 0)} and {@code (outerRadius, 0)}, center {@code (radius, 0)}.
 * The visual depth/height of the line belongs to the renderer, not to this domain geometry.
 */
public record FinishLine(TrackPoint start, TrackPoint end, TrackPoint crossingDirection) {
    /** Unit crossing direction toward {@code +Y}. */
    public static final TrackPoint CROSSING_TOWARD_POSITIVE_Y = new TrackPoint(0f, 1f);

    public FinishLine {
        Objects.requireNonNull(start, "start");
        Objects.requireNonNull(end, "end");
        Objects.requireNonNull(crossingDirection, "crossingDirection");
        if (start.equals(end)) {
            throw new IllegalArgumentException("Finish line requires distinct endpoints");
        }
        if (crossingDirection.x() == 0f && crossingDirection.y() == 0f) {
            throw new IllegalArgumentException("Crossing direction must be non-zero");
        }
    }

    /** Midpoint of the line. */
    public TrackPoint center() {
        return new TrackPoint((start.x() + end.x()) / 2f, (start.y() + end.y()) / 2f);
    }

    /** Length of the line. */
    public float length() {
        return (float) Math.hypot(end.x() - start.x(), end.y() - start.y());
    }

    /**
     * Finish line across the full track width on the right straight ({@code x = +radius},
     * {@code y = 0}), crossing toward {@code +Y}. Endpoints and span are derived from
     * {@code track}; nothing is duplicated.
     */
    public static FinishLine acrossRightStraight(OvalTrack track) {
        Objects.requireNonNull(track, "track");
        return new FinishLine(
                new TrackPoint(track.innerRadius(), 0f),
                new TrackPoint(track.outerRadius(), 0f),
                CROSSING_TOWARD_POSITIVE_Y);
    }
}
