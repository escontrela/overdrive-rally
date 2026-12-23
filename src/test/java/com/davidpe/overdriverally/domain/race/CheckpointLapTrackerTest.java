package com.davidpe.overdriverally.domain.race;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.track.FinishLine;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackGate;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import org.junit.jupiter.api.Test;

/**
 * OVE-68: ordered directional-gate lap validation on the Practice Track. Every test drives the
 * real centerline through the real gates; no oval axes are assumed.
 */
class CheckpointLapTrackerTest {

    private static final PracticeTrack TRACK = PracticeTrack.FIRST_CIRCUIT;
    private static final TrackDefinition DEFINITION = TrackDefinition.FIRST_CIRCUIT;
    private static final float SPEED = 600f; // world units per second
    private static final float STEP = 8f;
    private static final float LENGTH = TRACK.centerlineLength();
    private static final double LAP_SECONDS = LENGTH / SPEED;

    private static CheckpointLapTracker tracker() {
        return new CheckpointLapTracker(DEFINITION);
    }

    /** Drives forward along the centerline and returns the new progress. */
    private static float drive(CheckpointLapTracker tracker, float progress, float distance) {
        return drive(tracker, progress, distance, STEP);
    }

    private static float drive(CheckpointLapTracker tracker, float progress, float distance, float step) {
        return drive(tracker, progress, distance, step, SPEED);
    }

    private static float drive(CheckpointLapTracker tracker, float progress, float distance,
            float step, float speed) {
        float remaining = distance;
        TrackPoint previous = TRACK.pointAt(progress);
        while (Math.abs(remaining) > 1e-3f) {
            float delta = Math.signum(remaining) * Math.min(step, Math.abs(remaining));
            remaining -= delta;
            TrackPoint current = TRACK.pointAt(progress + (distance - remaining));
            tracker.step(previous.x(), previous.y(), current.x(), current.y(), Math.abs(delta) / speed);
            previous = current;
        }
        return progress + distance;
    }

    private static float gateProgress(int index) {
        TrackGate gate = TRACK.checkpoints().get(index);
        return TRACK.progressAt(gate.center().x(), gate.center().y());
    }

    /**
     * Arms the timer, drives past gate 0, jumps across the infield to just before gate 1, then
     * returns to the track. The shortcut skips more than ten percent of the circuit without adding
     * coverage and leaves the car 100 units before the finish.
     */
    private static float driveShortcutLapToNearFinish(CheckpointLapTracker tracker) {
        drive(tracker, LENGTH - 240f, 240f); // arm
        float gate0 = gateProgress(0);
        float gate1 = gateProgress(1);
        drive(tracker, 0f, gate0 + 50f);
        TrackPoint from = TRACK.pointAt(gate0 + 50f);
        TrackPoint to = TRACK.pointAt(gate1 - 50f);
        tracker.step(from.x(), from.y(), to.x(), to.y(), 1.0);
        return drive(tracker, gate1 - 50f, LENGTH - (gate1 - 50f) - 100f);
    }

    @Test
    void sameLapWithModerateMissingCoveragePassesAt85ButFailsAt90() {
        for (int minimum : new int[] {85, 90}) {
            CheckpointLapTracker tracker = new CheckpointLapTracker(DEFINITION,
                    new LapCoverageRequirement(minimum));
            drive(tracker, LENGTH - 240f, 240f); // arm
            float start = gateProgress(0) + 60f;
            float end = start + LENGTH * 0.125f;
            assertTrue(end < gateProgress(1) - 60f, "skip stays between checkpoints");
            drive(tracker, 0f, start);
            TrackPoint a = TRACK.pointAt(start);
            TrackPoint b = TRACK.pointAt(end);
            tracker.step(a.x(), a.y(), b.x(), b.y(), 1.0); // infield, no coverage
            drive(tracker, end, LENGTH - end - 100f);
            assertEquals(TRACK.checkpoints().size(), tracker.nextGateIndex());
            assertTrue(tracker.coverageFraction() > 0.85f && tracker.coverageFraction() < 0.90f,
                    "measured coverage: " + tracker.coverageFraction());
            drive(tracker, LENGTH - 100f, 100f);
            assertEquals(minimum == 85 ? 1 : 0, tracker.timer().completedLaps());
            assertEquals(minimum == 90, tracker.timer().lastLapInvalid());
            assertEquals(minimum == 85 ? 1 : 0, tracker.completedLaps().size());
            assertEquals(0f, tracker.coverageFraction());
        }
    }

