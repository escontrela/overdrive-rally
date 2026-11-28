package com.davidpe.overdriverally.infrastructure.gdx;

import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.DrivingTuning;
import java.util.Objects;

/**
 * Pure north-fixed follow-camera state for Stage 1 (OVE-22).
 *
 * <p>No LibGDX and no rendering: it holds the smoothed camera position and anticipation, and
 * computes the corrected framing from the shared {@link Astra.Snapshot} plus the logical viewport
 * size. It is presentation state, outside the race domain, and never mutates the snapshot or the
 * world. North stays up; there is no yaw and no automatic zoom.
 *
 * <p><b>Follow rule.</b> Target = snapshot position + anticipation ({@code velocity * 0.20s}),
 * magnitude-limited to {@code min(130u, 25% of the smaller visible side)}. Position and anticipation
 * use exponential smoothing with {@link #POSITION_TAU}. The initial framing (car at 50%X/35%Y) is
 * applied at construction and fades out once the car moves, so a stopped car converges near the car
 * without a permanent north offset (e.g. while travelling south). After smoothing, a safe-zone
 * correction keeps the full rotated sprite cell inside the central 70% of the viewport.
 */
public final class FollowCameraState {

  /** Exponential smoothing time constant, seconds. */
  public static final float POSITION_TAU = 0.15f;
  /** Anticipation look-ahead time, seconds. */
  public static final float ANTICIPATION_SECONDS = 0.20f;
  /** Absolute anticipation cap, world units. */
  public static final float MAX_ANTICIPATION_UNITS = 130f;
  /** Anticipation cap as a fraction of the smaller visible side. */
  public static final float ANTICIPATION_VISIBLE_FRACTION = 0.25f;
  /** Central safe-zone width/height as a fraction of the visible side. */
  public static final float SAFE_ZONE_FRACTION = 0.70f;

  private float x;
  private float y;
  private float aheadX;
  private float aheadY;
  private float initialWeight = 1f;
  private final float spriteHalfExtent;

  /** Frames the spawn at 50%X/35%Y using the given initial visible height. */
  public FollowCameraState(float spawnX, float spawnY, float initialVisibleHeight,
      float spriteHalfExtent) {
    this.spriteHalfExtent = spriteHalfExtent;
    this.x = spawnX;
    this.y = spawnY + initialOffsetY(initialVisibleHeight);
  }

  public float x() { return x; }
  public float y() { return y; }
  public float aheadX() { return aheadX; }
  public float aheadY() { return aheadY; }

  /** Remaining initial-framing weight (1 = at spawn framing, 0 = pure follow); tests only. */
  float initialWeight() { return initialWeight; }

  /**
   * Advances the smoothed framing for one frame. Invalid (non-positive/non-finite) {@code delta}
   * and viewport dimensions do not advance.
   */
  public void update(Astra.Snapshot snapshot, float deltaSeconds, float visibleWidth,
      float visibleHeight) {
    Objects.requireNonNull(snapshot, "snapshot");
    if (!Float.isFinite(deltaSeconds) || deltaSeconds <= 0f
        || !Float.isFinite(visibleWidth) || !Float.isFinite(visibleHeight)
        || visibleWidth <= 0f || visibleHeight <= 0f) {
      return;
    }

    float blend = (float) (1.0 - Math.exp(-deltaSeconds / POSITION_TAU));

    // Anticipation follows the real velocity (drift included), magnitude-limited.
    float maxAhead = maxAnticipation(visibleWidth, visibleHeight);
    float targetAheadX = snapshot.velocityX() * ANTICIPATION_SECONDS;
    float targetAheadY = snapshot.velocityY() * ANTICIPATION_SECONDS;
    float mag = (float) Math.hypot(targetAheadX, targetAheadY);
    if (mag > maxAhead) {
      float scale = maxAhead / mag;
      targetAheadX *= scale;
      targetAheadY *= scale;
    }
    aheadX += (targetAheadX - aheadX) * blend;
    aheadY += (targetAheadY - aheadY) * blend;

    // Desired camera = car + anticipation + faded initial framing offset.
    float desiredX = snapshot.x() + aheadX;
    float desiredY = snapshot.y() + aheadY + initialOffsetY(visibleHeight) * initialWeight;
    x += (desiredX - x) * blend;
    y += (desiredY - y) * blend;

    // Fade the initial offset out once the car starts moving (never comes back).
    if (snapshot.speed() > DrivingTuning.REST_EPSILON) {
      initialWeight += (0f - initialWeight) * blend;
    }

    // Safe-zone correction, after smoothing, so the full rotated sprite stays visible.
    float safeHalfWidth = SAFE_ZONE_FRACTION / 2f * visibleWidth - spriteHalfExtent;
    float safeHalfHeight = SAFE_ZONE_FRACTION / 2f * visibleHeight - spriteHalfExtent;
    x = correct(x, snapshot.x(), safeHalfWidth);
    y = correct(y, snapshot.y(), safeHalfHeight);
  }

  /** Snaps back to the initial framing at the given point (e.g. reset to spawn). */
  public void reset(float px, float py, float visibleHeight) {
    x = px;
    y = py + initialOffsetY(visibleHeight);
    aheadX = 0f;
    aheadY = 0f;
    initialWeight = 1f;
  }

  /** Vertical offset of the initial framing: the car sits at {@link CameraFraming#VERTICAL_FRACTION}. */
  static float initialOffsetY(float visibleHeight) {
    return (0.5f - CameraFraming.VERTICAL_FRACTION) * visibleHeight;
  }

  /** Anticipation magnitude cap for the given visible size. */
  static float maxAnticipation(float visibleWidth, float visibleHeight) {
    return Math.min(MAX_ANTICIPATION_UNITS,
        ANTICIPATION_VISIBLE_FRACTION * Math.min(visibleWidth, visibleHeight));
  }

  /** Clamps {@code camera} so {@code car} stays within {@code safeHalf} of the camera centre. */
  private static float correct(float camera, float car, float safeHalf) {
    if (safeHalf <= 0f) {
      return camera;
    }
    if (car < camera - safeHalf) {
      return car + safeHalf;
    }
    if (car > camera + safeHalf) {
      return car - safeHalf;
    }
    return camera;
  }
}
