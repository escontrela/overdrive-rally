package com.davidpe.overdriverally.application;

import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.TrackPoint;

/** Deterministic centerline follower. It produces ordinary driver inputs and never owns physics. */
final class TrainingRivalPilot {
  private static final float MIN_LOOK_AHEAD = 420f;
  private static final float MAX_LOOK_AHEAD = 900f;
  private static final float MAX_SPEED = 1_050f;

  DrivingActions actions(Astra.Snapshot car, PracticeTrack track) {
    float progress = track.progressAt(car.x(), car.y());
    float speed = (float) Math.hypot(car.velocityX(), car.velocityY());
    float lookAhead = Math.max(MIN_LOOK_AHEAD, Math.min(MAX_LOOK_AHEAD, 320f + speed * 0.8f));
    TrackPoint target = track.pointAt(progress + lookAhead);
    float preview = 1_050f + Math.min(900f, speed * 0.75f);
    return actionsToward(car, target, targetSpeed(track, progress, preview));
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
    float throttle = brake > 0f ? 0f : Math.min(1f, 0.34f + (targetSpeed - speed) / 110f);
    return new DrivingActions(throttle, brake, steering, false, true);
  }

  private static float targetSpeed(PracticeTrack track, float progress, float preview) {
    TrackPoint here = track.tangentAt(progress);
    TrackPoint ahead = track.tangentAt(progress + preview);
    float bend = Math.max(angle(here, ahead), angle(here, track.tangentAt(progress + preview * 1.7f)));
    float plannedCurveSpeed = 560f - Math.min(150f, bend * 180f);
    // Raise the minimum planned speed modestly, then keep the higher straight target out of
    // sharper bends by fading its bonus as the forward bend samples increase.
    float straightFactor = Math.max(0f, Math.min(1f, (0.38f - bend) / 0.22f));
    return plannedCurveSpeed + (MAX_SPEED - 560f) * straightFactor;
  }

  private static float angle(TrackPoint first, TrackPoint second) {
    return (float) Math.acos(Math.max(-1f, Math.min(1f,
        first.x() * second.x() + first.y() * second.y())));
  }
}