    @Test
    void substantialMissingCoverageStillInvalidatesAtDefault() {
        CheckpointLapTracker tracker = tracker();
        drive(tracker, LENGTH - 240f, 240f); // arm
        float start = gateProgress(0) + 60f;
        float end = gateProgress(1) - 60f;
        drive(tracker, 0f, start);
        jumpWithoutCoverage(tracker, start, end);
        float start2 = gateProgress(6) + 60f;
        float end2 = start2 + LENGTH * 0.06f;
        assertTrue(end2 < gateProgress(7) - 60f, "second skip stays between checkpoints");
        drive(tracker, end, start2 - end);
        jumpWithoutCoverage(tracker, start2, end2);
        drive(tracker, end2, LENGTH - end2 - 100f);
        assertEquals(TRACK.checkpoints().size(), tracker.nextGateIndex());
        assertTrue(tracker.coverageFraction() < 0.85f, "coverage: " + tracker.coverageFraction());
        drive(tracker, LENGTH - 100f, 100f);
        assertEquals(0, tracker.timer().completedLaps());
        assertTrue(tracker.timer().lastLapInvalid());
        assertTrue(tracker.completedLaps().isEmpty());
    }

    private static void jumpWithoutCoverage(CheckpointLapTracker tracker, float start, float end) {
        TrackPoint p = TRACK.pointAt(start);
        TrackPoint t = TRACK.tangentAt(start);
        TrackPoint q = TRACK.pointAt(end);
        TrackPoint u = TRACK.tangentAt(end);
        // Lateral excursion and return: travel outside the track, not through its cells.
        float x = p.x() + t.y() * 240f, y = p.y() - t.x() * 240f;
        float x2 = q.x() + u.y() * 240f, y2 = q.y() - u.x() * 240f;
        tracker.step(p.x(), p.y(), x, y, 0.1);
        tracker.step(x, y, x2, y2, 1.0);
        tracker.step(x2, y2, q.x(), q.y(), 0.1);
    }

    @Test
    void defaultCoverageIsEightyFiveAndBoundaryIsInclusive() {
        var requirement = tracker().coverageRequirement();
        assertEquals(85, requirement.minimumPercent());
        assertFalse(requirement.accepts(849, 1000));
        assertTrue(requirement.accepts(850, 1000));
        assertTrue(requirement.accepts(851, 1000));
        assertFalse(new LapCoverageRequirement(100).accepts(999, 1000));
        assertTrue(new LapCoverageRequirement(100).accepts(1000, 1000));
        assertThrows(IllegalArgumentException.class, () -> new LapCoverageRequirement(0));
        assertThrows(IllegalArgumentException.class, () -> new LapCoverageRequirement(101));
    }

    @Test
    void completedHistoryUsesOnlyValidFinishCrossingsAndPreservesSectorTimes() {
        CheckpointLapTracker tracker = tracker();
        float progress = drive(tracker, LENGTH - 240f, 280f);
        assertTrue(tracker.completedLaps().isEmpty());
        progress = drive(tracker, progress, LENGTH);
        var history = tracker.completedLaps();
        assertEquals(1, history.size());
        CompletedLap lap = history.getFirst();
        assertEquals(tracker.timer().lastSeconds(), lap.seconds(), 1e-8);
        assertEquals(lap.seconds(), lap.sector1() + lap.sector2() + lap.sector3(), 1e-8);
        progress = drive(tracker, progress, LENGTH, STEP, 500f);
        assertEquals(2, tracker.completedLaps().size());
        assertEquals(1, history.size(), "a captured snapshot is immutable");
        assertThrows(UnsupportedOperationException.class, () -> history.clear());
        drive(tracker, progress, 200f);
        assertEquals(2, tracker.completedLaps().size(), "incomplete lap is excluded");
        CheckpointLapTracker otherVehicle = tracker();
        assertTrue(otherVehicle.completedLaps().isEmpty(), "independent car/session");
    }

    @Test
    void invalidShortcutDoesNotEnterHistory() {
        CheckpointLapTracker tracker = new CheckpointLapTracker(DEFINITION, new LapCoverageRequirement(90));
        float nearFinish = driveShortcutLapToNearFinish(tracker);
        drive(tracker, nearFinish, 150f);
        assertEquals(0, tracker.timer().completedLaps());
        assertTrue(tracker.completedLaps().isEmpty());
    }

