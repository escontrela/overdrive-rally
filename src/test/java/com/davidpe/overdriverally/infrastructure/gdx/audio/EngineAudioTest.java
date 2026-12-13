package com.davidpe.overdriverally.infrastructure.gdx.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.audio.Sound;
import com.davidpe.overdriverally.domain.player.EngineTransmission;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class EngineAudioTest {

  @Test
  void loopsAreBoundedIdempotentAndPauseResumeWithoutRestarting() {
    Map<String, FakeSound> byPath = new LinkedHashMap<>();
    EngineAudio audio = new EngineAudio(path -> {
      FakeSound sound = new FakeSound();
      byPath.put(path, sound);
      return sound;
    });
    assertEquals(EngineAudio.LOADED_SOUNDS, byPath.size());

    audio.update(snapshot(1_000f, 0f, 1), 1f / 60f, true);
    audio.update(snapshot(4_000f, 1f, 3), 1f / 60f, true);
    for (FakeSound sound : loopSounds(byPath)) assertEquals(1, sound.loopCount);
    assertEquals(0, byPath.get(EngineAudio.SWITCH_PATH).playCount);
    assertEquals(0, byPath.get(EngineAudio.DOWN_PATH).playCount);

    audio.update(snapshot(4_000f, 0f, 3), 1f / 60f, false);
    audio.update(snapshot(4_000f, 0f, 3), 1f / 60f, false);
    for (FakeSound sound : loopSounds(byPath)) assertEquals(1, sound.pauseCount);
    audio.update(snapshot(4_000f, 0f, 3), 1f / 60f, true);
    for (FakeSound sound : loopSounds(byPath)) {
      assertEquals(1, sound.resumeCount);
      assertEquals(1, sound.loopCount, "resume reuses the same source IDs");
    }

    audio.stop();
    for (FakeSound sound : loopSounds(byPath)) assertEquals(1, sound.stopCount);
    audio.update(snapshot(2_000f, 0f, 1), 1f / 60f, true);
    for (FakeSound sound : loopSounds(byPath)) assertEquals(2, sound.loopCount, "re-entry starts one fresh set");
    audio.dispose();
    audio.dispose();
    for (FakeSound sound : byPath.values()) assertEquals(1, sound.disposeCount);
  }

  @Test
  void partialLoadFailureReleasesOnlyLoadedSamplesAndDisablesAudio() {
    FakeSound loaded = new FakeSound();
    int[] attempts = {0};
    EngineAudio audio = new EngineAudio(path -> {
      if (attempts[0]++ == 0) return loaded;
      throw new IllegalStateException("missing sample");
    });
    audio.update(snapshot(1_000f, 0f, 1), 1f / 60f, true);
    assertEquals(1, loaded.disposeCount);
    assertEquals(0, loaded.loopCount);
    audio.dispose();
    assertEquals(1, loaded.disposeCount, "partial cleanup and dispose must not double release");
  }

  @Test
  void sourceExhaustionStopsPartialVoicesAndDoesNotRetryEachFrame() {
    List<FakeSound> sounds = new ArrayList<>();
    EngineAudio audio = new EngineAudio(path -> {
      FakeSound sound = new FakeSound();
      sounds.add(sound);
      if (sounds.size() == 2) sound.failToAllocate = true;
      return sound;
    });
    audio.update(snapshot(1_000f, 0f, 1), 1f / 60f, true);
    audio.update(snapshot(1_000f, 0f, 1), 1f / 60f, true);
    assertEquals(1, sounds.get(0).loopCount);
    assertEquals(1, sounds.get(0).stopCount);
    assertEquals(1, sounds.get(1).loopCount);
    for (int i = 2; i < sounds.size(); i++) assertEquals(0, sounds.get(i).loopCount);
    audio.dispose();
    for (FakeSound sound : sounds) assertEquals(1, sound.disposeCount);
  }

  @Test
  void reverseSnapshotsReuseTheSameBoundedLoopsWithoutTransients() {
    List<FakeSound> sounds = new ArrayList<>();
    EngineAudio audio = new EngineAudio(path -> {
      FakeSound sound = new FakeSound();
      sounds.add(sound);
      return sound;
    });

    for (int frame = 0; frame < 120; frame++) {
      float rpm = 1_000f + frame * 20f;
      audio.update(new EngineTransmission.Snapshot(1, rpm, 1f, 1f, false,
          1, 1, 0f, 0f, false, true), 1f / 60f, true);
    }
    assertEquals(EngineAudio.LOADED_SOUNDS, sounds.size(), "reverse never allocates extra voices");
    for (int i = 0; i < EngineAudio.CONTINUOUS_VOICES; i++) {
      assertEquals(1, sounds.get(i).loopCount, "the bounded voice set is started only once");
      assertEquals(0, sounds.get(i).stopCount);
    }
    assertEquals(0, sounds.get(EngineAudio.CONTINUOUS_VOICES).playCount);
    assertEquals(0, sounds.get(EngineAudio.CONTINUOUS_VOICES + 1).playCount);
    audio.dispose();
  }

  @Test
  void upshiftAndDownshiftTransientsFireOncePerAcceptedShiftAtCatalogVolumes() {
    Map<String, FakeSound> byPath = new LinkedHashMap<>();
    EngineAudio audio = new EngineAudio(path -> {
      FakeSound sound = new FakeSound();
      byPath.put(path, sound);
      return sound;
    });
    FakeSound switchSound = byPath.get(EngineAudio.SWITCH_PATH);
    FakeSound downSound = byPath.get(EngineAudio.DOWN_PATH);

    audio.update(snapshot(6_500f, 1f, 1), 1f / 60f, true);
    drive(audio, shifting(1, 2, 0f), 5);
    drive(audio, shifting(1, 2, 0.5f), 3);
    assertEquals(1, switchSound.playCount, "one upshift event, one switch transient");
    assertEquals(EngineAudioMixer.SWITCH_VOLUME, switchSound.lastPlayVolume, 1e-6f);
    assertEquals(0, downSound.playCount);

    audio.update(snapshot(5_000f, 1f, 2), 1f / 60f, true);
    drive(audio, shifting(2, 3, 0f), 4);
    assertEquals(2, switchSound.playCount, "the next accepted upshift fires again");

    audio.update(snapshot(2_600f, 0f, 3), 1f / 60f, true);
    drive(audio, shifting(3, 2, 0f), 5);
    assertEquals(1, downSound.playCount, "one downshift event, one down transient");
    assertEquals(EngineAudioMixer.DOWN_VOLUME, downSound.lastPlayVolume, 1e-6f);
    assertEquals(2, switchSound.playCount);
    audio.dispose();
  }

  @Test
  void successiveDownshiftsRetriggerTheSingleBoundedDownVoice() {
    Map<String, FakeSound> byPath = new LinkedHashMap<>();
    EngineAudio audio = new EngineAudio(path -> {
      FakeSound sound = new FakeSound();
      byPath.put(path, sound);
      return sound;
    });
    FakeSound downSound = byPath.get(EngineAudio.DOWN_PATH);
    audio.update(snapshot(5_000f, 0f, 4), 1f / 60f, true);
    drive(audio, shifting(4, 3, 0f), 2);
    assertEquals(1, downSound.playCount);
    audio.update(snapshot(3_000f, 0f, 3), 1f / 60f, true);
    drive(audio, shifting(3, 2, 0f), 1f / 60f, 2);
    assertEquals(2, downSound.playCount, "each accepted reduction fires once");
    assertTrue(downSound.stopCount >= 1, "the previous down voice is stopped before retrigger");
    audio.dispose();
  }

  @Test
  void resumeAndReentryDoNotReplayStaleShiftTransients() {
    Map<String, FakeSound> byPath = new LinkedHashMap<>();
    EngineAudio audio = new EngineAudio(path -> {
      FakeSound sound = new FakeSound();
      byPath.put(path, sound);
      return sound;
    });
    FakeSound switchSound = byPath.get(EngineAudio.SWITCH_PATH);

    // First audible frame is already mid-shift (e.g. session restored): adopt, do not fire.
    drive(audio, shifting(2, 3, 0.5f), 3);
    assertEquals(0, switchSound.playCount);
    // Suspension adopts a new shift silently; resume must not replay it.
    drive(audio, shifting(3, 4, 0f), 1f / 60f, 3, false);
    drive(audio, shifting(3, 4, 0.4f), 3);
    assertEquals(0, switchSound.playCount);
    audio.update(snapshot(5_200f, 1f, 4), 1f / 60f, true);
    // stop()/re-entry also adopts the current snapshot silently.
    audio.stop();
    drive(audio, shifting(4, 5, 0.2f), 2);
    assertEquals(0, switchSound.playCount);
    audio.dispose();
  }

  @Test
  void stopSilencesInFlightTransientsAndLoops() {
    Map<String, FakeSound> byPath = new LinkedHashMap<>();
    EngineAudio audio = new EngineAudio(path -> {
      FakeSound sound = new FakeSound();
      byPath.put(path, sound);
      return sound;
    });
    FakeSound downSound = byPath.get(EngineAudio.DOWN_PATH);
    audio.update(snapshot(3_000f, 0f, 3), 1f / 60f, true);
    drive(audio, shifting(3, 2, 0f), 1);
    assertEquals(1, downSound.playCount);
    int stopsBefore = downSound.stopCount;
    audio.stop();
    assertTrue(downSound.stopCount > stopsBefore, "stop cuts the in-flight down voice");
    for (FakeSound sound : loopSounds(byPath)) assertEquals(1, sound.stopCount);
    audio.dispose();
  }

  private static List<FakeSound> loopSounds(Map<String, FakeSound> byPath) {
    List<FakeSound> loops = new ArrayList<>();
    loops.add(byPath.get(EngineAudio.IDLE_LOOP_PATH));
    for (String path : EngineAudio.GEAR_LOOP_PATHS) loops.add(byPath.get(path));
    return loops;
  }

  private static void drive(EngineAudio audio, EngineTransmission.Snapshot state, int frames) {
    drive(audio, state, 1f / 60f, frames, true);
  }

  private static void drive(EngineAudio audio, EngineTransmission.Snapshot state,
      float delta, int frames) {
    drive(audio, state, delta, frames, true);
  }

  private static void drive(EngineAudio audio, EngineTransmission.Snapshot state,
      float delta, int frames, boolean audible) {
    for (int i = 0; i < frames; i++) audio.update(state, delta, audible);
  }

  private static EngineTransmission.Snapshot snapshot(float rpm, float load, int gear) {
    return new EngineTransmission.Snapshot(gear, rpm, load, load, false, gear, gear, 0f, 0f, false);
  }

  private static EngineTransmission.Snapshot shifting(int from, int to, float progress) {
    return new EngineTransmission.Snapshot(from, 5_000f, 1f, 1f, true, from, to, progress, 0.2f, false);
  }

  static final class FakeSound implements Sound {
    int loopCount;
    int pauseCount;
    int resumeCount;
    int stopCount;
    int disposeCount;
    int playCount;
    float lastPlayVolume = -1f;
    boolean failToAllocate;

    @Override public long loop(float volume, float pitch, float pan) {
      loopCount++;
      return failToAllocate ? -1L : loopCount;
    }
    @Override public void pause(long soundId) { pauseCount++; }
    @Override public void resume(long soundId) { resumeCount++; }
    @Override public void stop(long soundId) { stopCount++; }
    @Override public void setPitch(long soundId, float pitch) {}
    @Override public void setVolume(long soundId, float volume) {}
    @Override public void setPan(long soundId, float pan, float volume) {}
    @Override public void setLooping(long soundId, boolean looping) {}
    @Override public long play() { playCount++; return playCount; }
    @Override public long play(float volume) { playCount++; lastPlayVolume = volume; return playCount; }
    @Override public long play(float volume, float pitch, float pan) {
      playCount++;
      lastPlayVolume = volume;
      return playCount;
    }
    @Override public long loop() { return loop(0f, 1f, 0f); }
    @Override public long loop(float volume) { return loop(volume, 1f, 0f); }
    @Override public void stop() {}
    @Override public void pause() {}
    @Override public void resume() {}
    @Override public void dispose() { disposeCount++; }
  }
}
