package com.davidpe.overdriverally.infrastructure.gdx.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.player.EngineTransmission;
import org.junit.jupiter.api.Test;

class EngineAudioMixerTest {

  @Test
  void idleLayerIsFullAtIdleRpmAndGearPitchFollowsCompressedRpmMapping() {
    EngineAudioMixer mixer = new EngineAudioMixer();
    for (int i = 0; i < 30; i++) mixer.update(snapshot(1_000f, 0f, 1), 0.1f);
    assertEquals(EngineAudioMixer.MIN_GAIN, mixer.volume(0), 1e-4f);
    for (int gear = 1; gear <= 6; gear++) assertEquals(0f, mixer.volume(gear), 1e-4f);
    assertEquals(1f, mixer.pitch(0), 1e-4f);

    for (int i = 0; i < 30; i++) mixer.update(snapshot(4_500f, 1f, 3), 0.1f);
    assertEquals(0f, mixer.volume(0), 1e-4f);
    assertEquals(EngineAudioMixer.MIN_GAIN + EngineAudioMixer.THROTTLE_GAIN, mixer.volume(3), 1e-4f);
    assertEquals(Math.pow(4_500f / 4_000f, 0.7), mixer.pitch(3), 1e-3f);
    assertEquals(0f, mixer.volume(2), 1e-4f);
    assertEquals(0f, mixer.volume(4), 1e-4f);
  }

  @Test
  void sustainedPartialThrottleKeepsOneGearLayerWithoutRestartOrWork() {
    EngineAudioMixer mixer = new EngineAudioMixer();
    for (int i = 0; i < 60; i++) mixer.update(snapshot(3_200f, 0.45f, 2), 1f / 60f);
    float expected = EngineAudioMixer.MIN_GAIN + EngineAudioMixer.THROTTLE_GAIN * 0.45f;
    assertEquals(expected, mixer.volume(2), 1e-3f);
    assertEquals(Math.pow(3_200f / 4_000f, 0.7), mixer.pitch(2), 1e-3f);
    // Releasing the throttle only lowers gain; the layer and pitch mapping stay put.
    for (int i = 0; i < 60; i++) mixer.update(snapshot(3_200f, 0f, 2), 1f / 60f);
    assertEquals(EngineAudioMixer.MIN_GAIN, mixer.volume(2), 1e-3f);
    assertTrue(mixer.volume(1) < 1e-3f && mixer.volume(3) < 1e-3f);
  }

  @Test
  void pitchIsClampedAtLimiterAndRestCrossfadesIdleIntoGearOne() {
    EngineAudioMixer mixer = new EngineAudioMixer();
    for (int i = 0; i < 30; i++) mixer.update(snapshot(7_500f, 1f, 6), 0.1f);
    assertEquals(EngineAudioMixer.GEAR_PITCH_MAX, mixer.pitch(6), 1e-4f);

    EngineAudioMixer rest = new EngineAudioMixer();
    for (int i = 0; i < 30; i++) rest.update(snapshot(1_250f, 0f, 1), 0.1f);
    assertTrue(rest.volume(0) > 0.2f && rest.volume(1) > 0.2f, "1250 RPM is midway idle/gear1");
    assertTrue(rest.volume(0) < EngineAudioMixer.MIN_GAIN);
  }

  @Test
  void acceptedShiftCrossfadesFromGearToGearWithShiftProgress() {
    EngineAudioMixer mixer = new EngineAudioMixer();
    for (int i = 0; i < 30; i++) mixer.update(snapshot(6_000f, 1f, 2), 0.1f);
    EngineTransmission.Snapshot midShift = new EngineTransmission.Snapshot(
        2, 5_500f, 1f, 1f, true, 2, 3, 0.5f, 0.12f, false);
    for (int i = 0; i < 30; i++) mixer.update(midShift, 0.1f);
    float gain = EngineAudioMixer.MIN_GAIN + EngineAudioMixer.THROTTLE_GAIN;
    assertEquals(gain * Math.cos(Math.PI / 4), mixer.volume(2), 2e-3f);
    assertEquals(gain * Math.sin(Math.PI / 4), mixer.volume(3), 2e-3f);
    assertEquals(0f, mixer.volume(0), 1e-3f);
  }

