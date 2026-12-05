package com.davidpe.overdriverally.domain.track;

import java.util.Objects;

/**
 * Immutable start/finish line ("salida/meta"). The line is a straight segment from
 * {@link #start()} to {@link #end()}; {@link #crossingDirection()} is the unit driving direction
 * at the line. No crossing validation is performed here.
 *
 * <p>For the Practice Track the line spans the full asphalt width across the track at the
 * arc-length origin (the meta): endpoints {@code (1080, -1640)} and {@code (1080, -1480)}, center
 * {@code (1080, -1560)}, crossing toward the west {@code (-1, 0)}. The visual depth of the line
 * belongs to the renderer, not to this domain geometry.
 */
public record FinishLine(TrackPoint start, TrackPoint end, TrackPoint crossingDirection) {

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
     * Finish line across the full asphalt width at {@code progress} on {@code track}, crossing in
     * the driving direction. Endpoints are the centerline point displaced by {@code ±halfWidth}
     * along the left normal; nothing is duplicated.
     */
    public static FinishLine acrossTrack(PracticeTrack track, float progress) {
        Objects.requireNonNull(track, "track");
        TrackPoint center = track.pointAt(progress);
        TrackPoint tangent = track.tangentAt(progress);
        float offsetX = -tangent.y() * track.halfWidth();
        float offsetY = tangent.x() * track.halfWidth();
        return new FinishLine(
                new TrackPoint(center.x() + offsetX, center.y() + offsetY),
                new TrackPoint(center.x() - offsetX, center.y() - offsetY),
                tangent);
    }
}
