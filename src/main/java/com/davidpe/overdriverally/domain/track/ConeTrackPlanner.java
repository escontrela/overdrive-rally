package com.davidpe.overdriverally.domain.track;

import com.davidpe.overdriverally.domain.collision.Aabb;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Pure, reusable planner for cone groups on the outer shoulder of a circuit. It accepts any
 * {@link PracticeTrack} plus the already-planned panels, grandstands, spawn, finish line and
 * checkpoints, so no Monza segment or screen coordinate leaks into the generic logic.
 *
 * <p>Every footprint (not just its centre) is validated against asphalt/kerb, braking panels,
 * grandstands, spawn, finish line, checkpoint gates and the other cones. Placements are computed
 * once from arc progress and lateral offset, so render and collision consume the same immutable
 * data. The planner fails fast instead of publishing an unsafe configuration.
 */
public final class ConeTrackPlanner {

    /** Extra grass required beyond the outer kerb for a cone footprint, world units. */
    public static final float MIN_GRASS_CLEARANCE = 8f;
    /** Minimum free gap between two cone footprints, world units. */
    public static final float MIN_CONE_GAP = 10f;
    /** Minimum progress distance between a cone and the finish line or a checkpoint, world units. */
    public static final float MIN_GATE_PROGRESS_DISTANCE = 120f;
    /** Minimum distance from the spawn centre, world units. */
    public static final float MIN_SPAWN_DISTANCE = 120f;
    /** Extra clearance used when testing against a braking panel footprint. */
    public static final float PANEL_MARGIN = 2f;
    /** Extra clearance used when testing against a grandstand footprint. */
    public static final float GRANDSTAND_MARGIN = 2f;

    private ConeTrackPlanner() {
    }

    public static List<ConePlacement> plan(PracticeTrack track, List<ConeGroupRequest> requests,
            List<BrakingPanel> panels, List<? extends Grandstand> grandstands, Spawn spawn,
            FinishLine finishLine) {
        Objects.requireNonNull(track, "track");
        Objects.requireNonNull(requests, "requests");
        Objects.requireNonNull(panels, "panels");
        Objects.requireNonNull(grandstands, "grandstands");
        Objects.requireNonNull(spawn, "spawn");
        Objects.requireNonNull(finishLine, "finishLine");
        if (requests.size() < 2 || requests.size() > 3) {
            throw new IllegalArgumentException("The active configuration needs 2 or 3 cone groups");
        }

        List<ConePlacement> placements = new ArrayList<>(requests.size() * 3);
        Set<String> groupIds = new HashSet<>();
        for (ConeGroupRequest request : requests) {
            Objects.requireNonNull(request, "cone group");
            if (!groupIds.add(request.id())) {
                throw new IllegalArgumentException("Duplicate cone group id: " + request.id());
            }
            addGroup(track, request, placements);
        }
        validate(track, placements, panels, grandstands, spawn, finishLine);
        return List.copyOf(placements);
    }

    private static void addGroup(PracticeTrack track, ConeGroupRequest request,
            List<ConePlacement> placements) {
        float halfSpan = (request.count() - 1) * 0.5f;
        for (int index = 0; index < request.count(); index++) {
            float progress = wrap(request.progress() + (index - halfSpan) * request.spacing(),
                    track.centerlineLength());
            TrackPoint point = track.pointAt(progress);
            TrackPoint tangent = track.tangentAt(progress);
            float lateral = request.outsideSign() * (track.halfWidth()
                    + TrackSurface.KERB_WIDTH + request.lateralClearance()
                    + ConePlacement.HALF_EXTENT);
            float x = point.x() - tangent.y() * lateral;
            float y = point.y() + tangent.x() * lateral;
            float heading = TrackDefinition.headingDegrees(tangent);
            placements.add(new ConePlacement(request.id() + "-" + (index + 1), request.id(),
                    progress, lateral, x, y, heading));
        }
    }

