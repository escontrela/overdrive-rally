package com.davidpe.overdriverally.domain.effect;

import com.davidpe.overdriverally.domain.player.DrivingTuning;
import com.davidpe.overdriverally.domain.player.SurfaceSampler;

/**
 * Bounded, world-anchored sand dust cloud behind Astra (OVE-141).
 *
 * <p>Puffs are laid at real wheel contacts whose wheel sits on sand, as the car travels in any
 * direction: coasting, braking and reversing on sand all emit, because the only gate is actual
 * motion (speed above {@link DrivingTuning#REST_EPSILON}) plus the sand wheel mask supplied by
 * {@code SurfaceSampler}. A stopped car lays nothing, and neither do asphalt or grass wheels.
 * Leaving the sand stops new emission, but live puffs keep expanding and fading in the world
 * until they expire, so the cloud visibly lingers behind the car.
 *
 * <p>Every puff is stored in world coordinates at emission and never recomputed from the car's
 * later pose. A small backward drift velocity is inherited from the wheel's heading at emission
 * and decays away; the puff otherwise stays planted while it grows from {@link #MIN_RADIUS} to
 * {@link #MAX_RADIUS} and fades with a quadratic curve from {@link #BASE_PEAK_ALPHA}.
 *
 * <p>The pool is created once ({@link #MAX_PUFFS} preallocated slots in a ring): update,
 * emission and drawing allocate nothing, and a saturating run recycles the oldest puff instead
 * of growing. Emission is distance-based along each wheel's continuous contact (same stable
 * spacing at any frame rate or speed), and a large jump (respawn/teleport) restarts that
 * wheel's span instead of bridging the gap with puffs.
 *
 * <p>This trail is independent from the engine smoke ({@link SmokeTrail}): it has its own pool,
 * colour, lifetime and emission rule, and never replaces or alters the smoke, the engine audio
 * or the braking sounds.
 */
public final class SandDustTrail {

  /** Hard pool cap; the oldest puff is recycled once a long sandy run fills it. */
  public static final int MAX_PUFFS = 320;

  /** World-unit distance kept between two consecutive puffs along one wheel contact. */
  public static final float PUFF_SPACING = 13f;

  /** Seconds a puff stays visible from emission until it is discarded (OVE-141 target band 1.5–2.5 s). */
  public static final float PUFF_LIFETIME_SECONDS = 2.0f;

  /** Peak alpha of a freshly emitted puff; denser than the engine smoke so the cloud reads clearly. */
  public static final float BASE_PEAK_ALPHA = 0.72f;

  /** Puff radius at emission, world units. */
  public static final float MIN_RADIUS = 9f;

  /** Puff radius at expiry, world units; the growth is what makes the cloud billow. */
  public static final float MAX_RADIUS = 40f;

  private static final float MAX_FRAME_SECONDS = 0.10f;
  private static final float MAX_CONTINUOUS_SEGMENT = 180f;
  private static final int MAX_EMISSIONS_PER_WHEEL = 4;
  private static final float MIN_MOVING_SPEED = DrivingTuning.REST_EPSILON;
  private static final double EXPIRY_EPSILON_SECONDS = 1e-6;

  private final Puff[] puffs = new Puff[MAX_PUFFS];
  private final boolean[] wheelActive = new boolean[4];
  private final float[] previousWheelX = new float[4];
  private final float[] previousWheelY = new float[4];
  private final float[] pendingDistance = new float[4];
  /** Physical index of the oldest live puff in the ring. */
  private int head;
  /** Number of live puffs, always contiguous from {@link #head}. */
  private int size;
  private double elapsedSeconds;

  /** Creates the fixed pool; no puff is alive until the first sandy moving update. */
  public SandDustTrail() {
    for (int index = 0; index < MAX_PUFFS; index++) {
      puffs[index] = new Puff(this);
    }
  }

