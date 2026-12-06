package com.davidpe.overdriverally.visual;

import com.davidpe.overdriverally.application.Stage1Session;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.TrackPoint;

/**
 * Test/evidence-only deterministic pure-pursuit driver. It only feeds real {@link DrivingActions}
 * into the production {@link Stage1Session}; it never injects lap, sector or coverage state.
 */
public final class EvidenceAutopilot {
  private static final float LOOKAHEAD_BASE = 180f;
  private static final float LOOKAHEAD_PER_SPEED = 0.25f;
  private static final float STEERING_DIVISOR = 35f;
  private static final float THROTTLE_CRUISE = 0.65f;
  private static final float THROTTLE_FAST = 0.15f;
  private static final float SPEED_THROTTLE_CUT = 420f;
  private static final float SPEED_BRAKE_THRESHOLD = 560f;
  private static final float BRAKE = 0.35f;

  private EvidenceAutopilot() {}

  /** Drives exactly {@code frames} fixed 60 Hz frames. */
  public static void drive(Stage1Session session, int frames) {
    PracticeTrack track = session.definition().track();
    for (int frame = 0; frame < frames; frame++) {
      Astra.Snapshot pose = session.visualSnapshot();
      float progress = track.progressAt(pose.x(), pose.y());
      float lookahead = LOOKAHEAD_BASE + pose.speed() * LOOKAHEAD_PER_SPEED;
      TrackPoint target = track.pointAt(progress + lookahead);
      float desired = (float) Math.toDegrees(Math.atan2(
          target.x() - pose.x(), target.y() - pose.y()));
      float steering = clamp(shortestArc(desired - pose.headingDegrees()) / STEERING_DIVISOR,
          -1f, 1f);
      float throttle = pose.speed() < SPEED_THROTTLE_CUT ? THROTTLE_CRUISE : THROTTLE_FAST;
      float brake = pose.speed() > SPEED_BRAKE_THRESHOLD ? BRAKE : 0f;
      session.step(new DrivingActions(throttle, brake, steering, false), 1f / 60f);
    }
  }

  /** Drives until the requested number of valid laps is completed or the frame cap is reached. */
  public static void driveLaps(Stage1Session session, int laps, int maxFrames) {
    for (int frame = 0; frame < maxFrames; frame++) {
      drive(session, 1);
      if (session.lapTimer().completedLaps() >= laps) {
        return;
      }
    }
    throw new IllegalStateException("Autopilot did not complete " + laps + " laps in " + maxFrames
        + " frames");
  }

  private static float shortestArc(float degrees) {
    float value = degrees % 360f;
    if (value > 180f) value -= 360f;
    if (value <= -180f) value += 360f;
    return value;
  }

  private static float clamp(float value, float min, float max) {
    return Math.max(min, Math.min(max, value));
  }
}
