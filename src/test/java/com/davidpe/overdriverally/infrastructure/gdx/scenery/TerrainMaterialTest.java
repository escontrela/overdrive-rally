package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/** OVE-85/OVE-86: reusable terrain material config and fine/legacy asset availability. */
class TerrainMaterialTest {

  private static final int TEXTURE_SIZE = 1254;

  @Test
  void currentMaterialPointsAtTheFineTexturesWithTheExistingUvScale() {
    assertEquals("assets/images/terrain/grass-rally-fine-v1.png",
        TerrainMaterial.RALLY_FINE.grassPath());
    assertEquals("assets/images/terrain/asphalt-rally-fine-v1.png",
        TerrainMaterial.RALLY_FINE.asphaltPath());
    assertEquals(TerrainMaterial.DEFAULT_TILE_SIZE, TerrainMaterial.RALLY_FINE.tileSize(), 0f);
  }

  @Test
  void fineAndLegacyAssetsRemainAvailableAtNonPowerOfTwoDimensions() throws Exception {
    assertTexture("assets/images/terrain/grass-rally-fine-v1.png");
    assertTexture("assets/images/terrain/asphalt-rally-fine-v1.png");
    assertTexture("assets/images/terrain/grass-02.png");
    assertTexture("assets/images/terrain/asphalt-01.png");
  }

  @Test
  void rejectsInvalidMaterialConfiguration() {
    assertThrows(NullPointerException.class,
        () -> new TerrainMaterial(null, "asphalt.png", 512f));
    assertThrows(IllegalArgumentException.class,
        () -> new TerrainMaterial("", "asphalt.png", 512f));
    assertThrows(IllegalArgumentException.class,
        () -> new TerrainMaterial("grass.png", " ", 512f));
    assertThrows(IllegalArgumentException.class,
        () -> new TerrainMaterial("grass.png", "asphalt.png", 0f));
    assertThrows(IllegalArgumentException.class,
        () -> new TerrainMaterial("grass.png", "asphalt.png", Float.NaN));
  }

  private static void assertTexture(String path) throws Exception {
    try (InputStream input = TerrainMaterialTest.class.getClassLoader().getResourceAsStream(path)) {
      assertNotNull(input, "resource must remain available: " + path);
      BufferedImage image = ImageIO.read(input);
      assertNotNull(image, "PNG must be readable: " + path);
      assertEquals(TEXTURE_SIZE, image.getWidth(), path + " width");
      assertEquals(TEXTURE_SIZE, image.getHeight(), path + " height");
      assertTrue((TEXTURE_SIZE & (TEXTURE_SIZE - 1)) != 0,
          "asset remains non-power-of-two; GL support is verified by the real capture harness");
    }
  }
}
