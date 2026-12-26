package com.davidpe.overdriverally.infrastructure.gdx.audio;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.utils.Disposable;
import com.davidpe.overdriverally.application.ImpactCue;
import java.util.List;

/** Spatial one-shot impact playback. The simulation owns when and how hard a collision occurs. */
public final class ImpactAudio implements Disposable {
  public static final String CRASH_ASSET = "assets/audio/effects/car-impact-v1.wav";
  public static final String CONE_ASSET = "assets/audio/effects/cone-impact-v1.wav";
  private static final float HEARING_DISTANCE = 900f, DEAD_TIME = .065f;
  private Sound crash, cone;
  private float cooldown;

  public ImpactAudio() { this(load(CRASH_ASSET),load(CONE_ASSET)); }
  ImpactAudio(Sound crash,Sound cone) { this.crash=crash;this.cone=cone; }

  /** Select the loudest event of this frame and suppress repeated micro-contacts.
   * A real later strike (e.g. the rear hitting the rail) can play over the previous decay. */
  public void update(float delta,List<ImpactCue> cues,float listenerX,float listenerY) {
    if (Float.isFinite(delta) && delta>0) cooldown=Math.max(0,cooldown-delta);
    if(cooldown>0) return;
    ImpactCue best=null;
    float loudest=0f;
    for(var cue:cues) {
      float attenuation=clamp(1f-(float)Math.hypot(cue.x()-listenerX,cue.y()-listenerY)/HEARING_DISTANCE,0,1);
      float severity=clamp(cue.strength()/300f,0,1);
      float volume=(cue.kind()==ImpactCue.Kind.CONE?.30f:.88f)
          *(float)Math.sqrt(severity)*attenuation*attenuation;
      if(volume>loudest && volume>.035f){best=cue;loudest=volume;}
    }
    if(best==null) return;
    var sound=best.kind()==ImpactCue.Kind.CONE?cone:crash;
    if(sound==null) return;
    float severity=clamp(best.strength()/300f,0,1);
    float pitch=1.18f-.30f*severity;
    float pan=clamp((best.x()-listenerX)/450f,-1,1);
    try { sound.play(loudest,pitch,pan);cooldown=DEAD_TIME; }
    catch(RuntimeException failure) { report("Unable to play impact",failure); }
  }

  public void stop() { stop(crash);stop(cone);cooldown=0; }
  @Override public void dispose() {
    stop();release(crash);release(cone);crash=null;cone=null;
  }
  private static float clamp(float x,float min,float max){return Math.max(min,Math.min(max,x));}
  private static Sound load(String path) {
    try { return Gdx.audio==null || Gdx.files==null?null:Gdx.audio.newSound(Gdx.files.internal(path)); }
    catch(RuntimeException failure){report("Unable to load "+path,failure);return null;}
  }
  private static void stop(Sound sound) {
    if(sound==null)return;
    try{sound.stop();}catch(RuntimeException failure){report("Unable to stop impact",failure);}
  }
  private static void release(Sound sound) {
    if(sound==null)return;
    try{sound.dispose();}catch(RuntimeException failure){report("Unable to dispose impact",failure);}
  }
  private static void report(String message,RuntimeException failure) {
    if(Gdx.app!=null)Gdx.app.error("ImpactAudio",message,failure);
    else System.err.println("ImpactAudio: "+message+": "+failure.getMessage());
  }
}
