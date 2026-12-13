package com.davidpe.overdriverally.infrastructure.gdx.audio;

import com.davidpe.overdriverally.domain.player.EngineTransmission;
import java.util.Arrays;

/**
 * Allocation-free RPM/gear-to-layer mixing policy, independent of LibGDX audio devices (OVE-124).
 *
 * <p>Seven continuous layers are addressed by index: {@code 0} is the idle loop and
 * {@code 1..6} are the derived per-gear loops. At most two layers carry weight at any time: idle
 * crossfades into gear 1 between idle RPM and {@link #REST_FADE_END_RPM}, and an accepted shift
 * crossfades from-gear to-gear with the authoritative {@code shiftProgress}. Pitch follows the
 * snapshot RPM compressed by {@link #PITCH_EXPONENT} around each layer's catalog reference RPM
 * and clamped to the catalog pitch range; the recorded file never drives RPM or shift timing.
 *
 * <p>{@link #consumeShiftEvent} is the single pure source of upshift/downshift transients: an
 * event exists only when the interpolated snapshot enters {@code shifting} for an accepted
 * (from,to) pair that was not already handled. Inaudible frames and the first audible frame
 * after construction, stop or suspension only sync the baseline, so resuming never replays a
 * stale transient, and a rejected downshift (which never enters {@code shifting}) stays silent.
 */
public final class EngineAudioMixer {

  public static final float MIN_GAIN = 0.42f;
  public static final float THROTTLE_GAIN = 0.28f;
  /** Pitch and ordinary volume changes remain smoothed over 65 ms. */
  public static final float SMOOTHING_SECONDS = 0.065f;
  /** Idle layer is full at idle RPM and fully replaced by gear 1 at 1500 RPM. */
  public static final float REST_FADE_END_RPM = 1_500f;
  public static final float PITCH_EXPONENT = 0.7f;
  public static final float GEAR_PITCH_MIN = 0.70f;
  public static final float GEAR_PITCH_MAX = 1.45f;
  public static final float IDLE_PITCH_MIN = 0.85f;
  public static final float IDLE_PITCH_MAX = 1.20f;
  /** switch (upshift) transient catalog volume. */
  public static final float SWITCH_VOLUME = 0.55f;
  /** downshift transient catalog volume; the brake sound keeps its own untouched volume. */
  public static final float DOWN_VOLUME = 0.50f;

  /** One accepted shift, fired exactly once by {@link #consumeShiftEvent}. */
  public enum ShiftEvent { NONE, UPSHIFT, DOWNSHIFT }

  private static final float SHIFT_VOLUME_SMOOTHING_SECONDS = 0.025f;
  // Catalog reference RPM per gear (OVE-124-engine-gear-catalog.json).
  private static final float[] GEAR_REFERENCE_RPM = {3_100f, 4_000f, 4_000f, 4_000f, 4_000f, 4_000f};

  private final float[] pitches = {1f, 1f, 1f, 1f, 1f, 1f, 1f};
  private final float[] volumes = new float[7];
  private final float[] targetVolumes = new float[7];
  private final float[] gearWeights = new float[7];

  private boolean baselineSynced;
  private int handledFrom;
  private int handledTo;
  private boolean handledActive;

