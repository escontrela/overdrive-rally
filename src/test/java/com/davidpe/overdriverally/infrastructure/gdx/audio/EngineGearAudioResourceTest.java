package com.davidpe.overdriverally.infrastructure.gdx.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** OVE-124: PO originals are preserved byte-for-byte; derived loops/transients are the runtime assets. */
class EngineGearAudioResourceTest {

  private static final Map<String, String> ORIGINAL_SHA256 = Map.ofEntries(
      Map.entry("engine_idle.wav", "31ccd659f3a7ce703d5617c10633d0db4bc504fae0f0e483d15471b952bf6a8d"),
      Map.entry("gear_shift_01.wav", "13549995f30d5929b99b20044fc5e665254ad9a663989a510adbfcae15b70026"),
      Map.entry("gear_shift_02.wav", "8dc6cc25386a1323e3ecdae3fc30524a5f8db8646ce709782ee5e8033e860068"),
      Map.entry("gear_shift_03.wav", "f4da2c183ded9c3a5ec1398cedd649d78d4fc024b88bcd40b5e308cfabdcce54"),
      Map.entry("gear_shift_04.wav", "ecfa4c5bf26fb611fda92e16654a9585c319ee21e9c3127e0ed9de997fa16064"),
      Map.entry("gear_shift_05.wav", "a4b54e31689e562bcdc98ad2dc301cbc534eb8f937a7fe30256c70f83f9cbf99"),
      Map.entry("gear_shift_06.wav", "689498bbfbc49230baa7eab457b0164782ccbbf93078bf77db39168d5244445b"),
      Map.entry("gear_shift_down.wav", "8d17391eeaa491cb8eff78365fb5a67c12e3877ccd9f7cb6f0d37af32e6d5a80"),
      Map.entry("gear_shift_switch.wav", "f8993ceec3b4a4eaf9f4f46cc66b258c215f944f143e0397b8459ea4b556edef"));

  @Test
  void allNineOriginalsArePackagedUnchanged() throws IOException, NoSuchAlgorithmException {
    for (Map.Entry<String, String> original : ORIGINAL_SHA256.entrySet()) {
      byte[] bytes = read("assets/audio/engine/gears/" + original.getKey());
      assertEquals(original.getValue(), HexFormat.of().formatHex(digest(bytes)),
          original.getKey() + " must be preserved byte-for-byte");
    }
  }

  @Test
  void derivedLoopsAndTransientsArePackagedWithCatalogDurations() throws IOException {
    // Idle: whole 10362-frame original, one 882-frame crossfade folded in (OVE-40 method).
    assertEquals(9_480, frames(read(EngineAudio.IDLE_LOOP_PATH)));
    // Gears: 0.60s segments (26460 frames), one 882-frame crossfade folded in.
    for (String path : EngineAudio.GEAR_LOOP_PATHS) {
      assertEquals(25_578, frames(read(path)), path);
    }
    assertEquals(9_554, frames(read(EngineAudio.SWITCH_PATH)));
    assertEquals(40_572, frames(read(EngineAudio.DOWN_PATH)));
    assertEquals(EngineAudio.SWITCH_DURATION_SECONDS, 9_554 / 44_100f, 1e-4f);
    assertEquals(EngineAudio.DOWN_DURATION_SECONDS, 40_572 / 44_100f, 1e-6f);
  }

  @Test
  void derivedLoopSeamsAreContinuousComparedWithRawOriginals() throws IOException {
    assertSeamContinuous("assets/audio/engine/gears/engine_idle.wav", true);
    assertSeamContinuous(EngineAudio.IDLE_LOOP_PATH, false);
    for (String path : EngineAudio.GEAR_LOOP_PATHS) assertSeamContinuous(path, false);
  }

  private static void assertSeamContinuous(String path, boolean expectRawClick) throws IOException {
    byte[] bytes = read(path);
    // PCM16 stereo: average channels, then compare last-to-first step with the median step.
    int frameCount = (bytes.length - 44) / 4;
    assertTrue(frameCount > 100, path);
    double[] mono = new double[frameCount];
    for (int i = 0; i < frameCount; i++) {
      int offset = 44 + i * 4;
      int left = (short) ((bytes[offset] & 0xFF) | (bytes[offset + 1] << 8));
      int right = (short) ((bytes[offset + 2] & 0xFF) | (bytes[offset + 3] << 8));
      mono[i] = (left + right) / 65_536.0;
    }
    double seam = Math.abs(mono[0] - mono[frameCount - 1]);
    double[] steps = new double[frameCount - 1];
    for (int i = 1; i < frameCount; i++) steps[i - 1] = Math.abs(mono[i] - mono[i - 1]);
    java.util.Arrays.sort(steps);
    double median = steps[steps.length / 2];
    if (expectRawClick) {
      assertTrue(seam > 10 * median, path + " raw seam clicks (audit finding): seam=" + seam);
    } else {
      assertTrue(seam < 4 * median + 0.01, path + " seam must be near a natural step: seam=" + seam
          + " median=" + median);
    }
  }

  private static int frames(byte[] wav) {
    // Canonical 44-byte PCM header written by the derivation script.
    return (wav.length - 44) / 4;
  }

  private static byte[] read(String path) throws IOException {
    try (InputStream stream = EngineGearAudioResourceTest.class.getClassLoader().getResourceAsStream(path)) {
      assertNotNull(stream, path + " must be on the classpath");
      return stream.readAllBytes();
    }
  }

  private static byte[] digest(byte[] bytes) throws NoSuchAlgorithmException {
    return MessageDigest.getInstance("SHA-256").digest(bytes);
  }
}