  /**
   * Ages every live puff by this frame's slice and, while a wheel is moving on sand, lays new
   * puffs along that wheel's path.
   *
   * @param deltaSeconds presentation slice of this frame
   * @param sandMask bit 0 front-left, bit 1 front-right, bit 2 rear-left, bit 3 rear-right
   * @param centerX visual Astra world X
   * @param centerY visual Astra world Y
   * @param headingDegrees visual Astra heading, clockwise from +Y
   * @param speed visual speed magnitude; at or below rest epsilon nothing emits
   */
  public void update(float deltaSeconds, int sandMask, float centerX, float centerY,
      float headingDegrees, float speed) {
    requireFinite(centerX, centerY, headingDegrees, speed);
    boolean validDelta = Float.isFinite(deltaSeconds) && deltaSeconds > 0f;
    float dt = validDelta ? Math.min(deltaSeconds, MAX_FRAME_SECONDS) : 0f;
    // Age follows presentation time (uncapped), so the two-second lifetime is honoured even
    // after a long frame; only the drift integration uses the capped slice.
    if (validDelta) {
      elapsedSeconds += deltaSeconds;
    }
    expirePuffs();
    driftPuffs(dt);
    boolean moving = speed > MIN_MOVING_SPEED;
    for (int wheel = 0; wheel < 4; wheel++) {
      boolean sandy = moving && (sandMask & (1 << wheel)) != 0;
      if (!sandy) {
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
        // Discontinuity while still sandy: restart the span at the new contact, never bridge it.
        previousWheelX[wheel] = x;
        previousWheelY[wheel] = y;
        pendingDistance[wheel] = 0f;
        emit(x, y, wheel, headingDegrees);
        continue;
      }
      float travelled = 0f;
      int emitted = 0;
      while (emitted < MAX_EMISSIONS_PER_WHEEL) {
        float needed = PUFF_SPACING - pendingDistance[wheel];
        if (travelled + needed > segment) {
          break;
        }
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

  /** True while at least one puff is still visible. */
  public boolean hasPuffs() {
    return size > 0;
  }

  /** Number of visible puffs, oldest first; zero once the cloud has fully dissipated. */
  public int puffCount() {
    return size;
  }

  /** One live puff, oldest first; only valid while {@link #puffCount()} is greater than zero. */
  public Puff puff(int index) {
    if (index < 0 || index >= size) {
      throw new IndexOutOfBoundsException("Sand dust puff index out of range: " + index);
    }
    int physical = head + index;
    if (physical >= MAX_PUFFS) {
      physical -= MAX_PUFFS;
    }
    return puffs[physical];
  }

  /** Stops emission and discards every puff (leaving Stage 1, new session, respawn). */
  public void clear() {
    head = 0;
    size = 0;
    elapsedSeconds = 0d;
    for (int wheel = 0; wheel < 4; wheel++) {
      wheelActive[wheel] = false;
      pendingDistance[wheel] = 0f;
    }
    for (Puff puff : puffs) {
      puff.hide();
    }
  }

  private void expirePuffs() {
    while (size > 0) {
      Puff oldest = puffs[head];
      if (elapsedSeconds - oldest.bornAtSeconds
          < PUFF_LIFETIME_SECONDS - EXPIRY_EPSILON_SECONDS) {
        return;
      }
      oldest.hide();
      head = head + 1 == MAX_PUFFS ? 0 : head + 1;
      size--;
    }
  }

  private void driftPuffs(float dt) {
    if (dt <= 0f) {
      return;
    }
    float damp = Math.max(0f, 1f - dt * 1.4f);
    for (int index = 0; index < size; index++) {
      Puff puff = puffs[(head + index) % MAX_PUFFS];
      puff.x += puff.vx * dt;
      puff.y += puff.vy * dt;
      puff.vx *= damp;
      puff.vy *= damp;
    }
  }

  private void emit(float x, float y, int wheel, float headingDegrees) {
    if (size == MAX_PUFFS) {
      // Recycle the oldest puff so a very long sandy run keeps a bounded, finite cloud.
      puffs[head].hide();
      head = head + 1 == MAX_PUFFS ? 0 : head + 1;
      size--;
    }
    Puff puff = puffs[(head + size) % MAX_PUFFS];
    puff.layout(x, y, wheel, headingDegrees, elapsedSeconds);
    size++;
  }

  private static void requireFinite(float x, float y, float heading, float speed) {
    if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(heading)
        || !Float.isFinite(speed)) {
      throw new IllegalArgumentException("Sand dust inputs must be finite");
    }
  }

  /**
   * One world-anchored dust puff. Age drives both opacity (quadratic fade from the peak alpha
   * captured at emission) and radius growth, so the cloud billows and dissolves instead of
   * vanishing abruptly. The owning trail mutates it in place; drawing reads it without
   * allocating.
   */
  public static final class Puff {
    private final SandDustTrail owner;
    private float x;
    private float y;
    private float vx;
    private float vy;
    private double bornAtSeconds;

    private Puff(SandDustTrail owner) {
      this.owner = owner;
      hide();
    }

    private void layout(float x, float y, int wheel, float headingDegrees, double bornAt) {
      this.x = x;
      this.y = y;
      float radians = (float) Math.toRadians(headingDegrees);
      float fx = (float) Math.sin(radians);
      float fy = (float) Math.cos(radians);
      float rx = (float) Math.cos(radians);
      float ry = (float) -Math.sin(radians);
      float side = (wheel == 0 || wheel == 2) ? -1f : 1f;
      // Kicked backward and slightly outward from the contact, like grit thrown by the tyre.
      this.vx = -fx * 26f + rx * side * 7f;
      this.vy = -fy * 26f + ry * side * 7f;
      this.bornAtSeconds = bornAt;
    }

    private void hide() {
      x = 0f;
      y = 0f;
      vx = 0f;
      vy = 0f;
      bornAtSeconds = owner.elapsedSeconds;
    }

    /** World X, including the small decaying drift since emission. */
    public float x() {
      return x;
    }

    /** World Y, including the small decaying drift since emission. */
    public float y() {
      return y;
    }

    /** Seconds elapsed since this puff was emitted. */
    public float ageSeconds() {
      return (float) Math.max(0d, owner.elapsedSeconds - bornAtSeconds);
    }

    /** Draw alpha in [0, 1]; it fades quadratically from the peak until the puff expires. */
    public float alpha() {
      float remaining = 1f - Math.min(1f, ageSeconds() / PUFF_LIFETIME_SECONDS);
      return Math.max(0f, BASE_PEAK_ALPHA * remaining * remaining);
    }

    /** Puff radius in world units; it grows steadily with age for a billowing cloud. */
    public float radius() {
      float grown = Math.min(1f, ageSeconds() / PUFF_LIFETIME_SECONDS);
      return MIN_RADIUS + (MAX_RADIUS - MIN_RADIUS) * grown;
    }
  }
}
