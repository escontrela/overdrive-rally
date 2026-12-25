package com.davidpe.overdriverally.domain.track;

import java.util.Objects;
import java.util.Optional;

/** Visual entry sign and its transverse limit line, both derived from the sampled pit lane.
 * This is a painted road marking, not an obstacle or a speed governor.
 */
public record PitLaneSpeedMarking(int limitKmh, TrackPoint signCenter, float radius,
        TrackPoint lineStart, TrackPoint lineEnd, TrackPoint tangent, float signArc, float lineArc) {
    private static final float CLEARANCE = 8f;
    private static final float LINE_HALF_THICKNESS = 3f;

    public static Optional<PitLaneSpeedMarking> plan(PitLaneLayout lane) {
        Objects.requireNonNull(lane);
        if (lane.isEmpty()) return Optional.empty();
        PracticeTrack track = lane.track();
        float separation = track.halfWidth() + TrackSurface.KERB_WIDTH + CLEARANCE;
        // First paint on the independent pit circulation strip, not at the shared fork.
        // Look only in the entry half, so a very short/unusable lane cannot get a sign at its exit.
        float entryEnd = lane.pitArcLength() * .45f;
        for (int i = 1; i < lane.sampleCount() - 1 && lane.arcAtSample(i) < entryEnd; i++) {
            if (Math.abs(lane.edgeLateralAtSample(i, true)) < separation) continue;
            float circulationWidth = Math.abs(lane.circulationLateralAtSample(i)
                    - lane.edgeLateralAtSample(i, true));
            float radius = Math.min(37f, circulationWidth * .19f);
            if (radius < 15f) continue;
            TrackPoint center = new TrackPoint(lane.centreXAt(i), lane.centreYAt(i));
            if (!circlePaved(lane, center, radius)) continue;
            float minimumLineArc = lane.arcAtSample(i) + radius + 32f;
            for (int j = i + 1; j < lane.sampleCount() - 1 && lane.arcAtSample(j) < entryEnd; j++) {
                if (lane.arcAtSample(j) < minimumLineArc
                        || Math.abs(lane.edgeLateralAtSample(j, true)) < separation) continue;
                float side = lane.config().sideSign();
                float near = lane.edgeLateralAtSample(j, true) + side * CLEARANCE;
                float far = lane.circulationLateralAtSample(j) - side * CLEARANCE;
                if ((far - near) * side <= 0f) continue;
                TrackPoint a = lateralPoint(lane, j, near);
                TrackPoint b = lateralPoint(lane, j, far);
                TrackPoint tangent = new TrackPoint(lane.tangentXAt(j), lane.tangentYAt(j));
                if (!linePaved(lane, a, b, tangent)) continue;
                return Optional.of(new PitLaneSpeedMarking(lane.config().speedLimitKmh(), center,
                        radius, a, b, tangent, lane.arcAtSample(i), lane.arcAtSample(j)));
            }
        }
        return Optional.empty();
    }

    private static TrackPoint lateralPoint(PitLaneLayout lane, int i, float lateral) {
        float offset = lateral - lane.centreLateralAtSample(i);
        return new TrackPoint(lane.centreXAt(i) - lane.tangentYAt(i) * offset,
                lane.centreYAt(i) + lane.tangentXAt(i) * offset);
    }

    private static boolean circlePaved(PitLaneLayout lane, TrackPoint center, float radius) {
        if (!paved(lane, center.x(), center.y())) return false;
        for (int i = 0; i < 32; i++) {
            double a = 2 * Math.PI * i / 32;
            if (!paved(lane, center.x() + radius * (float)Math.cos(a),
                    center.y() + radius * (float)Math.sin(a))) return false;
        }
        return true;
    }

    private static boolean linePaved(PitLaneLayout lane, TrackPoint a, TrackPoint b, TrackPoint t) {
        for (int i = 0; i <= 16; i++) {
            float x = a.x() + (b.x() - a.x()) * i / 16;
            float y = a.y() + (b.y() - a.y()) * i / 16;
            for (float depth : new float[]{-LINE_HALF_THICKNESS, LINE_HALF_THICKNESS}) {
                if (!paved(lane, x + depth*t.x(), y + depth*t.y())) return false;
            }
        }
        return true;
    }

    private static boolean paved(PitLaneLayout lane, float x, float y) {
        return lane.isDrivable(x,y) && Math.abs(lane.track().lateralDistanceAt(x,y))
                > lane.track().halfWidth() + TrackSurface.KERB_WIDTH;
    }
}
