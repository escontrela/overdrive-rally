package com.davidpe.overdriverally.domain.effect;

import com.davidpe.overdriverally.domain.player.DrivingTuning;
import com.davidpe.overdriverally.domain.player.SurfaceSampler;

/**
 * Bounded, world-anchored grass disturbance behind Astra.
 *
 * <p>Persistent motes are laid at real wheel contacts as the car travels over grass. They never
 * follow the car or camera and keep their own age: a slot stays visible for {@link
 * #MOTE_LIFETIME_SECONDS}, fades linearly during its last {@link #MOTE_FADE_SECONDS} and then
 * releases its slot. Marks are stored in a preallocated ring; {@link #mote(int)} exposes the active
 * marks in logical order, oldest first and newest last, regardless of where the ring wrapped.
 *
 * <p>Once the active count reaches {@link #MOTE_HIGH_WATER_MARK}, each new mark releases the oldest
 * live mark and appends in O(1) instead of waiting for the hard capacity. Expired slots are released
 * first, so an expired mark is always reused before a live one. Writing a slot resets its position,
 * radius, birth time and active state; no state is inherited. Volatile blades/dust are kept in a
 * separate fixed pool, disperse with a deterministic velocity and expire.
 *
 * <p>All slots are allocated once in the constructor: update, emission and drawing do not create
 * arrays, particles, random generators or native resources. The pool is sized for the OVE-28
 * five-second contract at 120 FPS with four wheels (2400 marks) rounded up to 2560, leaving a
 * 256-slot margin for short bursts; the high-water mark starts recycling at 90 % of capacity.
 *
 * <p>The caller supplies the last fixed-step grass mask from {@code SurfaceSampler}, so effects are
 * emitted only for actual wheel contacts, not merely because Astra's centre crossed the edge. A new
 * grass span starts at its current contact; large jumps restart that span instead of drawing a
 * bridge.
 */
public final class GrassTrail {

  /**
   * Maximum persistent world motes per Stage 1 session: five seconds at 120 FPS with four wheels
   * (2400) rounded up to a fixed 2560-slot pool.
   */
  public static final int MAX_PERSISTENT_MOTES = 2560;

  /**
   * Start recycling the oldest live mark at 90 % of capacity (2304). See {@link
   * #MAX_PERSISTENT_MOTES} for the burst margin.
   */
  public static final int MOTE_HIGH_WATER_MARK = 2304;

  /** Persistent mark lifetime from emission until its slot is released. */
  public static final float MOTE_LIFETIME_SECONDS = 5f;

  /** Persistent marks fade linearly from full alpha to zero during this final interval. */
  public static final float MOTE_FADE_SECONDS = 0.5f;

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
  /** Absorbs accumulated binary floating-point error at the exact five-second boundary. */
  private static final double EXPIRY_EPSILON_SECONDS = 1e-6;

  private final Mote[] motes;
  private final int moteHighWaterMark;
  private final Particle[] particles = new Particle[MAX_PARTICLES];
  private final boolean[] wheelActive = new boolean[4];
  private final float[] previousWheelX = new float[4];
  private final float[] previousWheelY = new float[4];
  private final float[] pendingDistance = new float[4];
  /** Physical index of the oldest active mark in the ring. */
  private int moteHead;
  private int moteCount;
  private double elapsedSeconds;
  private int particleCount;

  public GrassTrail() {
    this(MAX_PERSISTENT_MOTES, MOTE_HIGH_WATER_MARK);
  }

  /** Test/tuning seam: a preallocated ring with an explicit capacity and high-water mark. */
  GrassTrail(int capacity, int highWaterMark) {
    if (capacity < 1) {
      throw new IllegalArgumentException("capacity must be positive");
    }
    if (highWaterMark < 1 || highWaterMark > capacity) {
      throw new IllegalArgumentException("highWaterMark must be in [1, capacity]");
    }
    this.motes = new Mote[capacity];
    this.moteHighWaterMark = highWaterMark;
    for (int i = 0; i < motes.length; i++) motes[i] = new Mote(this);
    for (int i = 0; i < particles.length; i++) particles[i] = new Particle();
  }