    // ------------------------------------------------------------------ arming

    @Test
    void firstValidFinishCrossingOnlyArmsCurrent() {
        CheckpointLapTracker tracker = tracker();
        assertFalse(tracker.timer().running(), "not armed before the first crossing");
        float progress = drive(tracker, LENGTH - 240f, 200f);
        assertFalse(tracker.timer().running(), "no crossing yet");
        progress = drive(tracker, progress, 80f); // crosses the meta 240 in
        assertTrue(tracker.timer().running(), "first finish crossing arms CURRENT");
        assertEquals(0, tracker.timer().completedLaps());
        assertEquals(0, tracker.nextGateIndex());
        assertEquals(40f / SPEED, tracker.timer().currentSeconds(), 1e-4, "time after the crossing only");
    }

    @Test
    void armingRequiresTheFinishDirection() {
        CheckpointLapTracker tracker = tracker();
        // start past the meta and drive backwards across it: direction is rejected
        float progress = 200f;
        TrackPoint previous = TRACK.pointAt(progress);
        for (int i = 0; i < 50; i++) {
            progress -= 8f;
            TrackPoint current = TRACK.pointAt(progress);
            tracker.step(previous.x(), previous.y(), current.x(), current.y(), 8f / SPEED);
            previous = current;
        }
        assertFalse(tracker.timer().running(), "reverse crossing never arms");
    }

    @Test
    void gatesCrossedBeforeArmingAreNotCounted() {
        CheckpointLapTracker tracker = tracker();
        // one full loop from mid-track: every gate is crossed, then the finish arms at the end
        float progress = drive(tracker, 400f, LENGTH);
        assertTrue(tracker.timer().running());
        assertEquals(0, tracker.nextGateIndex(), "gates before arming are discarded");
        assertEquals(0, tracker.timer().completedLaps());
        drive(tracker, progress, LENGTH);
        assertEquals(1, tracker.timer().completedLaps(), "a full lap is still required");
    }

    // ------------------------------------------------------------------ complete laps

    @Test
    void threeConsecutiveLapsAreCountedInOrder() {
        CheckpointLapTracker tracker = tracker();
        float progress = drive(tracker, LENGTH - 240f, 240f); // arm at the meta
        assertTrue(tracker.timer().running());
        for (int lap = 1; lap <= 3; lap++) {
            progress = drive(tracker, progress, LENGTH);
            assertEquals(lap, tracker.timer().completedLaps(), "lap " + lap);
            assertEquals(0, tracker.nextGateIndex(), "sequence resets after the lap");
        }
        assertEquals(LAP_SECONDS, tracker.timer().lastSeconds(), 0.05);
        assertEquals(LAP_SECONDS, tracker.timer().bestSeconds(), 0.05);
        assertEquals(0.0, tracker.timer().currentSeconds(), 0.05);
        assertFalse(tracker.timer().lastLapInvalid(), "valid laps never leave ERROR");
    }

    @Test
    void fullOnTrackLapReachesTheRequiredCoverageBeforeValidating() {
        CheckpointLapTracker tracker = tracker();
        float progress = drive(tracker, LENGTH - 240f, 240f); // arm
        progress = drive(tracker, progress, LENGTH - 50f);

        assertTrue(tracker.coverageFraction() >= tracker.coverageRequirement().minimumPercent() / 100f,
                "on-track forward driving covers the circuit");
        drive(tracker, progress, 50f);

        assertEquals(1, tracker.timer().completedLaps());
        assertEquals(LAP_SECONDS, tracker.timer().lastSeconds(), 0.05);
        assertFalse(tracker.timer().lastLapInvalid());
    }

    // ------------------------------------------------------------------ sectors

