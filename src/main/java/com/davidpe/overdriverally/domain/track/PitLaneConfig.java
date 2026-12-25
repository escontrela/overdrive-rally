package com.davidpe.overdriverally.domain.track;

/**
 * Tunable widths and module dimensions of a parallel pit lane (OVE-139/OVE-142).
 *
 * <p>All distances are world units. Signed laterals follow the {@link PracticeTrack} convention
 * (positive toward the outside of the loop, negative toward the infield): {@link
 * #laneCentreLateral()} is the signed lateral of the pit-lane centre at full offset, so the same
 * mechanism serves a lane on either side of the main straight. The drivable band is asymmetric
 * around that centre: {@link #laneInnerHalfWidth()} reaches back toward the main track and {@link
 * #laneOuterHalfWidth()} reaches away from it, covering the circulation lane plus the pit-stall
 * apron in front of the buildings. Building modules repeat every {@link #buildingPitch()} along
 * the track; separation blocks repeat every {@link #separationBlockPitch()} at {@link
 * #separationLateral()}.
 *
 * <p>The anchors (where the lane forks from and merges back into the main straight) are placement,
 * not mechanism, so they live in the circuit configuration ({@link PracticeTrackPitLane}); this
 * record only holds the reusable dimensions. Nothing here depends on LibGDX.
 */
public record PitLaneConfig(
        float sampleStep,
        float laneCentreLateral,
        float laneInnerHalfWidth,
        float laneOuterHalfWidth,
        float buildingWidthAlong,
        float buildingDepthAcross,
        float buildingPitch,
        int buildingCount,
        float separationLateral,
        float separationBlockLengthAlong,
        float separationBlockThicknessAcross,
        float separationBlockPitch,
        int speedLimitKmh) {

    /** Active Practice Track tuning (OVE-140 plan): infield lane at lateral −330 (≈20 m). */
    public static final PitLaneConfig DEFAULT = new PitLaneConfig(
            40f, -330f, 115f, 245f, 340f, 170f, 414f, 6, -165f, 150f, 24f, 170f, 80);

    /** Backward-compatible geometry constructor; signage defaults to 80 km/h. */
    public PitLaneConfig(float sampleStep, float laneCentreLateral, float laneInnerHalfWidth,
            float laneOuterHalfWidth, float buildingWidthAlong, float buildingDepthAcross,
            float buildingPitch, int buildingCount, float separationLateral,
            float separationBlockLengthAlong, float separationBlockThicknessAcross,
            float separationBlockPitch) {
        this(sampleStep, laneCentreLateral, laneInnerHalfWidth, laneOuterHalfWidth,
                buildingWidthAlong, buildingDepthAcross, buildingPitch, buildingCount,
                separationLateral, separationBlockLengthAlong, separationBlockThicknessAcross,
                separationBlockPitch, 80);
    }

    public PitLaneConfig {
        if (speedLimitKmh < 1 || speedLimitKmh > 199) {
            throw new IllegalArgumentException("Invalid pit speed limit in km/h");
        }
        requirePositiveFinite(sampleStep, "sampleStep");
        if (!Float.isFinite(laneCentreLateral) || laneCentreLateral == 0f) {
            throw new IllegalArgumentException(
                    "laneCentreLateral must be finite and non-zero: " + laneCentreLateral);
        }
        requirePositiveFinite(laneInnerHalfWidth, "laneInnerHalfWidth");
        requirePositiveFinite(laneOuterHalfWidth, "laneOuterHalfWidth");
        requirePositiveFinite(buildingWidthAlong, "buildingWidthAlong");
        requirePositiveFinite(buildingDepthAcross, "buildingDepthAcross");
        requirePositiveFinite(buildingPitch, "buildingPitch");
        if (buildingPitch < buildingWidthAlong) {
            throw new IllegalArgumentException("buildingPitch must be >= buildingWidthAlong");
        }
        if (buildingCount < 1) {
            throw new IllegalArgumentException("buildingCount must be positive");
        }
        if (!Float.isFinite(separationLateral) || separationLateral == 0f) {
            throw new IllegalArgumentException(
                    "separationLateral must be finite and non-zero: " + separationLateral);
        }
        requirePositiveFinite(separationBlockLengthAlong, "separationBlockLengthAlong");
        requirePositiveFinite(separationBlockThicknessAcross, "separationBlockThicknessAcross");
        requirePositiveFinite(separationBlockPitch, "separationBlockPitch");
        if (separationBlockPitch < separationBlockLengthAlong) {
            throw new IllegalArgumentException(
                    "separationBlockPitch must be >= separationBlockLengthAlong");
        }
        // The separation line must sit strictly between the main centreline and the pit lane
        // centre, on the same side, or the blocks would land on the main track or inside the lane.
        if (Math.signum(separationLateral) != Math.signum(laneCentreLateral)
                || Math.abs(separationLateral) >= Math.abs(laneCentreLateral)) {
            throw new IllegalArgumentException(
                    "separationLateral must lie between the centreline and the pit lane centre");
        }
    }

    /** The active Practice Track tuning. */
    public static PitLaneConfig defaults() {
        return DEFAULT;
    }

    /** Sign of the pit lane side: −1 infield, +1 outside. */
    public float sideSign() {
        return Math.signum(laneCentreLateral);
    }

    private static void requirePositiveFinite(float value, String name) {
        if (!Float.isFinite(value) || value <= 0f) {
            throw new IllegalArgumentException(name + " must be positive finite: " + value);
        }
    }
}
