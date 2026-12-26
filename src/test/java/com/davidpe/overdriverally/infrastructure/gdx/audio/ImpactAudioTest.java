package com.davidpe.overdriverally.infrastructure.gdx.audio;

import com.badlogic.gdx.audio.Sound;
import com.davidpe.overdriverally.application.ImpactCue;
import com.davidpe.overdriverally.application.ImpactCue.Kind;
import java.io.BufferedInputStream;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import javax.sound.sampled.AudioSystem;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ImpactAudioTest {
  record Play(String name,float volume,float pitch,float pan) {}

  @Test void strengthDistanceAndKindShapePlaybackWithMicroContactSuppression() {
    var plays=new ArrayList<Play>();var life=new ArrayList<String>();
    var audio=new ImpactAudio(fake("crash",plays,life),fake("cone",plays,life));
    audio.update(.01f,List.of(new ImpactCue(Kind.SOLID,0,0,30)),0,0);
    audio.update(.01f,List.of(new ImpactCue(Kind.SOLID,0,0,300)),0,0);
    assertEquals(1,plays.size(),"no stuttering within a contact episode");
    audio.update(.1f,List.of(new ImpactCue(Kind.CAR,0,0,300)),0,0);
    assertTrue(plays.get(1).volume()>plays.get(0).volume());
    assertTrue(plays.get(1).pitch()<plays.get(0).pitch());
    audio.update(.1f,List.of(new ImpactCue(Kind.CAR,200,0,300)),0,0);
    assertTrue(plays.get(2).volume()<plays.get(1).volume());
    assertTrue(plays.get(2).pan()>0);
    audio.update(.1f,List.of(new ImpactCue(Kind.CAR,1200,0,300)),0,0);
    assertEquals(3,plays.size(),"distant collisions are inaudible");
    audio.update(.1f,List.of(new ImpactCue(Kind.CONE,0,0,300)),0,0);
    assertEquals("cone",plays.get(3).name());
    assertTrue(plays.get(3).volume()<plays.get(1).volume());
    audio.stop();
    audio.dispose();
    audio.dispose();
    assertEquals(1,life.stream().filter("crash dispose"::equals).count());
    assertEquals(1,life.stream().filter("cone dispose"::equals).count());
  }

  @Test void originalSamplesDecodeInMonoPcmWithHeadroom() throws Exception {
    verify(ImpactAudio.CRASH_ASSET,.34);
    verify(ImpactAudio.CONE_ASSET,.18);
  }
  private void verify(String path,double seconds) throws Exception {
    try(var raw=getClass().getClassLoader().getResourceAsStream(path)){
      assertNotNull(raw);
      try(var clip=AudioSystem.getAudioInputStream(new BufferedInputStream(raw))){
        assertEquals(1,clip.getFormat().getChannels());
        assertEquals(16,clip.getFormat().getSampleSizeInBits());
        assertEquals(seconds,clip.getFrameLength()/clip.getFormat().getFrameRate(),.002);
        var bytes=clip.readAllBytes();
        int peak=0;
        for(int i=0;i<bytes.length;i+=2)
          peak=Math.max(peak,Math.abs((short)((bytes[i]&255)|(bytes[i+1]<<8))));
        assertTrue(peak>20000&&peak<32000);
      }
    }
  }
  private Sound fake(String name,List<Play> plays,List<String> life) {
    return (Sound)Proxy.newProxyInstance(Sound.class.getClassLoader(),new Class<?>[]{Sound.class},
        (proxy,method,args)->switch(method.getName()){
          case "play"->{plays.add(new Play(name,(float)args[0],(float)args[1],(float)args[2]));yield 1L;}
          case "stop","dispose"->{life.add(name+" "+method.getName());yield null;}
          default->null;
        });
  }
}
