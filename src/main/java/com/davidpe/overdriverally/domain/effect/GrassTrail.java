package com.davidpe.overdriverally.domain.effect;

import com.davidpe.overdriverally.domain.player.DrivingTuning;
import com.davidpe.overdriverally.domain.player.SurfaceSampler;

/**
 * Bounded, world-anchored grass disturbance behind Astra.
 *
 * <p>Persistent motes are laid at real wheel contacts as the car travels over grass. They never
 * follow the car or camera and are never recycled during a session; once the fixed cap is reached,
 * new persistent marks are ignored. Volatile blades/dust are kept in a separate fixed pool, disperse
 * with a deterministic velocity and expire. All slots are allocated once in the constructor: update
 * and drawing do not create arrays, particles, random generators or native resources.
 *
 * <p>The caller supplies the last fixed-step grass mask from {@code SurfaceSampler}, so effects are
 * emitted only for actual wheel contacts, not merely because Astra's centre crossed the edge. A new
 * grass span starts at its current contact; large jumps restart that span instead of drawing a bridge.
 */
public final class GrassTrail {

  /** Maximum persistent world motes per Stage 1 session. Full pools stop adding, never erase old marks. */
  public static final int MAX_PERSISTENT_MOTES = 512;

  /** Maximum short-lived particles alive at once. Oldest volatile particle is reused when full. */
  public static final int MAX_PARTICLES = 96;

  /** Distance between persistent wheel marks along each continuous grass contact. */
  public static final float MOTE_SPACING = 12f;

  /** Volatile particle lifetime. */
  public static final float PARTICLE_LIFETIME_SECONDS = 0.55f;

  private static final float MAX_FRAME_SECONDS = 0.10f;
  private static final float MAX_CONTINUOUS_SEGMENT = 180f;
  private static final int MAX_EMISSIONS_PER_WHEEL = 4;
  private static final float MIN_MOVING_SPEED = DrivingTuning.REST_EPSILON;

  private final Mote[] motes = new Mote[MAX_PERSISTENT_MOTES];
  private final Particle[] particles = new Particle[MAX_PARTICLES];
  private final boolean[] wheelActive = new boolean[4];
  private final float[] previousWheelX = new float[4];
  private final float[] previousWheelY = new float[4];
  private final float[] pendingDistance = new float[4];
  private int moteCount;
  private int particleCount;

  public GrassTrail() {
    for (int i = 0; i < motes.length; i++) motes[i] = new Mote();
    for (int i = 0; i < particles.length; i++) particles[i] = new Particle();
  }

  /**
   * Ages volatile particles and lays marks/particles at moving grass wheel contacts.
   *
   * @param deltaSeconds presentation time slice
   * @param grassMask bit 0 front-left, bit 1 front-right, bit 2 rear-left, bit 3 rear-right
   * @param centerX visual Astra world X
   * @param centerY visual Astra world Y
   * @param headingDegrees visual Astra heading, clockwise from +Y
   * @param speed visual speed magnitude
   */
  public void update(float deltaSeconds, int grassMask, float centerX, float centerY,
      float headingDegrees, float speed) {
    requireFinite(centerX, centerY, headingDegrees, speed);
    float dt = Float.isFinite(deltaSeconds) && deltaSeconds > 0f
        ? Math.min(deltaSeconds, MAX_FRAME_SECONDS) : 0f;
    ageParticles(dt);
    boolean moving = speed > MIN_MOVING_SPEED;
    for (int wheel = 0; wheel < 4; wheel++) {
      boolean grass = moving && (grassMask & (1 << wheel)) != 0;
      if (!grass) {
        wheelActive[wheel] = false;
        pendingDistance[wheel] = 0f;
        continue;
      }
      float x = SurfaceSampler.wheelX(centerX, centerY, headingDegrees, wheel);
      float y = SurfaceSampler.wheelY(centerX, centerY, headingDegrees, wheel);
      if (!wheelActive[wheel]) {
        wheelActive[wheel] = true;
        previousWheelX[wheel] = x;
        previousWheelY[wheel] = y;
        pendingDistance[wheel] = 0f;
        emit(x, y, wheel, headingDegrees);
        continue;
      }

      float dx = x - previousWheelX[wheel];
      float dy = y - previousWheelY[wheel];
      float segment = (float) Math.hypot(dx, dy);
      if (segment > MAX_CONTINUOUS_SEGMENT) {
        previousWheelX[wheel] = x;
        previousWheelY[wheel] = y;
        pendingDistance[wheel] = 0f;
        emit(x, y, wheel, headingDegrees);
        continue;
      }

      float travelled = 0f;
      int emitted = 0;
      while (emitted < MAX_EMISSIONS_PER_WHEEL) {
        float needed = MOTE_SPACING - pendingDistance[wheel];
        if (travelled + needed > segment) break;
        travelled += needed;
        float fraction = travelled / segment;
        emit(previousWheelX[wheel] + dx * fraction, previousWheelY[wheel] + dy * fraction,
            wheel, headingDegrees);
        pendingDistance[wheel] = 0f;
        emitted++;
      }
      if (emitted < MAX_EMISSIONS_PER_WHEEL) {
        pendingDistance[wheel] += segment - travelled;
      } else {
        pendingDistance[wheel] = 0f;
      }
      previousWheelX[wheel] = x;
      previousWheelY[wheel] = y;
    }
  }

