package com.davidpe.overdriverally.application;

import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.TrackPoint;

/** Deterministic centerline follower. It produces ordinary driver inputs and never owns physics. */
final class TrainingRivalPilot {
  private static final float LOOK_AHEAD = 420f;
  private static final float MAX_SPEED = 360f;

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
    float heading = (float) Math.toRadians(car.headingDegrees());
    float longitudinalSpeed = car.velocityX() * (float) Math.sin(heading)
        + car.velocityY() * (float) Math.cos(heading);
    if (longitudinalSpeed < 0f) {
      // Collision rebound can leave signed motion opposite the chassis heading. A small forward
      // request recovers in D; brake-only at rest would otherwise age ReverseGear's explicit R
      // request timer even though this pilot never asks for reverse.
      return new DrivingActions(0.24f, 0f, steering, false, true);
    }
    float brake = speed > targetSpeed + 12f ? Math.min(0.75f, (speed - targetSpeed) / 100f) : 0f;
    float throttle = brake > 0f ? 0f : Math.min(0.82f, 0.28f + (targetSpeed - speed) / 150f);
    return new DrivingActions(throttle, brake, steering, false, true);
  }

  private static float targetSpeed(PracticeTrack track, float progress) {
    TrackPoint here = track.tangentAt(progress);
    TrackPoint ahead = track.tangentAt(progress + 1_050f);
    float bend = Math.max(angle(here, ahead), angle(here, track.tangentAt(progress + 1_800f)));
    float provenCurveLimit = 245f - Math.min(115f, bend * 175f);
    // Preserve the previously validated target speed in curves. Add speed only on straights,
    // fading the bonus to zero before the old curve-braking range begins.
    float straightFactor = Math.max(0f, Math.min(1f, (0.30f - bend) / 0.18f));
    return provenCurveLimit + (MAX_SPEED - 245f) * straightFactor;
  }

  private static float angle(TrackPoint first, TrackPoint second) {
    return (float) Math.acos(Math.max(-1f, Math.min(1f,
        first.x() * second.x() + first.y() * second.y())));
  }
}
