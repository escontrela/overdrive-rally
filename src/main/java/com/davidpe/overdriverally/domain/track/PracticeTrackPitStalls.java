package com.davidpe.overdriverally.domain.track;

import java.util.List;
import java.util.Objects;

/** Two separated service stalls in the reserved pit apron of the active Practice Track. */
public final class PracticeTrackPitStalls {
    private PracticeTrackPitStalls() {}

    public static List<PitStall> create(PracticeTrack track, PitLaneLayout lane) {
        Objects.requireNonNull(track, "track");
        Objects.requireNonNull(lane, "lane");
        if (lane.track() != track) throw new IllegalArgumentException("lane must belong to track");
        if (lane.isEmpty()) return List.of();
        // The rival retains its established inner stall. The player has a second stall 400 units
        // farther along the apron and on its outer half, clear of the building row.
        List<PitStall> stalls = List.of(at(track, lane, "rival", 100f, -100f),
                at(track, lane, "player", 500f, 100f));
        for (PitStall stall : stalls) {
            if (!lane.isDrivable(stall.position().x(), stall.position().y())) {
                throw new IllegalStateException("Pit stall leaves the drivable apron: " + stall.id());
            }
            for (PitBuilding building : lane.buildings()) {
                if (building.pieces().get(0).contains(stall.position().x(), stall.position().y())) {
                    throw new IllegalStateException("Pit stall overlaps building: " + stall.id());
                }
            }
        }
        double separation = Math.hypot(stalls.get(0).position().x() - stalls.get(1).position().x(),
                stalls.get(0).position().y() - stalls.get(1).position().y());
        if (separation < 140f) throw new IllegalStateException("Pit stalls overlap");
        return stalls;
    }

    private static PitStall at(PracticeTrack track, PitLaneLayout lane, String id,
            float canonical, float lateralFromCentre) {
        int nearest = 0;
        float best = Float.MAX_VALUE;
        for (int i = 0; i < lane.sampleCount(); i++) {
            float error = Math.abs(lane.canonicalAtSample(i) - canonical);
            error = Math.min(error, track.centerlineLength() - error);
            if (error < best) { best = error; nearest = i; }
        }
        float tx = lane.tangentXAt(nearest), ty = lane.tangentYAt(nearest);
        return new PitStall(id, new TrackPoint(lane.centreXAt(nearest) - ty * lateralFromCentre,
                lane.centreYAt(nearest) + tx * lateralFromCentre),
                (float) Math.toDegrees(Math.atan2(tx, ty)));
    }
}