  public int moteCount() { return moteCount; }
  public int particleCount() { return particleCount; }
  public Mote mote(int index) {
    if (index < 0 || index >= moteCount) throw new IndexOutOfBoundsException(index);
    return motes[index];
  }
  public Particle particle(int index) {
    if (index < 0 || index >= particles.length) throw new IndexOutOfBoundsException(index);
    int seen = 0;
    for (Particle particle : particles) {
      if (particle.active) {
        if (seen++ == index) return particle;
      }
    }
    throw new IndexOutOfBoundsException(index);
  }

  /** Clears both pools and all continuous wheel anchors for a new Stage 1 session. */
  public void clear() {
    moteCount = 0;
    particleCount = 0;
    for (int wheel = 0; wheel < 4; wheel++) {
      wheelActive[wheel] = false;
      pendingDistance[wheel] = 0f;
    }
    for (Particle particle : particles) particle.active = false;
  }

  private void emit(float x, float y, int wheel, float headingDegrees) {
    if (moteCount < MAX_PERSISTENT_MOTES) {
      Mote mote = motes[moteCount++];
      mote.x = x;
      mote.y = y;
      mote.radius = 2.2f + (wheel & 1) * 0.5f;
    }
    spawnParticle(x, y, wheel, headingDegrees);
  }

  private void spawnParticle(float x, float y, int wheel, float headingDegrees) {
    Particle chosen = null;
    float oldest = -1f;
    for (Particle particle : particles) {
      if (!particle.active) {
        chosen = particle;
        break;
      }
      if (particle.age > oldest) {
        oldest = particle.age;
        chosen = particle;
      }
    }
    if (!chosen.active) particleCount++;
    float radians = (float) Math.toRadians(headingDegrees);
    float fx = (float) Math.sin(radians);
    float fy = (float) Math.cos(radians);
    float rx = (float) Math.cos(radians);
    float ry = (float) -Math.sin(radians);
    float side = (wheel == 0 || wheel == 2) ? -1f : 1f;
    chosen.x = x;
    chosen.y = y;
    chosen.vx = -fx * 16f + rx * side * 8f;
    chosen.vy = -fy * 16f + ry * side * 8f;
    chosen.age = 0f;
    chosen.radius = 2.5f + (wheel % 2) * 0.7f;
    chosen.active = true;
  }

  private void ageParticles(float dt) {
    if (dt <= 0f) return;
    for (Particle particle : particles) {
      if (!particle.active) continue;
      particle.age += dt;
      particle.x += particle.vx * dt;
      particle.y += particle.vy * dt;
      if (particle.age >= PARTICLE_LIFETIME_SECONDS) {
        particle.active = false;
        particleCount--;
      }
    }
  }

  private static void requireFinite(float x, float y, float heading, float speed) {
    if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(heading) || !Float.isFinite(speed)) {
      throw new IllegalArgumentException("Grass trail inputs must be finite");
    }
  }

  public static final class Mote {
    private float x;
    private float y;
    private float radius;
    public float x() { return x; }
    public float y() { return y; }
    public float radius() { return radius; }
  }

  public static final class Particle {
    private float x;
    private float y;
    private float vx;
    private float vy;
    private float age;
    private float radius;
    private boolean active;
    public float x() { return x; }
    public float y() { return y; }
    public float ageSeconds() { return age; }
    public float alpha() {
      return Math.max(0f, 0.55f * (1f - age / PARTICLE_LIFETIME_SECONDS));
    }
    public float radius() { return radius + age * 2f; }
  }
}
