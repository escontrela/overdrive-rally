package com.davidpe.overdriverally.infrastructure.gdx.audio;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.utils.Disposable;
import com.davidpe.overdriverally.domain.player.EngineTransmission;
import java.util.Arrays;

/**
 * Owns Astra's bounded OVE-124 engine voices (screen-owned; loaded once) and follows one
 * interpolated motor snapshot shared with the HUD.
 *
 * <p>Seven continuous loops (idle + gears 1-6, derived sustainable segments of the preserved
 * PO recordings) are started once together and crossfaded by {@link EngineAudioMixer}; two
 * one-shot transients fire exactly once per accepted upshift/downshift. The brake sound is a
 * separate {@link AstraBrakingAudio} owner and is never touched here, so braking cues keep
 * playing at their existing volume while engine and downshift voices are active.
 * Load/play failures degrade engine audio to silence without affecting play.
 */
public final class EngineAudio implements Disposable {

  public static final String IDLE_LOOP_PATH =
      "assets/audio/engine/gears/derived/engine-idle-loop-v1.wav";
  public static final String[] GEAR_LOOP_PATHS = {
      "assets/audio/engine/gears/derived/gear-1-loop-v1.wav",
      "assets/audio/engine/gears/derived/gear-2-loop-v1.wav",
      "assets/audio/engine/gears/derived/gear-3-loop-v1.wav",
      "assets/audio/engine/gears/derived/gear-4-loop-v1.wav",
      "assets/audio/engine/gears/derived/gear-5-loop-v1.wav",
      "assets/audio/engine/gears/derived/gear-6-loop-v1.wav",
  };
  public static final String SWITCH_PATH =
      "assets/audio/engine/gears/derived/gear-shift-switch-v1.wav";
  public static final String DOWN_PATH =
      "assets/audio/engine/gears/derived/gear-shift-down-v1.wav";
  /** Derived switch transient duration (catalog). */
  public static final float SWITCH_DURATION_SECONDS = 0.2166f;
  /** Derived downshift transient duration (catalog). */
  public static final float DOWN_DURATION_SECONDS = 0.92f;
  /** Seven continuous loops: idle + six gears. At most two are audible during a crossfade. */
  public static final int CONTINUOUS_VOICES = 7;
  /** Total Sound objects loaded once: 7 loops + switch + down. Brake sound is separate. */
  public static final int LOADED_SOUNDS = 9;

  @FunctionalInterface
  public interface SoundLoader {
    Sound load(String internalPath);
  }

  private static final int SWITCH_INDEX = CONTINUOUS_VOICES;
  private static final int DOWN_INDEX = CONTINUOUS_VOICES + 1;

  private final Sound[] sounds = new Sound[LOADED_SOUNDS];
  private final long[] voiceIds = new long[CONTINUOUS_VOICES];
  private final EngineAudioMixer mixer = new EngineAudioMixer();
  private boolean available = true;
  private boolean playing;
  private boolean paused;
  private boolean disposed;
  private boolean diagnosticLogged;
  private boolean switchEnabled = true;
  private boolean downEnabled = true;
  private long switchVoiceId = -1L;
  private long downVoiceId = -1L;
  private float switchRemainingSeconds;
  private float downRemainingSeconds;

  /** Loads the derived loops/transients once; failure disables engine audio without affecting play. */
  public EngineAudio() {
    this(path -> Gdx.audio.newSound(Gdx.files.internal(path)));
  }

  /** Injectable loader for lifecycle/failure tests; production construction remains screen-owned. */
  EngineAudio(SoundLoader loader) {
    Arrays.fill(voiceIds, -1L);
    String[] paths = new String[LOADED_SOUNDS];
    paths[0] = IDLE_LOOP_PATH;
    System.arraycopy(GEAR_LOOP_PATHS, 0, paths, 1, GEAR_LOOP_PATHS.length);
    paths[SWITCH_INDEX] = SWITCH_PATH;
    paths[DOWN_INDEX] = DOWN_PATH;
    int loaded = 0;
    try {
      for (; loaded < paths.length; loaded++) sounds[loaded] = loader.load(paths[loaded]);
    } catch (RuntimeException failure) {
      available = false;
      for (int i = loaded - 1; i >= 0; i--) safeDispose(sounds[i]);
      for (int i = 0; i < loaded; i++) sounds[i] = null;
      reportFailure("Could not load derived engine gear samples", failure);
    }
  }

  /**
   * Updates mix targets, shift transients and voice state once per render frame. The simulation
   * snapshot remains authoritative; this method never advances the engine or starts a shift clock.
   */
  public void update(EngineTransmission.Snapshot state, float deltaSeconds, boolean shouldBeAudible) {
    if (disposed || !available) return;
    mixer.update(state, deltaSeconds);
    EngineAudioMixer.ShiftEvent event = mixer.consumeShiftEvent(state, shouldBeAudible);
    if (!shouldBeAudible) {
      if (playing && !paused) pauseVoices();
      return;
    }
    if (!playing) startVoices();
    if (!available) return;
    if (paused) resumeVoices();
    if (!available) return;
    if (event == EngineAudioMixer.ShiftEvent.UPSHIFT) playSwitch();
    else if (event == EngineAudioMixer.ShiftEvent.DOWNSHIFT) playDown();
    advanceTransientTimers(deltaSeconds);
    applyMix();
  }

