package com.davidpe.overdriverally.infrastructure.gdx.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.badlogic.gdx.audio.Sound;
import com.davidpe.overdriverally.domain.player.EngineTransmission;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class EngineAudioTest {

  @Test
  void loopsAreBoundedIdempotentAndPauseResumeWithoutRestarting() {
    List<FakeSound> sounds = new ArrayList<>();
    EngineAudio audio = new EngineAudio(path -> {
      FakeSound sound = new FakeSound();
      sounds.add(sound);
      return sound;
    });

    audio.update(snapshot(1_000f, 0f), 1f / 60f, true);
    audio.update(snapshot(4_000f, 1f), 1f / 60f, true);
    assertEquals(3, sounds.size());
    for (FakeSound sound : sounds) assertEquals(1, sound.loopCount);

    audio.update(snapshot(4_000f, 0f), 1f / 60f, false);
    audio.update(snapshot(4_000f, 0f), 1f / 60f, false);
    for (FakeSound sound : sounds) assertEquals(1, sound.pauseCount);
    audio.update(snapshot(4_000f, 0f), 1f / 60f, true);
    for (FakeSound sound : sounds) {
      assertEquals(1, sound.resumeCount);
      assertEquals(1, sound.loopCount, "resume reuses the same source ID");
    }

    audio.stop();
    for (FakeSound sound : sounds) assertEquals(1, sound.stopCount);
    audio.update(snapshot(2_000f, 0f), 1f / 60f, true);
    for (FakeSound sound : sounds) assertEquals(2, sound.loopCount, "re-entry starts one fresh set");
    audio.dispose();
    audio.dispose();
    for (FakeSound sound : sounds) assertEquals(1, sound.disposeCount);
  }

  @Test
  void partialLoadFailureReleasesOnlyLoadedSamplesAndDisablesAudio() {
    FakeSound loaded = new FakeSound();
    int[] attempts = {0};
    EngineAudio audio = new EngineAudio(path -> {
      if (attempts[0]++ == 0) return loaded;
      throw new IllegalStateException("missing sample");
    });
    audio.update(snapshot(1_000f, 0f), 1f / 60f, true);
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
    audio.update(snapshot(1_000f, 0f), 1f / 60f, true);
    audio.update(snapshot(1_000f, 0f), 1f / 60f, true);
    assertEquals(1, sounds.get(0).loopCount);
    assertEquals(1, sounds.get(0).stopCount);
    assertEquals(1, sounds.get(1).loopCount);
    assertEquals(0, sounds.get(2).loopCount);
    audio.dispose();
    for (FakeSound sound : sounds) assertEquals(1, sound.disposeCount);
  }

  @Test
  void reverseSnapshotsReuseTheSameThreeVoicesWithoutForwardGearChurn() {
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
    assertEquals(EngineAudio.MAX_VOICES, sounds.size(), "reverse never allocates extra voices");
    for (FakeSound sound : sounds) {
      assertEquals(1, sound.loopCount, "the bounded voice set is started only once");
      assertEquals(0, sound.stopCount);
    }
    audio.dispose();
  }

  private static EngineTransmission.Snapshot snapshot(float rpm, float load) {
    return new EngineTransmission.Snapshot(1, rpm, load, load, false, 1, 1, 0f, 0f, false);
  }

  private static final class FakeSound implements Sound {
    int loopCount;
    int pauseCount;
    int resumeCount;
    int stopCount;
    int disposeCount;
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
    @Override public long play() { return 1L; }
    @Override public long play(float volume) { return 1L; }
    @Override public long play(float volume, float pitch, float pan) { return 1L; }
    @Override public long loop() { return 1L; }
    @Override public long loop(float volume) { return 1L; }
    @Override public void stop() {}
    @Override public void pause() {}
    @Override public void resume() {}
    @Override public void dispose() { disposeCount++; }
  }
}
