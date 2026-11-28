package com.davidpe.overdriverally.infrastructure.gdx.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;

class AstraBrakingAudioResourceTest {

  @Test
  void suppliedWaveIsPackagedUnchangedAtTheRuntimePath() throws IOException, NoSuchAlgorithmException {
    try (InputStream stream = getClass().getClassLoader().getResourceAsStream(AstraBrakingAudio.ASSET_PATH)) {
      assertNotNull(stream, "the brake sound must be on the classpath for packaged builds");
      byte[] bytes = stream.readAllBytes();
      assertTrue(bytes.length > 44);
      assertEquals('R', bytes[0]);
      assertEquals('I', bytes[1]);
      assertEquals('F', bytes[2]);
      assertEquals('F', bytes[3]);
      assertEquals('W', bytes[8]);
      assertEquals('A', bytes[9]);
      assertEquals('V', bytes[10]);
      assertEquals('E', bytes[11]);
      byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
      assertEquals("2a33e44fc9491bd8f0aed8bf5ddb60e4474cbb93864a5e53a260f4383dae614c",
          HexFormat.of().formatHex(digest));
    }
  }
}
