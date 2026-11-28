package com.davidpe.overdriverally.domain.effect;

import com.davidpe.overdriverally.domain.player.DrivingTuning;
import com.davidpe.overdriverally.domain.player.SurfaceSampler;

/** Fixed-capacity, world-anchored tire-rubber flecks left during strong braking on the track. */
public final class TireRubberTrail {

  /** Hard upper bound for live and allocated rubber motes per Stage 1 session. */
  public static final int MAX_PARTICLES = 128;
  /** Initial lifetime from issue acceptance; particles fade completely before recycling. */
  public static final float PARTICLE_LIFETIME_SECONDS = 5f;
  /** Spawn one left/right rear-wheel pair at this interval while a braking episode is active. */
  public static final float EMISSION_INTERVAL_SECONDS = 0.14f;
  /** Minimum lateral velocity for visible tire slip, in world units per second. */
  public static final float MIN_DRIFT_LATERAL_SPEED = 20f;
  /** Minimum chassis/velocity angle for classifying cornering as a drift. */
  public static final float MIN_DRIFT_SLIP_ANGLE_DEGREES = 8f;

  private static final float MAX_FRAME_SECONDS = DrivingTuning.MAX_FRAME_DELTA_SECONDS;
  private final Particle[] particles;
  private final float lifetimeSeconds;
  private final float emissionIntervalSeconds;
  private int particleCount;
  private int nextParticle;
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
    this.particles = new Particle[capacity];
    this.lifetimeSeconds = lifetimeSeconds;
    this.emissionIntervalSeconds = emissionIntervalSeconds;
    for (int index = 0; index < particles.length; index++) {
      particles[index] = new Particle();
    }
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
    age(dt);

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

  public int particleCount() {
    return particleCount;
  }

  public int capacity() { return particles.length; }

  /** Active particles in fixed-slot order, for rendering and deterministic tests. */
  public Particle particle(int index) {
    if (index < 0 || index >= particleCount) {
      throw new IndexOutOfBoundsException(index);
    }
    int seen = 0;
    for (Particle particle : particles) {
      if (particle.active && seen++ == index) return particle;
    }
    throw new IndexOutOfBoundsException(index);
  }

  public void clear() {
    particleCount = 0;
    emissionSeconds = 0f;
    emissionSequence = 0;
    for (Particle particle : particles) particle.active = false;
  }

  private void emitRearContacts(int rearMask, float centerX, float centerY, float heading) {
    for (int wheel = 2; wheel <= 3; wheel++) {
      if ((rearMask & (1 << wheel)) == 0) continue;
      spawn(SurfaceSampler.wheelX(centerX, centerY, heading, wheel),
          SurfaceSampler.wheelY(centerX, centerY, heading, wheel), heading, wheel);
    }
  }

  private void spawn(float x, float y, float headingDegrees, int wheel) {
    Particle particle = particles[nextParticle];
    nextParticle = (nextParticle + 1) % particles.length;
    if (!particle.active) particleCount++;

    float radians = (float) Math.toRadians(headingDegrees);
    float forwardX = (float) Math.sin(radians);
    float forwardY = (float) Math.cos(radians);
    float rightX = (float) Math.cos(radians);
    float rightY = -forwardX;
    float side = wheel == 2 ? -1f : 1f;
    int variation = emissionSequence++ % 5 - 2;
    particle.x = x;
    particle.y = y;
    particle.vx = -forwardX * (5f + Math.abs(variation)) + rightX * side * (2f + variation * 0.25f);
    particle.vy = -forwardY * (5f + Math.abs(variation)) + rightY * side * (2f + variation * 0.25f);
    particle.age = 0f;
    particle.radius = 2.4f + (Math.abs(variation) % 3) * 0.45f;
    particle.shade = 0.07f + (Math.abs(variation) % 3) * 0.03f;
    particle.lifetimeSeconds = lifetimeSeconds;
    particle.active = true;
  }

  private void age(float dt) {
    if (dt <= 0f) return;
    for (Particle particle : particles) {
      if (!particle.active) continue;
      particle.age += dt;
      particle.x += particle.vx * dt;
      particle.y += particle.vy * dt;
      if (particle.age >= lifetimeSeconds) {
        particle.active = false;
        particleCount--;
      }
    }
  }

  private static void requireFinite(float x, float y, float heading, float speed) {
    if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(heading) || !Float.isFinite(speed)
        || speed < 0f) {
      throw new IllegalArgumentException("Tire trail inputs must be finite and speed non-negative");
    }
  }

  public static final class Particle {
    private float x;
    private float y;
    private float vx;
    private float vy;
    private float age;
    private float radius;
    private float shade;
    private float lifetimeSeconds = PARTICLE_LIFETIME_SECONDS;
    private boolean active;

    public float x() { return x; }
    public float y() { return y; }
    public float ageSeconds() { return age; }
    public float radius() { return radius; }
    public float shade() { return shade; }
    public float alpha() {
      return Math.max(0f, 0.78f * (1f - age / lifetimeSeconds));
    }
  }
}
