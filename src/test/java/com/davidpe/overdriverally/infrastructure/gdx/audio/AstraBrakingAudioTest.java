package com.davidpe.overdriverally.infrastructure.gdx.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.badlogic.gdx.audio.Sound;
import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class AstraBrakingAudioTest {

  @Test
  void playsAtMostOneVoiceAndStopsAndDisposesIt() {
    AtomicInteger plays = new AtomicInteger();
    AtomicInteger stops = new AtomicInteger();
    AtomicInteger disposals = new AtomicInteger();
    Sound sound = (Sound) Proxy.newProxyInstance(Sound.class.getClassLoader(),
        new Class<?>[] {Sound.class}, (proxy, method, args) -> switch (method.getName()) {
          case "play" -> { plays.incrementAndGet(); yield 17L; }
          case "isPlaying" -> true;
          case "stop" -> { stops.incrementAndGet(); yield null; }
          case "dispose" -> { disposals.incrementAndGet(); yield null; }
          default -> method.getReturnType() == boolean.class ? false
              : method.getReturnType() == long.class ? 0L : null;
        });
    AstraBrakingAudio audio = new AstraBrakingAudio(sound);

    audio.playBrakeCue();
    audio.playBrakeCue();
    assertEquals(1, plays.get());
    for (int frame = 0; frame < 24; frame++) audio.update(0.1f);
    audio.playBrakeCue();
    assertEquals(2, plays.get(), "a later episode may play after the known WAV duration");
    audio.stop();
    audio.dispose();
    audio.dispose();
    assertEquals(1, stops.get());
    assertEquals(1, disposals.get());
  }
}
