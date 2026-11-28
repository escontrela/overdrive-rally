package com.davidpe.overdriverally.infrastructure.gdx.audio;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.utils.Disposable;
import com.davidpe.overdriverally.domain.player.EngineTransmission;

/** Owns Astra's three bounded engine loop voices and follows one interpolated motor snapshot. */
public final class EngineAudio implements Disposable {

  public static final String LOW_PATH =
      "assets/audio/engine/loops/astra-engine-low-loop-v1.wav";
  public static final String MID_PATH =
      "assets/audio/engine/loops/astra-engine-mid-loop-v1.wav";
  public static final String HIGH_PATH =
      "assets/audio/engine/loops/astra-engine-high-loop-v1.wav";
  public static final int MAX_VOICES = 3;

  @FunctionalInterface
  public interface SoundLoader {
    Sound load(String internalPath);
  }

  private final Sound[] sounds = new Sound[MAX_VOICES];
  private final long[] voiceIds = {-1L, -1L, -1L};
  private final EngineAudioMixer mixer = new EngineAudioMixer();
  private boolean available = true;
  private boolean playing;
  private boolean paused;
  private boolean disposed;
  private boolean diagnosticLogged;

  /** Loads the three short prepared PCM loops once; failure disables audio without affecting play. */
  public EngineAudio() {
    this(path -> Gdx.audio.newSound(Gdx.files.internal(path)));
  }

  /** Injectable loader for lifecycle/failure tests; production construction remains screen-owned. */
  EngineAudio(SoundLoader loader) {
    String[] paths = {LOW_PATH, MID_PATH, HIGH_PATH};
    int loaded = 0;
    try {
      for (; loaded < paths.length; loaded++) sounds[loaded] = loader.load(paths[loaded]);
    } catch (RuntimeException failure) {
      available = false;
      for (int i = loaded - 1; i >= 0; i--) safeDispose(sounds[i]);
      for (int i = 0; i < loaded; i++) sounds[i] = null;
      reportFailure("Could not load prepared engine loop samples", failure);
    }
  }

  /**
   * Updates mix targets and voice state once per render frame. The simulation snapshot remains
   * authoritative; this method never advances the engine or starts an extra simulation clock.
   */
  public void update(EngineTransmission.Snapshot state, float deltaSeconds, boolean shouldBeAudible) {
    if (disposed || !available) return;
    mixer.update(state, deltaSeconds);
    if (!shouldBeAudible) {
      if (playing && !paused) pauseVoices();
      return;
    }
    if (!playing) startVoices();
    if (!available) return;
    if (paused) resumeVoices();
    applyMix();
  }

  /** Stops all three voices immediately; a later Stage 1 show can start a fresh bounded set. */
  public void stop() {
    if (disposed || !playing) return;
    for (int i = 0; i < sounds.length; i++) {
      if (voiceIds[i] >= 0L) {
        try {
          sounds[i].stop(voiceIds[i]);
        } catch (RuntimeException failure) {
          reportFailure("Could not stop an engine voice", failure);
        }
      }
      voiceIds[i] = -1L;
    }
    playing = false;
    paused = false;
  }

  private void startVoices() {
    try {
      for (int i = 0; i < sounds.length; i++) {
        voiceIds[i] = sounds[i].loop(0f, pitch(i), 0f);
        if (voiceIds[i] < 0L) {
          throw new IllegalStateException("LWJGL3 could not allocate engine source " + i);
        }
      }
      playing = true;
      paused = false;
    } catch (RuntimeException failure) {
      stopStartedVoices();
      available = false;
      reportFailure("Could not start the bounded engine loop voices", failure);
    }
  }

  private void stopStartedVoices() {
    for (int i = 0; i < sounds.length; i++) {
      if (voiceIds[i] >= 0L && sounds[i] != null) {
        try {
          sounds[i].stop(voiceIds[i]);
        } catch (RuntimeException ignored) {
          // Preserve the original load/play failure; disposal still releases the source buffers.
        }
      }
      voiceIds[i] = -1L;
    }
    playing = false;
    paused = false;
  }

  private void pauseVoices() {
    try {
      for (int i = 0; i < sounds.length; i++) sounds[i].pause(voiceIds[i]);
      paused = true;
    } catch (RuntimeException failure) {
      stopStartedVoices();
      available = false;
      reportFailure("Could not pause the engine loop voices", failure);
    }
  }

  private void resumeVoices() {
    try {
      for (int i = 0; i < sounds.length; i++) sounds[i].resume(voiceIds[i]);
      paused = false;
    } catch (RuntimeException failure) {
      stopStartedVoices();
      available = false;
      reportFailure("Could not resume the engine loop voices", failure);
    }
  }

  private void applyMix() {
    try {
      sounds[0].setPitch(voiceIds[0], mixer.lowPitch());
      sounds[1].setPitch(voiceIds[1], mixer.midPitch());
      sounds[2].setPitch(voiceIds[2], mixer.highPitch());
      sounds[0].setVolume(voiceIds[0], mixer.lowVolume());
      sounds[1].setVolume(voiceIds[1], mixer.midVolume());
      sounds[2].setVolume(voiceIds[2], mixer.highVolume());
    } catch (RuntimeException failure) {
      stopStartedVoices();
      available = false;
      reportFailure("Could not update engine loop parameters", failure);
    }
  }

  private float pitch(int voice) {
    return switch (voice) {
      case 0 -> mixer.lowPitch();
      case 1 -> mixer.midPitch();
      case 2 -> mixer.highPitch();
      default -> throw new IllegalArgumentException("voice index out of range");
    };
  }

  private void reportFailure(String message, RuntimeException failure) {
    if (diagnosticLogged) return;
    diagnosticLogged = true;
    if (Gdx.app != null) Gdx.app.error("EngineAudio", message, failure);
    else System.err.println("EngineAudio: " + message + ": " + failure.getMessage());
  }

  private static void safeDispose(Sound sound) {
    if (sound == null) return;
    try {
      sound.dispose();
    } catch (RuntimeException ignored) {
      // Loading failed partway through; continue releasing any resources that did load.
    }
  }

  @Override
  public void dispose() {
    if (disposed) return;
    stopStartedVoices();
    for (Sound sound : sounds) safeDispose(sound);
    disposed = true;
  }
}
