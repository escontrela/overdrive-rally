package com.davidpe.overdriverally.domain.race;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.track.PitLaneLayout;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * OVE-143: pit lane as a second valid route — canonical coverage without jumps or double
 * counting, finish crossed once inside the lane, stop/reverse/repeat and grass shortcuts earning
 * nothing, and the main route unchanged.
 */
final class CheckpointLapTrackerPitTest {

  private static final TrackDefinition DEFINITION = TrackDefinition.FIRST_CIRCUIT;
  private static final PracticeTrack TRACK = DEFINITION.track();
  private static final PitLaneLayout PIT = DEFINITION.pitLane();
  private static final float LENGTH = TRACK.centerlineLength();
  private static final double STEP_SECONDS = 0.05;
  private static final float MAIN_STEP = 200f;

  private static TrackPoint mainPoint(float canonical) {
    return TRACK.pointAt(canonical);
  }

  private static TrackPoint offsetPoint(float canonical, float lateral) {
    TrackPoint centre = TRACK.pointAt(canonical);
    TrackPoint tangent = TRACK.tangentAt(canonical);
    return new TrackPoint(centre.x() - tangent.y() * lateral,
        centre.y() + tangent.x() * lateral);
  }

  /** Main-centreline lap points from just after the finish back to just before it. */
  private static List<TrackPoint> mainLap() {
    List<TrackPoint> points = new ArrayList<>();
    for (float progress = 0f; progress < LENGTH; progress += MAIN_STEP) {
      points.add(mainPoint(progress));
    }
    return points;
  }

  /** Lap points that take the pit branch between fork and merge (finish crossed in the lane). */
  private static List<TrackPoint> pitLap() {
    List<TrackPoint> points = new ArrayList<>();
    float fork = PIT.forkProgress();
    float merge = PIT.mergeProgress();
    float span = PIT.canonicalSpanLength();
    for (TrackPoint point : mainLap()) {
      float relative = (TRACK.progressAt(point.x(), point.y()) - fork) % LENGTH;
      if (relative < 0f) {
        relative += LENGTH;
      }
      if (relative > MAIN_STEP && relative < span - MAIN_STEP) {
        continue; // replaced by the pit branch below
      }
      points.add(point);
    }
    // Insert the sampled pit centreline at the fork position.
    int insertion = 0;
    for (int i = 0; i < points.size(); i++) {
      TrackPoint point = points.get(i);
      float relative = (TRACK.progressAt(point.x(), point.y()) - fork) % LENGTH;
      if (relative < 0f) {
        relative += LENGTH;
      }
      if (relative <= MAIN_STEP) {
        insertion = i + 1;
      }
    }
    List<TrackPoint> branch = new ArrayList<>();
    for (int i = 0; i < PIT.sampleCount(); i++) {
      branch.add(new TrackPoint(PIT.centreXAt(i), PIT.centreYAt(i)));
    }
    points.addAll(insertion, branch);
    return points;
  }

  private static void stepPath(CheckpointLapTracker tracker, List<TrackPoint> points) {
    for (int i = 1; i < points.size(); i++) {
      TrackPoint from = points.get(i - 1);
      TrackPoint to = points.get(i);
      tracker.step(from.x(), from.y(), to.x(), to.y(), STEP_SECONDS);
    }
  }

  /** Drives one full main lap so the next finish crossing is a timed attempt. */
  private static CheckpointLapTracker armedTracker() {
    CheckpointLapTracker tracker = new CheckpointLapTracker(DEFINITION);
    List<TrackPoint> lap = mainLap();
    stepPath(tracker, lap);
    TrackPoint last = lap.get(lap.size() - 1);
    TrackPoint start = lap.get(0);
    tracker.step(last.x(), last.y(), start.x(), start.y(), STEP_SECONDS); // arms CURRENT
    assertTrue(tracker.timer().running(), "first finish crossing arms the timer");
    assertEquals(0, tracker.timer().completedLaps());
    return tracker;
  }

  @Test
  void fullLapThroughThePitLaneIsValid() {
    CheckpointLapTracker tracker = armedTracker();
    List<TrackPoint> lap = pitLap();
    stepPath(tracker, lap);
    TrackPoint last = lap.get(lap.size() - 1);
    TrackPoint start = lap.get(0);
    tracker.step(last.x(), last.y(), start.x(), start.y(), STEP_SECONDS);
    assertEquals(1, tracker.timer().completedLaps(), "lap via boxes completes exactly once");
    assertFalse(tracker.timer().lastLapInvalid(), "entering boxes must not invalidate the lap");
    assertTrue(tracker.timer().lastSeconds() > 0d, "time kept running through the lane");
  }

  @Test
  void fullLapOnTheMainRouteIsStillValid() {
    CheckpointLapTracker tracker = armedTracker();
    List<TrackPoint> lap = mainLap();
    stepPath(tracker, lap);
    TrackPoint last = lap.get(lap.size() - 1);
    TrackPoint start = lap.get(0);
    tracker.step(last.x(), last.y(), start.x(), start.y(), STEP_SECONDS);
    assertEquals(1, tracker.timer().completedLaps());
    assertFalse(tracker.timer().lastLapInvalid());
  }

