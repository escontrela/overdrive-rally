package com.davidpe.overdriverally.application;

import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.track.PitLaneLayout;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.TrackPoint;

/** One deterministic Practice Track rival stint, wholly driven by ordinary player actions. */
final class TrainingRivalStint {
  enum State { EXITING_BOXES, ON_TRACK, RETURNING_TO_BOXES, BOXED }

  private static final float BOX_ENTRY_PROGRESS = 100f;
  private static final float BOX_EXIT_PROGRESS = 39_960f;
  private static final float STALL_LATERAL_FROM_CENTRE = -100f;
  private final PracticeTrack track;
  private final PitLaneLayout lane;
  private final TrainingRivalPilot pilot = new TrainingRivalPilot();
  private final TrackPoint stall;
  private final int stallSample;
  private State state = State.EXITING_BOXES;
  private int lastLaneSample;

  TrainingRivalStint(PracticeTrack track, PitLaneLayout lane) {
    this.track = track;
    this.lane = lane;
    this.stallSample = sampleForProgress(BOX_ENTRY_PROGRESS);
    this.stall = pointAtLane(BOX_ENTRY_PROGRESS, STALL_LATERAL_FROM_CENTRE);
    this.lastLaneSample = sampleForProgress(BOX_EXIT_PROGRESS);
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
  void reset() {
    state = State.EXITING_BOXES;
    lastLaneSample = sampleForProgress(BOX_EXIT_PROGRESS);
  }

  DrivingActions actions(Astra.Snapshot car) {
    // Keep the car parked with the handbrake. Service brake at rest is also the reverse input.
    if (state == State.BOXED) return new DrivingActions(0f, 0f, 0f, true, true);
    TrackPoint target;
    float targetSpeed = 245f;
    if (state == State.EXITING_BOXES) {
      int i = nearestLaneSample(car.x(), car.y());
      target = laneLookAhead(i, 420f);
      if (i >= lane.sampleCount() - 2 && distance(car.x(), car.y(),
          lane.centreXAt(lane.sampleCount() - 1), lane.centreYAt(lane.sampleCount() - 1)) < 100f) {
        state = State.ON_TRACK;
      }
    } else if (state == State.ON_TRACK) {
      float progress = track.progressAt(car.x(), car.y());
      if (progress >= lane.forkProgress() - 250f) {
        state = State.RETURNING_TO_BOXES;
        lastLaneSample = 0;
        target = laneLookAhead(0, 420f);
      } else {
        return pilot.actions(car, track);
      }
    } else {
      int i = nearestLaneSample(car.x(), car.y());
      target = laneLookAhead(i, 420f);
      if (i >= stallSample - 2) {
        target = stall;
        targetSpeed = Math.min(70f, distance(car.x(), car.y(), stall.x(), stall.y()) * 0.8f);
        if (distance(car.x(), car.y(), stall.x(), stall.y()) < 75f
            && Math.hypot(car.velocityX(), car.velocityY()) < 18f) {
          state = State.BOXED;
          return new DrivingActions(0f, 0f, 0f, true, true);
        }
      }
    }
    return pilot.actionsToward(car, target, targetSpeed);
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
