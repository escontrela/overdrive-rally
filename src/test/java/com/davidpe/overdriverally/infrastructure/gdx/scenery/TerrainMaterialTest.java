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
    assertEquals("assets/images/terrain/asphalt-rally-dry-v2.png",
        TerrainMaterial.RALLY_FINE.asphaltPath());
    assertEquals(TerrainMaterial.DEFAULT_TILE_SIZE, TerrainMaterial.RALLY_FINE.tileSize(), 0f);
    assertEquals("assets/images/terrain/sand-yellow-fine-v1.png",
        TerrainMaterial.RALLY_FINE.sandPath());
    assertEquals(TerrainMaterial.DEFAULT_SAND_TILE_SIZE, TerrainMaterial.RALLY_FINE.sandTileSize(), 0f);
    assertEquals(96f, TerrainMaterial.RALLY_FINE.sandTileSize(), 0f);
  }

  @Test
  void circuitMaterialSelectsDustMatchingItsRunoffTexture() {
    var monza = TerrainMaterial.forCircuit(
        com.davidpe.overdriverally.domain.track.TrackDefinition.FIRST_CIRCUIT);
    var spa = TerrainMaterial.forCircuit(com.davidpe.overdriverally.domain.track.SpaCircuit.create());
    assertEquals(new TerrainMaterial.DustColor(.74f,.56f,.30f), monza.runoffDust());
    assertEquals("assets/images/terrain/gravel-grey-fine-v1.png", spa.sandPath());
    var gravel = spa.runoffDust();
    assertTrue(Math.abs(gravel.red()-gravel.green()) < .03f
        && Math.abs(gravel.red()-gravel.blue()) < .03f, "grey dust, no yellow cast");
    assertEquals(TerrainMaterial.GRAVEL_DUST, gravel);
    assertEquals(.5f, monza.runoffDust().renderedAlpha(.5f), 0f);
    assertEquals(.325f, gravel.renderedAlpha(.5f), .00001f);
    assertEquals(0f, gravel.renderedAlpha(0f), 0f);
    assertEquals(monza.runoffDust(),
        new TerrainMaterial("grass.png","asphalt.png",512f,"sand.png",96f).runoffDust(),
        "legacy construction preserves Monza dust");
  }

  @Test
  void rejectsInvalidDustColor() {
    assertThrows(IllegalArgumentException.class, () -> new TerrainMaterial.DustColor(-.01f,0f,0f));
    assertThrows(IllegalArgumentException.class, () -> new TerrainMaterial.DustColor(0f,1.01f,0f));
    assertThrows(IllegalArgumentException.class, () -> new TerrainMaterial.DustColor(0f,0f,Float.NaN));
    assertThrows(IllegalArgumentException.class, () -> new TerrainMaterial.DustColor(0f,0f,0f,1.01f));
    assertThrows(IllegalArgumentException.class, () -> new TerrainMaterial.DustColor(0f,0f,0f,Float.NaN));
    assertThrows(NullPointerException.class,
        () -> new TerrainMaterial("grass.png","asphalt.png",512f,"sand.png",96f,null));
  }

  @Test
  void yellowSandAssetIsFineGrainWithoutGravel() throws Exception {
    try (InputStream input = TerrainMaterialTest.class.getClassLoader()
        .getResourceAsStream(TerrainMaterial.RALLY_FINE.sandPath())) {
      assertNotNull(input, "OVE-133 sand texture must be packaged");
      BufferedImage image = ImageIO.read(input);
      assertNotNull(image, "sand PNG must be readable");
      assertEquals(512, image.getWidth());
      assertEquals(512, image.getHeight());
      // Every pixel is a warm yellow sand tone (R > G > B, bright): no grey stones or dark gravel.
      for (int y = 0; y < image.getHeight(); y += 7) {
        for (int x = 0; x < image.getWidth(); x += 7) {
          int rgb = image.getRGB(x, y);
          int r = (rgb >> 16) & 0xFF;
          int g = (rgb >> 8) & 0xFF;
          int b = rgb & 0xFF;
          assertTrue(r > g && g > b && r > 150, "pixel must be yellow sand at " + x + "," + y);
        }
      }
    }
  }

  @Test
  void newDryAsphaltIsNeutralFineGrainedAndSeamless() throws Exception {
    assertEquals(TerrainMaterial.RALLY_FINE.asphaltPath(),TerrainMaterial.PAVED.asphaltPath());
    try(InputStream input=TerrainMaterialTest.class.getClassLoader()
        .getResourceAsStream(TerrainMaterial.RALLY_FINE.asphaltPath())) {
      assertNotNull(input);
      BufferedImage image=ImageIO.read(input);
      assertEquals(512,image.getWidth());assertEquals(512,image.getHeight());
      double mean=0, square=0, seams=0, neighbours=0;
      for(int y=0;y<512;y++)for(int x=0;x<512;x++) {
        int rgb=image.getRGB(x,y),g=(rgb>>8)&255;
        assertTrue(Math.abs(((rgb>>16)&255)-g)<=2 && Math.abs((rgb&255)-g)<=2);
        mean+=g;square+=g*g;
      }
      mean/=512*512;square/=512*512;
      double sigma=Math.sqrt(square-mean*mean);
      assertTrue(mean>65 && mean<87,"dark asphalt, not black or concrete");
      assertTrue(sigma>3 && sigma<10,"fine grain and tonal variation without excessive noise");
      for(int i=0;i<512;i++){
        seams+=Math.abs(((image.getRGB(0,i)>>8)&255)-((image.getRGB(511,i)>>8)&255));
        seams+=Math.abs(((image.getRGB(i,0)>>8)&255)-((image.getRGB(i,511)>>8)&255));
        neighbours+=Math.abs(((image.getRGB(255,i)>>8)&255)-((image.getRGB(256,i)>>8)&255));
        neighbours+=Math.abs(((image.getRGB(i,255)>>8)&255)-((image.getRGB(i,256)>>8)&255));
      }
      assertTrue(seams<=neighbours*1.35,"wrapped boundary no stronger than a typical interior edge");
    }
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
        () -> new TerrainMaterial(null, "asphalt.png", 512f, "sand.png", 96f));
    assertThrows(IllegalArgumentException.class,
        () -> new TerrainMaterial("", "asphalt.png", 512f, "sand.png", 96f));
    assertThrows(IllegalArgumentException.class,
        () -> new TerrainMaterial("grass.png", " ", 512f, "sand.png", 96f));
    assertThrows(IllegalArgumentException.class,
        () -> new TerrainMaterial("grass.png", "asphalt.png", 0f, "sand.png", 96f));
    assertThrows(IllegalArgumentException.class,
        () -> new TerrainMaterial("grass.png", "asphalt.png", Float.NaN, "sand.png", 96f));
    assertThrows(IllegalArgumentException.class,
        () -> new TerrainMaterial("grass.png", "asphalt.png", 512f, " ", 96f));
    assertThrows(IllegalArgumentException.class,
        () -> new TerrainMaterial("grass.png", "asphalt.png", 512f, "sand.png", 0f));
    assertThrows(NullPointerException.class,
        () -> new TerrainMaterial("grass.png", "asphalt.png", 512f, null, 96f));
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
