package com.davidpe.overdriverally.domain.player;

import com.davidpe.overdriverally.domain.track.TrackPoint;
import com.davidpe.overdriverally.domain.track.TrackSurface;
import java.util.Objects;

/**
 * Pure, GL-free wheel sampling over the authoritative surface.
 *
 * <p>Samples the four wheel contact points (front/rear at ±WHEELBASE/2 along the chassis forward
 * axis, left/right at ±TRACK_WIDTH/2 along the chassis right axis), rotated by the heading and
 * translated to the car center. Each sample is classified asphalt-like or grass (kerbs count as
 * asphalt) and the resulting asphalt fraction (0, 0.25, 0.5, 0.75 or 1) blends the lateral grip and
 * coast resistance. The coefficients are smoothed over time with {@link
 * DrivingTuning#GRIP_TRANSITION_TAU} so crossing an edge never produces a step.
 */
public final class SurfaceSampler {

  private final TrackSurface surface;
  private float lateralGrip = DrivingTuning.ASPHALT_LATERAL_GRIP;
  private float coastResistance = DrivingTuning.COAST_RESISTANCE;
  private float engineSpeedLimit = DrivingTuning.MAX_ENGINE_SPEED;
  private float asphaltFraction = 1f;
  private int grassMask;

  public SurfaceSampler(TrackSurface surface) {
    this.surface = Objects.requireNonNull(surface, "surface");
  }

  /** Smoothed lateral grip coefficient, 1/seconds. */
  public float lateralGrip() {
    return lateralGrip;
  }

  /** Smoothed coast resistance coefficient, world units/second². */
  public float coastResistance() {
    return coastResistance;
  }

  /** Smoothed motor speed ceiling, reduced progressively as more wheels leave the asphalt. */
  public float engineSpeedLimit() {
    return engineSpeedLimit;
  }

  /** Last sampled asphalt fraction: 0, 0.25, 0.5, 0.75 or 1. */
  public float asphaltFraction() {
    return asphaltFraction;
  }

  /** Bit mask of the last wheel sample on grass; bit 0 is front-left, bit 3 rear-right. */
  public int grassMask() {
    return grassMask;
  }

  /** Samples the wheels at the given pose and advances the smoothed coefficients by {@code dt}. */
  public void update(float centerX, float centerY, float headingDegrees, float dtSeconds) {
    if (!Float.isFinite(centerX) || !Float.isFinite(centerY)
        || !Float.isFinite(headingDegrees) || !Float.isFinite(dtSeconds)) {
      throw new IllegalArgumentException("sampler inputs must be finite");
    }
    if (dtSeconds < 0f) {
      throw new IllegalArgumentException("dtSeconds must be non-negative");
    }

    int mask = grassMaskAt(centerX, centerY, headingDegrees);
    float fraction = (4 - Integer.bitCount(mask)) / 4f;
    float targetGrip = blendGrip(fraction);
    float targetResistance = blendResistance(fraction);
    float targetSpeedLimit = blendEngineSpeedLimit(fraction);

    if (dtSeconds > 0f) {
      float alpha = 1f - (float) Math.exp(-dtSeconds / DrivingTuning.GRIP_TRANSITION_TAU);
      lateralGrip += (targetGrip - lateralGrip) * alpha;
      coastResistance += (targetResistance - coastResistance) * alpha;
      engineSpeedLimit += (targetSpeedLimit - engineSpeedLimit) * alpha;
    }
    asphaltFraction = fraction;
    grassMask = mask;
  }

  /** Fraction of the four wheel samples that are asphalt-like (kerbs count as asphalt). */
  public float asphaltFractionAt(float centerX, float centerY, float headingDegrees) {
    if (!Float.isFinite(centerX) || !Float.isFinite(centerY) || !Float.isFinite(headingDegrees)) {
      throw new IllegalArgumentException("sampler inputs must be finite");
    }
    return (4 - Integer.bitCount(grassMaskAt(centerX, centerY, headingDegrees))) / 4f;
  }

