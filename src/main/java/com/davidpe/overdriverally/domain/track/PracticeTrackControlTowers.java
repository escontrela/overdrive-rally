package com.davidpe.overdriverally.domain.track;

import com.davidpe.overdriverally.domain.collision.Vec2;
import java.util.List;
import java.util.Objects;

/**
 * Deterministic control-tower configuration for the active Practice Track (OVE-160–OVE-164):
 * two twin elevated oval towers on the outside of the start/finish straight, one at each end.
 *
 * <p><b>Anchors.</b> In real Monza geography the north-west end of the straight holds the
 * Rettifilo first chicane and the south-east end holds the Parabolica exit; on the game map
 * (north up) those ends are the west and east ends of the bottom straight respectively. The
 * north tower is anchored just before the S01 braking panels at arc progress
 * {@link #FIRST_CHICANE_PROGRESS} (2400, i.e. 341 units before the 150&nbsp;m panel, facing the
 * chicane approach) and the south tower just past the Parabolica exit gate
 * {@code CP-S09-EXIT} (36530) at {@link #PARABOLICA_EXIT_PROGRESS} (37200). Both anchors lie
 * inside the reserved finish-straight interval derived by
 * {@link PracticeTrackRunoffs#metaStraightInterval} — the corridor already excluded from sand
 * runoff and guard barrier — and the factory fails fast if an anchor ever leaves it.
 *
 * <p><b>Side and facing.</b> Both towers sit on the outside of the loop (signed lateral
 * {@link #LATERAL_OFFSET}, left of travel), beyond the S00 grandstand line at the west end and
 * clear of the pit-lane fork at the east end, so no box, apron or separation block is touched.
 * Their long axes follow the authoritative tangent; the planner derives the sprite rotation
 * from tangent and side so the glazed frontage faces the straight in either placement side,
 * which keeps the mechanism reusable for other circuits. The twins share dimensions and vary
 * only {@code mirrored} (stair at opposite ends), so they never look like exact copies.
 *
 * <p><b>Safety.</b> Every footprint vertex, edge midpoint and centroid is probed against the
 * authoritative asphalt/kerb classification and, when supplied, the drivable pit band; the
 * factory refuses a tower closer than {@link #MIN_TRACK_CLEARANCE} to the kerb. Footprints
 * stay on the grass of the reserved straight: no asphalt, kerb, pit band, sand, barrier,
 * grandstand, panel, gate, spawn or finish-line overlap (all covered by tests). The towers
 * are solid furniture off the valid route, like the OVE-138 trees, so the layout revision and
 * every Hall of Fame file stay untouched.
 */
public final class PracticeTrackControlTowers {

    /** Stable id of the tower at the first-chicane (north-west in Monza geography) end. */
    public static final String NORTH_TOWER_ID = "CT-S00-NORTH";
    /** Stable id of the tower at the Parabolica-exit (south-east) end. */
    public static final String SOUTH_TOWER_ID = "CT-S00-SOUTH";

    /** Arc progress of the north tower centre, just before the S01 braking panels. */
    public static final float FIRST_CHICANE_PROGRESS = 2400f;
    /** Arc progress of the south tower centre, just past the Parabolica exit gate. */
    public static final float PARABOLICA_EXIT_PROGRESS = 37200f;

    /**
     * Signed centre lateral of both towers, world units: positive is left of travel, the
     * outside of the clockwise loop. The footprint inner edge therefore sits at
     * 260 − footprintDepth/2 ≈ 197 from the centreline, 88 beyond the kerb edge — on the same
     * furniture line as the S00 grandstands (inner edge at lateral 199), so the glazed
     * frontage enters the normal driving framing instead of sitting behind it.
     */
    public static final float LATERAL_OFFSET = 260f;

    /**
     * Full drawn sprite length along the track, world units. The drawn depth derives from the
     * variant aspect ratio (440 × 724/2172 ≈ 146.7); the solid footprint is the measured
     * visible silhouette (see {@link ControlTowerVariant}).
     */
    public static final float DRAWN_LENGTH = 440f;

    /** Refuse to publish a tower closer than this to asphalt/kerb, beyond its own footprint. */
    public static final float MIN_TRACK_CLEARANCE = 80f;

    private PracticeTrackControlTowers() {
    }