    @Test
    void sectorBoundariesUseTheExistingGateIdsAndResetAtTheFinish() {
        CheckpointLapTracker tracker = tracker();
        SectorTiming sectors = tracker.sectorTiming();
        float gate1End = gateProgress(2); // CP-S03-EXIT
        float gate2End = gateProgress(6); // CP-S07-EXIT

        drive(tracker, LENGTH - 240f, 240f); // arm
        drive(tracker, 0f, gate1End - 40f);
        assertEquals(2, tracker.nextGateIndex(), "S1 is still active before CP-S03-EXIT");
        assertEquals(0, sectors.activeSector());
        assertTrue(Double.isNaN(sectors.completedSeconds(0)));

        drive(tracker, gate1End - 40f, 80f);
        assertEquals(1, sectors.activeSector(), "CP-S03-EXIT completes S1");
        assertTrue(Double.isFinite(sectors.completedSeconds(0)));

        drive(tracker, gate1End + 40f, gate2End - (gate1End + 40f) - 40f);
        assertEquals(1, sectors.activeSector(), "S2 is active until CP-S07-EXIT");
        assertTrue(Double.isNaN(sectors.completedSeconds(1)));

        drive(tracker, gate2End - 40f, 80f);
        assertEquals(2, sectors.activeSector(), "CP-S07-EXIT completes S2");

        drive(tracker, gate2End + 40f, LENGTH - (gate2End + 40f));
        assertEquals(1, tracker.timer().completedLaps());
        assertFalse(tracker.timer().lastLapInvalid());
        assertTrue(Double.isFinite(sectors.bestSeconds(0)));
        assertTrue(Double.isFinite(sectors.bestSeconds(1)));
        assertTrue(Double.isFinite(sectors.bestSeconds(2)));
        assertEquals(0, sectors.activeSector());
        for (int sector = 0; sector < SectorTiming.SECTOR_COUNT; sector++) {
            assertTrue(Double.isNaN(sectors.completedSeconds(sector)),
                    "visible sector times reset at the finish");
        }
    }

    @Test
    void sectorSplitUsesTheSameFractionatedIntervalAsTheLapTimer() {
        CheckpointLapTracker tracker = tracker();
        SectorTiming sectors = tracker.sectorTiming();
        float gate = gateProgress(2);
        drive(tracker, LENGTH - 240f, 240f); // arm
        drive(tracker, 0f, gate - 40f);
        double before = tracker.timer().currentSeconds();
        assertEquals(before, sectors.currentSeconds(), 1e-9);

        TrackPoint from = TRACK.pointAt(gate - 40f);
        TrackPoint to = TRACK.pointAt(gate + 40f);
        TrackGate boundary = TRACK.checkpoints().get(2);
        float moveX = to.x() - from.x();
        float moveY = to.y() - from.y();
        float gateX = boundary.end().x() - boundary.start().x();
        float gateY = boundary.end().y() - boundary.start().y();
        float fraction = ((boundary.start().x() - from.x()) * gateY
                - (boundary.start().y() - from.y()) * gateX)
                / (moveX * gateY - moveY * gateX);
        assertTrue(fraction > 0f && fraction < 1f);

        tracker.step(from.x(), from.y(), to.x(), to.y(), 1.0);

        assertEquals(before + fraction, sectors.completedSeconds(0), 1e-9,
                "S1 gets exactly the interval up to the boundary");
        assertEquals(1.0 - fraction, sectors.currentSeconds(), 1e-9,
                "S2 starts on the exact remainder of the step");
        assertEquals(before + 1.0, tracker.timer().currentSeconds(), 1e-9);
        assertEquals(1, sectors.activeSector());
    }

    @Test
    void offTrackSectorBoundaryDoesNotSplitOrAdvanceTheSequence() {
        CheckpointLapTracker tracker = tracker();
        SectorTiming sectors = tracker.sectorTiming();
        float gate = gateProgress(2);
        drive(tracker, LENGTH - 240f, 240f); // arm
        drive(tracker, 0f, gate - 40f);
        assertEquals(2, tracker.nextGateIndex());

        TrackGate boundary = TRACK.checkpoints().get(2);
        TrackPoint center = boundary.center();
        TrackPoint direction = boundary.crossingDirection();
        float acrossX = -direction.y();
        float acrossY = direction.x();
        // Beyond the new asphalt (97) + kerb (12) but still inside the 127 gate span.
        float across = PracticeTrack.GATE_LATERAL_TOLERANCE - 7f;
        TrackPoint offTrackFrom = new TrackPoint(center.x() - direction.x() * 20f + acrossX * across,
                center.y() - direction.y() * 20f + acrossY * across);
        TrackPoint offTrackTo = new TrackPoint(center.x() + direction.x() * 20f + acrossX * across,
                center.y() + direction.y() * 20f + acrossY * across);
        assertFalse(TRACK.isAsphalt(offTrackFrom.x(), offTrackFrom.y()));
        tracker.step(offTrackFrom.x(), offTrackFrom.y(), offTrackTo.x(), offTrackTo.y(), 0.1);

        assertEquals(2, tracker.nextGateIndex(), "off-track boundary does not advance the gate");
        assertEquals(0, sectors.activeSector(), "off-track boundary does not split S1");
        assertTrue(Double.isNaN(sectors.completedSeconds(0)));

        TrackPoint onFrom = TRACK.pointAt(gate - 20f);
        TrackPoint onTo = TRACK.pointAt(gate + 20f);
        tracker.step(onFrom.x(), onFrom.y(), onTo.x(), onTo.y(), 0.1);
        assertEquals(3, tracker.nextGateIndex());
        assertEquals(1, sectors.activeSector(), "the on-track crossing completes S1");
    }