  /** Returns the four-wheel grass mask without creating a contact array. */
  public int grassMaskAt(float centerX, float centerY, float headingDegrees) {
    if (!Float.isFinite(centerX) || !Float.isFinite(centerY) || !Float.isFinite(headingDegrees)) {
      throw new IllegalArgumentException("sampler inputs must be finite");
    }
    int mask = 0;
    for (int wheel = 0; wheel < 4; wheel++) {
      if (!surface.isAsphaltLike(wheelX(centerX, centerY, headingDegrees, wheel),
          wheelY(centerX, centerY, headingDegrees, wheel))) {
        mask |= 1 << wheel;
      }
    }
    return mask;
  }

  /** The four wheel contact points, rotated by {@code headingDegrees} and translated to the center. */
  public static TrackPoint[] wheelSamples(float centerX, float centerY, float headingDegrees) {
    return new TrackPoint[] {
        new TrackPoint(wheelX(centerX, centerY, headingDegrees, 0), wheelY(centerX, centerY, headingDegrees, 0)),
        new TrackPoint(wheelX(centerX, centerY, headingDegrees, 1), wheelY(centerX, centerY, headingDegrees, 1)),
        new TrackPoint(wheelX(centerX, centerY, headingDegrees, 2), wheelY(centerX, centerY, headingDegrees, 2)),
        new TrackPoint(wheelX(centerX, centerY, headingDegrees, 3), wheelY(centerX, centerY, headingDegrees, 3)),
    };
  }

  /** World X coordinate of one wheel contact; no allocation. */
  public static float wheelX(float centerX, float centerY, float headingDegrees, int wheel) {
    float radians = (float) Math.toRadians(headingDegrees);
    float fx = (float) Math.sin(radians);
    float rx = (float) Math.cos(radians);
    float longitudinal = wheel < 2 ? DrivingTuning.WHEELBASE / 2f : -DrivingTuning.WHEELBASE / 2f;
    float lateral = (wheel == 0 || wheel == 2) ? -DrivingTuning.TRACK_WIDTH / 2f
        : DrivingTuning.TRACK_WIDTH / 2f;
    return centerX + fx * longitudinal + rx * lateral;
  }

  /** World Y coordinate of one wheel contact; no allocation. */
  public static float wheelY(float centerX, float centerY, float headingDegrees, int wheel) {
    float radians = (float) Math.toRadians(headingDegrees);
    float fy = (float) Math.cos(radians);
    float ry = (float) -Math.sin(radians);
    float longitudinal = wheel < 2 ? DrivingTuning.WHEELBASE / 2f : -DrivingTuning.WHEELBASE / 2f;
    float lateral = (wheel == 0 || wheel == 2) ? -DrivingTuning.TRACK_WIDTH / 2f
        : DrivingTuning.TRACK_WIDTH / 2f;
    return centerY + fy * longitudinal + ry * lateral;
  }

  /** Blends lateral grip by asphalt fraction. */
  static float blendGrip(float asphaltFraction) {
    return asphaltFraction * DrivingTuning.ASPHALT_LATERAL_GRIP
        + (1f - asphaltFraction) * DrivingTuning.GRASS_LATERAL_GRIP;
  }

  /** Blends coast resistance by asphalt fraction. */
  static float blendResistance(float asphaltFraction) {
    return asphaltFraction * DrivingTuning.COAST_RESISTANCE
        + (1f - asphaltFraction) * DrivingTuning.GRASS_COAST_RESISTANCE;
  }

  /** Blends the motor ceiling from asphalt to the lower full-grass limit. */
  static float blendEngineSpeedLimit(float asphaltFraction) {
    return asphaltFraction * DrivingTuning.MAX_ENGINE_SPEED
        + (1f - asphaltFraction) * DrivingTuning.GRASS_ENGINE_SPEED_LIMIT;
  }
}