    /** Builds and validates both towers of the active Practice Track against its pit band. */
    public static List<ControlTowerPlacement> create(PracticeTrack track,
            PitLaneLayout pitLane) {
        Objects.requireNonNull(track, "track");
        Objects.requireNonNull(pitLane, "pitLane");
        if (pitLane.track() != track) {
            throw new IllegalArgumentException("pit lane belongs to a different track");
        }
        ProgressInterval straight = PracticeTrackRunoffs.metaStraightInterval(track);
        ControlTowerPlacement north = at(track, NORTH_TOWER_ID, ControlTowerVariant.OVAL_V1,
                FIRST_CHICANE_PROGRESS, LATERAL_OFFSET, false);
        ControlTowerPlacement south = at(track, SOUTH_TOWER_ID, ControlTowerVariant.OVAL_V1,
                PARABOLICA_EXIT_PROGRESS, LATERAL_OFFSET, true);
        List<ControlTowerPlacement> towers = List.of(north, south);
        for (ControlTowerPlacement tower : towers) {
            if (!straight.contains(tower.progress())) {
                throw new IllegalStateException("Control tower " + tower.id()
                        + " anchor " + tower.progress()
                        + " leaves the reserved finish straight");
            }
        }
        validateClear(track, pitLane, towers);
        return towers;
    }

    /**
     * Reusable per-circuit placement: centre and heading derive from arc progress and a signed
     * lateral offset on the authoritative centreline, and the sprite rotation makes the glazed
     * frontage face the track from either side. Exterior placements (positive lateral) keep the
     * tangent rotation, whose local {@code -Y} side points right of travel, toward the
     * centreline; infield placements (negative lateral) rotate a further 180°.
     */
    public static ControlTowerPlacement at(PracticeTrack track, String id,
            ControlTowerVariant variant, float progress, float lateralOffset,
            boolean mirrored) {
        Objects.requireNonNull(track, "track");
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(variant, "variant");
        if (!Float.isFinite(progress) || !Float.isFinite(lateralOffset)
                || lateralOffset == 0f) {
            throw new IllegalArgumentException(
                    "tower anchor needs finite progress and a non-zero lateral offset");
        }
        float length = track.centerlineLength();
        float wrapped = progress % length;
        if (wrapped < 0f) {
            wrapped += length;
        }
        TrackPoint centre = track.pointAt(wrapped);
        TrackPoint tangent = track.tangentAt(wrapped);
        float leftX = -tangent.y();
        float leftY = tangent.x();
        float x = centre.x() + leftX * lateralOffset;
        float y = centre.y() + leftY * lateralOffset;
        float rotation = (float) Math.toDegrees(Math.atan2(tangent.y(), tangent.x()));
        if (lateralOffset < 0f) {
            rotation += 180f;
            if (rotation > 180f) {
                rotation -= 360f;
            }
        }
        float drawnDepth = DRAWN_LENGTH * variant.imageHeightPx() / variant.imageWidthPx();
        return new ControlTowerPlacement(id, variant, wrapped, lateralOffset, x, y,
                TrackDefinition.headingDegrees(tangent), rotation, mirrored,
                DRAWN_LENGTH, drawnDepth);
    }

    /**
     * Probes every footprint vertex, edge midpoint and centroid against the authoritative
     * asphalt/kerb surface and the drivable pit band. This catches another nearby arm of the
     * circuit, not just the local offset.
     */
    public static void validateClear(PracticeTrack track, PitLaneLayout pitLane,
            List<? extends ControlTowerPlacement> towers) {
        Objects.requireNonNull(track, "track");
        Objects.requireNonNull(pitLane, "pitLane");
        Objects.requireNonNull(towers, "towers");
        TrackSurface surface = new TrackSurface(track);
        float forbidden = track.halfWidth() + TrackSurface.KERB_WIDTH + MIN_TRACK_CLEARANCE;
        for (ControlTowerPlacement tower : towers) {
            var piece = tower.pieces().get(0);
            for (int i = 0; i < piece.vertices().size(); i++) {
                Vec2 first = piece.vertex(i);
                Vec2 second = piece.vertex((i + 1) % piece.vertices().size());
                checkPoint(track, surface, pitLane, forbidden, tower.id(),
                        first.x(), first.y());
                checkPoint(track, surface, pitLane, forbidden, tower.id(),
                        (first.x() + second.x()) * 0.5f, (first.y() + second.y()) * 0.5f);
            }
            checkPoint(track, surface, pitLane, forbidden, tower.id(),
                    piece.centroid().x(), piece.centroid().y());
            if (surface.isAsphaltLike(tower.centerX(), tower.centerY())
                    || pitLane.isDrivable(tower.centerX(), tower.centerY())) {
                throw new IllegalStateException(
                        "Control tower " + tower.id() + " centre is drivable");
            }
        }
    }

    private static void checkPoint(PracticeTrack track, TrackSurface surface,
            PitLaneLayout pitLane, float forbidden, String id, float x, float y) {
        if (surface.isAsphaltLike(x, y)
                || Math.abs(track.lateralDistanceAt(x, y)) < forbidden
                || pitLane.isDrivable(x, y)) {
            throw new IllegalStateException("Control tower " + id
                    + " is too close to the drivable route at (" + x + ", " + y + ")");
        }
    }
}