    /** Validates an already-built placement list against every forbidden area. */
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
            throw new IllegalArgumentException("Cone placement validation needs at least one cone");
        }

        TrackSurface surface = new TrackSurface(track);
        float minimumLateral = track.halfWidth() + TrackSurface.KERB_WIDTH
                + MIN_GRASS_CLEARANCE;
        Set<String> ids = new HashSet<>();
        List<Aabb> bounds = new ArrayList<>(placements.size());
        for (ConePlacement placement : placements) {
            Objects.requireNonNull(placement, "placement");
            if (!ids.add(placement.id())) {
                throw new IllegalStateException("Duplicate cone id: " + placement.id());
            }
            validateGrass(track, surface, minimumLateral, placement);
            validatePanels(placement, panels);
            validateGrandstands(placement, grandstands);
            validateSpawnAndGates(track, placement, spawn, finishLine);
            for (Aabb other : bounds) {
                if (placement.bounds().expanded(MIN_CONE_GAP).intersects(other)) {
                    throw new IllegalStateException("Cone " + placement.id()
                            + " overlaps another cone footprint");
                }
            }
            bounds.add(placement.bounds());
        }
    }

    private static void validateGrass(PracticeTrack track, TrackSurface surface,
            float minimumLateral, ConePlacement placement) {
        Aabb bounds = placement.bounds();
        float[] xs = {bounds.minX(), bounds.maxX(), placement.centerX(),
                bounds.minX(), bounds.maxX(), bounds.minX(), bounds.maxX(),
                placement.centerX(), placement.centerX()};
        float[] ys = {bounds.minY(), bounds.maxY(), placement.centerY(),
                placement.centerY(), placement.centerY(), placement.centerY(),
                placement.centerY(), bounds.minY(), bounds.maxY()};
        for (float x : xs) {
            for (float y : ys) {
                if (surface.isAsphaltLike(x, y)
                        || Math.abs(track.lateralDistanceAt(x, y)) < minimumLateral) {
                    throw new IllegalStateException("Cone " + placement.id()
                            + " invades the asphalt/kerb at (" + x + ", " + y + ")");
                }
            }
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
                    .expanded(PANEL_MARGIN);
            if (cone.intersects(panelBounds)) {
                throw new IllegalStateException("Cone " + placement.id()
                        + " overlaps braking panel " + panel.zoneId() + "/" + panel.metres());
            }
        }
    }

    private static void validateGrandstands(ConePlacement placement,
            List<? extends Grandstand> grandstands) {
        Aabb cone = placement.bounds();
        for (Grandstand grandstand : grandstands) {
            Objects.requireNonNull(grandstand, "grandstand");
            if (cone.intersects(grandstand.bounds().expanded(GRANDSTAND_MARGIN))) {
                throw new IllegalStateException("Cone " + placement.id()
                        + " overlaps grandstand " + grandstand.id());
            }
        }
    }

    private static void validateSpawnAndGates(PracticeTrack track, ConePlacement placement,
            Spawn spawn, FinishLine finishLine) {
        if (distance(placement.centerX(), placement.centerY(),
                spawn.position().x(), spawn.position().y()) < MIN_SPAWN_DISTANCE) {
            throw new IllegalStateException("Cone " + placement.id() + " is too close to spawn");
        }
        if (distance(placement.centerX(), placement.centerY(),
                finishLine.center().x(), finishLine.center().y()) < MIN_SPAWN_DISTANCE) {
            throw new IllegalStateException("Cone " + placement.id()
                    + " is too close to the finish line");
        }
        if (progressDistance(track, placement.progress(), 0f) < MIN_GATE_PROGRESS_DISTANCE) {
            throw new IllegalStateException("Cone " + placement.id()
                    + " is too close to the finish line progress");
        }
        for (TrackGate gate : track.checkpoints()) {
            float gateProgress = track.progressAt(gate.center().x(), gate.center().y());
            if (progressDistance(track, placement.progress(), gateProgress)
                    < MIN_GATE_PROGRESS_DISTANCE) {
                throw new IllegalStateException("Cone " + placement.id()
                        + " is too close to checkpoint " + gate.id());
            }
        }
    }

    private static float distance(float x0, float y0, float x1, float y1) {
        return (float) Math.hypot(x1 - x0, y1 - y0);
    }

    private static float progressDistance(PracticeTrack track, float a, float b) {
        float distance = Math.abs(wrap(a - b, track.centerlineLength()));
        return Math.min(distance, track.centerlineLength() - distance);
    }

    private static float wrap(float progress, float length) {
        float wrapped = progress % length;
        return wrapped < 0f ? wrapped + length : wrapped;
    }
}
