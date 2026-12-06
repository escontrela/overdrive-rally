package com.davidpe.overdriverally.domain.track;

import com.davidpe.overdriverally.domain.collision.ConvexPolygon;
import com.davidpe.overdriverally.domain.collision.ObstacleMaterial;
import com.davidpe.overdriverally.domain.collision.Vec2;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Deterministic grandstand configuration for the active Practice Track.
 *
 * <p>Four straight modules sit on two significant straights: three separate groups on the main
 * straight S00 and one group on the return straight S08. Two curved modules follow two different
 * broad curves (S04 and the S09 U-turn). The three S00 groups are individually larger than the
 * first OVE-93 revision but still compact enough that a single farthest-zoom panorama shows all
 * three at once with visible grass gaps between them.
 * Every module is placed from arc progress and a lateral offset; the orientation comes from the
 * authoritative tangent (straight) or from a circle fitted to three authoritative centreline
 * samples (curve). Nothing changes the centreline, width, kerbs, physics, camera, HUD or timing.
 *
 * <p>The returned stands are pure world geometry. Their collision pieces, bounds and renderer
 * input come from these same dimensions. The factory fails fast if a footprint is not on grass
 * with the configured extra clearance.
 */
public final class PracticeTrackGrandstands {

    /** Number of separate straight groups on the main straight S00. */
    public static final int MAIN_STRAIGHT_GROUPS = 3;
    /**
     * Compact main-straight module length, world units. OVE-93 PO follow-up: raised from 260 to
     * 290 (+11.5%) so the individual stands read clearly at the farthest gameplay zoom.
     */
    public static final float MAIN_STRAIGHT_LENGTH = 290f;
    /**
     * Visible grass gap between consecutive main-straight groups, world units. Narrowed from 100 to
     * 90 only to keep the wider three-group union inside the real ULTRA_LEJANA panorama with margin;
     * the gap still spans well over 60 screen pixels at both evidence resolutions.
     */
    public static final float MAIN_STRAIGHT_GAP = 90f;
    /** Arc progress of the first main-straight group; the others follow at pitch length+gap. */
    public static final float MAIN_STRAIGHT_FIRST_PROGRESS = 680f;
    /**
     * Return-straight module length, world units. Scaled proportionally with S00 in the PO
     * follow-up (520 → 580, about 11.5%) after verifying its clearance remains safe.
     */
    public static final float RETURN_STRAIGHT_LENGTH = 580f;
    /**
     * Stand depth from inner to outer edge, world units. Scaled proportionally with the module
     * length (90 → 100, about 11%) for all straight and curved stands; the inner edge stays at the
     * same cleared offset because placement adds half the depth.
     */
    public static final float DEPTH = 100f;
    /**
     * Curved-module sweep, degrees. Scaled proportionally with the straight modules (50° → 56°)
     * after the conservative clearance probe confirmed the wider arc still clears the track.
     */
    public static final float CURVE_SWEEP_DEGREES = 56f;
    /** Stepped rows visible from above. */
    public static final int ROWS = 6;
    /** Aisles dividing the seats. */
    public static final int AISLES = 5;
    /** Extra grass gap between the outer kerb and the inner footprint edge. */
    public static final float STRAIGHT_CLEARANCE = 90f;
    public static final float CURVE_CLEARANCE_S04 = 80f;
    public static final float CURVE_CLEARANCE_S09 = 140f;
    /** Refuse to publish a stand closer than this to asphalt or kerb, beyond its own clearance. */
    public static final float MIN_TRACK_CLEARANCE = 30f;

    /** Light contact: small bounce and moderate tangential scrub, no energy gain. */
    public static final ObstacleMaterial MATERIAL = new ObstacleMaterial(0.15f, 0.55f);

    private static final String[] MAIN_STRAIGHT_IDS = {"GS-S00-A", "GS-S00-B", "GS-S00-C"};
    private static final float MIN_CIRCLE_RADIUS = 100f;
    private static final float CURVE_SAMPLE_STEP = 25f;
    private static final int CURVE_FIT_MARGIN_PROGRESS = 300;

    private PracticeTrackGrandstands() {
    }

    /** Builds and validates every module of the active Practice Track. */
    public static List<Grandstand> create(PracticeTrack track) {
        Objects.requireNonNull(track, "track");
        List<Grandstand> stands = new ArrayList<>(6);
        for (int group = 0; group < MAIN_STRAIGHT_GROUPS; group++) {
            float progress = MAIN_STRAIGHT_FIRST_PROGRESS
                    + group * (MAIN_STRAIGHT_LENGTH + MAIN_STRAIGHT_GAP);
            stands.add(straight(track, MAIN_STRAIGHT_IDS[group], progress,
                    MAIN_STRAIGHT_LENGTH, STRAIGHT_CLEARANCE));
        }
        stands.add(straight(track, "GS-S08-A", 30_500f, RETURN_STRAIGHT_LENGTH,
                STRAIGHT_CLEARANCE));
        stands.add(curve(track, "GS-S04-CURVE", 16_200f, 16_800f, 17_400f,
                CURVE_SWEEP_DEGREES, CURVE_CLEARANCE_S04));
        stands.add(curve(track, "GS-S09-CURVE", 34_200f, 35_000f, 35_800f,
                CURVE_SWEEP_DEGREES, CURVE_CLEARANCE_S09));
        List<Grandstand> immutable = List.copyOf(stands);
        validateClearOfTrack(track, immutable, MIN_TRACK_CLEARANCE);
        return immutable;
    }

