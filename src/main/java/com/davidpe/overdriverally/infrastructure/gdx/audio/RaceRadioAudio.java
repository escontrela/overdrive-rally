package com.davidpe.overdriverally.infrastructure.gdx.audio;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.utils.Disposable;

/** Screen-owned, optional race radio; the application decides when to announce. */
public final class RaceRadioAudio implements Disposable {
  public static final String LAST_LAP_ASSET = "assets/audio/radio/last-lap-v1.wav";
  private static final float VOLUME = 0.9f;
  private Sound lastLap;
  private long voiceId = -1L;

  public RaceRadioAudio() {
    try {
      if (Gdx.audio != null && Gdx.files != null) {
        lastLap = Gdx.audio.newSound(Gdx.files.internal(LAST_LAP_ASSET));
      }
    } catch (RuntimeException failure) {
      report("Unable to load race radio", failure);
    }
  }

  RaceRadioAudio(Sound sound) { lastLap = sound; }

  public void playLastLap() {
    if (lastLap == null) return;
    try { voiceId = lastLap.play(VOLUME); }
    catch (RuntimeException failure) { report("Unable to play race radio", failure); }
  }

  public void stop() {
    if (lastLap == null || voiceId < 0L) return;
    try { lastLap.stop(voiceId); }
    catch (RuntimeException failure) { report("Unable to stop race radio", failure); }
    finally { voiceId = -1L; }
  }

  @Override public void dispose() {
    if (lastLap == null) return;
    stop();
    Sound owned = lastLap;
    lastLap = null;
    try { owned.dispose(); }
    catch (RuntimeException failure) { report("Unable to dispose race radio", failure); }
  }

  private static void report(String message, RuntimeException failure) {
    if (Gdx.app != null) Gdx.app.error("RaceRadioAudio", message, failure);
    else System.err.println("RaceRadioAudio: " + message + ": " + failure.getMessage());
  }
}
