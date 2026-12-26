package com.davidpe.overdriverally.infrastructure.gdx.audio;

import com.badlogic.gdx.audio.Sound;
import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicInteger;
import java.io.BufferedInputStream;
import javax.sound.sampled.AudioSystem;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RaceRadioAudioTest {
  @Test void packagedVoiceIsShortAudibleMonoPcm() throws Exception {
    try (var input = getClass().getClassLoader().getResourceAsStream(RaceRadioAudio.LAST_LAP_ASSET)) {
      assertNotNull(input);
      try (var wav = AudioSystem.getAudioInputStream(new BufferedInputStream(input))) {
        assertEquals(1, wav.getFormat().getChannels());
        assertEquals(22050f, wav.getFormat().getSampleRate());
        assertEquals(16, wav.getFormat().getSampleSizeInBits());
        double seconds = wav.getFrameLength() / wav.getFormat().getFrameRate();
        assertTrue(seconds > .5 && seconds < 2);
        var bytes = wav.readAllBytes();
        int peak = 0;
        for (int i = 0; i + 1 < bytes.length; i += 2) {
          peak = Math.max(peak, Math.abs((short)((bytes[i] & 255) | bytes[i+1] << 8)));
        }
        assertTrue(peak > 12000 && peak < 32767, "non-silent, unclipped PCM");
      }
    }
  }
  @Test void playbackStopsOnSuspensionAndDisposesOnce() {
    var plays = new AtomicInteger(); var stops = new AtomicInteger(); var disposals = new AtomicInteger();
    Sound sound = (Sound) Proxy.newProxyInstance(Sound.class.getClassLoader(),
        new Class<?>[]{Sound.class}, (proxy, method, args) -> switch (method.getName()) {
          case "play" -> { plays.incrementAndGet(); yield 19L; }
          case "stop" -> { assertEquals(19L, args[0]); stops.incrementAndGet(); yield null; }
          case "dispose" -> { disposals.incrementAndGet(); yield null; }
          default -> null;
        });
    var radio = new RaceRadioAudio(sound);
    radio.playLastLap();
    radio.stop(); radio.stop(); radio.dispose(); radio.dispose();
    assertEquals(1, plays.get()); assertEquals(1, stops.get()); assertEquals(1, disposals.get());
    assertDoesNotThrow(() -> new RaceRadioAudio(null).playLastLap());
  }
}
