package com.davidpe.overdriverally.domain.track;

import com.davidpe.overdriverally.domain.collision.Vec2;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Active Practice Track pit-lane configuration (OVE-139/OVE-140 plan, OVE-142 model): the
 * generic {@link PitLaneLayout} anchored on the reserved finish straight of {@link PracticeTrack}.
 *
 * <p>Driving order (west along the bottom straight, wrap across the finish at progress 0):
 * {@code CP-S09-EXIT} at 36530 is crossed on the main track, the lane forks at {@link
 * #FORK_PROGRESS} (37600), reaches full infield offset (lateral −330) at {@link
 * #FULL_FROM_PROGRESS} (38500), carries the finish inside the lane, holds offset until {@link
 * #FULL_TO_PROGRESS} (600) and merges back at {@link #MERGE_PROGRESS} (1500) — 559 units before
 * the first S01 braking panel at 2059, so signage is untouched. The six building modules line the
 * far side of the apron from canonical {@link #BUILDING_ROW_START_PROGRESS} (39600); separation
 * blocks wall off the strip between the tracks only along the full-offset stretch, leaving both
 * ramps open. The exterior S00 grandstands, the spawn (39960, on the main centreline at full
 * offset beside the lane) and every existing surface keep their geometry: the lane lives entirely
 * inside the corridor OVE-132 already reserved (no sand, no barrier on either side).
 */
public final class PracticeTrackPitLane {

    /** Canonical progress where the lane forks from the main centreline. */
    public static final float FORK_PROGRESS = 37600f;
    /** Canonical progress from which the lane runs at full offset. */
    public static final float FULL_FROM_PROGRESS = 38500f;
    /** Canonical progress until which the lane runs at full offset. */
    public static final float FULL_TO_PROGRESS = 600f;
    /** Canonical progress where the lane merges back into the main centreline. */
    public static final float MERGE_PROGRESS = 1500f;
    /** Canonical progress of the first building module's near edge (row start, wrap-aware). */
    public static final float BUILDING_ROW_START_PROGRESS = 39100f;
    /** Colour-slot cycle length handed to the renderer (domain stores only the slot index). */
    public static final int COLOUR_SLOTS = 4;

    /** Longitudinal margin kept between the first/last separation block and each ramp. */
    private static final float BLOCK_RAMP_MARGIN = 100f;
    /** Minimum clear gap demanded between building footprints and the main asphalt/kerb. */
    private static final float BUILDING_TRACK_CLEARANCE = 30f;

    private PracticeTrackPitLane() {
    }

    /** Circuit-owned canonical anchors, independent of geometry generation. */
    public record Anchors(float fork, float fullFrom, float fullTo, float merge, float buildingRowStart) {}

    /** Builds the validated pit-lane layout of the active Practice Track. */
    public static PitLaneLayout create(PracticeTrack track) {
        return create(track, PitLaneConfig.defaults(), new Anchors(FORK_PROGRESS, FULL_FROM_PROGRESS,
                FULL_TO_PROGRESS, MERGE_PROGRESS, BUILDING_ROW_START_PROGRESS));
    }

    public static PitLaneLayout create(PracticeTrack track, PitLaneConfig config, Anchors anchors) {
        Objects.requireNonNull(track, "track");
        Objects.requireNonNull(config, "config");
        Objects.requireNonNull(anchors, "anchors");
        float length = track.centerlineLength();
        ProgressInterval reserved = PracticeTrackRunoffs.metaStraightInterval(track);
        for (float anchor : new float[] {anchors.fork(), anchors.fullFrom(), anchors.fullTo(),
                anchors.merge(), anchors.buildingRowStart()}) {
            if (!reserved.contains(anchor)) {
                throw new IllegalStateException(
                        "pit anchor " + anchor + " leaves the reserved finish straight");
            }
        }
        List<PitBuilding> buildings = buildings(track, config, length, anchors);
        List<PitSeparationBlock> blocks = separationBlocks(track, config, length, anchors);
        PitLaneLayout layout = PitLaneLayout.of(track, config, anchors.fork(), anchors.fullFrom(),
                anchors.fullTo(), anchors.merge(), buildings, blocks);
        validate(track, layout);
        return layout;
    }

    private static List<PitBuilding> buildings(PracticeTrack track, PitLaneConfig config,
            float length, Anchors anchors) {
        float side = config.sideSign();
        float outerEdge = config.laneCentreLateral() + side * config.laneOuterHalfWidth();
        float centreLateral = outerEdge + side * config.buildingDepthAcross() / 2f;
        List<PitBuilding> buildings = new ArrayList<>(config.buildingCount());
        for (int index = 0; index < config.buildingCount(); index++) {
            float centreProgress = wrap(anchors.buildingRowStart()
                    + index * config.buildingPitch() + config.buildingWidthAlong() / 2f, length);
            TrackPoint centre = track.pointAt(centreProgress);
            TrackPoint tangent = track.tangentAt(centreProgress);
            float leftX = -tangent.y();
            float leftY = tangent.x();
            float x = centre.x() + leftX * centreLateral;
            float y = centre.y() + leftY * centreLateral;
            buildings.add(new PitBuilding("PIT-GARAGE-" + (index + 1), index,
                    index % COLOUR_SLOTS, centreProgress, centreLateral, x, y,
                    TrackDefinition.headingDegrees(tangent), config.buildingWidthAlong(),
                    config.buildingDepthAcross()));
        }
        return buildings;
    }

    private static List<PitSeparationBlock> separationBlocks(PracticeTrack track,
            PitLaneConfig config, float length, Anchors anchors) {
        List<PitSeparationBlock> blocks = new ArrayList<>();
        float from = forwardDistance(anchors.fork(), anchors.fullFrom(), length)
                + BLOCK_RAMP_MARGIN;
        float to = forwardDistance(anchors.fork(), anchors.fullTo(), length)
                - BLOCK_RAMP_MARGIN;
        int index = 0;
        for (float along = from; along <= to; along += config.separationBlockPitch()) {
            float progress = wrap(anchors.fork() + along, length);
            TrackPoint centre = track.pointAt(progress);
            TrackPoint tangent = track.tangentAt(progress);
            float leftX = -tangent.y();
            float leftY = tangent.x();
            float x = centre.x() + leftX * config.separationLateral();
            float y = centre.y() + leftY * config.separationLateral();
            blocks.add(new PitSeparationBlock("PIT-SEP-" + (index + 1), progress,
                    config.separationLateral(), x, y,
                    TrackDefinition.headingDegrees(tangent),
                    config.separationBlockLengthAlong(), config.separationBlockThicknessAcross()));
            index++;
        }
        return blocks;
    }

    /**
     * Fails fast if any module or block footprint touches the main asphalt/kerb band or another
     * arm of the circuit, or if a building centre lands inside the drivable band.
     */
    private static void validate(PracticeTrack track, PitLaneLayout layout) {
        TrackSurface surface = new TrackSurface(track);
        float forbidden = track.halfWidth() + TrackSurface.KERB_WIDTH + BUILDING_TRACK_CLEARANCE;
        for (PitBuilding building : layout.buildings()) {
            for (Vec2 vertex : building.pieces().get(0).vertices()) {
                checkClear(track, surface, forbidden, building.id(), vertex.x(), vertex.y());
            }
            if (layout.isDrivable(building.centerX(), building.centerY())) {
                throw new IllegalStateException(
                        "Pit building " + building.id() + " centre is drivable");
            }
        }
        for (PitSeparationBlock block : layout.separationBlocks()) {
            for (Vec2 vertex : block.pieces().get(0).vertices()) {
                checkClear(track, surface, forbidden, block.id(), vertex.x(), vertex.y());
            }
        }
    }

    private static void checkClear(PracticeTrack track, TrackSurface surface, float forbidden,
            String id, float x, float y) {
        if (surface.isAsphaltLike(x, y)
                || Math.abs(track.lateralDistanceAt(x, y)) < forbidden) {
            throw new IllegalStateException(
                    "Pit structure " + id + " is too close to the track at (" + x + ", " + y + ")");
        }
    }

    private static float wrap(float progress, float length) {
        float wrapped = progress % length;
        return wrapped < 0f ? wrapped + length : wrapped;
    }

    private static float forwardDistance(float from, float to, float length) {
        float distance = wrap(to, length) - wrap(from, length);
        if (distance < 0f) {
            distance += length;
        }
        return distance;
    }
}
