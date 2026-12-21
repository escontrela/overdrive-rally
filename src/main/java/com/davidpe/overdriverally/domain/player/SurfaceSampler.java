package com.davidpe.overdriverally.domain.player;

import com.davidpe.overdriverally.domain.track.TrackPoint;
import com.davidpe.overdriverally.domain.track.TrackSurface;
import java.util.Objects;

/**
 * Pure, GL-free wheel sampling over the authoritative surface.
 *
 * <p>Samples the four wheel contact points (front/rear at ±WHEELBASE/2 along the chassis forward
 * axis, left/right at ±TRACK_WIDTH/2 along the chassis right axis), rotated by the heading and
 * translated to the car center. Each sample is classified asphalt-like (kerbs count as asphalt),
 * sand runoff (OVE-132, geometric via {@link TrackSurface#isSand}) or grass, and the resulting
 * wheel fractions blend the lateral grip, coast resistance and motor ceiling between the three
 * surfaces. Wheels on the pit band (OVE-142) count as asphalt. The coefficients are smoothed over time with {@link
 * DrivingTuning#GRIP_TRANSITION_TAU} so crossing an edge never produces a step. A surface built
 * without sand keeps the historic asphalt/grass behaviour exactly.
 */
public final class SurfaceSampler {

  private final TrackSurface surface;
  private float lateralGrip = DrivingTuning.ASPHALT_LATERAL_GRIP;
  private float coastResistance = DrivingTuning.COAST_RESISTANCE;
  private float engineSpeedLimit = DrivingTuning.MAX_ENGINE_SPEED;
  private float asphaltFraction = 1f;
  private float sandFraction;
  private int grassMask;
  private int sandMask;

  public SurfaceSampler(TrackSurface surface) {
    this.surface = Objects.requireNonNull(surface, "surface");
  }

  /** Immutable circuit geometry; a new vehicle must construct its own sampler from it. */
  public TrackSurface trackSurface() { return surface; }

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

  /**
   * Bit mask of the last wheel sample off asphalt-like surface (sand or grass); bit 0 is
   * front-left, bit 3 rear-right. Kept as the historic "off asphalt" contact for effects.
   */
  public int grassMask() {
    return grassMask;
  }

  /** Last sampled sand fraction: 0, 0.25, 0.5, 0.75 or 1. Asphalt + sand + grass fractions sum to 1. */
  public float sandFraction() {
    return sandFraction;
  }

  /** Bit mask of the last wheel samples on sand; bit 0 is front-left, bit 3 rear-right. */
  public int sandMask() {
    return sandMask;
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

    int offAsphaltMask = 0;
    int onSandMask = 0;
    for (int wheel = 0; wheel < 4; wheel++) {
      float wx = wheelX(centerX, centerY, headingDegrees, wheel);
      float wy = wheelY(centerX, centerY, headingDegrees, wheel);
      // OVE-142: wheels on the pit band drive as asphalt (full grip), never as sand or grass.
      boolean onPitLane = !surface.isAsphaltLike(wx, wy) && surface.isPitLane(wx, wy);
      if (!surface.isAsphaltLike(wx, wy) && !onPitLane) {
        offAsphaltMask |= 1 << wheel;
        if (surface.isSand(wx, wy)) {
          onSandMask |= 1 << wheel;
        }
      }
    }
    float asphalt = (4 - Integer.bitCount(offAsphaltMask)) / 4f;
    float sand = Integer.bitCount(onSandMask) / 4f;
    float targetGrip = blendGrip(asphalt, sand);
    float targetResistance = blendResistance(asphalt, sand);
    float targetSpeedLimit = blendEngineSpeedLimit(asphalt, sand);

    if (dtSeconds > 0f) {
      float alpha = 1f - (float) Math.exp(-dtSeconds / DrivingTuning.GRIP_TRANSITION_TAU);
      lateralGrip += (targetGrip - lateralGrip) * alpha;
      coastResistance += (targetResistance - coastResistance) * alpha;
      engineSpeedLimit += (targetSpeedLimit - engineSpeedLimit) * alpha;
    }
    asphaltFraction = asphalt;
    sandFraction = sand;
    grassMask = offAsphaltMask;
    sandMask = onSandMask;
  }