  /** Stops every engine voice immediately and rearms shift-event baseline sync. */
  public void stop() {
    stopAllVoices();
    mixer.resetShiftEvents();
  }

  private void startVoices() {
    try {
      for (int i = 0; i < CONTINUOUS_VOICES; i++) {
        voiceIds[i] = sounds[i].loop(0f, mixer.pitch(i), 0f);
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

  private void playSwitch() {
    switchVoiceId = playTransient(SWITCH_INDEX, switchVoiceId, EngineAudioMixer.SWITCH_VOLUME, "switch");
    if (switchVoiceId < 0L) switchEnabled = false;
    else switchRemainingSeconds = SWITCH_DURATION_SECONDS;
  }

  private void playDown() {
    downVoiceId = playTransient(DOWN_INDEX, downVoiceId, EngineAudioMixer.DOWN_VOLUME, "downshift");
    if (downVoiceId < 0L) downEnabled = false;
    else downRemainingSeconds = DOWN_DURATION_SECONDS;
  }

  /** Plays one bounded transient voice, stopping its own previous voice first. Returns -1 on failure. */
  private long playTransient(int index, long previousVoiceId, float volume, String label) {
    if (index == SWITCH_INDEX && !switchEnabled) return -1L;
    if (index == DOWN_INDEX && !downEnabled) return -1L;
    if (sounds[index] == null) return -1L;
    try {
      if (previousVoiceId >= 0L) sounds[index].stop(previousVoiceId);
      long voiceId = sounds[index].play(volume, 1f, 0f);
      if (voiceId < 0L) throw new IllegalStateException("could not allocate " + label + " voice");
      return voiceId;
    } catch (RuntimeException failure) {
      reportFailure("Could not play the " + label + " transient", failure);
      return -1L;
    }
  }

  private void advanceTransientTimers(float deltaSeconds) {
    float dt = Float.isFinite(deltaSeconds) && deltaSeconds > 0f
        ? Math.min(deltaSeconds, 0.1f) : 0f;
    if (switchRemainingSeconds > 0f) {
      switchRemainingSeconds = Math.max(0f, switchRemainingSeconds - dt);
      if (switchRemainingSeconds == 0f) switchVoiceId = -1L;
    }
    if (downRemainingSeconds > 0f) {
      downRemainingSeconds = Math.max(0f, downRemainingSeconds - dt);
      if (downRemainingSeconds == 0f) downVoiceId = -1L;
    }
  }

  private void stopStartedVoices() {
    for (int i = 0; i < CONTINUOUS_VOICES; i++) {
      if (voiceIds[i] >= 0L && sounds[i] != null) {
        try {
          sounds[i].stop(voiceIds[i]);
        } catch (RuntimeException ignored) {
          // Preserve the original failure; disposal still releases the source buffers.
        }
      }
      voiceIds[i] = -1L;
    }
    playing = false;
    paused = false;
  }

  private void stopTransients() {
    if (switchVoiceId >= 0L && sounds[SWITCH_INDEX] != null) {
      try { sounds[SWITCH_INDEX].stop(switchVoiceId); } catch (RuntimeException ignored) { }
    }
    if (downVoiceId >= 0L && sounds[DOWN_INDEX] != null) {
      try { sounds[DOWN_INDEX].stop(downVoiceId); } catch (RuntimeException ignored) { }
    }
    switchVoiceId = -1L;
    downVoiceId = -1L;
    switchRemainingSeconds = 0f;
    downRemainingSeconds = 0f;
  }

  private void stopAllVoices() {
    if (disposed) return;
    stopTransients();
    if (!playing) return;
    stopStartedVoices();
  }

  private void pauseVoices() {
    try {
      for (int i = 0; i < CONTINUOUS_VOICES; i++) sounds[i].pause(voiceIds[i]);
      if (switchVoiceId >= 0L) sounds[SWITCH_INDEX].pause(switchVoiceId);
      if (downVoiceId >= 0L) sounds[DOWN_INDEX].pause(downVoiceId);
      paused = true;
    } catch (RuntimeException failure) {
      stopAllVoices();
      available = false;
      reportFailure("Could not pause the engine voices", failure);
    }
  }

  private void resumeVoices() {
    try {
      for (int i = 0; i < CONTINUOUS_VOICES; i++) sounds[i].resume(voiceIds[i]);
      if (switchVoiceId >= 0L) sounds[SWITCH_INDEX].resume(switchVoiceId);
      if (downVoiceId >= 0L) sounds[DOWN_INDEX].resume(downVoiceId);
      paused = false;
    } catch (RuntimeException failure) {
      stopAllVoices();
      available = false;
      reportFailure("Could not resume the engine voices", failure);
    }
  }

  private void applyMix() {
    try {
      for (int i = 0; i < CONTINUOUS_VOICES; i++) {
        sounds[i].setPitch(voiceIds[i], mixer.pitch(i));
        sounds[i].setVolume(voiceIds[i], mixer.volume(i));
      }
    } catch (RuntimeException failure) {
      stopAllVoices();
      available = false;
      reportFailure("Could not update engine loop parameters", failure);
    }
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
    stopAllVoices();
    for (int i = 0; i < sounds.length; i++) {
      safeDispose(sounds[i]);
      sounds[i] = null;
    }
    disposed = true;
  }
}