  public void update(EngineTransmission.Snapshot state, float deltaSeconds) {
    if (state == null) throw new NullPointerException("state");
    float rpm = clamp(state.rpm(), EngineTransmission.IDLE_RPM, EngineTransmission.LIMITER_RPM);
    float load = clamp(state.load(), 0f, 1f);
    float dt = Float.isFinite(deltaSeconds) && deltaSeconds > 0f
        ? Math.min(deltaSeconds, 0.1f) : 0f;

    Arrays.fill(targetVolumes, 0f);
    float rest = clamp01((REST_FADE_END_RPM - rpm) / (REST_FADE_END_RPM - EngineTransmission.IDLE_RPM));
    Arrays.fill(gearWeights, 0f);
    if (state.reverse()) {
      // OVE-111 policy preserved: reverse reuses gear 1, never walks forward gears.
      gearWeights[1] = 1f;
    } else if (state.shifting() && state.shiftFromGear() != state.shiftToGear()) {
      float progress = clamp01(state.shiftProgress());
      int from = clampGear(state.shiftFromGear());
      int to = clampGear(state.shiftToGear());
      gearWeights[from] += (float) Math.cos(progress * Math.PI * 0.5);
      gearWeights[to] += (float) Math.sin(progress * Math.PI * 0.5);
    } else {
      gearWeights[clampGear(state.shifting() ? state.shiftToGear() : state.gear())] = 1f;
    }
    float gearScale = 1f - rest;
    targetVolumes[0] = rest;
    double power = rest * rest;
    for (int gear = 1; gear <= 6; gear++) {
      targetVolumes[gear] = gearWeights[gear] * gearScale;
      power += targetVolumes[gear] * targetVolumes[gear];
    }
    float gain = MIN_GAIN + THROTTLE_GAIN * load;
    float norm = power > 0d ? (float) (gain / Math.sqrt(power)) : 0f;
    for (int i = 0; i < targetVolumes.length; i++) targetVolumes[i] *= norm;

    boolean shifting = state.shifting() || state.cooldownRemainingSeconds() > 0f;
    float volumeSmoothing = shifting ? SHIFT_VOLUME_SMOOTHING_SECONDS : SMOOTHING_SECONDS;
    float pitchAlpha = dt <= 0f ? 0f : 1f - (float) Math.exp(-dt / SMOOTHING_SECONDS);
    float volumeAlpha = dt <= 0f ? 0f : 1f - (float) Math.exp(-dt / volumeSmoothing);
    pitches[0] = lerp(pitches[0], clamp(pitch(rpm, EngineTransmission.IDLE_RPM),
        IDLE_PITCH_MIN, IDLE_PITCH_MAX), pitchAlpha);
    for (int gear = 1; gear <= 6; gear++) {
      pitches[gear] = lerp(pitches[gear], clamp(pitch(rpm, GEAR_REFERENCE_RPM[gear - 1]),
          GEAR_PITCH_MIN, GEAR_PITCH_MAX), pitchAlpha);
    }
    for (int i = 0; i < volumes.length; i++) volumes[i] = lerp(volumes[i], targetVolumes[i], volumeAlpha);
  }

  /**
   * Returns the transient for a newly entered accepted shift, or {@link ShiftEvent#NONE}.
   * While {@code audible} is false (pause/focus loss) it only syncs the baseline.
   */
  public ShiftEvent consumeShiftEvent(EngineTransmission.Snapshot state, boolean audible) {
    if (state == null) throw new NullPointerException("state");
    if (!audible || !baselineSynced) {
      syncBaseline(state);
      return ShiftEvent.NONE;
    }
    if (!state.shifting()) {
      handledActive = false;
      return ShiftEvent.NONE;
    }
    int from = state.shiftFromGear();
    int to = state.shiftToGear();
    if (handledActive && handledFrom == from && handledTo == to) return ShiftEvent.NONE;
    handledActive = true;
    handledFrom = from;
    handledTo = to;
    if (to > from) return ShiftEvent.UPSHIFT;
    return to < from ? ShiftEvent.DOWNSHIFT : ShiftEvent.NONE;
  }

  /** Rearms baseline sync; the next audible snapshot is adopted without firing a transient. */
  public void resetShiftEvents() {
    baselineSynced = false;
    handledActive = false;
  }

  private void syncBaseline(EngineTransmission.Snapshot state) {
    baselineSynced = true;
    handledActive = state.shifting();
    handledFrom = state.shiftFromGear();
    handledTo = state.shiftToGear();
  }

  /** Layer pitch at {@code index} (0 = idle, 1..6 = gears). */
  public float pitch(int index) {
    if (index < 0 || index > 6) throw new IllegalArgumentException("layer index out of range");
    return pitches[index];
  }

  /** Layer volume at {@code index} (0 = idle, 1..6 = gears). */
  public float volume(int index) {
    if (index < 0 || index > 6) throw new IllegalArgumentException("layer index out of range");
    return volumes[index];
  }

  public static float referenceRpmForGear(int gear) {
    if (gear < 1 || gear > 6) throw new IllegalArgumentException("gear must be 1-6");
    return GEAR_REFERENCE_RPM[gear - 1];
  }

  private static float pitch(float rpm, float referenceRpm) {
    return (float) Math.pow(rpm / referenceRpm, PITCH_EXPONENT);
  }

  private static int clampGear(int gear) {
    return Math.max(1, Math.min(6, gear));
  }

  private static float lerp(float from, float to, float progress) {
    return from + (to - from) * progress;
  }

  private static float clamp(float value, float min, float max) {
    return Math.max(min, Math.min(max, value));
  }

  private static float clamp01(float value) {
    return clamp(value, 0f, 1f);
  }
}
