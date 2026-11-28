package com.davidpe.overdriverally.infrastructure.gdx.audio;

import com.davidpe.overdriverally.domain.player.EngineTransmission;

/** Allocation-free RPM-to-loop mixing and smoothing policy, independent of LibGDX audio devices. */
public final class EngineAudioMixer {

  public static final float MIN_GAIN = 0.42f;
  public static final float THROTTLE_GAIN = 0.28f;
  /** Pitch and ordinary volume changes remain smoothed over 65 ms. */
  public static final float SMOOTHING_SECONDS = 0.065f;

  /** Shorter gain envelope while a gear shift and its cooldown are active. */
  private static final float SHIFT_VOLUME_SMOOTHING_SECONDS = 0.025f;
  private static final float LOW_MID_FADE_START_RPM = 2_700f;
  private static final float LOW_MID_FADE_END_RPM = 3_100f;
  private static final float MID_HIGH_FADE_START_RPM = 5_700f;
  private static final float MID_HIGH_FADE_END_RPM = 6_100f;

  private float lowPitch = 1f;
  private float midPitch = 1f;
  private float highPitch = 1f;
  private float lowVolume;
  private float midVolume;
  private float highVolume;

  public void update(EngineTransmission.Snapshot state, float deltaSeconds) {
    if (state == null) throw new NullPointerException("state");
    float rpm = clamp(state.rpm(), EngineTransmission.IDLE_RPM, EngineTransmission.LIMITER_RPM);
    float load = clamp(state.load(), 0f, 1f);
    float dt = Float.isFinite(deltaSeconds) && deltaSeconds > 0f
        ? Math.min(deltaSeconds, 0.1f) : 0f;

    float low = rpm <= LOW_MID_FADE_START_RPM ? 1f : rpm >= LOW_MID_FADE_END_RPM ? 0f
        : cosineFade((rpm - LOW_MID_FADE_START_RPM)
            / (LOW_MID_FADE_END_RPM - LOW_MID_FADE_START_RPM));
    float mid;
    if (rpm <= LOW_MID_FADE_START_RPM) {
      mid = 0f;
    } else if (rpm < LOW_MID_FADE_END_RPM) {
      mid = sineFade((rpm - LOW_MID_FADE_START_RPM)
          / (LOW_MID_FADE_END_RPM - LOW_MID_FADE_START_RPM));
    } else if (rpm <= MID_HIGH_FADE_START_RPM) {
      mid = 1f;
    } else if (rpm < MID_HIGH_FADE_END_RPM) {
      mid = cosineFade((rpm - MID_HIGH_FADE_START_RPM)
          / (MID_HIGH_FADE_END_RPM - MID_HIGH_FADE_START_RPM));
    } else {
      mid = 0f;
    }
    float high = rpm <= MID_HIGH_FADE_START_RPM ? 0f : rpm >= MID_HIGH_FADE_END_RPM ? 1f
        : sineFade((rpm - MID_HIGH_FADE_START_RPM)
            / (MID_HIGH_FADE_END_RPM - MID_HIGH_FADE_START_RPM));

    float power = (float) Math.sqrt(low * low + mid * mid + high * high);
    if (power > 0f) {
      low /= power;
      mid /= power;
      high /= power;
    }

    float gain = MIN_GAIN + THROTTLE_GAIN * load;
    boolean shifting = state.shifting() || state.cooldownRemainingSeconds() > 0f;
    float volumeSmoothing = shifting ? SHIFT_VOLUME_SMOOTHING_SECONDS : SMOOTHING_SECONDS;
    smoothTo(dt, rpm / 1_200f, 0.82f, 1.25f,
        rpm / 4_000f, 0.75f, 1.25f, rpm / 6_500f, 0.77f, 1.15f,
        low * gain, mid * gain, high * gain, volumeSmoothing);
  }

  private void smoothTo(float dt, float targetLowPitch, float minLowPitch, float maxLowPitch,
      float targetMidPitch, float minMidPitch, float maxMidPitch,
      float targetHighPitch, float minHighPitch, float maxHighPitch,
      float targetLowVolume, float targetMidVolume, float targetHighVolume,
      float volumeSmoothingSeconds) {
    float pitchAlpha = dt <= 0f ? 0f : 1f - (float) Math.exp(-dt / SMOOTHING_SECONDS);
    float volumeAlpha = dt <= 0f ? 0f
        : 1f - (float) Math.exp(-dt / volumeSmoothingSeconds);
    lowPitch = lerp(lowPitch, clamp(targetLowPitch, minLowPitch, maxLowPitch), pitchAlpha);
    midPitch = lerp(midPitch, clamp(targetMidPitch, minMidPitch, maxMidPitch), pitchAlpha);
    highPitch = lerp(highPitch, clamp(targetHighPitch, minHighPitch, maxHighPitch), pitchAlpha);
    lowVolume = lerp(lowVolume, targetLowVolume, volumeAlpha);
    midVolume = lerp(midVolume, targetMidVolume, volumeAlpha);
    highVolume = lerp(highVolume, targetHighVolume, volumeAlpha);
  }

  public float lowPitch() { return lowPitch; }
  public float midPitch() { return midPitch; }
  public float highPitch() { return highPitch; }
  public float lowVolume() { return lowVolume; }
  public float midVolume() { return midVolume; }
  public float highVolume() { return highVolume; }

  private static float sineFade(float progress) {
    return (float) Math.sin(clamp(progress, 0f, 1f) * Math.PI * 0.5f);
  }

  private static float cosineFade(float progress) {
    return (float) Math.cos(clamp(progress, 0f, 1f) * Math.PI * 0.5f);
  }

  private static float lerp(float from, float to, float progress) {
    return from + (to - from) * progress;
  }

  private static float clamp(float value, float min, float max) {
    return Math.max(min, Math.min(max, value));
  }
}
