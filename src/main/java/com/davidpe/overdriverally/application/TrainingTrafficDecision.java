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

  // Reusable deterministic racing profile: see docs/ove-215-competitive-overtaking.md.
  private static final float DETECTION_DISTANCE = 720f;
  private static final float FOLLOW_DISTANCE = 170f;
  private static final float PASS_MARGIN = 68f;
  private static final float PASS_LOOK_AHEAD = 600f;
  private static final float FOLLOW_BRAKING = 190f;
  private static final float CAR_CLEARANCE = 42f;
  private static final float BODY_HALF_LENGTH = 34f;
  private static final float BODY_HALF_WIDTH = 17f;
  private static final float PASS_COMPLETE_REAR_GAP = 86f;
  private float committedPassSide;
  private float committedLeaderProgress = Float.NaN;

  Result decide(Astra.Snapshot ego, PracticeTrack track, TrackPoint normalTarget,
      float plannedSpeed, List<VehicleView> traffic, List<TrackObstacle> obstacles) {
    return decide(ego, track, normalTarget, plannedSpeed, traffic, obstacles, Slipstream.Snapshot.NONE);
  }

  Result decide(Astra.Snapshot ego, PracticeTrack track, TrackPoint normalTarget,
      float plannedSpeed, List<VehicleView> traffic, List<TrackObstacle> obstacles,
      Slipstream.Snapshot draft) {
    if (traffic.isEmpty()) {
      clearCommitment();
      return new Result(normalTarget, plannedSpeed, Mode.CLEAR, Float.POSITIVE_INFINITY, 0f);
    }
    float progress = track.progressAt(ego.x(), ego.y());
    TrackPoint tangent = track.tangentAt(progress);
    float egoLongitudinal = ego.velocityX() * tangent.x() + ego.velocityY() * tangent.y();
    float nearestGap = Float.POSITIVE_INFINITY;
    float leadSpeed = 0f;
    float leadLateral = 0f;
    float egoLateral = track.lateralDistanceAt(ego.x(), ego.y());
    VehicleView nearest = null;
    for (VehicleView vehicle : traffic) {
      float otherProgress = track.progressAt(vehicle.x(), vehicle.y());
      float gap = signedDelta(otherProgress - progress, track.centerlineLength());
      boolean committed = committedPassSide != 0f && sameProgress(otherProgress,
          committedLeaderProgress, track.centerlineLength());
      if (gap < (committed ? -PASS_COMPLETE_REAR_GAP : -BODY_HALF_LENGTH)
          || gap > DETECTION_DISTANCE) continue;
      float lateral = track.lateralDistanceAt(vehicle.x(), vehicle.y());
      if (Math.abs(lateral - egoLateral) > 120f) continue;
      float otherSpeed = vehicle.velocityX() * tangent.x() + vehicle.velocityY() * tangent.y();
      // Ignore a car that is already alongside or safely behind unless it is our committed
      // pass leader. This prevents a second car from stealing a maneuver mid-overtake.
      if ((gap >= BODY_HALF_LENGTH || committed) && gap < nearestGap) {
        nearestGap = gap;
        leadSpeed = otherSpeed;
        leadLateral = lateral;
        nearest = vehicle;
      }
    }
    if (!Float.isFinite(nearestGap)) {
      clearCommitment();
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
    if (committedPassSide != 0f && nearestGap < -PASS_COMPLETE_REAR_GAP) {
      clearCommitment();
    }
    if (nearestGap > FOLLOW_DISTANCE && relativeSpeed <= 15f && !chargedForPass
        && !(committedPassSide != 0f && draft.charge() > 0f)) {
      clearCommitment();
      return new Result(normalTarget, plannedSpeed, Mode.CLEAR, nearestGap, relativeSpeed);
    }

    float side = leadLateral >= egoLateral ? 1f : -1f;
    if (committedPassSide != 0f) side = committedPassSide;
    for (float candidateSide : new float[] {side, -side}) {
      float targetLateral = clamp(egoLateral + candidateSide * PASS_MARGIN,
          -track.halfWidth() + BODY_HALF_WIDTH + 4f, track.halfWidth() - BODY_HALF_WIDTH - 4f);
      TrackPoint passTarget = offsetPoint(track, progress + PASS_LOOK_AHEAD, targetLateral);
      if (passPathClear(track, progress, egoLateral, targetLateral, egoLongitudinal,
          traffic, obstacles, chargedForPass || (committedPassSide != 0f && draft.charge() > 0f)
              ? 150f : 120f)) {
        committedPassSide = candidateSide;
        committedLeaderProgress = track.progressAt(nearest.x(), nearest.y());
        return new Result(passTarget, plannedSpeed, Mode.PASS, nearestGap, relativeSpeed);
      }
    }

    float safeGap = Math.max(0f, nearestGap - FOLLOW_DISTANCE);
    float followSpeed = (float) Math.sqrt(Math.max(0f, leadSpeed * leadSpeed
        + 2f * FOLLOW_BRAKING * safeGap));
    followSpeed = Math.min(plannedSpeed, Math.max(0f, followSpeed));
    return new Result(normalTarget, followSpeed, Mode.FOLLOW, nearestGap, relativeSpeed);
  }

  private static boolean passPathClear(PracticeTrack track, float progress, float startLateral,
      float targetLateral, float egoSpeed, List<VehicleView> traffic,
      List<TrackObstacle> obstacles, float transitionDistance) {
    for (float distance = 120f; distance <= PASS_LOOK_AHEAD; distance += 60f) {
      float transition = Math.min(1f, distance / transitionDistance);
      float pathLateral = startLateral + (targetLateral - startLateral) * transition;
      TrackPoint point = offsetPoint(track, progress + distance, pathLateral);
      if (!track.isAsphalt(point.x(), point.y())) return false;
      for (TrackObstacle obstacle : obstacles) {
        if (pointNearObstacle(point, obstacle, 34f)) return false;
      }
      for (VehicleView vehicle : traffic) {
        float vehicleProgress = track.progressAt(vehicle.x(), vehicle.y());
        float signedAlong = signedDelta(vehicleProgress - (progress + distance),
            track.centerlineLength());
        float lateralGap = Math.abs(track.lateralDistanceAt(vehicle.x(), vehicle.y())
            - pathLateral);
        float vehicleSpeed = vehicle.velocityX() * tangentAt(track, vehicleProgress).x()
            + vehicle.velocityY() * tangentAt(track, vehicleProgress).y();
        float time = distance / Math.max(180f, Math.max(egoSpeed, vehicleSpeed));
        float predictedAlong = signedAlong + (vehicleSpeed - egoSpeed) * time;
        if (Math.abs(predictedAlong) < BODY_HALF_LENGTH * 2f
            && lateralGap < CAR_CLEARANCE) return false;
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
    // PracticeTrack's positive lateral is cross(tangent, point-center): left of travel.
    return new TrackPoint(center.x() - tangent.y() * lateral,
        center.y() + tangent.x() * lateral);
  }

  private static TrackPoint tangentAt(PracticeTrack track, float progress) {
    return track.tangentAt(progress);
  }

  /** Smallest finite signed distance on the closed route, in [-length/2, length/2]. */
  private static float signedDelta(float distance, float trackLength) {
    float wrapped = distance % trackLength;
    if (wrapped > trackLength / 2f) wrapped -= trackLength;
    if (wrapped < -trackLength / 2f) wrapped += trackLength;
    return wrapped;
  }

  private static boolean sameProgress(float a, float b, float length) {
    return Float.isFinite(b) && Math.abs(signedDelta(a - b, length)) < 90f;
  }

  private void clearCommitment() {
    committedPassSide = 0f;
    committedLeaderProgress = Float.NaN;
  }

  private static float clamp(float value, float min, float max) {
    return Math.max(min, Math.min(max, value));
  }
}
