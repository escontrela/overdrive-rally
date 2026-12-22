package com.davidpe.overdriverally.application;

import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.TrackPoint;

/** Deterministic centerline follower. It produces ordinary driver inputs and never owns physics. */
final class TrainingRivalPilot {
  private static final float LOOK_AHEAD = 420f;
  private static final float MAX_SPEED = 245f;

  DrivingActions actions(Astra.Snapshot car, PracticeTrack track) {
    float progress = track.progressAt(car.x(), car.y());
    TrackPoint target = track.pointAt(progress + LOOK_AHEAD);
    return actionsToward(car, target, targetSpeed(track, progress));
  }

  DrivingActions actionsToward(Astra.Snapshot car, TrackPoint target, float targetSpeed) {
    float desiredHeading = (float) Math.toDegrees(Math.atan2(target.x() - car.x(),
        target.y() - car.y()));
    float error = (float) Math.IEEEremainder(desiredHeading - car.headingDegrees(), 360.0);
    float steering = Math.max(-1f, Math.min(1f, error / 32f));

    return actionsForSpeed(car, targetSpeed, steering);
  }

  private static DrivingActions actionsForSpeed(Astra.Snapshot car, float targetSpeed,
      float steering) {
    float speed = (float) Math.hypot(car.velocityX(), car.velocityY());
    float brake = speed > targetSpeed + 12f ? Math.min(0.75f, (speed - targetSpeed) / 100f) : 0f;
    float throttle = brake > 0f ? 0f : Math.min(0.82f, 0.28f + (targetSpeed - speed) / 150f);
    return new DrivingActions(throttle, brake, steering, false, true);
  }

  private static float targetSpeed(PracticeTrack track, float progress) {
    TrackPoint here = track.tangentAt(progress);
    TrackPoint ahead = track.tangentAt(progress + 1050f);
    float bend = (float) Math.acos(Math.max(-1f, Math.min(1f,
        here.x() * ahead.x() + here.y() * ahead.y())));
    return MAX_SPEED - Math.min(115f, bend * 175f);
  }
}