  /** Fraction of the four wheel samples that are asphalt-like (kerbs count as asphalt). */
  public float asphaltFractionAt(float centerX, float centerY, float headingDegrees) {
    if (!Float.isFinite(centerX) || !Float.isFinite(centerY) || !Float.isFinite(headingDegrees)) {
      throw new IllegalArgumentException("sampler inputs must be finite");
    }
    return (4 - Integer.bitCount(grassMaskAt(centerX, centerY, headingDegrees))) / 4f;
  }

  /** Fraction of the four wheel samples on sand runoff (OVE-132). */
  public float sandFractionAt(float centerX, float centerY, float headingDegrees) {
    if (!Float.isFinite(centerX) || !Float.isFinite(centerY) || !Float.isFinite(headingDegrees)) {
      throw new IllegalArgumentException("sampler inputs must be finite");
    }
    return Integer.bitCount(sandMaskAt(centerX, centerY, headingDegrees)) / 4f;
  }

  /** Returns the four-wheel sand mask without creating a contact array. */
  public int sandMaskAt(float centerX, float centerY, float headingDegrees) {
    if (!Float.isFinite(centerX) || !Float.isFinite(centerY) || !Float.isFinite(headingDegrees)) {
      throw new IllegalArgumentException("sampler inputs must be finite");
    }
    int mask = 0;
    for (int wheel = 0; wheel < 4; wheel++) {
      float wx = wheelX(centerX, centerY, headingDegrees, wheel);
      float wy = wheelY(centerX, centerY, headingDegrees, wheel);
      if (!surface.isDrivableAsphalt(wx, wy) && surface.isSand(wx, wy)) {
        mask |= 1 << wheel;
      }
    }
    return mask;
  }

  /**
   * Returns the four-wheel off-road mask (sand or grass, neither main asphalt nor pit band)
   * without creating a contact array. The historic name is kept for effects and tests; use
   * {@link #sandMaskAt} for sand itself.
   */
  public int grassMaskAt(float centerX, float centerY, float headingDegrees) {
    if (!Float.isFinite(centerX) || !Float.isFinite(centerY) || !Float.isFinite(headingDegrees)) {
      throw new IllegalArgumentException("sampler inputs must be finite");
    }
    int mask = 0;
    for (int wheel = 0; wheel < 4; wheel++) {
      if (!surface.isDrivableAsphalt(wheelX(centerX, centerY, headingDegrees, wheel),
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

  /** Three-surface grip blend; the remaining fraction is grass. */
  static float blendGrip(float asphaltFraction, float sandFraction) {
    return asphaltFraction * DrivingTuning.ASPHALT_LATERAL_GRIP
        + sandFraction * DrivingTuning.SAND_LATERAL_GRIP
        + (1f - asphaltFraction - sandFraction) * DrivingTuning.GRASS_LATERAL_GRIP;
  }

  /** Three-surface coast-resistance blend; the remaining fraction is grass. */
  static float blendResistance(float asphaltFraction, float sandFraction) {
    return asphaltFraction * DrivingTuning.COAST_RESISTANCE
        + sandFraction * DrivingTuning.SAND_COAST_RESISTANCE
        + (1f - asphaltFraction - sandFraction) * DrivingTuning.GRASS_COAST_RESISTANCE;
  }

  /** Three-surface motor-ceiling blend; the remaining fraction is grass. */
  static float blendEngineSpeedLimit(float asphaltFraction, float sandFraction) {
    return asphaltFraction * DrivingTuning.MAX_ENGINE_SPEED
        + sandFraction * DrivingTuning.SAND_ENGINE_SPEED_LIMIT
        + (1f - asphaltFraction - sandFraction) * DrivingTuning.GRASS_ENGINE_SPEED_LIMIT;
  }
}
