package com.davidpe.overdriverally.domain.race;

import com.davidpe.overdriverally.domain.track.FinishLine;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackGate;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import com.davidpe.overdriverally.domain.track.PitLaneLayout;
import com.davidpe.overdriverally.domain.track.TrackSurface;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Ordered directional-gate lap validation for the Practice Track. Owns a reusable {@link LapTimer}
 * and consumes the authoritative gates of the active {@link TrackDefinition}.
 *
 * <p><b>Semantics.</b> A first valid start/finish crossing (movement in {@link
 * FinishLine#crossingDirection()}) only arms CURRENT. A lap completes exactly once after every
 * checkpoint gate has been crossed in order and the next forward finish crossing happens, provided
 * the car also covered at least {@link LapCoverageRequirement} of the circuit on track. Checkpoint
 * gates must be crossed in the published order; an out-of-order gate is ignored and never advances
 * the sequence, so an omitted gate makes the lap invalid.
 *
 * <p><b>Coverage.</b> Coverage is the union of arc-length cells traversed while the car centre is on
 * asphalt or kerb and moving forward along the route. Off-track excursions and reverse movement add
 * no coverage, so cutting through the infield or reversing over missed sections cannot manufacture
 * a valid lap. Leaving the track does not freeze the timer; the driver may re-enter and continue
 * collecting the missing forward coverage.
 *
 * <p><b>Pit lane (OVE-143).</b> The parallel pit lane of {@link
 * com.davidpe.overdriverally.domain.track.PitLaneLayout} is a second valid route over the same
 * canonical interval: while the centre is inside the pit band, coverage and progress come from the
 * lane's own monotonic mapping ({@code canonicalProgressAt}), which coincides with the main
 * progress at the fork/merge anchors, so entering, stopping, reversing or leaving adds no jump and
 * never double-counts (cells are a boolean union). The finish segment used for crossings extends
 * across the pit band on the lane side only, so a forward crossing inside the lane completes the
 * lap exactly once, in the same direction rule as the main track; every checkpoint gate keeps its
 * place (on this circuit the last gate precedes the fork, so it needs no equivalent). Grass of the
 * separation strip stays off-route: no global surface exception lets a lateral shortcut score.
 *
 * <p><b>Invalid attempts.</b> Every forward finish crossing after arming closes the attempt. If the
 * gate sequence or the coverage threshold is not met, the timer keeps LAST/BEST unchanged, marks the
 * attempt as invalid (ERROR in the HUD) and restarts CURRENT from zero for the next lap. A later
 * valid lap clears the error normally.
 *
 * <p><b>Geometry.</b> Each crossing is the intersection of the movement segment (previous to
 * current position) with the gate segment; the intersection fraction is kept so several ordered
 * crossings inside one simulation step are processed by increasing fraction, splitting the step
 * duration exactly once per interval. No assumption is made about the finish line being
 * horizontal or crossed toward {@code +Y}; direction comes from {@link
 * FinishLine#crossingDirection()} and each gate's own direction. Never uses distance to a track
 * center or a nearest-segment percentage.
 */
public final class CheckpointLapTracker {

    private static final String SECTOR_1_END_GATE_ID = "CP-S03-EXIT";
    private static final String SECTOR_2_END_GATE_ID = "CP-S07-EXIT";
    private static final int COVERAGE_CELLS = 1000;
    private static final int FINISH = -1;

    private final LapCoverageRequirement coverageRequirement;
    private final FinishLine finishLine;
    /** Effective finish segment for crossings: extended across the pit band when a lane exists. */
    private final TrackPoint finishStart;
    private final TrackPoint finishEnd;
    private final List<TrackGate> gates;
    private final PracticeTrack track;
    private final TrackSurface surface;
    private final LapTimer timer = new LapTimer();
    private final SectorTiming sectors = new SectorTiming();
    private final List<CompletedLap> completedLaps = new ArrayList<>();
    private final boolean[] coverage = new boolean[COVERAGE_CELLS];
    private final int sector1EndGate;
    private final int sector2EndGate;
    private int coveredCells;
    private int nextGate;
    private double elapsedSessionSeconds;
    private double lastCompletionAt = Double.NaN;

    public CheckpointLapTracker(TrackDefinition definition) {
        this(definition, LapCoverageRequirement.TRAINING_DEFAULT);
    }

    public CheckpointLapTracker(TrackDefinition definition, LapCoverageRequirement coverageRequirement) {
        Objects.requireNonNull(definition, "definition");
        this.coverageRequirement = Objects.requireNonNull(coverageRequirement, "coverageRequirement");
        this.finishLine = definition.finishLine();
        TrackPoint[] effectiveFinish = effectiveFinishSegment(definition);
        this.finishStart = effectiveFinish[0];
        this.finishEnd = effectiveFinish[1];
        this.gates = definition.track().checkpoints();
        this.track = definition.track();
        this.surface = new TrackSurface(track, definition.runoff().sand(), definition.pitLane());
        this.sector1EndGate = gateIndex(gates, SECTOR_1_END_GATE_ID);
        this.sector2EndGate = gateIndex(gates, SECTOR_2_END_GATE_ID);
        if (sector1EndGate >= sector2EndGate) {
            throw new IllegalArgumentException("Sector boundaries must follow the driving order");
        }
    }

    public LapCoverageRequirement coverageRequirement() { return coverageRequirement; }

    public LapTimer timer() {
        return timer;
    }

    /** Immutable chronological snapshot; only validated, fully completed laps are retained. */
    public List<CompletedLap> completedLaps() { return List.copyOf(completedLaps); }

    /** Elapsed simulation time since entry; valid completion time is measured on this same clock. */
    public double elapsedSessionSeconds() { return elapsedSessionSeconds; }
    public double lastCompletionAt() { return lastCompletionAt; }

    /** Session-only sector times and bests, updated from the same crossings as the lap timer. */
    public SectorTiming sectorTiming() {
        return sectors;
    }

    /** Index of the next expected checkpoint gate; equals the gate count before the finish. */
    int nextGateIndex() {
        return nextGate;
    }

    /** Share of the circuit covered so far in the current lap attempt, in {@code [0, 1]}. */
    float coverageFraction() {
        return coveredCells / (float) COVERAGE_CELLS;
    }

    /**
     * Advances one simulation step from the previous to the current car position. {@code seconds}
     * is split at every crossing fraction so the timer accounts each interval exactly once.
     */
    public void step(float x0, float y0, float x1, float y1, double seconds) {
        requireFinite(x0, y0, x1, y1);
        if (!Double.isFinite(seconds) || seconds < 0.0) {
            throw new IllegalArgumentException("seconds must be finite and non-negative");
        }
        List<Crossing> crossings = new ArrayList<>(2);
        collect(crossings, x0, y0, x1, y1, FINISH, finishStart, finishEnd,
                finishLine.crossingDirection());
        for (int i = 0; i < gates.size(); i++) {
            TrackGate gate = gates.get(i);
            collect(crossings, x0, y0, x1, y1, i, gate.start(), gate.end(), gate.crossingDirection());
        }
        crossings.sort(Comparator.comparingDouble(Crossing::fraction));

        double previousFraction = 0.0;
        for (Crossing crossing : crossings) {
            accumulateCoverage(x0, y0, x1, y1, previousFraction, crossing.fraction());
            advanceTime(seconds * (crossing.fraction() - previousFraction));
            handle(crossing);
            previousFraction = crossing.fraction();
        }
        accumulateCoverage(x0, y0, x1, y1, previousFraction, 1.0);
        advanceTime(seconds * (1.0 - previousFraction));
    }

    /** Advance the shared clock, but grant no checkpoint, lap or coverage credit. */
    public void advanceWithoutProgress(double seconds) {
        if (!Double.isFinite(seconds) || seconds < 0)
            throw new IllegalArgumentException("seconds must be finite and non-negative");
        advanceTime(seconds);
    }

    private void advanceTime(double seconds) {
        elapsedSessionSeconds += seconds;
        if (timer.running()) {
            sectors.advance(seconds);
        }
        timer.advance(seconds);
    }

    private void handle(Crossing crossing) {
        if (crossing.gate() == FINISH) {
            if (!timer.running()) {
                nextGate = 0;
                resetCoverage();
                sectors.startLap();
                timer.crossStartFinish(); // first valid crossing only arms CURRENT
            } else {
                boolean valid = nextGate == gates.size() && coverageRequirement.accepts(coveredCells, COVERAGE_CELLS);
                if (valid) {
                    int before = timer.completedLaps();
                    timer.crossStartFinish(); // ordered gates + enough coverage -> valid lap
                    if (timer.completedLaps() > before) {
                        lastCompletionAt = elapsedSessionSeconds;
                        completedLaps.add(new CompletedLap(timer.completedLaps(), timer.lastSeconds(),
                                sectors.completedSeconds(0), sectors.completedSeconds(1),
                                sectors.activeSector() == 2 ? sectors.currentSeconds() : Double.NaN));
                    }
                } else {
                    timer.invalidateLap(); // keep LAST/BEST, show ERROR and restart CURRENT
                }
                sectors.finishLap(valid); // commits candidates only for a valid, complete lap
                nextGate = 0;
                resetCoverage();
            }
            return;
        }
        if (!timer.running()) {
            return; // gates before the first valid finish crossing never count
        }
        if (crossing.gate() == nextGate) {
            boolean sectorBoundary = crossing.gate() == sector1EndGate
                    || crossing.gate() == sector2EndGate;
            if (sectorBoundary && !crossing.onTrack()) {
                return; // off-track boundary crossings never split or advance the gate
            }
            if (sectorBoundary) {
                sectors.completeSector();
            }
            nextGate++;
        }
    }

    /** Adds coverage for the movement fraction inside one timer interval. */
    private void accumulateCoverage(float x0, float y0, float x1, float y1,
            double fromFraction, double toFraction) {
        if (!timer.running() || toFraction <= fromFraction) {
            return;
        }
        float from = (float) fromFraction;
        float to = (float) toFraction;
        accumulateCoverage(
                x0 + (x1 - x0) * from, y0 + (y1 - y0) * from,
                x0 + (x1 - x0) * to, y0 + (y1 - y0) * to);
    }

    private void accumulateCoverage(float x0, float y0, float x1, float y1) {
        float moveX = x1 - x0;
        float moveY = y1 - y0;
        if (moveX == 0f && moveY == 0f) {
            return;
        }
        float middleX = (x0 + x1) * 0.5f;
        float middleY = (y0 + y1) * 0.5f;
        if (!surface.isDrivableAsphalt(x0, y0) || !surface.isDrivableAsphalt(middleX, middleY)
                || !surface.isDrivableAsphalt(x1, y1)) {
            return; // grass distance never counts as circuit coverage (pit band does, OVE-143)
        }
        float length = track.centerlineLength();
        float from = routeProgress(x0, y0);
        float to = routeProgress(x1, y1);
        float delta = to - from;
        if (delta <= -length * 0.5f) {
            delta += length;
        } else if (delta >= length * 0.5f) {
            delta -= length;
        }
        if (delta <= 0f) {
            return; // reverse or stationary progress never counts
        }
        float middleProgress = from + delta * 0.5f;
        if (middleProgress >= length) {
            middleProgress -= length;
        }
        TrackPoint tangent = track.tangentAt(middleProgress);
        if (moveX * tangent.x() + moveY * tangent.y() <= 0f) {
            return; // movement must follow the circuit direction
        }
        markCoverage(from, delta);
    }

    private void markCoverage(float from, float delta) {
        float length = track.centerlineLength();
        float normalizedFrom = from % length;
        if (normalizedFrom < 0f) {
            normalizedFrom += length;
        }
        float endProgress = normalizedFrom + delta;
        int startCell = cellAt(normalizedFrom, length);
        int endCell = cellAt(endProgress, length);
        if (endProgress < length) {
            markCells(startCell, endCell);
        } else {
            markCells(startCell, COVERAGE_CELLS - 1);
            markCells(0, endCell);
        }
    }

    private void markCells(int startCell, int endCell) {
        for (int cell = startCell; cell <= endCell; cell++) {
            if (!coverage[cell]) {
                coverage[cell] = true;
                coveredCells++;
            }
        }
    }

    private static int cellAt(float progress, float length) {
        float wrapped = progress % length;
        if (wrapped < 0f) {
            wrapped += length;
        }
        int cell = (int) (wrapped / length * COVERAGE_CELLS);
        return Math.max(0, Math.min(COVERAGE_CELLS - 1, cell));
    }

    private void resetCoverage() {
        if (coveredCells == 0) {
            return;
        }
        Arrays.fill(coverage, false);
        coveredCells = 0;
    }

    /**
     * Canonical circuit progress of a drivable point: inside the pit band the lane's own
     * monotonic mapping (continuous with the main progress at fork/merge), on the main track the
     * centreline projection. Callers gate with {@link TrackSurface#isDrivableAsphalt} first.
     */
    private float routeProgress(float x, float y) {
        return surface.canonicalProgressAt(x, y);
    }

    /**
     * Finish segment used for crossings: when the circuit has a pit lane, the endpoint on the
     * lane side extends across the whole pit band (lane plus apron, with a small margin), so a
     * forward crossing inside the boxes counts exactly like one on the main track. Without a
     * lane the authoritative segment is returned unchanged.
     */
    private static TrackPoint[] effectiveFinishSegment(TrackDefinition definition) {
        FinishLine finish = definition.finishLine();
        PitLaneLayout lane = definition.pitLane();
        if (lane.isEmpty()) {
            return new TrackPoint[] {finish.start(), finish.end()};
        }
        PracticeTrack track = definition.track();
        float side = lane.config().sideSign();
        float targetLateral = lane.config().laneCentreLateral()
                + side * (lane.config().laneOuterHalfWidth() + 25f);
        float startLateral = track.lateralDistanceAt(finish.start().x(), finish.start().y());
        float endLateral = track.lateralDistanceAt(finish.end().x(), finish.end().y());
        boolean startIsPitSide = Math.abs(startLateral - targetLateral)
                < Math.abs(endLateral - targetLateral);
        TrackPoint pitEndpoint = startIsPitSide ? finish.start() : finish.end();
        float endpointLateral = startIsPitSide ? startLateral : endLateral;
        TrackPoint direction = finish.crossingDirection();
        float normalX = -direction.y();
        float normalY = direction.x();
        float shift = targetLateral - endpointLateral;
        TrackPoint extended = new TrackPoint(pitEndpoint.x() + normalX * shift,
                pitEndpoint.y() + normalY * shift);
        return startIsPitSide
                ? new TrackPoint[] {extended, finish.end()}
                : new TrackPoint[] {finish.start(), extended};
    }

    private void collect(List<Crossing> crossings, float x0, float y0, float x1, float y1,
            int gate, TrackPoint start, TrackPoint end, TrackPoint direction) {
        float moveX = x1 - x0;
        float moveY = y1 - y0;
        if (moveX == 0f && moveY == 0f) {
            return;
        }
        if (moveX * direction.x() + moveY * direction.y() <= 0f) {
            return; // reverse crossing never counts
        }
        float gateX = end.x() - start.x();
        float gateY = end.y() - start.y();
        float denominator = moveX * gateY - moveY * gateX;
        if (denominator == 0f) {
            return; // parallel
        }
        float fraction = ((start.x() - x0) * gateY - (start.y() - y0) * gateX) / denominator;
        float onGate = ((start.x() - x0) * moveY - (start.y() - y0) * moveX) / denominator;
        // fraction in (0, 1]: a step starting exactly on a gate does not count it twice
        if (fraction > 0f && fraction <= 1f && onGate >= 0f && onGate <= 1f) {
            float crossingX = x0 + moveX * fraction;
            float crossingY = y0 + moveY * fraction;
            boolean onTrack = surface.isAsphaltLike(crossingX, crossingY);
            crossings.add(new Crossing(fraction, gate, onTrack));
        }
    }

    private static int gateIndex(List<TrackGate> gates, String id) {
        for (int i = 0; i < gates.size(); i++) {
            if (id.equals(gates.get(i).id())) {
                return i;
            }
        }
        throw new IllegalArgumentException("Track is missing sector gate " + id);
    }

    private static void requireFinite(float x0, float y0, float x1, float y1) {
        if (!Float.isFinite(x0) || !Float.isFinite(y0) || !Float.isFinite(x1) || !Float.isFinite(y1)) {
            throw new IllegalArgumentException("positions must be finite");
        }
    }

    private record Crossing(float fraction, int gate, boolean onTrack) {
    }
}