    @Test
    void invalidLapDiscardsFasterSectorCandidatesAndKeepsSessionBests() {
        CheckpointLapTracker tracker = tracker();
        SectorTiming sectors = tracker.sectorTiming();
        drive(tracker, LENGTH - 240f, 240f); // arm
        drive(tracker, 0f, LENGTH); // valid reference lap
        assertEquals(1, tracker.timer().completedLaps());
        double best1 = sectors.bestSeconds(0);
        double best2 = sectors.bestSeconds(1);
        double best3 = sectors.bestSeconds(2);

        float gate2End = gateProgress(6);
        drive(tracker, 0f, gate2End + 40f, STEP, 1200f);
        assertTrue(sectors.completedSeconds(0) < best1, "faster S1 candidate");
        assertTrue(sectors.completedSeconds(1) < best2, "faster S2 candidate");
        assertTrue(sectors.improved(0));
        assertTrue(sectors.improved(1));

        TrackPoint from = TRACK.pointAt(gate2End + 40f);
        TrackPoint to = TRACK.pointAt(LENGTH - 100f);
        tracker.step(from.x(), from.y(), to.x(), to.y(), 1.0); // infield shortcut, no coverage
        drive(tracker, LENGTH - 100f, 100f, STEP, 1200f); // invalid finish crossing

        assertTrue(tracker.timer().lastLapInvalid());
        assertEquals(1, tracker.timer().completedLaps(), "the invalid lap is not counted");
        assertEquals(best1, sectors.bestSeconds(0), 0.0, "invalid S1 candidate discarded");
        assertEquals(best2, sectors.bestSeconds(1), 0.0, "invalid S2 candidate discarded");
        assertEquals(best3, sectors.bestSeconds(2), 0.0, "invalid S3 candidate discarded");
        assertEquals(0, sectors.activeSector());
        for (int sector = 0; sector < SectorTiming.SECTOR_COUNT; sector++) {
            assertTrue(Double.isNaN(sectors.completedSeconds(sector)));
            assertFalse(sectors.improved(sector));
        }
    }

    @Test
    void seamCrossingIsContinuous() {
        CheckpointLapTracker tracker = tracker();
        // one step that starts just before the seam and ends just after it
        TrackPoint before = TRACK.pointAt(LENGTH - 5f);
        TrackPoint after = TRACK.pointAt(5f);
        tracker.step(before.x(), before.y(), after.x(), after.y(), 10f / SPEED);
        assertTrue(tracker.timer().running(), "seam crossing arms like any other crossing");
        // and a complete loop from there still completes
        drive(tracker, 5f, LENGTH);
        assertEquals(1, tracker.timer().completedLaps());
    }

    // ------------------------------------------------------------------ invalid laps

    @Test
    void finishBounceAndZigzagDoNotCreateLaps() {
        CheckpointLapTracker tracker = tracker();
        float progress = drive(tracker, LENGTH - 240f, 240f); // arm
        for (int i = 0; i < 3; i++) {
            progress = drive(tracker, progress, 120f);          // forward across the meta
            progress = drive(tracker, progress, -160f);         // reverse
        }
        progress = drive(tracker, progress, 120f);
        assertEquals(0, tracker.timer().completedLaps(), "no lap from bouncing on the finish");
        assertTrue(tracker.timer().lastLapInvalid(), "the forward crossing is reported as ERROR");
        assertEquals(0.0, tracker.timer().currentSeconds(), 1e-6,
                "the invalid attempt restarts the timer");
    }