  /**
   * Ages persistent marks and volatile particles, then lays marks/particles at moving grass wheel
   * contacts.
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
    boolean validDelta = Float.isFinite(deltaSeconds) && deltaSeconds > 0f;
    float dt = validDelta ? Math.min(deltaSeconds, MAX_FRAME_SECONDS) : 0f;
    // Persistent age follows wall-clock time, not the movement cap, so the five-second contract is
    // honoured even after a long frame. Volatile particles keep their existing capped movement.
    elapsedSeconds += validDelta ? deltaSeconds : 0d;
    expireMotes();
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

  /**
   * Active mark at logical index {@code 0} (oldest) through {@code moteCount() - 1} (newest). The
   * ring's wrap-around is hidden from the renderer; age/alpha are always read from the live clock.
   */
  public Mote mote(int index) {
    if (index < 0 || index >= moteCount) throw new IndexOutOfBoundsException(index);
    int physical = moteHead + index;
    if (physical >= motes.length) physical -= motes.length;
    return motes[physical];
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

  /** Clears both pools, the ring clock and all continuous wheel anchors for a new session. */
  public void clear() {
    moteHead = 0;
    moteCount = 0;
    elapsedSeconds = 0d;
    for (Mote mote : motes) {
      mote.x = 0f;
      mote.y = 0f;
      mote.radius = 0f;
      mote.bornAtSeconds = 0d;
      mote.active = false;
    }
    particleCount = 0;
    for (int wheel = 0; wheel < 4; wheel++) {
      wheelActive[wheel] = false;
      pendingDistance[wheel] = 0f;
    }
    for (Particle particle : particles) particle.active = false;
  }

  private void expireMotes() {
    while (moteCount > 0) {
      Mote oldest = motes[moteHead];
      if (elapsedSeconds - oldest.bornAtSeconds
          < MOTE_LIFETIME_SECONDS - EXPIRY_EPSILON_SECONDS) {
        return;
      }
      oldest.active = false;
      moteHead = nextIndex(moteHead);
      moteCount--;
    }
  }

  private void emit(float x, float y, int wheel, float headingDegrees) {
    if (moteCount >= moteHighWaterMark) {
      // Release the oldest live mark and advance the head in O(1). The high-water margin always
      // leaves a free physical slot after the tail for the new mark; no copy or compaction.
      motes[moteHead].active = false;
      moteHead = nextIndex(moteHead);
      moteCount--;
    }
    int tail = moteHead + moteCount;
    if (tail >= motes.length) tail -= motes.length;
    overwriteMote(motes[tail], x, y, wheel);
    moteCount++;
    spawnParticle(x, y, wheel, headingDegrees);
  }

  private void overwriteMote(Mote mote, float x, float y, int wheel) {
    mote.x = x;
    mote.y = y;
    mote.radius = 2.2f + (wheel & 1) * 0.5f;
    mote.bornAtSeconds = elapsedSeconds;
    mote.active = true;
  }

  private int nextIndex(int index) {
    return index + 1 == motes.length ? 0 : index + 1;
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
    private final GrassTrail owner;
    private float x;
    private float y;
    private float radius;
    private double bornAtSeconds;
    private boolean active;

    private Mote(GrassTrail owner) {
      this.owner = owner;
    }

    public float x() { return x; }
    public float y() { return y; }
    public float radius() { return radius; }
    public boolean active() { return active; }

    /** Age in seconds, read from the trail's live clock. */
    public float ageSeconds() {
      return (float) Math.max(0d, owner.elapsedSeconds - bornAtSeconds);
    }

    /** Full alpha until the fade window, then linear fade to zero at the five-second expiry. */
    public float alpha() {
      float age = ageSeconds();
      if (age >= MOTE_LIFETIME_SECONDS) return 0f;
      float remaining = MOTE_LIFETIME_SECONDS - age;
      return remaining >= MOTE_FADE_SECONDS ? 1f : remaining / MOTE_FADE_SECONDS;
    }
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
