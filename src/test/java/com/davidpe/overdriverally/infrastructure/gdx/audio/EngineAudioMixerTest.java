package com.davidpe.overdriverally.infrastructure.gdx.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.player.EngineTransmission;
import org.junit.jupiter.api.Test;

class EngineAudioMixerTest {

  @Test
  void rpmSelectsLowMidAndHighLayersWithBoundedPitchAndLoadGain() {
    EngineAudioMixer mixer = new EngineAudioMixer();
    for (int i = 0; i < 20; i++) mixer.update(snapshot(1_000f, 0f), 0.1f);
    assertEquals(EngineAudioMixer.MIN_GAIN, mixer.lowVolume(), 1e-4f);
    assertEquals(0f, mixer.midVolume(), 1e-4f);
    assertEquals(0f, mixer.highVolume(), 1e-4f);
    assertEquals(1_000f / 1_200f, mixer.lowPitch(), 1e-4f);

    for (int i = 0; i < 20; i++) mixer.update(snapshot(4_500f, 1f), 0.1f);
    assertEquals(0f, mixer.lowVolume(), 1e-4f);
    assertEquals(EngineAudioMixer.MIN_GAIN + EngineAudioMixer.THROTTLE_GAIN,
        mixer.midVolume(), 1e-4f);
    assertEquals(0f, mixer.highVolume(), 1e-4f);
    assertEquals(1.125f, mixer.midPitch(), 1e-4f);

    for (int i = 0; i < 20; i++) mixer.update(snapshot(7_500f, 1f), 0.1f);
    assertEquals(0f, mixer.midVolume(), 1e-4f);
    assertEquals(EngineAudioMixer.MIN_GAIN + EngineAudioMixer.THROTTLE_GAIN,
        mixer.highVolume(), 1e-4f);
    assertEquals(1.15f, mixer.highPitch(), 1e-4f);
  }

  @Test
  void crossfadesOverlapAndLargeFrameDeltasRemainBoundedAndSmooth() {
    EngineAudioMixer mixer = new EngineAudioMixer();
    mixer.update(snapshot(3_000f, 0.7f), 0.1f);
    assertTrue(mixer.lowVolume() > 0f);
    assertTrue(mixer.midVolume() > 0f);

    float oldLow = mixer.lowVolume();
    mixer.update(snapshot(7_500f, 0.7f), 0.001f);
    assertTrue(mixer.lowVolume() > 0f, "small frame delta should not hard-cut a layer");
    assertTrue(mixer.highVolume() > 0f);
    assertTrue(mixer.lowVolume() < oldLow);

    for (int i = 0; i < 20; i++) mixer.update(snapshot(7_500f, 0.7f), 5f);
    assertEquals(0f, mixer.lowVolume(), 1e-4f, "long deltas clamp at 100 ms");
    assertTrue(mixer.highVolume() > 0f && mixer.highVolume() <= 0.7f);
  }

  @Test
  void crossfadesBackDownAcrossBandsWithoutAOneWayLayerLatch() {
    EngineAudioMixer mixer = new EngineAudioMixer();
    for (int i = 0; i < 30; i++) mixer.update(snapshot(7_500f, 1f), 1f / 60f);
    assertTrue(mixer.highVolume() > 0f);

    float highBeforeDrop = mixer.highVolume();
    mixer.update(snapshot(1_000f, 0f), 1f / 60f);
    assertTrue(mixer.highVolume() < highBeforeDrop, "high layer fades when RPM falls");
    assertTrue(mixer.highVolume() > 0f, "the reverse transition remains smoothed");
    assertTrue(mixer.lowVolume() > 0f, "low layer fades in during a downshift");

    for (int i = 0; i < 30; i++) mixer.update(snapshot(1_000f, 0f), 1f / 60f);
    assertEquals(EngineAudioMixer.MIN_GAIN, mixer.lowVolume(), 1e-3f);
    assertEquals(0f, mixer.midVolume(), 1e-3f);
    assertEquals(0f, mixer.highVolume(), 1e-3f);
    assertEquals(1_000f / 1_200f, mixer.lowPitch(), 1e-3f);
  }

  @Test
  void highLoopClearsByTheEndOfAnUpshiftInsteadOfLingeringUnderTheNewBand() {
    EngineAudioMixer mixer = new EngineAudioMixer();
    for (int i = 0; i < 20; i++) mixer.update(snapshot(6_500f, 1f), 0.1f);
    assertTrue(mixer.highVolume() > 0.69f);

    float dt = 1f / 60f;
    float fromRpm = 6_500f;
    float toRpm = 4_977f;
    for (int frame = 1; frame <= 15; frame++) {
      float elapsed = frame * dt;
      float progress = Math.min(1f, elapsed / 0.16f);
      float rpm = fromRpm + (toRpm - fromRpm) * progress;
      boolean shifting = elapsed < 0.16f;
      float cooldown = Math.max(0f, 0.25f - elapsed);
      EngineTransmission.Snapshot shift = new EngineTransmission.Snapshot(4, rpm, 1f, 1f,
          shifting, 3, 4, shifting ? progress : 0f, cooldown, false);
      mixer.update(shift, dt);
    }

    assertTrue(mixer.highVolume() < 0.03f,
        "the previous high layer should be inaudible by the end of the shift cooldown");
    assertTrue(mixer.midVolume() > 0.65f, "the new mid band should carry the engine sound");
  }

  private static EngineTransmission.Snapshot snapshot(float rpm, float load) {
    return new EngineTransmission.Snapshot(1, rpm, load, load, false, 1, 1, 0f, 0f, false);
  }
}