    @Test
    void reverseDrivingDoesNotCompleteResetOrAddCoverage() {
        CheckpointLapTracker tracker = tracker();
        float progress = drive(tracker, LENGTH - 240f, 240f);
        progress = drive(tracker, progress, LENGTH * 0.20f);
        float covered = tracker.coverageFraction();
        double armed = tracker.timer().currentSeconds();
        progress = drive(tracker, progress, -300f); // backwards across the meta
        assertEquals(0, tracker.timer().completedLaps());
        assertTrue(tracker.timer().running(), "reverse does not stop the timer");
        assertTrue(tracker.timer().currentSeconds() > armed, "timer keeps running");
        assertEquals(covered, tracker.coverageFraction(), 1e-6f,
                "reverse movement never adds forward circuit coverage");
    }

    @Test
    void skippedGateInvalidatesTheLapAndResetsTheSequence() {
        CheckpointLapTracker tracker = tracker();
        float progress = drive(tracker, LENGTH - 240f, 240f); // arm
        progress = drive(tracker, progress, gateProgress(2) - 40f); // just before gate 2
        assertEquals(2, tracker.nextGateIndex());

        // cut around gate 2 through the infield (grass), never crossing the gate segment
        float coverageBeforeCut = tracker.coverageFraction();
        float gate = gateProgress(2);
        TrackPoint onTrack = TRACK.pointAt(gate - 24f);
        TrackPoint tangent = TRACK.tangentAt(gate - 24f);
        float leftX = -tangent.y();
        float leftY = tangent.x();
        float infield = -150f; // negative lateral = infield
        TrackPoint cutIn = new TrackPoint(onTrack.x() + leftX * infield, onTrack.y() + leftY * infield);
        tracker.step(onTrack.x(), onTrack.y(), cutIn.x(), cutIn.y(), 0.05);
        TrackPoint after = TRACK.pointAt(gate + 24f);
        TrackPoint afterTangent = TRACK.tangentAt(gate + 24f);
        TrackPoint cutOut = new TrackPoint(after.x() + (-afterTangent.y()) * infield,
                after.y() + afterTangent.x() * infield);
        tracker.step(cutIn.x(), cutIn.y(), cutOut.x(), cutOut.y(), 0.5);
        tracker.step(cutOut.x(), cutOut.y(), after.x(), after.y(), 0.05);

        assertEquals(2, tracker.nextGateIndex(), "omitted gate stays pending");
        assertEquals(coverageBeforeCut, tracker.coverageFraction(), 1e-6f,
                "the off-track cut adds no circuit coverage");
        // finish the rest of the loop and cross the finish: the attempt becomes ERROR
        progress = drive(tracker, gate + 24f, LENGTH - (gate + 24f));
        assertEquals(0, tracker.timer().completedLaps(), "skipped gate blocks the lap");
        assertTrue(tracker.timer().lastLapInvalid(), "the finish crossing reports ERROR");
        assertEquals(0, tracker.nextGateIndex(), "the next lap starts with a clean gate sequence");
        assertEquals(0f, tracker.coverageFraction(), 0f, "coverage resets for the next lap");

        // a clean full lap after the invalid attempt is valid and clears ERROR
        drive(tracker, progress, LENGTH);
        assertEquals(1, tracker.timer().completedLaps(), "valid sequence recompleted");
        assertFalse(tracker.timer().lastLapInvalid());
    }

    @Test
    void grassExitAndReentryKeepsTheTimerRunning() {
        CheckpointLapTracker tracker = tracker();
        float progress = drive(tracker, LENGTH - 240f, 240f);
        progress = drive(tracker, progress, gateProgress(3) + 40f);
        double beforeExit = tracker.timer().currentSeconds();
        float coverageBeforeExit = tracker.coverageFraction();

        // leave the track into the grass, wander, come back without crossing any gate
        TrackPoint p = TRACK.pointAt(progress);
        TrackPoint t = TRACK.tangentAt(progress);
        TrackPoint grass = new TrackPoint(p.x() - t.y() * -260f, p.y() + t.x() * -260f);
        tracker.step(p.x(), p.y(), grass.x(), grass.y(), 0.2);
        tracker.step(grass.x(), grass.y(), grass.x() + 100f, grass.y(), 0.5);
        tracker.step(grass.x() + 100f, grass.y(), grass.x() + 100f, grass.y() - 60f, 0.3);
        TrackPoint back = TRACK.pointAt(progress);
        tracker.step(grass.x() + 100f, grass.y() - 60f, back.x(), back.y(), 0.2);

        assertTrue(tracker.timer().running(), "grass does not freeze the timer");
        assertTrue(tracker.timer().currentSeconds() > beforeExit, "grass time still counts");
        assertEquals(4, tracker.nextGateIndex(), "no gate was skipped");
        assertEquals(coverageBeforeExit, tracker.coverageFraction(), 1e-6f,
                "off-track wandering adds no circuit coverage");

        drive(tracker, progress, LENGTH - (progress % LENGTH));
        assertEquals(1, tracker.timer().completedLaps(), "lap completes after re-entry");
        assertFalse(tracker.timer().lastLapInvalid());
    }

