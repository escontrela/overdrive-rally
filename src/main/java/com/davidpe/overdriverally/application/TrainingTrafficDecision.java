package com.davidpe.overdriverally.application;

import com.davidpe.overdriverally.domain.collision.TrackObstacle;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.Slipstream;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import java.util.List;

/** Read-only traffic perception and safe follow/pass choice for a training driver. */
final class TrainingTrafficDecision {
  enum Mode { CLEAR, FOLLOW, PASS, DRAFT }

  record VehicleView(float x, float y, float velocityX, float velocityY, float headingDegrees) {
    VehicleView(float x, float y, float velocityX, float velocityY) {
      this(x, y, velocityX, velocityY, 0f);
    }
    static VehicleView from(Astra.Snapshot snapshot) {
      return new VehicleView(snapshot.x(), snapshot.y(), snapshot.velocityX(), snapshot.velocityY(),
          snapshot.headingDegrees());
    }
  }

  record Result(TrackPoint target, float targetSpeed, Mode mode, float gap, float relativeSpeed) {}

  private static final float DETECTION_DISTANCE = 720f;
  private static final float FOLLOW_DISTANCE = 170f;
  private static final float PASS_MARGIN = 56f;
  private static final float PASS_LOOK_AHEAD = 600f;
  private static final float FOLLOW_BRAKING = 190f;
  private static final float CAR_CLEARANCE = 42f;
  private float committedPassSide;

  Result decide(Astra.Snapshot ego, PracticeTrack track, TrackPoint normalTarget,
      float plannedSpeed, List<VehicleView> traffic, List<TrackObstacle> obstacles) {
    return decide(ego, track, normalTarget, plannedSpeed, traffic, obstacles, Slipstream.Snapshot.NONE);
  }

  Result decide(Astra.Snapshot ego, PracticeTrack track, TrackPoint normalTarget,
      float plannedSpeed, List<VehicleView> traffic, List<TrackObstacle> obstacles,
      Slipstream.Snapshot draft) {
    if (traffic.isEmpty()) {
      committedPassSide = 0f;
      return new Result(normalTarget, plannedSpeed, Mode.CLEAR, Float.POSITIVE_INFINITY, 0f);
    }
    float progress = track.progressAt(ego.x(), ego.y());
    TrackPoint tangent = track.tangentAt(progress);
    float egoLongitudinal = ego.velocityX() * tangent.x() + ego.velocityY() * tangent.y();
    float nearestGap = Float.POSITIVE_INFINITY;
    float leadSpeed = 0f;
    float leadLateral = 0f;
    for (VehicleView vehicle : traffic) {
      float otherProgress = track.progressAt(vehicle.x(), vehicle.y());
      float gap = wrapAhead(otherProgress - progress, track.centerlineLength());
      if (gap < 8f || gap > DETECTION_DISTANCE) continue;
      float lateral = track.lateralDistanceAt(vehicle.x(), vehicle.y());
      if (Math.abs(lateral - track.lateralDistanceAt(ego.x(), ego.y())) > 120f) continue;
      float otherSpeed = vehicle.velocityX() * tangent.x() + vehicle.velocityY() * tangent.y();
      if (gap < nearestGap) {
        nearestGap = gap;
        leadSpeed = otherSpeed;
        leadLateral = lateral;
      }
    }
    if (!Float.isFinite(nearestGap)) {
      committedPassSide = 0f;
      return new Result(normalTarget, plannedSpeed, Mode.CLEAR, Float.POSITIVE_INFINITY, 0f);
    }
    float relativeSpeed = egoLongitudinal - leadSpeed;
    // When already in a genuine wake, a driver may wait behind a similarly paced car to
    // build the shared aero charge, but not at the expense of the safe following distance.
    boolean draftingGap = draft.inWake() && nearestGap >= FOLLOW_DISTANCE
        && relativeSpeed <= 35f && Math.abs(relativeSpeed) <= 70f && plannedSpeed >= leadSpeed;
    if (draftingGap && committedPassSide == 0f && draft.charge() < .92f) {
      float target = Math.min(plannedSpeed, leadSpeed + Math.min(10f, (nearestGap-FOLLOW_DISTANCE)*.08f));
      return new Result(normalTarget, target, Mode.DRAFT, nearestGap, relativeSpeed);
    }
    boolean chargedForPass = draftingGap && draft.charge() >= .92f;
    if (nearestGap > FOLLOW_DISTANCE && relativeSpeed <= 15f && !chargedForPass
        && !(committedPassSide != 0f && draft.charge() > 0f)) {
      committedPassSide = 0f;
      return new Result(normalTarget, plannedSpeed, Mode.CLEAR, nearestGap, relativeSpeed);
    }

    float side = leadLateral >= track.lateralDistanceAt(ego.x(), ego.y()) ? -1f : 1f;
    if (committedPassSide != 0f) side = committedPassSide;
    for (float candidateSide : new float[] {side, -side}) {
      TrackPoint passTarget = offsetPoint(track, progress + PASS_LOOK_AHEAD,
          candidateSide * PASS_MARGIN);
      if (passPathClear(track, progress, candidateSide * PASS_MARGIN, traffic, obstacles,
          chargedForPass || (committedPassSide != 0f && draft.charge() > 0f) ? 180f : 360f)) {
        committedPassSide = candidateSide;
        return new Result(passTarget, plannedSpeed, Mode.PASS, nearestGap, relativeSpeed);
      }
    }

    float safeGap = Math.max(0f, nearestGap - FOLLOW_DISTANCE);
    float followSpeed = (float) Math.sqrt(Math.max(0f, leadSpeed * leadSpeed
        + 2f * FOLLOW_BRAKING * safeGap));
    followSpeed = Math.min(plannedSpeed, Math.max(0f, followSpeed));
    return new Result(normalTarget, followSpeed, Mode.FOLLOW, nearestGap, relativeSpeed);
  }

