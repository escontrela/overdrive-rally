package com.davidpe.overdriverally.infrastructure.gdx.audio;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.utils.Disposable;

/** Optional, screen-owned one-shot brake sound. It never creates a voice per render frame. */
public final class AstraBrakingAudio implements Disposable {

  public static final String ASSET_PATH = "assets/audio/effects/car-braking-v1.wav";
  /** WAV duration measured from the supplied PCM source; Sound has no playback-state query. */
  public static final float PLAYBACK_DURATION_SECONDS = 2.1682f;
  private static final float COMPLETION_GUARD_SECONDS = 0.15f;
  private static final float VOLUME = 0.58f;

  private Sound sound;
  private long soundId;
  private boolean hasSoundId;
  private float remainingSeconds;

  /** Loads once when the Stage 1 screen is built; audio failure must not disable driving. */
  public AstraBrakingAudio() {
    try {
      if (Gdx.audio != null && Gdx.files != null) {
        sound = Gdx.audio.newSound(Gdx.files.internal(ASSET_PATH));
      }
    } catch (RuntimeException failure) {
      logAudioFailure("Unable to load optional brake sound", failure);
      sound = null;
    }
  }

  /** Test seam for lifecycle checks without a native audio device. */
  AstraBrakingAudio(Sound sound) {
    this.sound = sound;
  }

  /** Starts one voice only if the previous braking sound has completed. */
  public void playBrakeCue() {
    if (sound == null) return;
    if (remainingSeconds > 0f) return;
    try {
      soundId = sound.play(VOLUME);
      hasSoundId = true;
      remainingSeconds = PLAYBACK_DURATION_SECONDS + COMPLETION_GUARD_SECONDS;
    } catch (RuntimeException failure) {
      disableAfterFailure(failure, "Unable to play brake sound");
    }
  }

  /** Advances the known one-shot duration; LibGDX Sound does not expose voice playback state. */
  public void update(float deltaSeconds) {
    if (!Float.isFinite(deltaSeconds) || deltaSeconds <= 0f || remainingSeconds <= 0f) return;
    remainingSeconds = Math.max(0f, remainingSeconds - Math.min(deltaSeconds, 0.1f));
    if (remainingSeconds == 0f) hasSoundId = false;
  }

  /** Stops an in-flight brake cue, used on suspension, screen exit, and disposal. */
  public void stop() {
    if (sound == null || !hasSoundId) return;
    try {
      sound.stop(soundId);
    } catch (RuntimeException failure) {
      disableAfterFailure(failure, "Unable to stop brake sound");
    } finally {
      hasSoundId = false;
      remainingSeconds = 0f;
    }
  }

  @Override
  public void dispose() {
    if (sound == null) return;
    Sound owned = sound;
    RuntimeException first = null;
    try {
      stop();
    } catch (RuntimeException failure) {
      first = failure;
    }
    sound = null;
    try {
      owned.dispose();
    } catch (RuntimeException failure) {
      if (first == null) first = failure;
    }
    if (first != null) logAudioFailure("Unable to dispose optional brake sound", first);
  }

  private void disableAfterFailure(RuntimeException failure, String message) {
    logAudioFailure(message, failure);
    Sound broken = sound;
    sound = null;
    hasSoundId = false;
    remainingSeconds = 0f;
    if (broken != null) {
      try {
        broken.dispose();
      } catch (RuntimeException disposeFailure) {
        logAudioFailure("Unable to dispose failed brake sound", disposeFailure);
      }
    }
  }

  private static void logAudioFailure(String failureMessage, RuntimeException failure) {
    String message = failureMessage + " at " + ASSET_PATH;
    if (Gdx.app != null) Gdx.app.error("AstraBrakingAudio", message, failure);
    else System.err.println("AstraBrakingAudio: " + message + ": " + failure.getMessage());
  }
}
