package com.davidpe.overdriverally.application;

import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.collision.TrackObstacle;
import com.davidpe.overdriverally.domain.track.PitLaneLayout;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import java.util.Objects;
import java.util.List;
import java.util.random.RandomGenerator;

/** Application-owned Practice Track training cycles, driven only by ordinary car actions. */
final class TrainingRivalStint {
  enum State { EXITING_BOXES, ON_TRACK, RETURNING_TO_BOXES, BOXED }

  private static final int MIN_LAPS_PER_STINT = 2;
  private static final int MAX_LAPS_PER_STINT = 5;
  private static final float MIN_BOX_WAIT_SECONDS = 8f;
  private static final float MAX_BOX_WAIT_SECONDS = 20f;
  private static final float BOX_ENTRY_PROGRESS = 100f;
  private static final float BOX_EXIT_PROGRESS = 39_960f;
  private static final float STALL_LATERAL_FROM_CENTRE = -100f;

  private final PracticeTrack track;
  private final PitLaneLayout lane;
  private final RandomGenerator random;
  private final TrainingRivalPilot pilot = new TrainingRivalPilot();
  private final TrackPoint stall;
  private final int stallSample;
  private State state = State.EXITING_BOXES;
  private int lastLaneSample;
  private int lapsAtStintStart;
  private int targetLaps;
  private float boxWaitSeconds;

  TrainingRivalStint(PracticeTrack track, PitLaneLayout lane, RandomGenerator random) {
    this.track = Objects.requireNonNull(track, "track");
    this.lane = Objects.requireNonNull(lane, "lane");
    this.random = Objects.requireNonNull(random, "random");
    this.stallSample = sampleForProgress(BOX_ENTRY_PROGRESS);
    this.stall = pointAtLane(BOX_ENTRY_PROGRESS, STALL_LATERAL_FROM_CENTRE);
    this.lastLaneSample = sampleForProgress(BOX_EXIT_PROGRESS);
    chooseNextStint(0);
    TrackPoint exit = initialPosition();
    if (!lane.isDrivable(exit.x(), exit.y()) || !lane.isDrivable(stall.x(), stall.y())) {
      throw new IllegalStateException("Training rival boxes must stay inside the pit access");
    }
    for (var building : lane.buildings()) {
      if (building.pieces().get(0).contains(exit.x(), exit.y())
          || building.pieces().get(0).contains(stall.x(), stall.y())) {
        throw new IllegalStateException("Training rival boxes overlap a pit building");
      }
    }
  }

  TrackPoint initialPosition() { return pointAtLane(BOX_EXIT_PROGRESS, 75f); }
  State state() { return state; }
  int targetLaps() { return targetLaps; }
  String trafficMode() { return pilot.lastTrafficMode().name(); }
  TrainingRivalPilot.Observation pilotObservation() { return pilot.observation(); }
  int completedLaps(int totalCompletedLaps) {
    return Math.max(0, Math.min(targetLaps, totalCompletedLaps - lapsAtStintStart));
  }
  float boxWaitSeconds() { return state == State.BOXED ? boxWaitSeconds : 0f; }

  void reset() {
    state = State.EXITING_BOXES;
    lastLaneSample = sampleForProgress(BOX_EXIT_PROGRESS);
    chooseNextStint(0);
  }

