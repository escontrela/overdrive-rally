package com.davidpe.overdriverally.domain.effect;

/**
 * Purely presentational, bounded trail of smoke puffs that the rally car leaves behind while the
 * engine is really moving it.
 *
 * <p>It knows nothing about LibGDX, cameras, textures, keys or the car itself: the caller supplies
 * the elapsed time, whether the trail is emitting and the current world position of the emission
 * point (behind Astra). Every puff is stored in world coordinates at the moment it is emitted and is
 * never recomputed from the car's later position or heading, so the trail stays anchored to the
 * ground while the car drives on and the camera follows. Puffs age with the elapsed time, lose
 * opacity and are discarded when their lifetime ends.
 *
 * <p>The pool is created once ({@link #MAX_SAMPLES} slots, every one reused), so a long acceleration
 * cannot grow the state and drawing never allocates per frame. When a very long run saturates the
 * pool the oldest puff is recycled, which shortens the visible tail instead of accumulating samples.
 *
 * <p>Sampling is distance based along the emission path, which keeps the spacing stable at any frame
 * rate and at any speed: faster motion produces more puffs per second but the same puffs per world
 * unit. A frame only interpolates inside the same continuous emission span; the first puff of a new
 * acceleration is laid exactly at the current emission point, and a large jump (respawn/teleport)
 * restarts the span, so two separate runs can never be joined by a straight line across the gap.
 *
 * <p>Emission is a presentation trigger, never a physics rule: stopping the throttle, braking,
 * pausing or losing focus only stops <em>new</em> puffs; the existing ones keep fading.
 */
public final class SmokeTrail {

  /** Hard pool cap; the oldest sample is recycled once a long acceleration fills it. */
  public static final int MAX_SAMPLES = 64;

  /** World-unit distance kept between two consecutive puffs along the emission path. */
  public static final float SAMPLE_SPACING = 10f;

  /** Seconds a puff stays visible from its emission until it is discarded. */
  public static final float SAMPLE_LIFETIME_SECONDS = 0.8f;

  /** Peak alpha of a freshly emitted puff; subtle so the road and the car stay readable. */
  public static final float BASE_PEAK_ALPHA = 0.38f;

  /**
   * Longest frame slice this model will integrate. A stalled frame never re-simulates the effect
   * unbounded; the rest of the frame only shortens the produced spacing.
   */
  private static final float MAX_FRAME_SECONDS = 0.10f;

  /**
   * Cap on puffs created by a single update. A long frame therefore cannot dump a burst of samples
   * along one straight segment; spacing restarts from the new emission point instead.
   */
  private static final int MAX_SAMPLES_PER_FRAME = 8;

  /**
   * Largest emission-point jump still treated as continuous motion. A bigger jump (respawn or
   * teleport while emitting) starts a new span instead of bridging the gap.
   */
  private static final float MAX_CONTINUOUS_SEGMENT_WORLD = 200f;

  private static final float MIN_RADIUS = 5f;
  private static final float MAX_RADIUS = 14f;
  private static final float MIN_DISTANCE = 0.0001f;

  private final Sample[] samples = new Sample[MAX_SAMPLES];
  /** Ring position of the oldest live puff. */
  private int first;
  /** Number of live puffs, always contiguous from {@link #first}. */
  private int size;
  private boolean emittingContinuously;
  private float pendingDistance;
  private float lastTailX;
  private float lastTailY;

  /** Creates the fixed pool; no sample is alive until the first emitting update. */
  public SmokeTrail() {
    for (int index = 0; index < MAX_SAMPLES; index++) {
      samples[index] = new Sample();
    }
  }