    private static StraightGrandstand straight(PracticeTrack track, String id, float progress,
            float length, float clearance) {
        TrackPoint point = track.pointAt(progress);
        TrackPoint tangent = track.tangentAt(progress);
        // Positive lateral distance is left of travel, the outside of the clockwise loop.
        float lateral = track.halfWidth() + TrackSurface.KERB_WIDTH + clearance + DEPTH / 2f;
        float x = point.x() - tangent.y() * lateral;
        float y = point.y() + tangent.x() * lateral;
        return new StraightGrandstand(id, MATERIAL, wrap(progress, track.centerlineLength()),
                lateral, x, y, TrackDefinition.headingDegrees(tangent), length, DEPTH,
                ROWS, AISLES, clearance);
    }

    private static CurvedGrandstand curve(PracticeTrack track, String id, float p0, float p1,
            float p2, float sweepDegrees, float clearance) {
        TrackPoint a = track.pointAt(p0);
        TrackPoint b = track.pointAt(p1);
        TrackPoint c = track.pointAt(p2);
        Circle circle = fitCircle(a, b, c);
        if (circle.radius() < MIN_CIRCLE_RADIUS) {
            throw new IllegalStateException(id + " fitted radius is too small: " + circle.radius());
        }
        float maximumRadius = 0f;
        float from = p0 - CURVE_FIT_MARGIN_PROGRESS;
        float to = p2 + CURVE_FIT_MARGIN_PROGRESS;
        int samples = Math.max(2, (int) Math.ceil((to - from) / CURVE_SAMPLE_STEP));
        for (int i = 0; i <= samples; i++) {
            TrackPoint sample = track.pointAt(from + (to - from) * i / samples);
            maximumRadius = Math.max(maximumRadius,
                    (float) Math.hypot(sample.x() - circle.centerX(),
                            sample.y() - circle.centerY()));
        }
        float innerRadius = maximumRadius + track.halfWidth() + TrackSurface.KERB_WIDTH + clearance;
        float outerRadius = innerRadius + DEPTH;
        TrackPoint middle = track.pointAt(p1);
        float middleAngle = (float) Math.toDegrees(Math.atan2(middle.y() - circle.centerY(),
                middle.x() - circle.centerX()));
        float startDegrees = middleAngle - sweepDegrees / 2f;
        return new CurvedGrandstand(id, MATERIAL, wrap(p1, track.centerlineLength()),
                circle.centerX(), circle.centerY(), innerRadius, outerRadius, startDegrees,
                sweepDegrees, ROWS, AISLES, clearance);
    }

    private static Circle fitCircle(TrackPoint a, TrackPoint b, TrackPoint c) {
        float ax = a.x();
        float ay = a.y();
        float bx = b.x();
        float by = b.y();
        float cx = c.x();
        float cy = c.y();
        float d = 2f * (ax * (by - cy) + bx * (cy - ay) + cx * (ay - by));
        if (Math.abs(d) < 1e-4f) {
            throw new IllegalArgumentException("Curve samples are collinear");
        }
        float ux = ((ax * ax + ay * ay) * (by - cy)
                + (bx * bx + by * by) * (cy - ay)
                + (cx * cx + cy * cy) * (ay - by)) / d;
        float uy = ((ax * ax + ay * ay) * (cx - bx)
                + (bx * bx + by * by) * (ax - cx)
                + (cx * cx + cy * cy) * (bx - ax)) / d;
        return new Circle(ux, uy, (float) Math.hypot(ax - ux, ay - uy));
    }

    /**
     * Probes every footprint vertex, edge midpoint and centroid against the authoritative
     * asphalt/kerb classification. This catches another nearby arm, not just the local offset.
     */
    public static void validateClearOfTrack(PracticeTrack track, List<? extends Grandstand> stands,
            float minimumClearance) {
        Objects.requireNonNull(track, "track");
        Objects.requireNonNull(stands, "stands");
        if (!Float.isFinite(minimumClearance) || minimumClearance < 0f) {
            throw new IllegalArgumentException("minimumClearance must be non-negative finite");
        }
        TrackSurface surface = new TrackSurface(track);
        float forbidden = track.halfWidth() + TrackSurface.KERB_WIDTH + minimumClearance;
        for (Grandstand stand : stands) {
            for (ConvexPolygon piece : stand.pieces()) {
                List<Vec2> vertices = piece.vertices();
                for (int i = 0; i < vertices.size(); i++) {
                    Vec2 first = vertices.get(i);
                    Vec2 second = vertices.get((i + 1) % vertices.size());
                    checkPoint(track, surface, forbidden, stand.id(), first.x(), first.y());
                    checkPoint(track, surface, forbidden, stand.id(),
                            (first.x() + second.x()) * 0.5f,
                            (first.y() + second.y()) * 0.5f);
                }
                checkPoint(track, surface, forbidden, stand.id(), piece.centroid().x(),
                        piece.centroid().y());
            }
        }
    }

    private static void checkPoint(PracticeTrack track, TrackSurface surface, float forbidden,
            String id, float x, float y) {
        if (surface.isAsphaltLike(x, y)
                || Math.abs(track.lateralDistanceAt(x, y)) < forbidden) {
            throw new IllegalStateException("Grandstand " + id
                    + " is too close to the track at (" + x + ", " + y + ")");
        }
    }

    private static float wrap(float progress, float length) {
        float wrapped = progress % length;
        return wrapped < 0f ? wrapped + length : wrapped;
    }

    private record Circle(float centerX, float centerY, float radius) {
    }
}