  DrivingActions actions(Astra.Snapshot car, int totalCompletedLaps, float dtSeconds,
      List<TrainingTrafficDecision.VehicleView> traffic, List<TrackObstacle> obstacles) {
    int completedThisStint = completedLaps(totalCompletedLaps);
    if (state == State.BOXED) {
      boxWaitSeconds = Math.max(0f, boxWaitSeconds - dtSeconds);
      if (boxWaitSeconds == 0f) {
        lastLaneSample = nearestLaneSample(car.x(), car.y());
        chooseNextStint(totalCompletedLaps);
        state = State.EXITING_BOXES;
      } else {
        // Handbrake holds a stopped car without requesting reverse from ReverseGear.
        return new DrivingActions(0f, 0f, 0f, true, true);
      }
    }

    TrackPoint target;
    float targetSpeed = 245f;
    if (state == State.EXITING_BOXES) {
      int i = nearestLaneSample(car.x(), car.y());
      float lateralError = distance(car.x(), car.y(), lane.centreXAt(i), lane.centreYAt(i));
      // Return laterally to the lane center first, at low speed, from the offset service stall.
      target = laneLookAhead(i, lateralError > 35f ? 0f : 220f);
      targetSpeed = lateralError > 35f ? 35f : 100f;
      if (i >= lane.sampleCount() - 2 && distance(car.x(), car.y(),
          lane.centreXAt(lane.sampleCount() - 1), lane.centreYAt(lane.sampleCount() - 1)) < 100f
          && lateralError <= 35f) {
        state = State.ON_TRACK;
      }
    } else if (state == State.ON_TRACK) {
      float progress = track.progressAt(car.x(), car.y());
      // Commit to the pit route only on the last lap of the selected stint. The
      // tracker validates that lap at the finish crossing inside the pit lane;
      // diverting earlier would count a pit-lane lap between every main-track lap.
      if (completedThisStint >= targetLaps - 1
          && progress >= lane.forkProgress() - 250f) {
        state = State.RETURNING_TO_BOXES;
        lastLaneSample = 0;
        target = laneLookAhead(0, 420f);
      } else {
        return pilot.actions(car, track, traffic, obstacles);
      }
    } else {
      int i = nearestLaneSample(car.x(), car.y());
      boolean objectiveComplete = completedThisStint >= targetLaps;
      if (objectiveComplete && i >= stallSample - 2) {
        target = stall;
        targetSpeed = Math.min(70f, distance(car.x(), car.y(), stall.x(), stall.y()) * 0.8f);
        if (distance(car.x(), car.y(), stall.x(), stall.y()) < 75f
            && Math.hypot(car.velocityX(), car.velocityY()) < 18f) {
          state = State.BOXED;
          boxWaitSeconds = MIN_BOX_WAIT_SECONDS
              + random.nextFloat() * (MAX_BOX_WAIT_SECONDS - MIN_BOX_WAIT_SECONDS);
          return new DrivingActions(0f, 0f, 0f, true, true);
        }
      } else {
        // For interim laps, pass the pit lane and rejoin at its real merge point.
        target = laneLookAhead(i, 260f);
        targetSpeed = 105f;
        if (i >= lane.sampleCount() - 2 && distance(car.x(), car.y(),
            lane.centreXAt(lane.sampleCount() - 1), lane.centreYAt(lane.sampleCount() - 1)) < 100f) {
          state = State.ON_TRACK;
        }
      }
    }
    return pilot.actionsToward(car, target, targetSpeed);
  }

  private void chooseNextStint(int totalCompletedLaps) {
    lapsAtStintStart = totalCompletedLaps;
    targetLaps = MIN_LAPS_PER_STINT + random.nextInt(MAX_LAPS_PER_STINT - MIN_LAPS_PER_STINT + 1);
  }

  private TrackPoint pointAtLane(float canonicalProgress, float lateralFromCentre) {
    int nearest = sampleForProgress(canonicalProgress);
    float x = lane.centreXAt(nearest) - lane.tangentYAt(nearest) * lateralFromCentre;
    float y = lane.centreYAt(nearest) + lane.tangentXAt(nearest) * lateralFromCentre;
    return new TrackPoint(x, y);
  }

  private int sampleForProgress(float canonicalProgress) {
    int nearest = 0;
    float best = Float.MAX_VALUE;
    for (int i = 0; i < lane.sampleCount(); i++) {
      float error = Math.abs(lane.canonicalAtSample(i) - canonicalProgress);
      error = Math.min(error, track.centerlineLength() - error);
      if (error < best) { best = error; nearest = i; }
    }
    return nearest;
  }

  private TrackPoint laneLookAhead(int index, float lookAhead) {
    float targetArc = lane.arcAtSample(index) + lookAhead;
    int target = index;
    while (target + 1 < lane.sampleCount() && lane.arcAtSample(target) < targetArc) target++;
    return new TrackPoint(lane.centreXAt(target), lane.centreYAt(target));
  }

  private int nearestLaneSample(float x, float y) {
    int nearest = lastLaneSample;
    float best = Float.MAX_VALUE;
    int from = Math.max(0, lastLaneSample - 3);
    int to = Math.min(lane.sampleCount() - 1, lastLaneSample + 16);
    for (int i = from; i <= to; i++) {
      float distance = distance(x, y, lane.centreXAt(i), lane.centreYAt(i));
      if (distance < best) { best = distance; nearest = i; }
    }
    lastLaneSample = nearest;
    return nearest;
  }

  private static float distance(float x0, float y0, float x1, float y1) {
    return (float) Math.hypot(x1 - x0, y1 - y0);
  }
}