  @Test
  void reverseSnapshotUsesGearOneLayerOnly() {
    EngineAudioMixer mixer = new EngineAudioMixer();
    EngineTransmission.Snapshot reverse = new EngineTransmission.Snapshot(
        1, 3_000f, 1f, 1f, false, 1, 1, 0f, 0f, false, true);
    for (int i = 0; i < 30; i++) mixer.update(reverse, 0.1f);
    assertEquals(EngineAudioMixer.MIN_GAIN + EngineAudioMixer.THROTTLE_GAIN, mixer.volume(1), 1e-3f);
    for (int gear = 2; gear <= 6; gear++) assertEquals(0f, mixer.volume(gear), 1e-3f);
  }

  @Test
  void shiftEventsFireOncePerAcceptedShiftAndRearmAfterCompletion() {
    EngineAudioMixer mixer = new EngineAudioMixer();
    EngineTransmission.Snapshot idle = snapshot(1_000f, 0f, 1);
    assertEquals(EngineAudioMixer.ShiftEvent.NONE, mixer.consumeShiftEvent(idle, true));

    EngineTransmission.Snapshot up12 = shifting(1, 2, 0f);
    assertEquals(EngineAudioMixer.ShiftEvent.UPSHIFT, mixer.consumeShiftEvent(up12, true));
    assertEquals(EngineAudioMixer.ShiftEvent.NONE, mixer.consumeShiftEvent(shifting(1, 2, 0.5f), true));
    assertEquals(EngineAudioMixer.ShiftEvent.NONE, mixer.consumeShiftEvent(shifting(1, 2, 1f), true));
    assertEquals(EngineAudioMixer.ShiftEvent.NONE, mixer.consumeShiftEvent(snapshot(5_000f, 1f, 2), true));

    assertEquals(EngineAudioMixer.ShiftEvent.UPSHIFT,
        mixer.consumeShiftEvent(shifting(2, 3, 0f), true));
    assertEquals(EngineAudioMixer.ShiftEvent.NONE, mixer.consumeShiftEvent(snapshot(5_000f, 1f, 3), true));
    assertEquals(EngineAudioMixer.ShiftEvent.DOWNSHIFT,
        mixer.consumeShiftEvent(shifting(3, 2, 0f), true));
    assertEquals(EngineAudioMixer.ShiftEvent.NONE, mixer.consumeShiftEvent(shifting(3, 2, 0.4f), true));
  }

  @Test
  void baselineSyncAndInaudibleFramesNeverReplayStaleTransients() {
    EngineAudioMixer mixer = new EngineAudioMixer();
    // First audible contact is already mid-shift: adopt silently.
    assertEquals(EngineAudioMixer.ShiftEvent.NONE,
        mixer.consumeShiftEvent(shifting(4, 5, 0.5f), true));
    assertEquals(EngineAudioMixer.ShiftEvent.NONE,
        mixer.consumeShiftEvent(shifting(4, 5, 0.6f), true));
    // Suspension while a downshift begins: silenced, then adopted without replay on resume.
    assertEquals(EngineAudioMixer.ShiftEvent.NONE,
        mixer.consumeShiftEvent(shifting(5, 4, 0f), false));
    assertEquals(EngineAudioMixer.ShiftEvent.NONE,
        mixer.consumeShiftEvent(shifting(5, 4, 0.3f), true));
    assertEquals(EngineAudioMixer.ShiftEvent.NONE, mixer.consumeShiftEvent(snapshot(3_000f, 0f, 4), true));
    // stop()/reuse rearms the same way.
    mixer.resetShiftEvents();
    assertEquals(EngineAudioMixer.ShiftEvent.NONE,
        mixer.consumeShiftEvent(shifting(4, 3, 0f), true));
  }

  @Test
  void rejectedDownshiftNeverEntersShiftingAndStaysSilent() {
    EngineAudioMixer mixer = new EngineAudioMixer();
    // Coasting at high road speed in gear 3: protection keeps gear 3, snapshot never shifts.
    for (int frame = 0; frame < 60; frame++) {
      assertEquals(EngineAudioMixer.ShiftEvent.NONE,
          mixer.consumeShiftEvent(snapshot(2_200f, 0f, 3), true));
    }
  }

  private static EngineTransmission.Snapshot snapshot(float rpm, float load, int gear) {
    return new EngineTransmission.Snapshot(gear, rpm, load, load, false, gear, gear, 0f, 0f, false);
  }

  private static EngineTransmission.Snapshot shifting(int from, int to, float progress) {
    return new EngineTransmission.Snapshot(from, 5_000f, 1f, 1f, true, from, to, progress, 0.2f, false);
  }
}
