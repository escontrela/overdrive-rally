package com.davidpe.overdriverally.infrastructure.gdx.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.audio.Sound;
import com.davidpe.overdriverally.domain.player.EngineTransmission;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * OVE-124 PO requirement: the existing brake sounds, triggers and volume are preserved intact
 * and remain audible simultaneously with the new engine/downshift voices. The brake sound is a
 * separate owner ({@link AstraBrakingAudio}); engine stop/dispose must never cut or release it.
 */
class EngineAudioBrakingRegressionTest {

  @Test
  void brakeCueKeepsPlayingThroughDownshiftWhileEngineStopsAndDisposes() {
    Map<String, EngineAudioTest.FakeSound> engineByPath = new LinkedHashMap<>();
    EngineAudio engine = new EngineAudio(path -> {
      EngineAudioTest.FakeSound sound = new EngineAudioTest.FakeSound();
      engineByPath.put(path, sound);
      return sound;
    });
    EngineAudioTest.FakeSound brakeSound = new EngineAudioTest.FakeSound();
    AstraBrakingAudio braking = new AstraBrakingAudio(brakeSound);

    // Strong braking episode starts at its existing volume; engine is running in gear 3.
    engine.update(snapshot(2_600f, 0f, 3), 1f / 60f, true);
    braking.playBrakeCue();
    assertEquals(1, brakeSound.playCount);
    assertEquals(0.58f, brakeSound.lastPlayVolume, 1e-6f, "existing brake volume is unchanged");

    // A downshift reduction fires its transient mid-brake: brake voice is not cut or silenced.
    engine.update(shifting(3, 2), 1f / 60f, true);
    assertEquals(1, engineByPath.get(EngineAudio.DOWN_PATH).playCount);
    assertEquals(1, brakeSound.playCount, "repeated cue request keeps existing duration semantics");
    assertEquals(0, brakeSound.stopCount, "engine downshift must not stop the brake voice");

    // Engine suspension/stop/dispose leaves the brake owner completely untouched.
    engine.update(snapshot(2_600f, 0f, 2), 1f / 60f, false);
    assertEquals(0, brakeSound.stopCount);
    engine.stop();
    assertEquals(0, brakeSound.stopCount);
    assertEquals(0, brakeSound.disposeCount);

    // After the known brake duration a later episode plays again at full existing volume,
    // even though engine audio was disposed in between (separate owners, no shared release).
    for (int frame = 0; frame < 30; frame++) braking.update(0.1f);
    braking.playBrakeCue();
    assertEquals(2, brakeSound.playCount);
    assertEquals(0.58f, brakeSound.lastPlayVolume, 1e-6f);

    engine.dispose();
    assertEquals(0, brakeSound.disposeCount, "engine disposal must not release the brake sound");
    for (EngineAudioTest.FakeSound sound : engineByPath.values()) {
      assertEquals(1, sound.disposeCount);
    }

    braking.dispose();
    braking.dispose();
    assertEquals(1, brakeSound.disposeCount);
    // Brake disposal did not double-release any engine sound.
    for (EngineAudioTest.FakeSound sound : engineByPath.values()) {
      assertEquals(1, sound.disposeCount);
    }
  }

  @Test
  void handbrakeBrakeCueAndDownshiftOverlapWithIndependentVolumes() {
    Map<String, EngineAudioTest.FakeSound> engineByPath = new LinkedHashMap<>();
    EngineAudio engine = new EngineAudio(path -> {
      EngineAudioTest.FakeSound sound = new EngineAudioTest.FakeSound();
      engineByPath.put(path, sound);
      return sound;
    });
    EngineAudioTest.FakeSound brakeSound = new EngineAudioTest.FakeSound();
    AstraBrakingAudio braking = new AstraBrakingAudio(brakeSound);

    engine.update(snapshot(6_000f, 1f, 5), 1f / 60f, true);
    braking.playBrakeCue();
    engine.update(shifting(5, 4), 1f / 60f, true);
    assertEquals(1, engineByPath.get(EngineAudio.DOWN_PATH).playCount);
    assertEquals(EngineAudioMixer.DOWN_VOLUME,
        engineByPath.get(EngineAudio.DOWN_PATH).lastPlayVolume, 1e-6f);
    assertEquals(1, brakeSound.playCount);
    assertEquals(0.58f, brakeSound.lastPlayVolume, 1e-6f);
    assertTrue(brakeSound.stopCount == 0 && engineByPath.get(EngineAudio.GEAR_LOOP_PATHS[4]).stopCount == 0,
        "brake and downshift/engine voices overlap without cutting each other");
    engine.dispose();
    braking.dispose();
  }

  private static EngineTransmission.Snapshot snapshot(float rpm, float load, int gear) {
    return new EngineTransmission.Snapshot(gear, rpm, load, load, false, gear, gear, 0f, 0f, false);
  }

  private static EngineTransmission.Snapshot shifting(int from, int to) {
    return new EngineTransmission.Snapshot(from, 3_200f, 0f, 0f, true, from, to, 0f, 0.2f, false);
  }
}