    @Test
    void incompleteLapShowsErrorAndNeverProducesARecord() {
        CheckpointLapTracker tracker = tracker();
        drive(tracker, LENGTH - 240f, 240f); // arm
        float progress = drive(tracker, 0f, gateProgress(1) + 40f); // two gates only
        float coverageBeforeJump = tracker.coverageFraction();
        TrackPoint from = TRACK.pointAt(progress);
        TrackPoint to = TRACK.pointAt(LENGTH - 100f);
        tracker.step(from.x(), from.y(), to.x(), to.y(), 1.0); // infield jump to the finish area
        assertEquals(coverageBeforeJump, tracker.coverageFraction(), 1e-6f,
                "the infield jump adds no coverage");
        drive(tracker, LENGTH - 100f, 100f); // forward across the finish

        assertEquals(0, tracker.timer().completedLaps());
        assertTrue(tracker.timer().lastLapInvalid(), "the short attempt is reported as ERROR");
        assertEquals(0.0, tracker.timer().currentSeconds(), 1e-6, "current restarts from zero");
        assertTrue(Double.isNaN(tracker.timer().lastSeconds()), "no last time");
        assertTrue(Double.isNaN(tracker.timer().bestSeconds()), "no best time");
    }

    @Test
    void offTrackShortcutCoversLessThanNinetyPercentAndInvalidatesTheLap() {
        CheckpointLapTracker tracker = new CheckpointLapTracker(DEFINITION, new LapCoverageRequirement(90));
        float progress = driveShortcutLapToNearFinish(tracker);

        assertTrue(tracker.coverageFraction() < tracker.coverageRequirement().minimumPercent() / 100f,
                "the infield shortcut leaves more than ten percent uncovered");
        drive(tracker, progress, 100f); // forward across the finish

        assertEquals(0, tracker.timer().completedLaps());
        assertTrue(tracker.timer().lastLapInvalid());
        assertTrue(Double.isNaN(tracker.timer().lastSeconds()));
        assertTrue(Double.isNaN(tracker.timer().bestSeconds()));
        assertEquals(0f, tracker.coverageFraction(), 0f);
    }

    @Test
    void validLapAfterErrorClearsItAndContinuesNormally() {
        CheckpointLapTracker tracker = new CheckpointLapTracker(DEFINITION, new LapCoverageRequirement(90));
        float progress = driveShortcutLapToNearFinish(tracker);
        drive(tracker, progress, 100f); // invalid finish crossing
        assertTrue(tracker.timer().lastLapInvalid());

        drive(tracker, LENGTH, LENGTH); // clean lap from the reset finish line

        assertEquals(1, tracker.timer().completedLaps());
        assertFalse(tracker.timer().lastLapInvalid(), "the valid lap clears ERROR");
        assertEquals(LAP_SECONDS, tracker.timer().lastSeconds(), 0.05);
        assertEquals(LAP_SECONDS, tracker.timer().bestSeconds(), 0.05);
    }

    // ------------------------------------------------------------------ timing

    @Test
    void pauseBetweenStepsDoesNotAdvanceTime() {
        CheckpointLapTracker tracker = tracker();
        float progress = drive(tracker, LENGTH - 240f, 240f);
        progress = drive(tracker, progress, LENGTH / 2f);
        double beforePause = tracker.timer().currentSeconds();
        // the caller simply stops stepping (pause / focus loss): no time passes
        assertEquals(beforePause, tracker.timer().currentSeconds(), 0.0);
        drive(tracker, progress, LENGTH / 2f);
        assertEquals(1, tracker.timer().completedLaps());
        assertEquals(LAP_SECONDS, tracker.timer().lastSeconds(), 0.05, "pause excluded from the lap");
    }