  private static boolean passPathClear(PracticeTrack track, float progress, float lateral,
      List<VehicleView> traffic, List<TrackObstacle> obstacles, float transitionDistance) {
    for (float distance = 120f; distance <= PASS_LOOK_AHEAD; distance += 60f) {
      float transition = Math.min(1f, distance / transitionDistance);
      float pathLateral = lateral * transition;
      TrackPoint point = offsetPoint(track, progress + distance, pathLateral);
      if (!track.isAsphalt(point.x(), point.y())) return false;
      for (TrackObstacle obstacle : obstacles) {
        if (pointNearObstacle(point, obstacle, 34f)) return false;
      }
      for (VehicleView vehicle : traffic) {
        float vehicleProgress = track.progressAt(vehicle.x(), vehicle.y());
        float along = wrapAhead(vehicleProgress - (progress + distance), track.centerlineLength());
        float lateralGap = Math.abs(track.lateralDistanceAt(vehicle.x(), vehicle.y())
            - pathLateral);
        if (along < 115f || along > track.centerlineLength() - 115f) {
          if (lateralGap < CAR_CLEARANCE) return false;
        }
      }
    }
    return true;
  }

  private static boolean pointNearObstacle(TrackPoint point, TrackObstacle obstacle, float margin) {
    if (point.x() < obstacle.bounds().minX() - margin
        || point.x() > obstacle.bounds().maxX() + margin
        || point.y() < obstacle.bounds().minY() - margin
        || point.y() > obstacle.bounds().maxY() + margin) return false;
    for (var piece : obstacle.pieces()) {
      if (point.x() >= piece.bounds().minX() - margin
          && point.x() <= piece.bounds().maxX() + margin
          && point.y() >= piece.bounds().minY() - margin
          && point.y() <= piece.bounds().maxY() + margin) return true;
    }
    return false;
  }

  private static TrackPoint offsetPoint(PracticeTrack track, float progress, float lateral) {
    TrackPoint center = track.pointAt(progress);
    TrackPoint tangent = track.tangentAt(progress);
    return new TrackPoint(center.x() + tangent.y() * lateral,
        center.y() - tangent.x() * lateral);
  }

  private static float wrapAhead(float distance, float trackLength) {
    float wrapped = distance % trackLength;
    if (wrapped < 0f) wrapped += trackLength;
    return wrapped > trackLength / 2f ? Float.POSITIVE_INFINITY : wrapped;
  }
}
