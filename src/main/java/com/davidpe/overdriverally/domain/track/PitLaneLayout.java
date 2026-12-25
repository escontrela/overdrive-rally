package com.davidpe.overdriverally.domain.track;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Immutable parallel pit-lane geometry derived from the authoritative {@link PracticeTrack}
 * (OVE-139/OVE-142). The pit centreline forks from the main centreline at {@link #forkProgress()},
 * ramps smoothly to the full lateral offset, runs parallel through the finish straight and
 * merges back at {@link #mergeProgress()}; every sample is built from the same centreline
 * points/tangents the rest of the circuit uses, so render, sampling and progress can never
 * disagree about a boundary.
 *
 * <p><b>Canonical progress.</b> {@link #canonicalProgressAt(float, float)} maps a world point to
 * the main circuit's arc-length interval {@code [fork, merge]} (wrap-aware) by its position along
 * the pit centreline: the mapping is monotonic, coincides with the main progress at both anchors,
 * and therefore never jumps or double-counts when the car crosses between the two surfaces.
 * Stopping inside the lane does not advance it and reversing lowers it, exactly like the main
 * route.
 *
 * <p><b>Drivable band.</b> {@link #isDrivable(float, float)} classifies against the sampled pit
 * centreline explicitly (nearest segment, asymmetric half-widths from {@link PitLaneConfig})
 * rather than projecting onto the main centreline, whose nearest arm can change far into the
 * infield. At the anchors the band cross-section coincides with the main asphalt cross-section
 * (centre and width), so the fork and merge are continuous with no square shoulder or seam.
 */
public final class PitLaneLayout {

    private final PracticeTrack track;
    private final PitLaneConfig config;
    private final boolean empty;
    private final float forkProgress;
    private final float fullFromProgress;
    private final float fullToProgress;
    private final float mergeProgress;
    private final float canonicalSpan;
    private final float[] xs;
    private final float[] ys;
    private final float[] tangentXs;
    private final float[] tangentYs;
    private final float[] centreLaterals;
    private final float[] edgeTowardLaterals;
    private final float[] circulationLaterals;
    private final float[] edgeAwayLaterals;
    private final float[] canonicalAt;
    private final float[] arcAt;
    private final float pitArcLength;
    private final List<PitBuilding> buildings;
    private final List<PitSeparationBlock> separationBlocks;

    private PitLaneLayout(PracticeTrack track, PitLaneConfig config, boolean empty,
            float forkProgress, float fullFromProgress, float fullToProgress, float mergeProgress,
            float canonicalSpan, float[] xs, float[] ys, float[] tangentXs, float[] tangentYs,
            float[] centreLaterals, float[] edgeTowardLaterals, float[] circulationLaterals,
            float[] edgeAwayLaterals, float[] canonicalAt, float[] arcAt, float pitArcLength,
            List<PitBuilding> buildings, List<PitSeparationBlock> separationBlocks) {
        this.track = track;
        this.config = config;
        this.empty = empty;
        this.forkProgress = forkProgress;
        this.fullFromProgress = fullFromProgress;
        this.fullToProgress = fullToProgress;
        this.mergeProgress = mergeProgress;
        this.canonicalSpan = canonicalSpan;
        this.xs = xs;
        this.ys = ys;
        this.tangentXs = tangentXs;
        this.tangentYs = tangentYs;
        this.centreLaterals = centreLaterals;
        this.edgeTowardLaterals = edgeTowardLaterals;
        this.circulationLaterals = circulationLaterals;
        this.edgeAwayLaterals = edgeAwayLaterals;
        this.canonicalAt = canonicalAt;
        this.arcAt = arcAt;
        this.pitArcLength = pitArcLength;
        this.buildings = buildings;
        this.separationBlocks = separationBlocks;
    }

    /** Layout with no pit lane anywhere, for circuits and tests that opt out. */
    public static PitLaneLayout empty(PracticeTrack track) {
        Objects.requireNonNull(track, "track");
        float[] none = new float[0];
        return new PitLaneLayout(track, PitLaneConfig.defaults(), true, 0f, 0f, 0f, 0f, 0f,
                none, none, none, none, none, none, none, none, none, none, 0f, List.of(), List.of());
    }

    /**
     * Builds the sampled pit centreline between the anchors. Anchor order is validated in
     * unwrapped driving direction from the fork: fork &lt; full-from &lt; full-to &lt; merge,
     * with the whole canonical span shorter than half the circuit.
     */
    public static PitLaneLayout of(PracticeTrack track, PitLaneConfig config, float forkProgress,
            float fullFromProgress, float fullToProgress, float mergeProgress,
            List<PitBuilding> buildings, List<PitSeparationBlock> separationBlocks) {
        Objects.requireNonNull(track, "track");
        Objects.requireNonNull(config, "config");
        Objects.requireNonNull(buildings, "buildings");
        Objects.requireNonNull(separationBlocks, "separationBlocks");
        float length = track.centerlineLength();
        float fork = wrap(forkProgress, length);
        float rampIn = forwardDistance(fork, fullFromProgress, length);
        float full = forwardDistance(fork, fullToProgress, length);
        float span = forwardDistance(fork, mergeProgress, length);
        if (!(rampIn > 0f) || !(full > rampIn) || !(span > full)) {
            throw new IllegalArgumentException(
                    "pit anchors must order fork < full-from < full-to < merge along the route");
        }
        if (span >= length * 0.5f) {
            throw new IllegalArgumentException("pit canonical span must stay below half the circuit");
        }
        float rampOutStart = full;
        int steps = Math.max(2, (int) Math.ceil(span / config.sampleStep()));
        float[] xs = new float[steps + 1];
        float[] ys = new float[steps + 1];
        float[] txs = new float[steps + 1];
        float[] tys = new float[steps + 1];
        float[] lats = new float[steps + 1];
        float[] edgeToward = new float[steps + 1];
        float[] circulation = new float[steps + 1];
        float[] edgeAway = new float[steps + 1];
        float[] canonical = new float[steps + 1];
        float[] arc = new float[steps + 1];
        float accumulated = 0f;
        float previousX = 0f;
        float previousY = 0f;
        for (int i = 0; i <= steps; i++) {
            float along = span * i / steps;
            float progress = wrap(fork + along, length);
            TrackPoint centre = track.pointAt(progress);
            TrackPoint tangent = track.tangentAt(progress);
            float lateral = centreLateralAt(along, rampIn, rampOutStart, span,
                    config.laneCentreLateral());
            float leftX = -tangent.y();
            float leftY = tangent.x();
            float x = centre.x() + leftX * lateral;
            float y = centre.y() + leftY * lateral;
            if (i > 0) {
                accumulated += (float) Math.hypot(x - previousX, y - previousY);
            }
            previousX = x;
            previousY = y;
            xs[i] = x;
            ys[i] = y;
            txs[i] = tangent.x();
            tys[i] = tangent.y();
            lats[i] = lateral;
            // Band edges taper at the anchors (OVE-144 seam): at fork/merge both half-widths
            // shrink to the main asphalt half-width, so the band cross-section there is exactly
            // the main-track cross-section (same centre, same width, same tangent) and widens
            // with the ramp instead of starting/ending as a rectangular slab protruding past
            // the main edges. The circulation/apron boundary tapers with the toward edge, so
            // the apron depth is zero at the anchors and grows with the ramp. Render and
            // physics share these stored values. Anchor halves are clamped to the configured
            // halves so a hypothetical wider main track can never invert the band.
            float taper = config.laneCentreLateral() == 0f ? 1f
                    : Math.max(0f, Math.min(1f, lateral / config.laneCentreLateral()));
            float anchorTowardHalf = Math.min(track.halfWidth(), config.laneInnerHalfWidth());
            float anchorAwayHalf = Math.min(track.halfWidth(), config.laneOuterHalfWidth());
            float towardHalf = anchorTowardHalf
                    + (config.laneInnerHalfWidth() - anchorTowardHalf) * taper;
            float awayHalf = anchorAwayHalf
                    + (config.laneOuterHalfWidth() - anchorAwayHalf) * taper;
            edgeToward[i] = lateral - config.sideSign() * towardHalf;
            circulation[i] = lateral + config.sideSign() * towardHalf;
            edgeAway[i] = lateral + config.sideSign() * awayHalf;
            canonical[i] = progress;
            arc[i] = accumulated;
        }
        return new PitLaneLayout(track, config, false, fork, wrap(fullFromProgress, length),
                wrap(fullToProgress, length), wrap(mergeProgress, length), span, xs, ys, txs, tys,
                lats, edgeToward, circulation, edgeAway, canonical, arc, accumulated,
                List.copyOf(buildings), List.copyOf(separationBlocks));
    }

    public PracticeTrack track() {
        return track;
    }

    public PitLaneConfig config() {
        return config;
    }

    /** Painted entry limit derived from the actual lane geometry, absent if there is no pit. */
    public java.util.Optional<PitLaneSpeedMarking> speedMarking() {
        return PitLaneSpeedMarking.plan(this);
    }

    /** True when this circuit has no pit lane; every query then reports the historic surface. */
    public boolean isEmpty() {
        return empty;
    }

    /** Canonical progress where the lane forks from the main centreline. */
    public float forkProgress() {
        return forkProgress;
    }

    /** Canonical progress from which the lane runs at full lateral offset. */
    public float fullFromProgress() {
        return fullFromProgress;
    }

    /** Canonical progress until which the lane runs at full lateral offset. */
    public float fullToProgress() {
        return fullToProgress;
    }

    /** Canonical progress where the lane merges back into the main centreline. */
    public float mergeProgress() {
        return mergeProgress;
    }

    /** Canonical arc length of the interval [fork, merge], wrap-aware. */
    public float canonicalSpanLength() {
        return canonicalSpan;
    }

    /** Arc length of the sampled pit centreline itself (slightly longer than the span). */
    public float pitArcLength() {
        return pitArcLength;
    }

    /** Number of sampled pit-centreline points, fork and merge included. */
    public int sampleCount() {
        return xs.length;
    }

    /** Sampled pit-centre X at {@code index} (fork first, merge last). */
    public float centreXAt(int index) {
        requireSample(index);
        return xs[index];
    }

    /** Sampled pit-centre Y at {@code index} (fork first, merge last). */
    public float centreYAt(int index) {
        requireSample(index);
        return ys[index];
    }

    /** Main-circuit unit tangent X at a sample (before the lateral offset was applied). */
    public float tangentXAt(int index) {
        requireSample(index);
        return tangentXs[index];
    }

    /** Main-circuit unit tangent Y at a sample (before the lateral offset was applied). */
    public float tangentYAt(int index) {
        requireSample(index);
        return tangentYs[index];
    }

    /** Signed lateral offset of a sample from the main centreline. */
    public float centreLateralAtSample(int index) {
        requireSample(index);
        return centreLaterals[index];
    }

    /** Wrapped canonical (main-circuit) progress of a sample. */
    public float canonicalAtSample(int index) {
        requireSample(index);
        return canonicalAt[index];
    }

    /** Pit-centreline arc length at a sample, from the fork. */
    public float arcAtSample(int index) {
        requireSample(index);
        return arcAt[index];
    }

    /** Reusable building modules along this lane, in placement order. */
    public List<PitBuilding> buildings() {
        return buildings;
    }

    /** Separation blocks between the main straight and the lane, in placement order. */
    public List<PitSeparationBlock> separationBlocks() {
        return separationBlocks;
    }

    /**
     * Signed band-edge lateral at a sample: toward the main track or away from it (apron side).
     * Edges taper at the anchors (see {@link #of}); at full offset they are the asymmetric
     * widths of {@link PitLaneConfig}. Renderer and classification share these stored values.
     */
    public float edgeLateralAtSample(int index, boolean towardMain) {
        requireSample(index);
        return towardMain ? edgeTowardLaterals[index] : edgeAwayLaterals[index];
    }

    /**
     * Signed lateral of the circulation/apron boundary at a sample: the outer edge of the
     * asphalt circulation lane, where the concrete apron tint starts. It tapers with the toward
     * edge, so at the fork/merge anchors it coincides with the away edge (apron depth zero,
     * no square apron slab at the seam) and at full offset it is the inner half-width from the
     * pit centreline. The renderer draws the apron between this lateral and the away edge.
     */
    public float circulationLateralAtSample(int index) {
        requireSample(index);
        return circulationLaterals[index];
    }

    /**
     * True if the world point lies inside the drivable pit band (circulation lane plus apron):
     * its projection onto the sampled pit centreline is within the asymmetric half-widths at that
     * arc position. Points outside the fork–merge span, or beyond the band edges, are false even
     * when they sit on the lateral extension of the band.
     */
    public boolean isDrivable(float x, float y) {
        if (!Float.isFinite(x) || !Float.isFinite(y)) {
            throw new IllegalArgumentException("pit lane coordinates must be finite");
        }
        if (empty) {
            return false;
        }
        int segment = nearestSegment(x, y);
        float maxHalf = Math.max(config.laneInnerHalfWidth(), config.laneOuterHalfWidth());
        if (closestDistance(segment, x, y) > maxHalf + 1e-3f) {
            return false; // beyond the fork/merge caps the band does not extend
        }
        float arc = arcAtSegment(segment, x, y);
        float centreLateral = centreLateralAtArc(arc);
        float offset = lateralOffsetAt(segment, arc, x, y);
        float lateral = centreLateral + offset;
        float toward = interpolatedAtArc(edgeTowardLaterals, arc);
        float away = interpolatedAtArc(edgeAwayLaterals, arc);
        float low = Math.min(toward, away);
        float high = Math.max(toward, away);
        return lateral >= low && lateral <= high;
    }

    /**
     * Canonical (main-circuit) progress of the pit-centreline position nearest to the point:
     * monotonic from fork to merge along the sampled centreline, wrap-aware across the finish.
     * Covered distance along the lane therefore maps onto the same canonical interval the main
     * route covers, with no jump at either anchor.
     */
    public float canonicalProgressAt(float x, float y) {
        if (!Float.isFinite(x) || !Float.isFinite(y)) {
            throw new IllegalArgumentException("pit lane coordinates must be finite");
        }
        if (empty) {
            throw new IllegalStateException("an empty pit lane has no canonical progress");
        }
        int segment = nearestSegment(x, y);
        float arc = arcAtSegment(segment, x, y);
        float fraction = pitArcLength <= 0f ? 0f : arc / pitArcLength;
        return wrap(forkProgress + fraction * canonicalSpan, track.centerlineLength());
    }

    // ------------------------------------------------------------------ internals

    private void requireSample(int index) {
        if (index < 0 || index >= xs.length) {
            throw new IndexOutOfBoundsException("pit sample index: " + index);
        }
    }

    /** Index of the segment (sample i → i+1) whose closest point is nearest to (x, y). */
    private int nearestSegment(float x, float y) {
        int best = 0;
        float bestDistance = Float.MAX_VALUE;
        for (int i = 0; i + 1 < xs.length; i++) {
            float closestX = xs[i];
            float closestY = ys[i];
            float dx = xs[i + 1] - xs[i];
            float dy = ys[i + 1] - ys[i];
            float lengthSquared = dx * dx + dy * dy;
            float t = lengthSquared <= 0f ? 0f : ((x - xs[i]) * dx + (y - ys[i]) * dy) / lengthSquared;
            t = Math.max(0f, Math.min(1f, t));
            closestX = xs[i] + dx * t;
            closestY = ys[i] + dy * t;
            float ex = x - closestX;
            float ey = y - closestY;
            float distance = ex * ex + ey * ey;
            if (distance < bestDistance) {
                bestDistance = distance;
                best = i;
            }
        }
        return best;
    }

    /** Euclidean distance from (x, y) to its closest point on {@code segment}. */
    private float closestDistance(int segment, float x, float y) {
        float dx = xs[segment + 1] - xs[segment];
        float dy = ys[segment + 1] - ys[segment];
        float lengthSquared = dx * dx + dy * dy;
        float t = lengthSquared <= 0f ? 0f
                : ((x - xs[segment]) * dx + (y - ys[segment]) * dy) / lengthSquared;
        t = Math.max(0f, Math.min(1f, t));
        float ex = x - (xs[segment] + dx * t);
        float ey = y - (ys[segment] + dy * t);
        return (float) Math.hypot(ex, ey);
    }

    /** Pit-arc position of the projection of (x, y) onto {@code segment}. */
    private float arcAtSegment(int segment, float x, float y) {
        float dx = xs[segment + 1] - xs[segment];
        float dy = ys[segment + 1] - ys[segment];
        float lengthSquared = dx * dx + dy * dy;
        float t = lengthSquared <= 0f ? 0f
                : ((x - xs[segment]) * dx + (y - ys[segment]) * dy) / lengthSquared;
        t = Math.max(0f, Math.min(1f, t));
        return arcAt[segment] + t * (arcAt[segment + 1] - arcAt[segment]);
    }

    /** Signed lateral offset of (x, y) from the pit centreline at its projected arc position. */
    private float lateralOffsetAt(int segment, float arc, float x, float y) {
        float t = arcAt[segment + 1] > arcAt[segment]
                ? (arc - arcAt[segment]) / (arcAt[segment + 1] - arcAt[segment]) : 0f;
        t = Math.max(0f, Math.min(1f, t));
        float closestX = xs[segment] + (xs[segment + 1] - xs[segment]) * t;
        float closestY = ys[segment] + (ys[segment + 1] - ys[segment]) * t;
        float dx = xs[segment + 1] - xs[segment];
        float dy = ys[segment + 1] - ys[segment];
        float length = (float) Math.hypot(dx, dy);
        if (length <= 0f) {
            return 0f;
        }
        float normalX = -dy / length;
        float normalY = dx / length;
        return (x - closestX) * normalX + (y - closestY) * normalY;
    }

    /** Centre lateral interpolated linearly between samples at a pit-arc position. */
    private float centreLateralAtArc(float arc) {
        return interpolatedAtArc(centreLaterals, arc);
    }

    /** Per-sample lateral array interpolated linearly at a pit-arc position. */
    private float interpolatedAtArc(float[] values, float arc) {
        if (values.length == 0) {
            return 0f;
        }
        if (arc <= 0f) {
            return values[0];
        }
        if (arc >= pitArcLength) {
            return values[values.length - 1];
        }
        int low = 0;
        int high = arcAt.length - 1;
        while (low < high) {
            int mid = (low + high + 1) >>> 1;
            if (arcAt[mid] <= arc) {
                low = mid;
            } else {
                high = mid - 1;
            }
        }
        float span = arcAt[low + 1] - arcAt[low];
        float fraction = span <= 0f ? 0f : (arc - arcAt[low]) / span;
        return values[low] + (values[low + 1] - values[low]) * fraction;
    }

    /** Full-offset planner: smoothstep ramps at both ends, constant in between. */
    private static float centreLateralAt(float along, float rampIn, float rampOutStart,
            float span, float fullOffset) {
        if (along <= 0f) {
            return 0f;
        }
        if (along < rampIn) {
            return fullOffset * smoothstep(along / rampIn);
        }
        if (along <= rampOutStart) {
            return fullOffset;
        }
        if (along >= span) {
            return 0f;
        }
        return fullOffset * (1f - smoothstep((along - rampOutStart) / (span - rampOutStart)));
    }

    private static float smoothstep(float t) {
        float clamped = Math.max(0f, Math.min(1f, t));
        return clamped * clamped * (3f - 2f * clamped);
    }

    private static float forwardDistance(float from, float to, float length) {
        float distance = wrap(to, length) - wrap(from, length);
        if (distance < 0f) {
            distance += length;
        }
        return distance;
    }

    private static float wrap(float progress, float length) {
        float wrapped = progress % length;
        return wrapped < 0f ? wrapped + length : wrapped;
    }
}
