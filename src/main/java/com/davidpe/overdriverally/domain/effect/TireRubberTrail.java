package com.davidpe.overdriverally.domain.effect;

import com.davidpe.overdriverally.domain.player.DrivingTuning;
import com.davidpe.overdriverally.domain.player.SurfaceSampler;

/** Fixed-capacity, world-anchored tire-rubber flecks left during strong braking on the track. */
public final class TireRubberTrail {

  /** Hard upper bound for rubber and bodywork marks per vehicle. */
  public static final int MAX_PARTICLES = 384;
  /** Initial lifetime from issue acceptance; particles fade completely before recycling. */
  public static final float PARTICLE_LIFETIME_SECONDS = 5f;
  /** Spawn one left/right rear-wheel pair at this interval while a braking episode is active. */
  public static final float EMISSION_INTERVAL_SECONDS = 0.14f;
  /** Minimum lateral velocity for visible tire slip, in world units per second. */
  public static final float MIN_DRIFT_LATERAL_SPEED = 20f;
  /** Minimum chassis/velocity angle for classifying cornering as a drift. */
  public static final float MIN_DRIFT_SLIP_ANGLE_DEGREES = 8f;

  private static final float MAX_FRAME_SECONDS = DrivingTuning.MAX_FRAME_DELTA_SECONDS;
  private final GroundMarkPool marks;
  private final float lifetimeSeconds;
  private final float emissionIntervalSeconds;
  private float emissionSeconds;
  private int emissionSequence;

  /** Classifies chassis slip independently of braking input, for smoke-free drift skid motes. */
  public static boolean isDrifting(float speed, float lateralSpeed, float slipAngleDegrees) {
    return Float.isFinite(speed) && Float.isFinite(lateralSpeed) && Float.isFinite(slipAngleDegrees)
        && speed > BrakingFeedback.MIN_SPEED
        && Math.abs(lateralSpeed) >= MIN_DRIFT_LATERAL_SPEED
        && Math.abs(slipAngleDegrees) >= MIN_DRIFT_SLIP_ANGLE_DEGREES;
  }

  public TireRubberTrail() {
    this(MAX_PARTICLES, PARTICLE_LIFETIME_SECONDS, EMISSION_INTERVAL_SECONDS);
  }

  /** Package-private bounded-pool seam for exercising saturation and recycling deterministically. */
  TireRubberTrail(int capacity, float lifetimeSeconds, float emissionIntervalSeconds) {
    if (capacity <= 0 || !Float.isFinite(lifetimeSeconds) || lifetimeSeconds <= 0f
        || !Float.isFinite(emissionIntervalSeconds) || emissionIntervalSeconds <= 0f) {
      throw new IllegalArgumentException("Pool capacity and timing values must be positive");
    }
    this.marks = new GroundMarkPool(capacity);
    this.lifetimeSeconds = lifetimeSeconds;
    this.emissionIntervalSeconds = emissionIntervalSeconds;

  }

  /**
   * Ages existing flecks and emits at rear tire contacts that are on asphalt/kerb. Bits 2 and 3
   * in {@code grassMask} are the rear-left and rear-right wheel contacts; grass contacts emit none.
   */
  public void update(float deltaSeconds, boolean brakingActive, int grassMask,
      float centerX, float centerY, float headingDegrees, float speed) {
    requireFinite(centerX, centerY, headingDegrees, speed);
    float dt = Float.isFinite(deltaSeconds) && deltaSeconds > 0f
        ? Math.min(deltaSeconds, MAX_FRAME_SECONDS) : 0f;
    marks.age(dt);

    boolean movingOnTrack = brakingActive && speed > BrakingFeedback.MIN_SPEED;
    int asphaltRearMask = (~grassMask) & 0b1100;
    if (!movingOnTrack || asphaltRearMask == 0) {
      emissionSeconds = 0f;
      return;
    }

    if (emissionSeconds <= 0f) {
      emitRearContacts(asphaltRearMask, centerX, centerY, headingDegrees);
      emissionSeconds = emissionIntervalSeconds;
    }
    emissionSeconds -= dt;
    int catchUp = 0;
    while (emissionSeconds <= 0f && catchUp++ < 2) {
      emitRearContacts(asphaltRearMask, centerX, centerY, headingDegrees);
      emissionSeconds += emissionIntervalSeconds;
    }
  }

  public int particleCount() { return marks.count(); }
  public int capacity() { return marks.capacity(); }
  public GroundMarkPool.Particle particle(int index) { return marks.particle(index); }
  public GroundMarkPool.Particle slot(int index) { return marks.slot(index); }

  /** Bodywork debris and tyre motes occupy the same fixed slots. */
  public int emitFragments(float x,float y,float vx,float vy,float dvx,float dvy,float strength,int rgb) {
    return marks.fragments(x,y,vx,vy,dvx,dvy,strength,rgb);
  }

  public void clear() {
    emissionSeconds=0;
    emissionSequence=0;
    marks.clear();
  }

  private void emitRearContacts(int rearMask, float centerX, float centerY, float heading) {
    for (int wheel = 2; wheel <= 3; wheel++) {
      if ((rearMask & (1 << wheel)) == 0) continue;
      spawn(SurfaceSampler.wheelX(centerX, centerY, heading, wheel),
          SurfaceSampler.wheelY(centerX, centerY, heading, wheel), heading, wheel);
    }
  }

  private void spawn(float x, float y, float headingDegrees, int wheel) {
    float radians = (float) Math.toRadians(headingDegrees);
    float forwardX = (float) Math.sin(radians);
    float forwardY = (float) Math.cos(radians);
    float rightX = (float) Math.cos(radians);
    float rightY = -forwardX;
    float side = wheel == 2 ? -1f : 1f;
    int variation = emissionSequence++ % 5 - 2;
    marks.rubber(x,y,-forwardX * (5f + Math.abs(variation)) + rightX * side * (2f + variation * 0.25f),
        -forwardY * (5f + Math.abs(variation)) + rightY * side * (2f + variation * 0.25f),
        2.4f + (Math.abs(variation) % 3) * .45f,.07f + (Math.abs(variation) % 3) * .03f,lifetimeSeconds);
  }

  private static void requireFinite(float x, float y, float heading, float speed) {
    if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(heading) || !Float.isFinite(speed)
        || speed < 0f) {
      throw new IllegalArgumentException("Tire trail inputs must be finite and speed non-negative");
    }
  }

}
