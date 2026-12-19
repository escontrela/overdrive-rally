package com.davidpe.overdriverally.domain.track;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Deterministic cone configuration for the active Practice Track.
 *
 * <p>The generic {@link ConeCurveSelector} chooses the tightest separated minor curves from the
 * real centerline. {@link ConeTrackPlanner} then places two or three small cones on the outer
 * shoulder of each one and validates every footprint against the whole circuit. The returned
 * placements are immutable circuit data; flight, topple and roll state lives in the session.
 *
 * <p>OVE-104 deliberately touches no other circuit dimension: centerline, width, kerbs, panels,
 * grandstands, spawn, gates, timing, camera, HUD and car tuning stay unchanged. Because the cones
 * add a new recoverable obstacle to the driving surface, the layout identity advances to
 * {@code practice-track-monza-v6} (later superseded by the OVE-132 runoff revision, which
 * preserves the v6 file untouched like every earlier revision).
 *
 * <p>OVE-165 appends the {@link PracticeTrackCenterlineCones} row on the S08 straight before the
 * S09 U-turn, after the shoulder groups, so their ids and order are unchanged. The knockable row
 * creates no shortcut and no invalid lap, and a clean line exists on both sides of it, so the
 * active record identity ({@code practice-track-monza-v9}) is deliberately preserved.
 */
public final class PracticeTrackCones {

    /** Number of groups selected from the tightest minor curves. */
    public static final int GROUP_COUNT = 3;
    /** Cones per group. */
    public static final int CONES_PER_GROUP = 3;
    /** Arc separation between consecutive cones of one group, world units. */
    public static final float CONE_SPACING = 26f;
    /** Grass gap between the outer kerb and the nearest cone footprint edge, world units. */
    public static final float LATERAL_CLEARANCE = 20f;

    private PracticeTrackCones() {
    }

    /**
     * Builds the validated cone placements used by render and collision. Distinct minor curves
     * are tried tightest-first; a combination that would overlap a grandstand, panel, gate, spawn
     * or another cone is skipped deterministically. The active route has enough separated bends
     * to publish three groups, and a two-group fallback keeps the contract for tighter circuits.
     * The OVE-165 centerline row is then appended and cross-checked against the shoulder groups.
     */
    public static List<ConePlacement> create(PracticeTrack track, List<BrakingPanel> panels,
            List<? extends Grandstand> grandstands, Spawn spawn, FinishLine finishLine) {
        Objects.requireNonNull(track, "track");
        List<ConeCurveSelector.MinorCurve> curves = distinctCurves(track);
        if (curves.size() < 2) {
            throw new IllegalStateException("The circuit needs at least two minor curves for cones");
        }
        for (int a = 0; a < curves.size(); a++) {
            for (int b = a + 1; b < curves.size(); b++) {
                for (int c = b + 1; c < curves.size(); c++) {
                    List<ConePlacement> placements = tryCombination(track,
                            List.of(curves.get(a), curves.get(b), curves.get(c)),
                            panels, grandstands, spawn, finishLine);
                    if (placements != null) {
                        return withCenterlineRow(track, placements, panels, grandstands, spawn,
                                finishLine);
                    }
                }
            }
        }
        for (int a = 0; a < curves.size(); a++) {
            for (int b = a + 1; b < curves.size(); b++) {
                List<ConePlacement> placements = tryCombination(track,
                        List.of(curves.get(a), curves.get(b)),
                        panels, grandstands, spawn, finishLine);
                if (placements != null) {
                    return withCenterlineRow(track, placements, panels, grandstands, spawn,
                            finishLine);
                }
            }
        }
        throw new IllegalStateException("No safe cone group combination exists on this circuit");
    }

    /**
     * Appends the OVE-165 centerline row after the shoulder groups and checks that no centerline
     * footprint comes within the shared cone gap of a shoulder footprint.
     */
    private static List<ConePlacement> withCenterlineRow(PracticeTrack track,
            List<ConePlacement> shoulderCones, List<BrakingPanel> panels,
            List<? extends Grandstand> grandstands, Spawn spawn, FinishLine finishLine) {
        List<ConePlacement> row = PracticeTrackCenterlineCones.create(track, panels, grandstands,
                spawn, finishLine);
        for (ConePlacement centerline : row) {
            for (ConePlacement shoulder : shoulderCones) {
                if (centerline.bounds().expanded(ConeTrackPlanner.MIN_CONE_GAP)
                        .intersects(shoulder.bounds())) {
                    throw new IllegalStateException("Centerline cone " + centerline.id()
                            + " overlaps shoulder cone " + shoulder.id());
                }
            }
        }
        List<ConePlacement> all = new ArrayList<>(shoulderCones.size() + row.size());
        all.addAll(shoulderCones);
        all.addAll(row);
        return List.copyOf(all);
    }

    private static List<ConePlacement> tryCombination(PracticeTrack track,
            List<ConeCurveSelector.MinorCurve> curves, List<BrakingPanel> panels,
            List<? extends Grandstand> grandstands, Spawn spawn, FinishLine finishLine) {
        List<ConeGroupRequest> requests = new ArrayList<>(curves.size());
        for (int index = 0; index < curves.size(); index++) {
            ConeCurveSelector.MinorCurve curve = curves.get(index);
            requests.add(new ConeGroupRequest("CONE-G" + (index + 1), curve.progress(),
                    curve.outsideSign(), CONES_PER_GROUP, CONE_SPACING, LATERAL_CLEARANCE));
        }
        try {
            return ConeTrackPlanner.plan(track, requests, panels, grandstands, spawn, finishLine);
        } catch (IllegalStateException | IllegalArgumentException unsafe) {
            return null;
        }
    }

    private static List<ConeCurveSelector.MinorCurve> distinctCurves(PracticeTrack track) {
        List<ConeCurveSelector.MinorCurve> distinct = new ArrayList<>();
        for (ConeCurveSelector.MinorCurve candidate : ConeCurveSelector.candidates(track)) {
            boolean separated = true;
            for (ConeCurveSelector.MinorCurve chosen : distinct) {
                float distance = Math.abs(candidate.progress() - chosen.progress());
                distance = Math.min(distance, track.centerlineLength() - distance);
                if (distance < ConeCurveSelector.MIN_GROUP_SEPARATION) {
                    separated = false;
                    break;
                }
            }
            if (separated) {
                distinct.add(candidate);
            }
        }
        return List.copyOf(distinct);
    }
}
