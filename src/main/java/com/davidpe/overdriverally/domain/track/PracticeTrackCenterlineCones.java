package com.davidpe.overdriverally.domain.track;

import com.davidpe.overdriverally.domain.collision.Aabb;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * OVE-165/OVE-166: deterministic centerline cone row on the S08 straight, immediately before the
 * S09 180-degree U-turn of the Practice Track.
 *
 * <p>Anchors are read from the authoritative route, never from world coordinates: the straight
 * starts at the {@code CP-S07-EXIT} gate (the S08 sector boundary), the first S09 braking panel
 * (150 m board) and the U-turn entry come from {@link PracticeTrackBrakingZones}. The last cone
 * sits {@link #END_CLEARANCE_BEFORE_FIRST_PANEL} before that first board, so the row ends before
 * the braking zone proper and leaves the full panel sequence and turn-in clear; the first cone
 * sits at least {@link #MIN_REACTION_FROM_STRAIGHT_START} after the straight starts, so the driver
 * leaves the S07 exit bend, straightens and can choose a lane before reaching the row. Every pose
 * derives from progress and tangent ({@code pointAt}/{@code tangentAt}) at lateral offset zero.
 *
 * <p>Unlike the OVE-104 shoulder groups, these cones intentionally stand on the asphalt: each side
 * keeps a continuous corridor at least one visible Astra width wide (in practice about 90 world
 * units from cone edge to asphalt edge against the 97-unit half width), so a car that holds either
 * lane centre passes the whole row without touching a cone. The placements feed the same
 * {@link ConeBody} flight/topple/roll, session reset and render pipeline as every other cone; no
 * wall, checkpoint, timing or track-width change is involved.
 */
public final class PracticeTrackCenterlineCones {

    /** Stable group id of the centerline row; cone ids append a 1-based index. */
    public static final String GROUP_ID = "CONE-CENTER";
    /** Checkpoint gate that opens the S08 straight (contract sector boundary). */
    public static final String STRAIGHT_START_GATE_ID = "CP-S07-EXIT";
    /** Braking zone of the 180-degree U-turn that closes the straight. */
    public static final String U_TURN_ZONE_ID = "S09-u-turn";

    /** Cones in the row. */
    public static final int CONE_COUNT = 13;
    /** Arc separation between consecutive cones of the row, world units. */
    public static final float CONE_SPACING = 80f;
    /** Progress gap between the last cone and the first (150 m) S09 braking panel, world units. */
    public static final float END_CLEARANCE_BEFORE_FIRST_PANEL = 650f;
    /** Minimum progress between the S08 straight start gate and the first cone, world units. */
    public static final float MIN_REACTION_FROM_STRAIGHT_START = 1_400f;
    /** Maximum heading deviation tolerated anywhere on the row interval, degrees. */
    public static final float MAX_ROW_HEADING_DEVIATION_DEGREES = 1f;
    /** Sampling step of the row straightness check, world units. */
    private static final float STRAIGHTNESS_SCAN_STEP = 20f;

    private PracticeTrackCenterlineCones() {
    }

    /**
     * Builds the validated centerline row used by render and collision. Fails fast instead of
     * publishing a row that would invade a braking panel, a grandstand, a gate, the spawn or the
     * turn-in, or that would leave either lane without a full-car-width corridor.
     */
    public static List<ConePlacement> create(PracticeTrack track, List<BrakingPanel> panels,
            List<? extends Grandstand> grandstands, Spawn spawn, FinishLine finishLine) {
        Objects.requireNonNull(track, "track");
        Objects.requireNonNull(panels, "panels");
        Objects.requireNonNull(grandstands, "grandstands");
        Objects.requireNonNull(spawn, "spawn");
        Objects.requireNonNull(finishLine, "finishLine");

        float straightStart = straightStartProgress(track);
        BrakingZone uTurn = uTurnZone();
        float firstPanel = firstPanelProgress(panels, uTurn);
        float rowEnd = firstPanel - END_CLEARANCE_BEFORE_FIRST_PANEL;
        float rowStart = rowEnd - (CONE_COUNT - 1) * CONE_SPACING;

        if (rowStart - straightStart < MIN_REACTION_FROM_STRAIGHT_START) {
            throw new IllegalStateException("Centerline row starts too soon after the S08 straight"
                    + " start: reaction " + (rowStart - straightStart) + " < "
                    + MIN_REACTION_FROM_STRAIGHT_START);
        }
        // By construction the row ends before the first panel, so the whole placed panel
        // sequence (first panel to U-turn entry) and the turn-in after it stay clear of the row.
        if (!(firstPanel < uTurn.entryProgress()) || !(rowEnd < firstPanel)) {
            throw new IllegalStateException("Centerline row invades the S09 braking/turn-in zone");
        }
        validateStraight(track, rowStart, rowEnd);

        List<ConePlacement> placements = new ArrayList<>(CONE_COUNT);
        for (int index = 0; index < CONE_COUNT; index++) {
            float progress = rowStart + index * CONE_SPACING;
            TrackPoint point = track.pointAt(progress);
            TrackPoint tangent = track.tangentAt(progress);
            float heading = TrackDefinition.headingDegrees(tangent);
            placements.add(new ConePlacement(GROUP_ID + "-" + (index + 1), GROUP_ID,
                    progress, 0f, point.x(), point.y(), heading));
        }
        validate(track, placements, panels, grandstands, spawn, finishLine);
        return List.copyOf(placements);
    }

    /** Progress of the gate that opens the final straight before the U-turn. */
    public static float straightStartProgress(PracticeTrack track) {
        Objects.requireNonNull(track, "track");
        for (TrackGate gate : track.checkpoints()) {
            if (gate.id().equals(STRAIGHT_START_GATE_ID)) {
                return track.progressAt(gate.center().x(), gate.center().y());
            }
        }
        throw new IllegalStateException("Missing straight-start gate " + STRAIGHT_START_GATE_ID);
    }

    /** Entry progress of the 180-degree U-turn braking zone. */
    public static BrakingZone uTurnZone() {
        for (BrakingZone zone : PracticeTrackBrakingZones.ZONES) {
            if (zone.id().equals(U_TURN_ZONE_ID)) {
                return zone;
            }
        }
        throw new IllegalStateException("Missing U-turn braking zone " + U_TURN_ZONE_ID);
    }

    /** Progress of the earliest placed braking panel of the U-turn approach. */
    static float firstPanelProgress(List<BrakingPanel> panels, BrakingZone zone) {
        float first = Float.MAX_VALUE;
        for (BrakingPanel panel : panels) {
            Objects.requireNonNull(panel, "panel");
            if (panel.zoneId().equals(zone.id())) {
                first = Math.min(first, panel.progress());
            }
        }
        if (first == Float.MAX_VALUE) {
            throw new IllegalStateException("No placed braking panel for zone " + zone.id());
        }
        return first;
    }

    /** Validates an already-built centerline row against every forbidden area and both lanes. */
    public static void validate(PracticeTrack track, List<ConePlacement> placements,
            List<BrakingPanel> panels, List<? extends Grandstand> grandstands, Spawn spawn,
            FinishLine finishLine) {
        Objects.requireNonNull(track, "track");
        Objects.requireNonNull(placements, "placements");
        Objects.requireNonNull(panels, "panels");
        Objects.requireNonNull(grandstands, "grandstands");
        Objects.requireNonNull(spawn, "spawn");
        Objects.requireNonNull(finishLine, "finishLine");
        if (placements.isEmpty()) {
            throw new IllegalArgumentException(
                    "Centerline row validation needs at least one cone");
        }
        Set<String> ids = new HashSet<>();
        List<Aabb> bounds = new ArrayList<>(placements.size());
        for (ConePlacement placement : placements) {
            Objects.requireNonNull(placement, "placement");
            if (!ids.add(placement.id())) {
                throw new IllegalStateException("Duplicate cone id: " + placement.id());
            }
            if (placement.lateralOffset() != 0f) {
                throw new IllegalStateException("Centerline cone " + placement.id()
                        + " is off the centerline: lateral " + placement.lateralOffset());
            }
            validateFootprintOnAsphalt(track, placement);
            validateLaneCorridors(track, placement);
            validatePanels(placement, panels);
            validateGrandstands(placement, grandstands);
            validateSpawnAndGates(track, placement, spawn, finishLine);
            for (Aabb other : bounds) {
                if (placement.bounds().expanded(ConeTrackPlanner.MIN_CONE_GAP).intersects(other)) {
                    throw new IllegalStateException("Centerline cone " + placement.id()
                            + " overlaps another cone footprint");
                }
            }
            bounds.add(placement.bounds());
        }
    }

    private static void validateStraight(PracticeTrack track, float rowStart, float rowEnd) {
        float reference = TrackDefinition.headingDegrees(track.tangentAt(rowStart));
        int steps = Math.max(1,
                (int) Math.ceil((rowEnd - rowStart) / STRAIGHTNESS_SCAN_STEP));
        for (int i = 0; i <= steps; i++) {
            float progress = rowStart + (rowEnd - rowStart) * i / steps;
            float heading = TrackDefinition.headingDegrees(track.tangentAt(progress));
            float deviation = Math.abs(shortestArcDegrees(heading - reference));
            if (deviation > MAX_ROW_HEADING_DEVIATION_DEGREES) {
                throw new IllegalStateException("Centerline row leaves the straight at progress "
                        + progress + ": heading deviation " + deviation + " degrees");
            }
        }
    }

    private static void validateFootprintOnAsphalt(PracticeTrack track, ConePlacement placement) {
        double radians = Math.toRadians(placement.headingDegrees());
        float forwardX = (float) Math.sin(radians);
        float forwardY = (float) Math.cos(radians);
        float rightX = (float) Math.cos(radians);
        float rightY = -(float) Math.sin(radians);
        float half = ConePlacement.HALF_EXTENT;
        for (float along : new float[] {-half, half}) {
            for (float across : new float[] {-half, half}) {
                float x = placement.centerX() + forwardX * along + rightX * across;
                float y = placement.centerY() + forwardY * along + rightY * across;
                if (!track.isAsphalt(x, y)) {
                    throw new IllegalStateException("Centerline cone " + placement.id()
                            + " footprint corner leaves the asphalt at (" + x + ", " + y + ")");
                }
            }
        }
    }

    private static void validateLaneCorridors(PracticeTrack track, ConePlacement placement) {
        // Conservative lateral half extent of the rotated square footprint (same projection
        // ConePlacement.bounds() uses for its AABB): each side must keep at least one full
        // visible Astra width between the cone edge and the asphalt edge.
        double radians = Math.toRadians(placement.headingDegrees());
        float lateralExtent = ConePlacement.HALF_EXTENT
                * (float) (Math.abs(Math.sin(radians)) + Math.abs(Math.cos(radians)));
        float freePerSide = track.halfWidth() - lateralExtent;
        if (freePerSide < PracticeTrack.EXTRA_CAR_WIDTH) {
            throw new IllegalStateException("Centerline cone " + placement.id()
                    + " leaves no full-car-width corridor: free " + freePerSide);
        }
    }

    private static void validatePanels(ConePlacement placement, List<BrakingPanel> panels) {
        Aabb cone = placement.bounds();
        for (BrakingPanel panel : panels) {
            Objects.requireNonNull(panel, "panel");
            Aabb panelBounds = new Aabb(
                    panel.position().x() - BrakingPanelPlanner.PANEL_WIDTH_ACROSS / 2f,
                    panel.position().y() - BrakingPanelPlanner.PANEL_LENGTH_ALONG / 2f,
                    panel.position().x() + BrakingPanelPlanner.PANEL_WIDTH_ACROSS / 2f,
                    panel.position().y() + BrakingPanelPlanner.PANEL_LENGTH_ALONG / 2f)
                    .expanded(ConeTrackPlanner.PANEL_MARGIN);
            if (cone.intersects(panelBounds)) {
                throw new IllegalStateException("Centerline cone " + placement.id()
                        + " overlaps braking panel " + panel.zoneId() + "/" + panel.metres());
            }
        }
    }

    private static void validateGrandstands(ConePlacement placement,
            List<? extends Grandstand> grandstands) {
        Aabb cone = placement.bounds();
        for (Grandstand grandstand : grandstands) {
            Objects.requireNonNull(grandstand, "grandstand");
            if (cone.intersects(grandstand.bounds()
                    .expanded(ConeTrackPlanner.GRANDSTAND_MARGIN))) {
                throw new IllegalStateException("Centerline cone " + placement.id()
                        + " overlaps grandstand " + grandstand.id());
            }
        }
    }

    private static void validateSpawnAndGates(PracticeTrack track, ConePlacement placement,
            Spawn spawn, FinishLine finishLine) {
        if (distance(placement.centerX(), placement.centerY(),
                spawn.position().x(), spawn.position().y())
                < ConeTrackPlanner.MIN_SPAWN_DISTANCE) {
            throw new IllegalStateException(
                    "Centerline cone " + placement.id() + " is too close to spawn");
        }
        if (distance(placement.centerX(), placement.centerY(),
                finishLine.center().x(), finishLine.center().y())
                < ConeTrackPlanner.MIN_SPAWN_DISTANCE) {
            throw new IllegalStateException(
                    "Centerline cone " + placement.id() + " is too close to the finish line");
        }
        for (TrackGate gate : track.checkpoints()) {
            float gateProgress = track.progressAt(gate.center().x(), gate.center().y());
            if (progressDistance(track, placement.progress(), gateProgress)
                    < ConeTrackPlanner.MIN_GATE_PROGRESS_DISTANCE) {
                throw new IllegalStateException("Centerline cone " + placement.id()
                        + " is too close to checkpoint " + gate.id());
            }
        }
        // The centre must really be the centreline point of its own progress.
        TrackPoint centre = track.pointAt(placement.progress());
        if (centre.x() != placement.centerX() || centre.y() != placement.centerY()) {
            throw new IllegalStateException("Centerline cone " + placement.id()
                    + " centre does not match its progress point");
        }
    }

    private static float distance(float x0, float y0, float x1, float y1) {
        return (float) Math.hypot(x1 - x0, y1 - y0);
    }

    private static float progressDistance(PracticeTrack track, float a, float b) {
        float distance = Math.abs(a - b) % track.centerlineLength();
        return Math.min(distance, track.centerlineLength() - distance);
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
