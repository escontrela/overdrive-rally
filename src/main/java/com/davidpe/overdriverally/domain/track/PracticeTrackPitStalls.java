package com.davidpe.overdriverally.domain.track;

import java.util.List;
import java.util.Objects;

/** Two separated service stalls in the reserved pit apron of the active Practice Track. */
public final class PracticeTrackPitStalls {
    private static final float MIN_CREW_CLEARANCE = 220f;
    private PracticeTrackPitStalls() {}

    public static List<PitStall> create(PracticeTrack track, PitLaneLayout lane) {
        Objects.requireNonNull(track, "track");
        Objects.requireNonNull(lane, "lane");
        if (lane.track() != track) throw new IllegalArgumentException("lane must belong to track");
        if (lane.isEmpty()) return List.of();
        // Reuse the first and last existing garage aprons. The renderer and service session call
        // this same factory, so every painted active box is exactly its accepted footprint.
        List<PitStall> stalls = List.of(at(track, lane,
                        lane.buildings().get(lane.buildings().size() - 1), PitStall.Marking.RIVAL),
                at(track, lane, lane.buildings().get(0), PitStall.Marking.PLAYER));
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
        if (separation < MIN_CREW_CLEARANCE) {
            throw new IllegalStateException("Pit stalls leave insufficient crew clearance");
        }
        return stalls;
    }

    private static PitStall at(PracticeTrack track, PitLaneLayout lane, PitBuilding building,
            PitStall.Marking marking) {
        float heading = building.headingDegrees();
        float radians = (float) Math.toRadians(heading);
        float rightX = (float) Math.cos(radians), rightY = -(float) Math.sin(radians);
        TrackPoint mainCentre = track.pointAt(building.progress());
        float toMainX = mainCentre.x() - building.centerX();
        float toMainY = mainCentre.y() - building.centerY();
        float frontSign = toMainX * rightX + toMainY * rightY >= 0f ? 1f : -1f;
        float apronDepth = lane.config().laneOuterHalfWidth() - lane.config().laneInnerHalfWidth();
        float centreDepth = frontSign * (building.depthAcross() / 2f + apronDepth / 2f);
        TrackPoint centre = new TrackPoint(building.centerX() + rightX * centreDepth,
                building.centerY() + rightY * centreDepth);
        return new PitStall("PIT-STALL-" + marking, centre, heading, -frontSign,
                building.widthAlong() / 2f - 6f, apronDepth / 2f, marking);
    }
}
