package com.davidpe.overdriverally.domain.track;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Pure, deterministic placement of braking panels from {@link BrakingZone} data.
 *
 * <p><b>Arc-length distance.</b> One metre is {@link TrackDistanceScale#WORLD_UNITS_PER_METRE}
 * world units. For a requested distance {@code d}, the panel progress is
 * {@code wrap(entry - d * unitsPerMetre, length)}; positions and headings come from the same
 * authoritative {@link PracticeTrack}. No Euclidean shortcuts and no random placement.
 *
 * <p><b>Useful approach.</b> A panel is only placed when the approach between the panel and the
 * curve entry is straight enough: the maximum heading deviation from the entry tangent must not
 * exceed {@value #MAX_APPROACH_DEVIATION_DEGREES} degrees. This omits 150/100 m distances that
 * would land inside the previous curve instead of inventing a misleading number.
 *
 * <p><b>Grass placement.</b> The panel footprint starts after the asphalt half-width + shared kerb
 * width + a grass gap and has a car-proportional size. The planner probes the complete footprint
 * against the authoritative asphalt/kerb classification, so another nearby arm of the circuit is
 * detected too. It tries the preferred side (outside of the turn by default), then the opposite
 * side, and records an omission when neither is free.
 *
 * <p><b>Stability.</b> Zones and distances are processed deterministically, closure is circular and
 * a minimum arc separation prevents overlapping panels. The result is cached by the caller once;
 * no work is done per frame.
 */
public final class BrakingPanelPlanner {

    /** Panel extent across the track, world units; roughly one car wide plus a margin. */
    public static final float PANEL_WIDTH_ACROSS = 44f;
    /** Panel extent along the track, world units. */
    public static final float PANEL_LENGTH_ALONG = 26f;
    /** Grass gap between the kerb outer edge and the panel footprint. */
    public static final float GRASS_GAP = 10f;
    /** Extra probe margin around the footprint so a panel never touches asphalt/kerb. */
    public static final float FOOTPRINT_MARGIN = 2f;
    /** Maximum heading deviation of a useful braking approach, degrees. */
    public static final float MAX_APPROACH_DEVIATION_DEGREES = 12f;
    /** Minimum arc distance between two placed panel centres, world units. */
    public static final float MIN_PANEL_SEPARATION = 80f;
    /** Sampling step of the approach straightness check, world units. */
    private static final float APPROACH_SAMPLE_STEP = 25f;
    /** Grid subdivisions per axis for the footprint-vs-surface probe. */
    private static final int FOOTPRINT_STEPS = 4;

    private static final String REASON_APPROACH =
            "aproximación no recta: la distancia cae dentro de una curva previa";
    private static final String REASON_SEPARATION =
            "separación mínima con otro panel de frenada";
    private static final String REASON_NO_ROOM =
            "sin espacio libre en césped fuera del asfalto/piano";

    private BrakingPanelPlanner() {
    }

    /** Plans every zone in the supplied order; the same inputs always return the same plan. */
    public static BrakingPlan plan(PracticeTrack track, List<BrakingZone> zones) {
        Objects.requireNonNull(track, "track");
        Objects.requireNonNull(zones, "zones");
        TrackSurface surface = new TrackSurface(track);
        float length = track.centerlineLength();
        List<BrakingZonePlan> zonePlans = new ArrayList<>(zones.size());
        List<BrakingPanel> placed = new ArrayList<>();

        for (BrakingZone zone : zones) {
            Objects.requireNonNull(zone, "zone");
            List<BrakingPanel> panels = new ArrayList<>();
            List<BrakingPanelOmission> omissions = new ArrayList<>();
            for (int metres : zone.distancesMetres()) {
                float progress = wrap(zone.entryProgress()
                        - TrackDistanceScale.metresToWorldUnits(metres), length);
                if (approachDeviation(track, progress, zone.entryProgress()) >
                        MAX_APPROACH_DEVIATION_DEGREES) {
                    omissions.add(new BrakingPanelOmission(metres, REASON_APPROACH));
                    continue;
                }
                if (tooCloseToPlaced(placed, progress, length)) {
                    omissions.add(new BrakingPanelOmission(metres, REASON_SEPARATION));
                    continue;
                }
                BrakingPanel panel = place(track, surface, zone, metres, progress);
                if (panel == null) {
                    omissions.add(new BrakingPanelOmission(metres, REASON_NO_ROOM));
                    continue;
                }
                panels.add(panel);
                placed.add(panel);
            }
            zonePlans.add(new BrakingZonePlan(zone, panels, omissions));
        }
        return new BrakingPlan(zonePlans);
    }

    private static BrakingPanel place(PracticeTrack track, TrackSurface surface, BrakingZone zone,
            int metres, float progress) {
        TrackSide preferred = zone.preferredSide();
        BrakingPanel panel = candidate(track, zone, metres, progress, preferred);
        if (footprintClear(surface, panel)) {
            return panel;
        }
        TrackSide opposite = preferred == TrackSide.LEFT_OF_TRAVEL
                ? TrackSide.RIGHT_OF_TRAVEL : TrackSide.LEFT_OF_TRAVEL;
        panel = candidate(track, zone, metres, progress, opposite);
        return footprintClear(surface, panel) ? panel : null;
    }

    private static BrakingPanel candidate(PracticeTrack track, BrakingZone zone, int metres,
            float progress, TrackSide side) {
        TrackPoint centre = track.pointAt(progress);
        TrackPoint tangent = track.tangentAt(progress);
        float leftX = -tangent.y();
        float leftY = tangent.x();
        float lateral = track.halfWidth() + TrackSurface.KERB_WIDTH + GRASS_GAP
                + PANEL_WIDTH_ACROSS / 2f;
        float x = centre.x() + leftX * side.sign() * lateral;
        float y = centre.y() + leftY * side.sign() * lateral;
        return new BrakingPanel(zone.id(), metres, progress, new TrackPoint(x, y),
                headingDegrees(tangent), side);
    }

    private static boolean footprintClear(TrackSurface surface, BrakingPanel panel) {
        // The renderer draws the plate world-axis-aligned for a north-up cenital read, so the
        // collision probe uses exactly the same rectangle (world X = panel width, Y = length).
        float halfX = PANEL_WIDTH_ACROSS / 2f + FOOTPRINT_MARGIN;
        float halfY = PANEL_LENGTH_ALONG / 2f + FOOTPRINT_MARGIN;
        for (int i = 0; i <= FOOTPRINT_STEPS; i++) {
            float x = panel.position().x() - halfX + 2f * halfX * i / FOOTPRINT_STEPS;
            for (int j = 0; j <= FOOTPRINT_STEPS; j++) {
                float y = panel.position().y() - halfY + 2f * halfY * j / FOOTPRINT_STEPS;
                if (surface.isAsphaltLike(x, y)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean tooCloseToPlaced(List<BrakingPanel> placed, float progress,
            float length) {
        for (BrakingPanel panel : placed) {
            if (circularDistance(panel.progress(), progress, length) < MIN_PANEL_SEPARATION) {
                return true;
            }
        }
        return false;
    }

    /**
     * Maximum absolute heading deviation between every sampled point of the approach and the
     * entry tangent. Zero on a straight, large when the interval wraps around a previous curve.
     */
    static float approachDeviation(PracticeTrack track, float fromProgress, float toProgress) {
        float length = track.centerlineLength();
        float from = wrap(fromProgress, length);
        float to = wrap(toProgress, length);
        float span = positiveArcDistance(from, to, length);
        if (span <= 1e-3f) {
            return 0f;
        }
        float entryHeading = headingDegrees(track.tangentAt(to));
        int steps = Math.max(2, (int) Math.ceil(span / APPROACH_SAMPLE_STEP));
        float maximum = 0f;
        for (int i = 0; i <= steps; i++) {
            float progress = wrap(from + span * i / steps, length);
            float heading = headingDegrees(track.tangentAt(progress));
            maximum = Math.max(maximum, Math.abs(shortestArcDegrees(heading - entryHeading)));
        }
        return maximum;
    }

    private static float headingDegrees(TrackPoint tangent) {
        float degrees = (float) Math.toDegrees(Math.atan2(tangent.x(), tangent.y()));
        degrees %= 360f;
        return degrees < 0f ? degrees + 360f : degrees;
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

    private static float positiveArcDistance(float from, float to, float length) {
        float distance = (to - from) % length;
        if (distance < 0f) {
            distance += length;
        }
        return distance;
    }

    private static float circularDistance(float a, float b, float length) {
        float distance = Math.abs(a - b) % length;
        return Math.min(distance, length - distance);
    }

    private static float wrap(float progress, float length) {
        float wrapped = progress % length;
        return wrapped < 0f ? wrapped + length : wrapped;
    }
}
