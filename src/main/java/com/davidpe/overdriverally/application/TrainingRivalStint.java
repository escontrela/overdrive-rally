package com.davidpe.overdriverally.application;

import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.player.FuelTank;
import com.davidpe.overdriverally.domain.player.Slipstream;
import com.davidpe.overdriverally.domain.collision.TrackObstacle;
import com.davidpe.overdriverally.domain.track.PitLaneLayout;
import com.davidpe.overdriverally.domain.track.ConeBody;
import com.davidpe.overdriverally.domain.track.PitStall;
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
  private static final float BOX_EXIT_PROGRESS = 39_960f;

  private final PracticeTrack track;
  private final PitLaneLayout lane;
  private final RandomGenerator random;
  private final TrainingRivalPilot pilot = new TrainingRivalPilot();
  private final TrainingRivalRecovery recovery = new TrainingRivalRecovery();
  private final TrackPoint stall;
  private final int stallSample;
  private State state = State.EXITING_BOXES;
  private int lastLaneSample;
  private int lapsAtStintStart;
  private int targetLaps;
  private boolean fuelStopCommitted;
  private final boolean freeTraining;
  private final float exitProgress;

  TrainingRivalStint(PracticeTrack track, PitLaneLayout lane, PitStall serviceStall,
      RandomGenerator random) {
    this(track, lane, serviceStall, random, true);
  }

  TrainingRivalStint(PracticeTrack track, PitLaneLayout lane, PitStall serviceStall,
      RandomGenerator random, boolean freeTraining) {
    this.freeTraining = freeTraining;
    state = freeTraining ? State.EXITING_BOXES : State.ON_TRACK;
    this.track = Objects.requireNonNull(track, "track");
    this.lane = Objects.requireNonNull(lane, "lane");
    this.random = Objects.requireNonNull(random, "random");
    this.stall = Objects.requireNonNull(serviceStall, "serviceStall").position();
    exitProgress = freeTraining ? BOX_EXIT_PROGRESS : lane.canonicalAtSample(Math.max(0, lane.sampleCount()-8));
    this.stallSample = sampleForPoint(stall);
    this.lastLaneSample = sampleForProgress(exitProgress);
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

  TrackPoint initialPosition() { return pointAtLane(exitProgress, 75f); }
  State state() { return state; }
  int targetLaps() { return targetLaps; }
  String trafficMode() { return pilot.lastTrafficMode().name(); }
  TrainingRivalRecovery.Phase recoveryPhase() { return recovery.phase(); }
  void observeContact(boolean contacted) {
    recovery.observeContact(state == State.ON_TRACK && contacted);
  }
  TrainingRivalPilot.Observation pilotObservation() { return pilot.observation(); }
  int completedLaps(int totalCompletedLaps) {
    return Math.max(0, Math.min(targetLaps, totalCompletedLaps - lapsAtStintStart));
  }
  float boxWaitSeconds() { return 0f; }

  void reset() {
    recovery.reset();
    state = freeTraining ? State.EXITING_BOXES : State.ON_TRACK;
    lastLaneSample = sampleForProgress(exitProgress);
    chooseNextStint(0);
  }

  DrivingActions actions(Astra.Snapshot car, int totalCompletedLaps, boolean serviceReleased,
      boolean stoppedInMarkedStall, FuelTank.Snapshot fuel,
      List<TrainingTrafficDecision.VehicleView> traffic, List<TrackObstacle> obstacles,
      List<ConeBody> cones, float dt, Slipstream.Snapshot draft) {
    if (state != State.ON_TRACK || fuel.empty()) recovery.reset();
    int completedThisStint = completedLaps(totalCompletedLaps);
    if (state == State.BOXED) {
      if (serviceReleased) {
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
      if (recovery.active()) {
        return recovery.actions(car, pilot.actions(car, track, traffic, obstacles, draft), dt, traffic, obstacles, cones);
      }
      float progress = track.progressAt(car.x(), car.y());
      // Commit to the pit route only on the last lap of the selected stint. The
      // tracker validates that lap at the finish crossing inside the pit lane;
      // diverting earlier would count a pit-lane lap between every main-track lap.
      // Decide before the fork. Budget a full extra lap conservatively at 400 world units/s,
      // plus the low-speed pit route and margin; carry the reason until actual parking.
      boolean fuelNeedsStop = !fuel.infinite()
          && fuel.litres() <= Math.max(fuel.spec().reserve(),
              fuel.budget(track.centerlineLength() / 400.0 + 30.0));
      boolean atReachableFork = progress >= lane.forkProgress() - 250f
          && progress <= lane.forkProgress() + 100f;
      if (((freeTraining && completedThisStint >= targetLaps - 1) || fuelNeedsStop) && atReachableFork) {
        recovery.reset();
        fuelStopCommitted = fuelNeedsStop;
        state = State.RETURNING_TO_BOXES;
        lastLaneSample = 0;
        target = laneLookAhead(0, 420f);
      } else {
        DrivingActions normal = pilot.actions(car, track, traffic, obstacles, draft);
        return fuel.empty() ? normal : recovery.actions(car, normal, dt, traffic, obstacles, cones);
      }
    } else {
      int i = nearestLaneSample(car.x(), car.y());
      boolean objectiveComplete = (freeTraining && completedThisStint >= targetLaps) || fuelStopCommitted;
      if (objectiveComplete && i >= stallSample - 2) {
        target = stall;
        float stallDistance = distance(car.x(), car.y(), stall.x(), stall.y());
        if (stoppedInMarkedStall) {
          state = State.BOXED;
          return new DrivingActions(0f, 0f, 0f, true, true);
        }
        return pilot.parkingActionsToward(car, target, stallDistance);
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
    fuelStopCommitted = false;
    lapsAtStintStart = totalCompletedLaps;
    targetLaps = freeTraining ? MIN_LAPS_PER_STINT + random.nextInt(MAX_LAPS_PER_STINT - MIN_LAPS_PER_STINT + 1) : Integer.MAX_VALUE;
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

  private int sampleForPoint(TrackPoint point) {
    int nearest = 0;
    float best = Float.MAX_VALUE;
    for (int i = 0; i < lane.sampleCount(); i++) {
      float candidate = distance(point.x(), point.y(), lane.centreXAt(i), lane.centreYAt(i));
      if (candidate < best) { best = candidate; nearest = i; }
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
