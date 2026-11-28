package com.davidpe.overdriverally.infrastructure.gdx.audio;

import com.davidpe.overdriverally.domain.player.EngineTransmission;

/** Allocation-free RPM-to-loop mixing and smoothing policy, independent of LibGDX audio devices. */
public final class EngineAudioMixer {

  public static final float MIN_GAIN = 0.42f;
  public static final float THROTTLE_GAIN = 0.28f;
  public static final float SMOOTHING_SECONDS = 0.065f;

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

    float low = rpm <= 2_500f ? 1f : rpm >= 3_500f ? 0f
        : cosineFade((rpm - 2_500f) / 1_000f);
    float mid;
    if (rpm <= 2_500f) {
      mid = 0f;
    } else if (rpm < 3_500f) {
      mid = sineFade((rpm - 2_500f) / 1_000f);
    } else if (rpm <= 5_000f) {
      mid = 1f;
    } else if (rpm < 6_500f) {
      mid = cosineFade((rpm - 5_000f) / 1_500f);
    } else {
      mid = 0f;
    }
    float high = rpm <= 5_000f ? 0f : rpm >= 6_500f ? 1f
        : sineFade((rpm - 5_000f) / 1_500f);

    float power = (float) Math.sqrt(low * low + mid * mid + high * high);
    if (power > 0f) {
      low /= power;
      mid /= power;
      high /= power;
    }

    float gain = MIN_GAIN + THROTTLE_GAIN * load;
    smoothTo(dt, rpm / 1_200f, 0.82f, 1.25f,
        rpm / 4_000f, 0.75f, 1.25f, rpm / 6_500f, 0.77f, 1.15f,
        low * gain, mid * gain, high * gain);
  }

  private void smoothTo(float dt, float targetLowPitch, float minLowPitch, float maxLowPitch,
      float targetMidPitch, float minMidPitch, float maxMidPitch,
      float targetHighPitch, float minHighPitch, float maxHighPitch,
      float targetLowVolume, float targetMidVolume, float targetHighVolume) {
    float alpha = dt <= 0f ? 0f : 1f - (float) Math.exp(-dt / SMOOTHING_SECONDS);
    lowPitch = lerp(lowPitch, clamp(targetLowPitch, minLowPitch, maxLowPitch), alpha);
    midPitch = lerp(midPitch, clamp(targetMidPitch, minMidPitch, maxMidPitch), alpha);
    highPitch = lerp(highPitch, clamp(targetHighPitch, minHighPitch, maxHighPitch), alpha);
    lowVolume = lerp(lowVolume, targetLowVolume, alpha);
    midVolume = lerp(midVolume, targetMidVolume, alpha);
    highVolume = lerp(highVolume, targetHighVolume, alpha);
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