  @Test
  void pitCoverageMatchesTheCanonicalSpanWithoutExtraCredit() {
    // Fresh trackers armed at the same finish, driven only across the fork->merge interval:
    // both routes must credit (almost) the same canonical cells.
    CheckpointLapTracker main = armedTracker();
    float fork = PIT.forkProgress();
    float span = PIT.canonicalSpanLength();
    TrackPoint previous = mainPoint(fork);
    for (float along = MAIN_STEP; along <= span; along += MAIN_STEP) {
      TrackPoint next = mainPoint(fork + along);
      main.step(previous.x(), previous.y(), next.x(), next.y(), STEP_SECONDS);
      previous = next;
    }
    CheckpointLapTracker pit = armedTracker();
    for (int i = 1; i < PIT.sampleCount(); i++) {
      pit.step(PIT.centreXAt(i - 1), PIT.centreYAt(i - 1), PIT.centreXAt(i), PIT.centreYAt(i),
          STEP_SECONDS);
    }
    // The span drive crosses the finish, which closes the (gate-less) attempt and resets the
    // coverage union on BOTH trackers alike; what remains credited is the post-finish share
    // (merge progress 1500 of 40584 ≈ 0.037). Equality is the agreement that matters here.
    float postFinishShare = PIT.mergeProgress() / LENGTH;
    assertEquals(postFinishShare, main.coverageFraction(), 0.01f,
        "main route credits the post-finish canonical cells");
    assertEquals(main.coverageFraction(), pit.coverageFraction(), 0.01f,
        "pit route credits the same canonical cells, no more");
    assertTrue(span > 0f);
  }

  @Test
  void stoppingInsideTheLaneAdvancesNothing() {
    CheckpointLapTracker tracker = armedTracker();
    int sample = PIT.sampleCount() / 2;
    float x = PIT.centreXAt(sample);
    float y = PIT.centreYAt(sample);
    tracker.step(x, y, x, y, STEP_SECONDS);
    float coverage = tracker.coverageFraction();
    int nextGate = tracker.nextGateIndex();
    for (int i = 0; i < 20; i++) {
      tracker.step(x, y, x, y, STEP_SECONDS);
    }
    assertEquals(coverage, tracker.coverageFraction(), 0f, "parked in boxes: no % advance");
    assertEquals(nextGate, tracker.nextGateIndex());
  }

  @Test
  void grassShortcutAlongTheSeparationStripEarnsNoCoverage() {
    CheckpointLapTracker tracker = armedTracker();
    float before = tracker.coverageFraction();
    // Full-offset stretch only (inside the entry ramp the drivable band legitimately sweeps
    // across the strip: that diagonal IS the fork mouth, not a shortcut).
    TrackPoint previous = offsetPoint(PIT.forkProgress() + 1200f, -165f);
    for (float along = 1300f; along <= 2200f; along += 100f) {
      TrackPoint next = offsetPoint(PIT.forkProgress() + along, -165f);
      tracker.step(previous.x(), previous.y(), next.x(), next.y(), STEP_SECONDS);
      previous = next;
    }
    assertEquals(before, tracker.coverageFraction(), 0f,
        "cutting the separation grass must not score pit coverage");
  }

  @Test
  void forwardFinishCrossingBeyondTheApronDoesNotTrigger() {
    CheckpointLapTracker tracker = armedTracker();
    // Crossing the finish longitude at lateral -700 (past the apron edge -600): no event —
    // had it triggered, the gate-less attempt would have closed as invalid.
    TrackPoint east = offsetPoint(LENGTH - 300f, -700f);
    TrackPoint west = offsetPoint(300f, -700f);
    tracker.step(east.x(), east.y(), west.x(), west.y(), STEP_SECONDS);
    assertEquals(0, tracker.timer().completedLaps());
    assertFalse(tracker.timer().lastLapInvalid(), "no finish event beyond the apron");
    assertTrue(tracker.timer().running());
  }

  @Test
  void reverseCrossingOfTheExtendedFinishDoesNotCompleteAnything() {
    CheckpointLapTracker tracker = armedTracker();
    int beforeFinish = sampleNearCanonical(LENGTH - 150f);
    int afterFinish = sampleNearCanonical(150f);
    float fromX = PIT.centreXAt(afterFinish);
    float fromY = PIT.centreYAt(afterFinish);
    float toX = PIT.centreXAt(beforeFinish);
    float toY = PIT.centreYAt(beforeFinish);
    tracker.step(fromX, fromY, toX, toY, STEP_SECONDS); // eastward: against driving direction
    assertEquals(0, tracker.timer().completedLaps());
    assertFalse(tracker.timer().lastLapInvalid(), "reverse crossing is not an attempt close");
  }

  @Test
  void repeatedForwardCrossingsInTheLaneCannotDuplicateALap() {
    CheckpointLapTracker tracker = armedTracker();
    int beforeFinish = sampleNearCanonical(LENGTH - 150f);
    int afterFinish = sampleNearCanonical(150f);
    // Forward across the extended finish without gates: closes the attempt as invalid once.
    stepPit(tracker, beforeFinish, afterFinish);
    assertEquals(0, tracker.timer().completedLaps());
    assertTrue(tracker.timer().lastLapInvalid());
    // Back over it in reverse (silent), then forward again: still no gifted lap.
    stepPit(tracker, afterFinish, beforeFinish);
    stepPit(tracker, beforeFinish, afterFinish);
    assertEquals(0, tracker.timer().completedLaps(), "oscillation grants no lap");
    assertTrue(tracker.timer().lastLapInvalid());
  }

  private static void stepPit(CheckpointLapTracker tracker, int from, int to) {
    tracker.step(PIT.centreXAt(from), PIT.centreYAt(from), PIT.centreXAt(to), PIT.centreYAt(to),
        STEP_SECONDS);
  }

  private static int sampleNearCanonical(float canonical) {
    int best = 0;
    float bestDistance = Float.MAX_VALUE;
    for (int i = 0; i < PIT.sampleCount(); i++) {
      float distance = Math.abs(PIT.canonicalAtSample(i) - canonical);
      distance = Math.min(distance, LENGTH - distance);
      if (distance < bestDistance) {
        bestDistance = distance;
        best = i;
      }
    }
    return best;
  }
}