  /**
   * Ages every live puff by this frame's slice and, when {@code emitting} is true, lays new puffs
   * along the path the emission point followed since the previous update.
   *
   * <p>Invalid or non-positive deltas age nothing but still let the caller start sampling at the new
   * emission point. Passing {@code emitting = false} stops the emission, drops the interpolation
   * anchor and keeps the existing puffs fading until they expire.
   *
   * @param deltaSeconds presentation slice of this frame, or a non-positive value
   * @param emitting whether the car is really accelerating and moving during this slice
   * @param tailX world X of the emission point behind the car
   * @param tailY world Y of the emission point behind the car
   */
  public void update(float deltaSeconds, boolean emitting, float tailX, float tailY) {
    if (!Float.isFinite(tailX) || !Float.isFinite(tailY)) {
      throw new IllegalArgumentException("Smoke emission point must be finite");
    }
    float frame = Float.isFinite(deltaSeconds) && deltaSeconds > 0f
        ? Math.min(deltaSeconds, MAX_FRAME_SECONDS) : 0f;
    advance(frame);
    if (!emitting) {
      emittingContinuously = false;
      pendingDistance = 0f;
      return;
    }
    if (!emittingContinuously) {
      // A new acceleration starts at the current emission point: nothing is interpolated from the
      // previous run.
      emittingContinuously = true;
      pendingDistance = 0f;
      emit(tailX, tailY);
      lastTailX = tailX;
      lastTailY = tailY;
      return;
    }
    float deltaX = tailX - lastTailX;
    float deltaY = tailY - lastTailY;
    float segment = (float) Math.hypot(deltaX, deltaY);
    if (segment > MAX_CONTINUOUS_SEGMENT_WORLD) {
      // Discontinuity while still emitting: restart the span at the new point, never bridge the gap.
      pendingDistance = 0f;
      emit(tailX, tailY);
      lastTailX = tailX;
      lastTailY = tailY;
      return;
    }
    if (segment > MIN_DISTANCE) {
      float travelled = 0f;
      int emitted = 0;
      while (emitted < MAX_SAMPLES_PER_FRAME) {
        float needed = SAMPLE_SPACING - pendingDistance;
        if (travelled + needed > segment) {
          break;
        }
        travelled += needed;
        float fraction = travelled / segment;
        emit(lastTailX + deltaX * fraction, lastTailY + deltaY * fraction);
        pendingDistance = 0f;
        emitted++;
      }
      if (emitted < MAX_SAMPLES_PER_FRAME) {
        pendingDistance += segment - travelled;
      } else {
        // Saturated frame: restart the spacing from the new point instead of carrying the debt.
        pendingDistance = 0f;
      }
    }
    lastTailX = tailX;
    lastTailY = tailY;
  }

  /** True while at least one puff is still visible. */
  public boolean hasSamples() {
    return size > 0;
  }

  /** Number of visible puffs, oldest first; zero once the trail has fully faded. */
  public int sampleCount() {
    return size;
  }

  /** One live puff, oldest first; only valid while {@link #sampleCount()} is greater than zero. */
  public Sample sample(int index) {
    if (index < 0 || index >= size) {
      throw new IndexOutOfBoundsException("Smoke sample index out of range: " + index);
    }
    return samples[(first + index) % MAX_SAMPLES];
  }

  /** True while the caller is still emitting inside one continuous acceleration. */
  public boolean isEmitting() {
    return emittingContinuously;
  }

  /** Stops the emission and discards every puff (leaving Stage 1, new session, respawn). */
  public void clear() {
    emittingContinuously = false;
    pendingDistance = 0f;
    for (int index = 0; index < size; index++) {
      samples[(first + index) % MAX_SAMPLES].hide();
    }
    first = 0;
    size = 0;
  }

  private void advance(float frameSeconds) {
    if (frameSeconds <= 0f) {
      return;
    }
    for (int index = 0; index < size; index++) {
      samples[(first + index) % MAX_SAMPLES].age(frameSeconds);
    }
    while (size > 0 && samples[first].ageSeconds() >= SAMPLE_LIFETIME_SECONDS) {
      samples[first].hide();
      first = (first + 1) % MAX_SAMPLES;
      size--;
    }
  }

  private void emit(float x, float y) {
    if (size == MAX_SAMPLES) {
      // Recycle the oldest puff so a very long run keeps a bounded, finite tail.
      samples[first].hide();
      first = (first + 1) % MAX_SAMPLES;
      size--;
    }
    Sample sample = samples[(first + size) % MAX_SAMPLES];
    sample.layout(x, y);
    size++;
  }

  /**
   * One world-anchored puff. Age drives both opacity (quadratic fade from the peak alpha captured at
   * emission) and a gentle radius growth, so the tail dissolves instead of vanishing abruptly. The
   * owning trail mutates it in place; drawing reads it without allocating.
   */
  public static final class Sample {

    private float x;
    private float y;
    private float ageSeconds;

    private Sample() {
      hide();
    }

    private void layout(float x, float y) {
      this.x = x;
      this.y = y;
      this.ageSeconds = 0f;
    }

    private void age(float frameSeconds) {
      ageSeconds += frameSeconds;
    }

    private void hide() {
      x = 0f;
      y = 0f;
      ageSeconds = SAMPLE_LIFETIME_SECONDS;
    }

    /** World X frozen at the emission instant. */
    public float x() {
      return x;
    }

    /** World Y frozen at the emission instant. */
    public float y() {
      return y;
    }

    /** Seconds elapsed since this puff was emitted. */
    public float ageSeconds() {
      return ageSeconds;
    }

    /** Draw alpha in [0, 1]; it fades from the peak until the puff expires. */
    public float alpha() {
      float remaining = 1f - Math.min(1f, ageSeconds / SAMPLE_LIFETIME_SECONDS);
      return Math.max(0f, BASE_PEAK_ALPHA * remaining * remaining);
    }

    /** Puff radius in world units; it grows gently with age for a smoke-like expansion. */
    public float radius() {
      float grown = Math.min(1f, ageSeconds / SAMPLE_LIFETIME_SECONDS);
      return MIN_RADIUS + (MAX_RADIUS - MIN_RADIUS) * grown;
    }
  }
}
