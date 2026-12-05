package com.davidpe.overdriverally.domain.race;

import com.davidpe.overdriverally.domain.track.FinishLine;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackGate;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Ordered directional-gate lap validation for the Practice Track. Owns a reusable {@link LapTimer}
 * and consumes the authoritative gates of the active {@link TrackDefinition}.
 *
 * <p><b>Semantics.</b> A first valid start/finish crossing (movement in {@link
 * FinishLine#crossingDirection()}) only arms CURRENT. A lap completes exactly once after every
 * checkpoint gate has been crossed in order and the next valid finish crossing happens. Checkpoint
 * gates must be crossed in the published order; an out-of-order gate is ignored and never advances
 * the sequence, so an omitted gate stays pending. Leaving the asphalt does not reset, freeze or
 * penalize the timer: re-entering the track resumes from the pending gate.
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

    private static final int FINISH = -1;

    private final FinishLine finishLine;
    private final List<TrackGate> gates;
    private final LapTimer timer = new LapTimer();
    private int nextGate;

    public CheckpointLapTracker(TrackDefinition definition) {
        Objects.requireNonNull(definition, "definition");
        this.finishLine = definition.finishLine();
        this.gates = definition.track().checkpoints();
    }

    public LapTimer timer() {
        return timer;
    }

    /** Index of the next expected checkpoint gate; equals the gate count before the finish. */
    int nextGateIndex() {
        return nextGate;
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
        collect(crossings, x0, y0, x1, y1, FINISH, finishLine.start(), finishLine.end(),
                finishLine.crossingDirection());
        for (int i = 0; i < gates.size(); i++) {
            TrackGate gate = gates.get(i);
            collect(crossings, x0, y0, x1, y1, i, gate.start(), gate.end(), gate.crossingDirection());
        }
        crossings.sort(Comparator.comparingDouble(Crossing::fraction));

        double previousFraction = 0.0;
        for (Crossing crossing : crossings) {
            timer.advance(seconds * (crossing.fraction() - previousFraction));
            handle(crossing);
            previousFraction = crossing.fraction();
        }
        timer.advance(seconds * (1.0 - previousFraction));
    }

    private void handle(Crossing crossing) {
        if (crossing.gate() == FINISH) {
            if (!timer.running()) {
                nextGate = 0;
                timer.crossStartFinish(); // first valid crossing only arms CURRENT
            } else if (nextGate == gates.size()) {
                timer.crossStartFinish(); // all gates in order + next valid finish -> one lap
                nextGate = 0;
            }
            return;
        }
        if (!timer.running()) {
            return; // gates before the first valid finish crossing never count
        }
        if (crossing.gate() == nextGate) {
            nextGate++;
        }
    }

    private static void collect(List<Crossing> crossings, float x0, float y0, float x1, float y1,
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
            crossings.add(new Crossing(fraction, gate));
        }
    }

    private static void requireFinite(float x0, float y0, float x1, float y1) {
        if (!Float.isFinite(x0) || !Float.isFinite(y0) || !Float.isFinite(x1) || !Float.isFinite(y1)) {
            throw new IllegalArgumentException("positions must be finite");
        }
    }

    private record Crossing(float fraction, int gate) {
    }
}