    @Test
    void multipleOrderedGateCrossingsInOneStepAdvanceInOrder() {
        CheckpointLapTracker tracker = tracker();
        float progress = drive(tracker, LENGTH - 240f, 240f);
        progress = drive(tracker, progress, gateProgress(1) - 30f); // before S03 entry
        assertEquals(1, tracker.nextGateIndex());
        double before = tracker.timer().currentSeconds();
        TrackPoint from = TRACK.pointAt(gateProgress(1) - 30f);
        TrackPoint to = TRACK.pointAt(gateProgress(2) + 30f); // past S03 exit
        tracker.step(from.x(), from.y(), to.x(), to.y(), 0.5);
        assertEquals(3, tracker.nextGateIndex(), "both gates crossed in order in one step");
        assertEquals(before + 0.5, tracker.timer().currentSeconds(), 1e-4, "time advanced exactly once");
    }

    @Test
    void finishCrossingSplitsTheStepAtTheExactFraction() {
        CheckpointLapTracker tracker = tracker();
        float progress = drive(tracker, LENGTH - 240f, 240f);
        progress = drive(tracker, progress, gateProgress(8) - 40f); // all gates except the last
        assertEquals(8, tracker.nextGateIndex());
        double before = tracker.timer().currentSeconds();

        // A horizontal synthetic step on the bottom straight: it crosses the S09 gate and then
        // the finish (exactly at the finish center for any y between its endpoints).
        TrackGate last = TRACK.checkpoints().get(8);
        FinishLine finish = DEFINITION.finishLine();
        float metaX = finish.center().x();
        float metaY = finish.center().y();
        TrackPoint from = new TrackPoint(last.center().x() + 100f, metaY);
        TrackPoint to = new TrackPoint(metaX - 400f, metaY);
        float gateX = last.start().x()
                + (metaY - last.start().y()) / (last.end().y() - last.start().y())
                * (last.end().x() - last.start().x());
        float gateFraction = (from.x() - gateX) / (from.x() - to.x());
        float finishFraction = (from.x() - metaX) / (from.x() - to.x());
        assertTrue(gateFraction > 0f && gateFraction < finishFraction, "gate before finish");

        tracker.step(from.x(), from.y(), to.x(), to.y(), 1.0);
        assertEquals(before + finishFraction, tracker.timer().lastSeconds(), 1e-4);
        assertEquals(1.0 - finishFraction, tracker.timer().currentSeconds(), 1e-4,
                "the remainder stays in CURRENT");
        assertEquals(1, tracker.timer().completedLaps());
    }

    @Test
    void sameRouteAtThirtySixtyAndOneHundredTwentyFpsGivesTheSameLaps() {
        double[] lastTimes = new double[3];
        int[] fpsValues = {30, 60, 120};
        for (int k = 0; k < fpsValues.length; k++) {
            CheckpointLapTracker tracker = tracker();
            float step = SPEED / fpsValues[k];
            float progress = drive(tracker, LENGTH - 240f, 240f, step);
            for (int lap = 0; lap < 2; lap++) {
                progress = drive(tracker, progress, LENGTH, step);
            }
            assertEquals(2, tracker.timer().completedLaps(), fpsValues[k] + " FPS laps");
            lastTimes[k] = tracker.timer().lastSeconds();
        }
        assertEquals(lastTimes[0], lastTimes[1], 1e-2, "30 vs 60 FPS");
        assertEquals(lastTimes[0], lastTimes[2], 1e-2, "30 vs 120 FPS");
        assertEquals(LAP_SECONDS, lastTimes[2], 0.05);
    }

    // ------------------------------------------------------------------ degenerate input

    @Test
    void rejectsNonFinitePositionsAndInvalidDurations() {
        CheckpointLapTracker tracker = tracker();
        assertThrows(IllegalArgumentException.class, () -> tracker.step(Float.NaN, 0f, 1f, 1f, 0.1));
        assertThrows(IllegalArgumentException.class, () -> tracker.step(0f, 0f, 1f, Float.POSITIVE_INFINITY, 0.1));
        assertThrows(IllegalArgumentException.class, () -> tracker.step(0f, 0f, 1f, 1f, Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> tracker.step(0f, 0f, 1f, 1f, -0.1));
        assertThrows(NullPointerException.class, () -> new CheckpointLapTracker(null));
    }
}
