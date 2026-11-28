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
  private float asphaltFraction = 1f;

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

  /** Last sampled asphalt fraction: 0, 0.25, 0.5, 0.75 or 1. */
  public float asphaltFraction() {
    return asphaltFraction;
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

    float fraction = asphaltFractionAt(centerX, centerY, headingDegrees);
    float targetGrip = blendGrip(fraction);
    float targetResistance = blendResistance(fraction);

    if (dtSeconds > 0f) {
      float alpha = 1f - (float) Math.exp(-dtSeconds / DrivingTuning.GRIP_TRANSITION_TAU);
      lateralGrip += (targetGrip - lateralGrip) * alpha;
      coastResistance += (targetResistance - coastResistance) * alpha;
    }
    asphaltFraction = fraction;
  }

  /** Fraction of the four wheel samples that are asphalt-like (kerbs count as asphalt). */
  public float asphaltFractionAt(float centerX, float centerY, float headingDegrees) {
    if (!Float.isFinite(centerX) || !Float.isFinite(centerY) || !Float.isFinite(headingDegrees)) {
      throw new IllegalArgumentException("sampler inputs must be finite");
    }
    int asphalt = 0;
    for (TrackPoint p : wheelSamples(centerX, centerY, headingDegrees)) {
      if (surface.isAsphaltLike(p.x(), p.y())) {
        asphalt++;
      }
    }
    return asphalt / 4f;
  }

  /** The four wheel contact points, rotated by {@code headingDegrees} and translated to the center. */
  public static TrackPoint[] wheelSamples(float centerX, float centerY, float headingDegrees) {
    Heading heading = new Heading(headingDegrees);
    float fx = heading.forwardX();
    float fy = heading.forwardY();
    float rx = heading.rightX();
    float ry = heading.rightY();
    float halfWheelbase = DrivingTuning.WHEELBASE / 2f;
    float halfTrack = DrivingTuning.TRACK_WIDTH / 2f;
    return new TrackPoint[] {
        new TrackPoint(centerX + fx * halfWheelbase - rx * halfTrack,
            centerY + fy * halfWheelbase - ry * halfTrack), // front-left
        new TrackPoint(centerX + fx * halfWheelbase + rx * halfTrack,
            centerY + fy * halfWheelbase + ry * halfTrack), // front-right
        new TrackPoint(centerX - fx * halfWheelbase - rx * halfTrack,
            centerY - fy * halfWheelbase - ry * halfTrack), // rear-left
        new TrackPoint(centerX - fx * halfWheelbase + rx * halfTrack,
            centerY - fy * halfWheelbase + ry * halfTrack), // rear-right
    };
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
}
