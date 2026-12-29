package com.davidpe.overdriverally.domain.track;

import com.davidpe.overdriverally.domain.collision.ConvexPolygon;
import com.davidpe.overdriverally.domain.collision.StaticObstacle;
import com.davidpe.overdriverally.domain.collision.TrackObstacle;
import com.davidpe.overdriverally.domain.collision.Vec2;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Pure, deterministic planner for the sand runoff bands and the guard barrier (OVE-132).
 *
 * <p>Everything derives from the authoritative {@link PracticeTrack} centreline, sampled at
 * {@link RunoffConfig#sampleStep()}: no screen coordinate, no colour and no per-frame state is
 * consulted. Widths come from curvature (wide outside tight curves, narrower inside), a
 * low-frequency deterministic ripple so the band edge is organic rather than uniform, and a
 * smooth taper at both ends of the reserved pit straight. Every candidate outer edge is then
 * clamped against the rest of the circuit:
 *
 * <ul>
 *   <li>a neighbouring arm must stay at least the configured clearance beyond its kerb;</li>
 *   <li>a grandstand footprint must stay clear of the sand edge, and the barrier must stop well
 *       before it instead of closing its frontage;</li>
 *   <li>braking panels and cones must never be cut by the sand edge: where the edge would cross
 *       a footprint it is extended past it (preferred) or pulled before it.</li>
 * </ul>
 *
 * <p>The barrier rail centre sits {@link RunoffConfig#barrierDistanceMetres()} beyond the kerb
 * (converted with {@link TrackDistanceScale}) and is only built on segments whose endpoints and
 * midpoint pass the same clearances. Consecutive segments are grouped into small
 * {@link StaticObstacle} chunks so the solver broad phase only touches nearby pieces; the
 * renderer expands the same run points, keeping drawn and solid rails identical.
 */
public final class RunoffPlanner {

    /** Segments grouped into one static-obstacle chunk. */
    static final int BARRIER_CHUNK_SEGMENTS = 8;
    /** Arc window around a sample excluded from the neighbouring-arm scan (the sample's own arm). */
    private static final float REFERENCE_STEP_DIVISOR = 2f;
    /** Maximum width change per sample while smoothing (world units per sample). */
    private static final float MAX_WIDTH_STEP_FRACTION = 0.45f;
    /** Samples either side of a smoothing window (9 samples, about 360 units at the default step). */
    private static final int SMOOTH_RADIUS = 4;
    /** Extra lateral margin that keeps a sand edge from cutting a cone/panel footprint. */
    private static final float LANDMARK_EDGE_MARGIN = 18f;
    /** How far before a footprint the edge is pulled when extending past it is too wide. */
    private static final float LANDMARK_BEFORE_MARGIN = 15f;
    /** Largest widening accepted to clear a landmark footprint instead of narrowing before it. */
    private static final float LANDMARK_MAX_WIDEN = 90f;
    /** Lateral step of the ray scan that clamps a sand edge at its first obstruction. */
    private static final float CLAMP_SCAN_STEP = 20f;

    private RunoffPlanner() {
    }

    /** Plans sand and barrier for any circuit given its existing trackside furniture. */
    public static RunoffLayout plan(PracticeTrack track, List<? extends Grandstand> grandstands,
            List<ConePlacement> cones, List<BrakingPanel> panels,
            ProgressInterval pitStraightExclusion, RunoffConfig config) {
        return plan(track,grandstands,cones,panels,pitStraightExclusion,config,false);
    }

    /** Street-circuit mode: no loose sand, keep the exterior rail through an infield pit opening.
     * Existing permanent circuits keep their exact previous surface and barrier geometry. */
    public static RunoffLayout plan(PracticeTrack track, List<? extends Grandstand> grandstands,
            List<ConePlacement> cones, List<BrakingPanel> panels, ProgressInterval pitStraightExclusion,
            RunoffConfig config, boolean streetCircuit) {
        Objects.requireNonNull(track, "track");
        Objects.requireNonNull(grandstands, "grandstands");
        Objects.requireNonNull(cones, "cones");
        Objects.requireNonNull(panels, "panels");
        Objects.requireNonNull(pitStraightExclusion, "pitStraightExclusion");
        Objects.requireNonNull(config, "config");
        if (Math.abs(pitStraightExclusion.length() - track.centerlineLength()) > 1f) {
            throw new IllegalArgumentException(
                    "pit straight exclusion length does not match the track length");
        }

        float length = track.centerlineLength();
        int count = Math.max(32, Math.round(length / config.sampleStep()));
        float step = length / count;
        float inner = track.halfWidth() + TrackSurface.KERB_WIDTH;

        float[] turn = smoothedTurn(track, count, step, config);
        // widths[sideIndex][sample]; sideIndex 0 = left (+), 1 = right (-).
        float[][] widths = desiredWidths(track, count, step, turn, config, pitStraightExclusion);

        ReferencePoints reference = new ReferencePoints(track, config.localExclusionArc());
        clampAgainstCircuit(track, widths, count, step, inner, grandstands, cones, panels,
                reference, config);

        float[] outerLeft = new float[count];
        float[] outerRight = new float[count];
        for (int i = 0; i < count; i++) {
            outerLeft[i] = inner + (streetCircuit ? 0f : widths[0][i]);
            outerRight[i] = inner + (streetCircuit ? 0f : widths[1][i]);
        }
        SandRunoff sand = new SandRunoff(track, config, outerLeft, outerRight);
        GuardBarrier barrier = buildBarrier(track, widths, count, step, inner, grandstands,
                pitStraightExclusion, reference, config,streetCircuit);

        validateOnGrass(track, sand, barrier, count, step, inner);
        return new RunoffLayout(sand, barrier, pitStraightExclusion, config);
    }

    // ------------------------------------------------------------------ desired widths

    private static float[] smoothedTurn(PracticeTrack track, int count, float step,
            RunoffConfig config) {
        float[] raw = new float[count];
        float halfWindow = config.curvatureWindow() / 2f;
        for (int i = 0; i < count; i++) {
            float progress = i * step;
            float delta = headingDegrees(track.tangentAt(progress + halfWindow))
                    - headingDegrees(track.tangentAt(progress - halfWindow));
            raw[i] = shortestArcDegrees(delta);
        }
        float[] smoothed = new float[count];
        int window = 2 * SMOOTH_RADIUS + 1;
        for (int i = 0; i < count; i++) {
            float sum = 0f;
            for (int k = -SMOOTH_RADIUS; k <= SMOOTH_RADIUS; k++) {
                sum += raw[Math.floorMod(i + k, count)];
            }
            smoothed[i] = sum / window;
        }
        return smoothed;
    }

    private static float[][] desiredWidths(PracticeTrack track, int count, float step,
            float[] turn, RunoffConfig config, ProgressInterval pitInterval) {
        float[][] widths = new float[2][count];
        for (int i = 0; i < count; i++) {
            float progress = i * step;
            float intensity = smoothstep(clamp01(
                    Math.abs(turn[i]) / config.curvatureFullTurnDegrees()));
            // Positive heading change turns right; the outside is then the left (+1), matching
            // ConeCurveSelector's outsideSign convention.
            float exteriorSign = turn[i] >= 0f ? 1f : -1f;
            for (int sideIndex = 0; sideIndex < 2; sideIndex++) {
                float sign = sideIndex == 0 ? 1f : -1f;
                float base = sign == exteriorSign
                        ? lerp(config.straightWidthBeyondKerb(),
                                config.maxExteriorWidthBeyondKerb(), intensity)
                        : lerp(config.straightWidthBeyondKerb(),
                                config.interiorWidthBeyondKerb(), intensity);
                float width = base * organicFactor(progress, sign, config);
                if (pitInterval.distanceOutside(progress) >= config.pitTransitionLength()) {
                    width = Math.max(width, config.minWidthBeyondKerb());
                }
                widths[sideIndex][i] = width;
            }
        }
        for (int sideIndex = 0; sideIndex < 2; sideIndex++) {
            smoothCircular(widths[sideIndex], 2);
            limitSlope(widths[sideIndex], MAX_WIDTH_STEP_FRACTION * step);
        }
        // Pit reservation: zero inside the interval, smoothstep taper over the transition.
        for (int i = 0; i < count; i++) {
            float progress = i * step;
            float factor = smoothstep(clamp01(
                    pitInterval.distanceOutside(progress) / config.pitTransitionLength()));
            widths[0][i] *= factor;
            widths[1][i] *= factor;
        }
        return widths;
    }

    /** Deterministic low-frequency ripple; separate phases per side keep the two edges unrelated. */
    private static float organicFactor(float progress, float sign, RunoffConfig config) {
        float phase = sign > 0f ? 0f : 1.93f;
        double wave = 0.55 * Math.sin(progress * (2.0 * Math.PI / 1500.0) + phase)
                + 0.30 * Math.sin(progress * (2.0 * Math.PI / 640.0) + phase * 1.7 + 0.71 * sign)
                + 0.15 * Math.sin(progress * (2.0 * Math.PI / 270.0) + phase * 2.9 + 2.13);
        return 1f + config.organicAmplitude() * (float) wave;
    }

    private static void smoothCircular(float[] values, int radius) {
        int count = values.length;
        float[] copy = values.clone();
        int window = 2 * radius + 1;
        for (int i = 0; i < count; i++) {
            float sum = 0f;
            for (int k = -radius; k <= radius; k++) {
                sum += copy[Math.floorMod(i + k, count)];
            }
            values[i] = sum / window;
        }
    }

    private static void limitSlope(float[] values, float maxDelta) {
        int count = values.length;
        for (int pass = 0; pass < 3; pass++) {
            for (int i = 0; i < count; i++) {
                int previous = Math.floorMod(i - 1, count);
                float delta = values[i] - values[previous];
                if (delta > maxDelta) {
                    values[i] = values[previous] + maxDelta;
                } else if (delta < -maxDelta) {
                    values[i] = values[previous] - maxDelta;
                }
            }
            for (int i = count - 1; i >= 0; i--) {
                int next = Math.floorMod(i + 1, count);
                float delta = values[i] - values[next];
                if (delta > maxDelta) {
                    values[i] = values[next] + maxDelta;
                } else if (delta < -maxDelta) {
                    values[i] = values[next] - maxDelta;
                }
            }
        }
    }

    // ------------------------------------------------------------------ clamping

    private static void clampAgainstCircuit(PracticeTrack track, float[][] widths, int count,
            float step, float inner, List<? extends Grandstand> grandstands,
            List<ConePlacement> cones, List<BrakingPanel> panels, ReferencePoints reference,
            RunoffConfig config) {
        clearLandmarks(track, widths, count, step, inner, cones, panels, config);
        float forbiddenOther = track.halfWidth() + TrackSurface.KERB_WIDTH
                + config.neighborClearanceBeyondKerb();
        for (int sideIndex = 0; sideIndex < 2; sideIndex++) {
            float sign = sideIndex == 0 ? 1f : -1f;
            for (int i = 0; i < count; i++) {
                float width = widths[sideIndex][i];
                if (width <= 0f) {
                    continue;
                }
                float progress = i * step;
                TrackPoint point = track.pointAt(progress);
                TrackPoint tangent = track.tangentAt(progress);
                float leftX = -tangent.y();
                float leftY = tangent.x();
                float desired = inner + width;
                // The clearance predicate is not monotonic along the ray: a desired edge can
                // sit clear *beyond* a grandstand while the band between kerb and edge passes
                // through it. Scan from the kerb outward and clamp at the first obstruction, so
                // the band always stops before whatever blocks it.
                if (!sandPointClear(point, leftX, leftY, sign, inner + 1f, progress,
                        forbiddenOther, grandstands, reference, config)) {
                    widths[sideIndex][i] = 0f;
                    continue;
                }
                float lastClear = inner;
                float blockedAt = -1f;
                for (float lateral = inner + CLAMP_SCAN_STEP; lateral < desired;
                        lateral += CLAMP_SCAN_STEP) {
                    if (!sandPointClear(point, leftX, leftY, sign, lateral, progress,
                            forbiddenOther, grandstands, reference, config)) {
                        blockedAt = lateral;
                        break;
                    }
                    lastClear = lateral;
                }
                if (blockedAt < 0f) {
                    if (sandPointClear(point, leftX, leftY, sign, desired, progress,
                            forbiddenOther, grandstands, reference, config)) {
                        continue;
                    }
                    blockedAt = desired;
                }
                float low = lastClear;
                float high = blockedAt;
                for (int iteration = 0; iteration < 10; iteration++) {
                    float middle = (low + high) * 0.5f;
                    if (sandPointClear(point, leftX, leftY, sign, middle, progress,
                            forbiddenOther, grandstands, reference, config)) {
                        low = middle;
                    } else {
                        high = middle;
                    }
                }
                widths[sideIndex][i] = Math.max(0f, low - inner);
            }
        }
        // Hard clamps can step the edge; re-limit slopes without widening past a clamp: only
        // ever pull a sample toward its neighbours, never push it outward.
        for (int sideIndex = 0; sideIndex < 2; sideIndex++) {
            pullInSteepSteps(widths[sideIndex], MAX_WIDTH_STEP_FRACTION * step);
        }
    }

    private static boolean sandPointClear(TrackPoint point, float leftX, float leftY,
            float sign, float absoluteLateral, float progress, float forbiddenOther,
            List<? extends Grandstand> grandstands, ReferencePoints reference,
            RunoffConfig config) {
        float x = point.x() + leftX * sign * absoluteLateral;
        float y = point.y() + leftY * sign * absoluteLateral;
        if (reference.distanceToOtherArms(x, y, progress) < forbiddenOther) {
            return false;
        }
        return distanceToGrandstands(x, y, grandstands) >= config.grandstandSandMargin();
    }

    /**
     * Keeps the sand edge from cutting through a cone or braking-panel footprint. When the edge
     * would land inside the footprint's expanded zone it is moved past the footprint (preferred,
     * so the furniture sits in the sand) or, if that needs too much extra width, pulled before
     * it. Landmarks already fully inside or fully outside the band are untouched.
     */
    private static void clearLandmarks(PracticeTrack track, float[][] widths, int count,
            float step, float inner, List<ConePlacement> cones, List<BrakingPanel> panels,
            RunoffConfig config) {
        record Landmark(float progress, float sign, float innerAbs, float outerAbs) {
        }
        List<Landmark> landmarks = new ArrayList<>();
        for (ConePlacement cone : cones) {
            landmarks.add(new Landmark(cone.progress(), Math.signum(cone.lateralOffset()),
                    Math.abs(cone.lateralOffset()) - ConePlacement.HALF_EXTENT,
                    Math.abs(cone.lateralOffset()) + ConePlacement.HALF_EXTENT));
        }
        for (BrakingPanel panel : panels) {
            // The panel rectangle is world-axis aligned (see BrakingPanelPlanner); project its
            // half extents onto the lateral axis at its own progress to get the footprint band.
            float signedLateral = track.lateralDistanceAt(panel.position().x(),
                    panel.position().y());
            TrackPoint tangent = track.tangentAt(panel.progress());
            float halfAcross = BrakingPanelPlanner.PANEL_WIDTH_ACROSS / 2f
                    * Math.abs(-tangent.y()) + BrakingPanelPlanner.PANEL_LENGTH_ALONG / 2f
                            * Math.abs(tangent.x());
            float centreAbs = Math.abs(signedLateral);
            landmarks.add(new Landmark(panel.progress(), panel.side().sign(),
                    centreAbs - halfAcross, centreAbs + halfAcross));
        }
        for (Landmark landmark : landmarks) {
            int sideIndex = landmark.sign() > 0f ? 0 : 1;
            int centre = Math.floorMod(Math.round(landmark.progress() / step), count);
            float outer = inner + widths[sideIndex][centre];
            float edgeLow = landmark.innerAbs() - LANDMARK_BEFORE_MARGIN;
            float edgeHigh = landmark.outerAbs() + LANDMARK_EDGE_MARGIN;
            if (outer <= edgeLow || outer >= edgeHigh) {
                continue; // edge already clear of the footprint
            }
            float target = edgeHigh - outer <= LANDMARK_MAX_WIDEN
                    ? edgeHigh
                    : Math.max(inner, edgeLow);
            float targetWidth = Math.max(0f, target - inner);
            for (int offset = -2; offset <= 2; offset++) {
                int index = Math.floorMod(centre + offset, count);
                float blend = 1f - Math.abs(offset) / 3f;
                widths[sideIndex][index] = lerp(widths[sideIndex][index], targetWidth, blend);
            }
        }
    }

    private static void pullInSteepSteps(float[] widths, float maxDelta) {
        int count = widths.length;
        for (int pass = 0; pass < 3; pass++) {
            for (int i = 0; i < count; i++) {
                int previous = Math.floorMod(i - 1, count);
                int next = Math.floorMod(i + 1, count);
                float limit = Math.min(widths[previous], widths[next]) + maxDelta;
                if (widths[i] > limit && widths[i] > 0f) {
                    widths[i] = Math.max(0f, limit);
                }
            }
        }
    }

    // ------------------------------------------------------------------ barrier

    private static GuardBarrier buildBarrier(PracticeTrack track, float[][] widths, int count,
            float step, float inner, List<? extends Grandstand> grandstands,
            ProgressInterval pitInterval, ReferencePoints reference, RunoffConfig config, boolean preservePitExterior) {
        // The interior-offset radius must use a short heading window: over a long window an
        // S-transition averages opposite bends away and can hide a tight local radius where the
        // offset curve would cusp. Eighty units with a 3-sample smoothing tracks the local bend.
        float[] localTurn = new float[count];
        for (int i = 0; i < count; i++) {
            float progress = i * step;
            float delta = headingDegrees(track.tangentAt(progress + 40f))
                    - headingDegrees(track.tangentAt(progress - 40f));
            localTurn[i] = shortestArcDegrees(delta);
        }
        float[] smoothedLocalTurn = new float[count];
        for (int i = 0; i < count; i++) {
            smoothedLocalTurn[i] = (localTurn[Math.floorMod(i - 1, count)] + localTurn[i]
                    + localTurn[Math.floorMod(i + 1, count)]) / 3f;
        }
        float barrierLateral = inner
                + TrackDistanceScale.metresToWorldUnits(config.barrierDistanceMetres());
        float forbiddenOther = track.halfWidth() + TrackSurface.KERB_WIDTH
                + config.neighborClearanceBeyondKerb();
        List<GuardBarrier.Run> runs = new ArrayList<>();
        List<TrackObstacle> obstacles = new ArrayList<>();

        for (int sideIndex = 0; sideIndex < 2; sideIndex++) {
            float sign = sideIndex == 0 ? 1f : -1f;
            GuardBarrier.Point[] points = new GuardBarrier.Point[count];
            boolean[] present = new boolean[count];
            for (int i = 0; i < count; i++) {
                float progress = i * step;
                TrackPoint point = track.pointAt(progress);
                TrackPoint tangent = track.tangentAt(progress);
                float leftX = -tangent.y();
                float leftY = tangent.x();
                float x = point.x() + leftX * sign * barrierLateral;
                float y = point.y() + leftY * sign * barrierLateral;
                points[i] = new GuardBarrier.Point(progress, x, y, -leftX * sign, -leftY * sign);
                boolean preserve=preservePitExterior && sideIndex==0 && pitInterval.contains(progress);
                present[i] = (widths[sideIndex][i] > 0f || preserve)
                        && interiorRadiusAllows(smoothedLocalTurn[i], 80f, sign, barrierLateral, config)
                        && (!pitInterval.contains(progress)||preserve)
                        && reference.distanceToOtherArms(x, y, progress) >= forbiddenOther
                        && distanceToGrandstands(x, y, grandstands)
                                >= config.grandstandBarrierClearance();
            }
            boolean[] segmentPresent = new boolean[count];
            for (int i = 0; i < count; i++) {
                int next = (i + 1) % count;
                if (!present[i] || !present[next]) {
                    continue;
                }
                float midX = (points[i].x() + points[next].x()) * 0.5f;
                float midY = (points[i].y() + points[next].y()) * 0.5f;
                float midProgress = (points[i].progress()
                        + points[next].progress() + (next == 0 ? track.centerlineLength() : 0f))
                        * 0.5f;
                // Geometric guard: on an offset curve that folds, the chord between samples
                // stops advancing along the track tangent. Rejecting those chords keeps every
                // emitted quad convex whatever the local curvature estimate said.
                TrackPoint midTangent = track.tangentAt(midProgress);
                float chordX = points[next].x() - points[i].x();
                float chordY = points[next].y() - points[i].y();
                float forward = chordX * midTangent.x() + chordY * midTangent.y();
                segmentPresent[i] = forward > step * 0.25f
                        && (!pitInterval.contains(midProgress)||preservePitExterior&&sideIndex==0)
                        && reference.distanceToOtherArms(midX, midY, midProgress) >= forbiddenOther
                        && distanceToGrandstands(midX, midY, grandstands)
                                >= config.grandstandBarrierClearance() * 0.75f;
            }
            runs.addAll(buildRuns(points, segmentPresent, track.centerlineLength(), sideIndex == 0
                    ? TrackSide.LEFT_OF_TRAVEL : TrackSide.RIGHT_OF_TRAVEL));
        }

        int postSpacing = Math.max(1, Math.round(config.barrierPostSpacing() / step));
        int leftSequence = 0;
        int rightSequence = 0;
        for (GuardBarrier.Run run : runs) {
            List<ConvexPolygon> pieces = new ArrayList<>();
            String prefix = "BARRIER-" + (run.side() == TrackSide.LEFT_OF_TRAVEL ? "L" : "R") + "-";
            for (int i = 0; i < run.segmentCount(); i++) {
                GuardBarrier.Point a = run.points().get(i);
                GuardBarrier.Point b = run.points().get(i + 1);
                pieces.add(segmentPiece(a, b, config.barrierThickness()));
                if (pieces.size() == BARRIER_CHUNK_SEGMENTS || i == run.segmentCount() - 1) {
                    int sequence = run.side() == TrackSide.LEFT_OF_TRAVEL
                            ? ++leftSequence : ++rightSequence;
                    obstacles.add(new StaticObstacle(
                            prefix + String.format("%03d", sequence),
                            GuardBarrier.MATERIAL, pieces));
                    pieces = new ArrayList<>();
                }
            }
        }
        return new GuardBarrier(runs, obstacles, config.barrierThickness(), postSpacing);
    }

    /**
     * On the inside of a curve the barrier is an offset curve of radius {@code R - lateral};
     * below {@link RunoffConfig#minInteriorBarrierRadius()} the rail would bunch or fold, so the
     * segment is omitted. The outside of a curve always grows the radius and is unaffected.
     */
    private static boolean interiorRadiusAllows(float turnDegrees, float windowArc, float sign,
            float barrierLateral, RunoffConfig config) {
        float exteriorSign = turnDegrees >= 0f ? 1f : -1f;
        if (sign == exteriorSign) {
            return true;
        }
        double turnRadians = Math.toRadians(Math.abs(turnDegrees));
        if (turnRadians < 1e-6) {
            return true;
        }
        float radius = (float) (windowArc / turnRadians);
        return radius - barrierLateral >= config.minInteriorBarrierRadius();
    }

    static ConvexPolygon segmentPiece(GuardBarrier.Point a, GuardBarrier.Point b,
            float thickness) {
        float half = thickness / 2f;
        return new ConvexPolygon(List.of(
                new Vec2(a.x() + a.normalTowardTrackX() * half,
                        a.y() + a.normalTowardTrackY() * half),
                new Vec2(a.x() - a.normalTowardTrackX() * half,
                        a.y() - a.normalTowardTrackY() * half),
                new Vec2(b.x() - b.normalTowardTrackX() * half,
                        b.y() - b.normalTowardTrackY() * half),
                new Vec2(b.x() + b.normalTowardTrackX() * half,
                        b.y() + b.normalTowardTrackY() * half)));
    }

    /** Splits circular segment presence into maximal runs, starting after a gap when one exists. */
    private static List<GuardBarrier.Run> buildRuns(GuardBarrier.Point[] points,
            boolean[] segmentPresent, float length, TrackSide side) {
        int count = points.length;
        int presentCount = 0;
        for (boolean present : segmentPresent) {
            if (present) {
                presentCount++;
            }
        }
        List<GuardBarrier.Run> runs = new ArrayList<>();
        if (presentCount == 0) {
            return runs;
        }
        if (presentCount == count) {
            List<GuardBarrier.Point> loop = new ArrayList<>(count + 1);
            for (GuardBarrier.Point point : points) {
                loop.add(point);
            }
            GuardBarrier.Point first = points[0];
            loop.add(new GuardBarrier.Point(length, first.x(), first.y(),
                    first.normalTowardTrackX(), first.normalTowardTrackY()));
            runs.add(new GuardBarrier.Run(side, loop));
            return runs;
        }
        int start = 0;
        for (int i = 0; i < count; i++) {
            if (!segmentPresent[i]) {
                start = (i + 1) % count;
                break;
            }
        }
        List<GuardBarrier.Point> current = new ArrayList<>();
        current.add(points[start]);
        for (int offset = 1; offset <= count; offset++) {
            int segment = Math.floorMod(start + offset - 1, count);
            int pointIndex = Math.floorMod(start + offset, count);
            if (segmentPresent[segment]) {
                current.add(points[pointIndex]);
            } else {
                if (current.size() >= 2) {
                    runs.add(new GuardBarrier.Run(side, current));
                }
                current = new ArrayList<>();
                current.add(points[pointIndex]);
            }
        }
        if (current.size() >= 2) {
            runs.add(new GuardBarrier.Run(side, current));
        }
        return runs;
    }

    // ------------------------------------------------------------------ validation

    private static void validateOnGrass(PracticeTrack track, SandRunoff sand,
            GuardBarrier barrier, int count, float step, float inner) {
        TrackSurface surface = new TrackSurface(track);
        for (int sideIndex = 0; sideIndex < 2; sideIndex++) {
            TrackSide side = sideIndex == 0
                    ? TrackSide.LEFT_OF_TRAVEL : TrackSide.RIGHT_OF_TRAVEL;
            float sign = side.sign();
            for (int i = 0; i < count; i++) {
                float outer = sand.outerLateralAtSample(i, side);
                if (outer <= inner) {
                    continue;
                }
                TrackPoint point = track.pointAt(i * step);
                TrackPoint tangent = track.tangentAt(i * step);
                float x = point.x() - tangent.y() * sign * outer;
                float y = point.y() + tangent.x() * sign * outer;
                if (surface.isAsphaltLike(x, y)) {
                    throw new IllegalStateException("sand edge invades asphalt/kerb at progress "
                            + (i * step) + " side " + side);
                }
            }
        }
        for (TrackObstacle obstacle : barrier.obstacles()) {
            for (ConvexPolygon piece : obstacle.pieces()) {
                for (Vec2 vertex : piece.vertices()) {
                    if (surface.isAsphaltLike(vertex.x(), vertex.y())) {
                        throw new IllegalStateException("barrier " + obstacle.id()
                                + " invades asphalt/kerb");
                    }
                }
                if (surface.isAsphaltLike(piece.centroid().x(), piece.centroid().y())) {
                    throw new IllegalStateException("barrier " + obstacle.id()
                            + " centroid invades asphalt/kerb");
                }
            }
        }
    }

    // ------------------------------------------------------------------ distances

    /** Minimum distance from a point to any grandstand piece (zero inside a footprint). */
    static float distanceToGrandstands(float x, float y,
            List<? extends Grandstand> grandstands) {
        float best = Float.MAX_VALUE;
        for (Grandstand grandstand : grandstands) {
            for (ConvexPolygon piece : grandstand.pieces()) {
                float lowerBound = distanceToAabb(x, y, piece.bounds());
                if (lowerBound >= best) {
                    continue;
                }
                best = Math.min(best, distanceToConvexPolygon(x, y, piece));
            }
        }
        return best == Float.MAX_VALUE ? Float.POSITIVE_INFINITY : best;
    }

    private static float distanceToConvexPolygon(float x, float y, ConvexPolygon piece) {
        if (piece.contains(x, y)) {
            return 0f;
        }
        float best = Float.MAX_VALUE;
        int vertices = piece.vertexCount();
        for (int i = 0; i < vertices; i++) {
            Vec2 a = piece.vertex(i);
            Vec2 b = piece.vertex((i + 1) % vertices);
            best = Math.min(best, pointSegmentDistance(x, y, a.x(), a.y(), b.x(), b.y()));
        }
        return best;
    }

    private static float pointSegmentDistance(float px, float py, float ax, float ay,
            float bx, float by) {
        float dx = bx - ax;
        float dy = by - ay;
        float lengthSquared = dx * dx + dy * dy;
        float t = lengthSquared <= 0f ? 0f
                : clamp01(((px - ax) * dx + (py - ay) * dy) / lengthSquared);
        return (float) Math.hypot(px - (ax + dx * t), py - (ay + dy * t));
    }

    private static float distanceToAabb(float x, float y,
            com.davidpe.overdriverally.domain.collision.Aabb bounds) {
        float dx = x < bounds.minX() ? bounds.minX() - x : Math.max(0f, x - bounds.maxX());
        float dy = y < bounds.minY() ? bounds.minY() - y : Math.max(0f, y - bounds.maxY());
        return (float) Math.hypot(dx, dy);
    }

    /** Coarse centreline reference sampled at half the planning step for neighbour queries. */
    static final class ReferencePoints {
        private final float[] xs;
        private final float[] ys;
        private final float length;
        private final float localExclusionArc;

        ReferencePoints(PracticeTrack track, float localExclusionArc) {
            float referenceStep = RunoffConfig.DEFAULT.sampleStep() / REFERENCE_STEP_DIVISOR;
            int count = Math.max(64, Math.round(track.centerlineLength() / referenceStep));
            float step = track.centerlineLength() / count;
            this.xs = new float[count];
            this.ys = new float[count];
            for (int i = 0; i < count; i++) {
                TrackPoint point = track.pointAt(i * step);
                xs[i] = point.x();
                ys[i] = point.y();
            }
            this.length = track.centerlineLength();
            this.localExclusionArc = localExclusionArc;
        }

        /** Minimum distance to centreline samples outside the local arc window around progress. */
        float distanceToOtherArms(float x, float y, float progress) {
            float bestSquared = Float.MAX_VALUE;
            int count = xs.length;
            for (int i = 0; i < count; i++) {
                float arc = Math.abs(progress - i * (length / count));
                arc = arc % length;
                arc = Math.min(arc, length - arc);
                if (arc < localExclusionArc) {
                    continue;
                }
                float dx = xs[i] - x;
                float dy = ys[i] - y;
                float squared = dx * dx + dy * dy;
                if (squared < bestSquared) {
                    bestSquared = squared;
                }
            }
            return bestSquared == Float.MAX_VALUE ? Float.POSITIVE_INFINITY
                    : (float) Math.sqrt(bestSquared);
        }
    }

    // ------------------------------------------------------------------ small helpers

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

    private static float lerp(float from, float to, float fraction) {
        return from + (to - from) * fraction;
    }

    private static float clamp01(float value) {
        return Math.max(0f, Math.min(1f, value));
    }

    private static float smoothstep(float value) {
        float t = clamp01(value);
        return t * t * (3f - 2f * t);
    }
}
