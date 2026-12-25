package com.davidpe.overdriverally.application;

import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.player.Slipstream;
import com.davidpe.overdriverally.domain.collision.TrackObstacle;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import java.util.List;

/** Deterministic centerline follower. It produces ordinary driver inputs and never owns physics. */
final class TrainingRivalPilot {
  record Observation(float progress, float actualSpeed, float targetSpeed, float brake) {}
  private static final float MIN_LOOK_AHEAD = 420f;
  private static final float MAX_LOOK_AHEAD = 900f;
  private static final float MAX_SPEED = 1_050f;
  private static final float SPEED_SAMPLE_DISTANCE = 120f;
  private static final float SPEED_LOOK_AHEAD = 2_400f;
  // The actual controller requests up to 75% service brake. Keep a modest margin below the
  // measured 450 u/s² service-brake ceiling so the plan accounts for steering and load transfer.
  private static final float PLANNED_BRAKING = 375f;
  private static final float PLANNED_LATERAL_ACCELERATION = 250f;
  private final TrainingTrafficDecision trafficDecision = new TrainingTrafficDecision();
  private TrainingTrafficDecision.Mode lastTrafficMode = TrainingTrafficDecision.Mode.CLEAR;
  private Observation observation = new Observation(0f, 0f, MAX_SPEED, 0f);

  TrainingTrafficDecision.Mode lastTrafficMode() { return lastTrafficMode; }
  Observation observation() { return observation; }

  DrivingActions actions(Astra.Snapshot car, PracticeTrack track) {
    return actions(car, track, List.of(), List.of());
  }

  DrivingActions actions(Astra.Snapshot car, PracticeTrack track,
      List<TrainingTrafficDecision.VehicleView> traffic, List<TrackObstacle> obstacles) {
    return actions(car, track, traffic, obstacles, Slipstream.Snapshot.NONE);
  }

  DrivingActions actions(Astra.Snapshot car, PracticeTrack track,
      List<TrainingTrafficDecision.VehicleView> traffic, List<TrackObstacle> obstacles,
      Slipstream.Snapshot draft) {
    float progress = track.progressAt(car.x(), car.y());
    float speed = (float) Math.hypot(car.velocityX(), car.velocityY());
    float lookAhead = Math.max(MIN_LOOK_AHEAD, Math.min(MAX_LOOK_AHEAD, 320f + speed * 0.8f));
    TrackPoint target = track.pointAt(progress + lookAhead);
    float targetSpeed = plannedSpeed(track, progress);
    TrainingTrafficDecision.Result trafficResult = trafficDecision.decide(car, track, target,
        targetSpeed, traffic, obstacles, draft);
    lastTrafficMode = trafficResult.mode();
    DrivingActions result = actionsToward(car, trafficResult.target(), trafficResult.targetSpeed());
    observation = new Observation(progress, speed, trafficResult.targetSpeed(), result.brake());
    return result;
  }

  DrivingActions actionsToward(Astra.Snapshot car, TrackPoint target, float targetSpeed) {
    float desiredHeading = (float) Math.toDegrees(Math.atan2(target.x() - car.x(),
        target.y() - car.y()));
    float error = (float) Math.IEEEremainder(desiredHeading - car.headingDegrees(), 360.0);
    float steering = Math.max(-1f, Math.min(1f, error / 32f));

    return actionsForSpeed(car, targetSpeed, steering);
  }

  /** Low-speed, brake-first approach for a marked service stall; never uses reverse. */
  DrivingActions parkingActionsToward(Astra.Snapshot car, TrackPoint target, float distance) {
    float desiredHeading = (float) Math.toDegrees(Math.atan2(target.x() - car.x(),
        target.y() - car.y()));
    float error = (float) Math.IEEEremainder(desiredHeading - car.headingDegrees(), 360.0);
    float steering = Math.max(-1f, Math.min(1f, error / 28f));
    float speed = (float) Math.hypot(car.velocityX(), car.velocityY());
    float targetSpeed = Math.min(42f, Math.max(0f, (distance - 18f) * 0.30f));
    float brake = speed > targetSpeed + 0.35f
        ? Math.min(0.82f, (speed - targetSpeed) / 28f) : 0f;
    float throttle = brake > 0f ? 0f
        : Math.max(0.02f, Math.min(0.30f, 0.06f + (targetSpeed - speed) / 90f));
    return new DrivingActions(throttle, brake, steering, false, true);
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

  float plannedSpeed(PracticeTrack track, float progress) {
    float allowedSpeed = MAX_SPEED;
    // Walk forward through the line and propagate each curve's safe entry speed back to this
    // sample using v² = v_curve² + 2*a*distance. This keeps speed on the straight until the
    // available braking distance is actually needed, while still accounting for tighter bends.
    for (float distance = SPEED_SAMPLE_DISTANCE; distance <= SPEED_LOOK_AHEAD;
        distance += SPEED_SAMPLE_DISTANCE) {
      float curveSpeed = curveSpeedAt(track, progress + distance);
      float reachableSpeed = (float) Math.sqrt(curveSpeed * curveSpeed
          + 2f * PLANNED_BRAKING * distance);
      allowedSpeed = Math.min(allowedSpeed, reachableSpeed);
    }
    return allowedSpeed;
  }

  private static float curveSpeedAt(PracticeTrack track, float progress) {
    float sample = 110f;
    TrackPoint before = track.tangentAt(progress - sample);
    TrackPoint after = track.tangentAt(progress + sample);
    float curvature = angle(before, after) / (sample * 2f);
    if (curvature < 0.00001f) return MAX_SPEED;
    return Math.min(MAX_SPEED, (float) Math.sqrt(PLANNED_LATERAL_ACCELERATION / curvature));
  }

  private static float angle(TrackPoint first, TrackPoint second) {
    return (float) Math.acos(Math.max(-1f, Math.min(1f,
        first.x() * second.x() + first.y() * second.y())));
  }
}
