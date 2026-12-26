package com.davidpe.overdriverally.infrastructure.gdx.audio;

import com.badlogic.gdx.audio.Sound;
import com.davidpe.overdriverally.application.race.StartCountdownCues.Cue;
import java.io.BufferedInputStream;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import javax.sound.sampled.AudioSystem;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StartSignalAudioTest {
  @Test void twoBundledPcmSoundsHaveDifferentPitchAndDuration() throws Exception {
    verify(StartSignalAudio.WARNING_ASSET, 660, .16);
    verify(StartSignalAudio.GO_ASSET, 1000, .28);
  }
  private void verify(String path, double hz, double duration) throws Exception {
    try (var raw = getClass().getClassLoader().getResourceAsStream(path)) {
      assertNotNull(raw);
      try (var wav = AudioSystem.getAudioInputStream(new BufferedInputStream(raw))) {
        assertEquals(1, wav.getFormat().getChannels());
        assertEquals(16, wav.getFormat().getSampleSizeInBits());
        assertEquals(duration, wav.getFrameLength() / wav.getFormat().getFrameRate(), .001);
        byte[] bytes = wav.readAllBytes();
        int crossings = 0, peak = 0, previous = 0;
        for (int i = 0; i < bytes.length; i += 2) {
          int value = (short)((bytes[i] & 255) | bytes[i+1] << 8);
          if (previous <= 0 && value > 0) crossings++;
          previous = value;
          peak = Math.max(peak, Math.abs(value));
        }
        assertEquals(hz, crossings / duration, 15);
        assertTrue(peak > 12000 && peak < 32767);
      }
    }
  }
  @Test void playsWarningTwiceThenGoAndOwnsItsLifecycle() {
    var events = new ArrayList<String>();
    var audio = new StartSignalAudio(fake("warning", events), fake("go", events));
    audio.play(Cue.WARNING); audio.play(Cue.NONE); audio.play(Cue.WARNING); audio.play(Cue.GO);
    audio.stop(); audio.stop(); audio.dispose(); audio.dispose();
    assertEquals(List.of("warning play", "warning stop", "warning play", "warning stop",
        "go play", "go stop", "warning dispose", "go dispose"), events);
  }
  private Sound fake(String name, List<String> events) {
    return (Sound) Proxy.newProxyInstance(Sound.class.getClassLoader(), new Class<?>[]{Sound.class},
        (proxy, method, args) -> switch (method.getName()) {
          case "play" -> { events.add(name + " play"); yield 17L; }
          case "stop", "dispose" -> { events.add(name + " " + method.getName()); yield null; }
          default -> null;
        });
  }
}
