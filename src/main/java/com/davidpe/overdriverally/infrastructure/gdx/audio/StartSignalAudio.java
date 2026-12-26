package com.davidpe.overdriverally.infrastructure.gdx.audio;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.utils.Disposable;
import com.davidpe.overdriverally.application.race.StartCountdownCues.Cue;

/** Owns two short one-shot sounds; timing and deduplication are supplied by the countdown. */
public final class StartSignalAudio implements Disposable {
  public static final String WARNING_ASSET = "assets/audio/start/countdown-v1.wav";
  public static final String GO_ASSET = "assets/audio/start/green-v1.wav";
  private static final float VOLUME = .8f;
  private Sound warning, go, playing;
  private long voiceId = -1;

  public StartSignalAudio() {
    this(load(WARNING_ASSET), load(GO_ASSET));
  }

  StartSignalAudio(Sound warning, Sound go) { this.warning = warning; this.go = go; }

  public void play(Cue cue) {
    if (cue == Cue.NONE) return;
    stop();
    Sound sound = cue == Cue.WARNING ? warning : go;
    if (sound == null) return;
    try {
      voiceId = sound.play(VOLUME);
      if (voiceId >= 0) playing = sound;
    } catch (RuntimeException failure) { report("Unable to play start cue", failure); }
  }

  public void stop() {
    if (playing == null) return;
    try { playing.stop(voiceId); }
    catch (RuntimeException failure) { report("Unable to stop start cue", failure); }
    finally { playing = null; voiceId = -1; }
  }

  @Override public void dispose() {
    stop();
    release(warning); release(go);
    warning = null; go = null;
  }

  private static Sound load(String path) {
    try {
      return Gdx.audio == null || Gdx.files == null ? null : Gdx.audio.newSound(Gdx.files.internal(path));
    } catch (RuntimeException failure) { report("Unable to load " + path, failure); return null; }
  }

  private static void release(Sound sound) {
    if (sound == null) return;
    try { sound.dispose(); }
    catch (RuntimeException failure) { report("Unable to dispose start cue", failure); }
  }

  private static void report(String message, RuntimeException failure) {
    if (Gdx.app != null) Gdx.app.error("StartSignalAudio", message, failure);
    else System.err.println("StartSignalAudio: " + message + ": " + failure.getMessage());
  }
}
