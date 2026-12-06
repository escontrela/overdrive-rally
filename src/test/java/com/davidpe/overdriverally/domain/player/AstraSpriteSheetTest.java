package com.davidpe.overdriverally.domain.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.Files;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.davidpe.overdriverally.infrastructure.gdx.HeadlessGdx;
import java.io.File;
import java.lang.reflect.Proxy;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** OVE-101: both atlases are preloaded once and selected by pose + brake-light flag. */
class AstraSpriteSheetTest {

  private static Files previousFiles;

  @BeforeAll
  static void installHeadlessGlobals() {
    HeadlessGdx.install();
    previousFiles = Gdx.files;
    Gdx.files = (Files) Proxy.newProxyInstance(
        Files.class.getClassLoader(), new Class<?>[] {Files.class},
        (proxy, method, args) -> {
          if (method.getName().equals("internal") && args != null && args.length == 1) {
            return new FileHandle(new File("src/main/resources", (String) args[0]));
          }
          return null;
        });
  }

  @AfterAll
  static void restoreHeadlessGlobals() {
    Gdx.files = previousFiles;
    HeadlessGdx.restore();
  }

  @Test
  void loadsBothAtlasesAndSelectsNormalBrakingOrReversePerPose() {
    AstraSpriteSheet sprites = new AstraSpriteSheet();
    try {
      assertEquals(AstraSpriteLayout.measured().pivotPxX(), sprites.layout().pivotPxX(), 1e-4f);
      assertEquals(AstraSpriteLayout.measured().pivotPxY(), sprites.layout().pivotPxY(), 1e-4f);
      assertEquals(AstraSpriteSheet.CELL_WIDTH, sprites.region(Astra.SteeringPose.STRAIGHT).getRegionWidth());

      for (Astra.SteeringPose pose : Astra.SteeringPose.values()) {
        var normal = sprites.region(pose, false);
        var braking = sprites.region(pose, true);
        var reverse = sprites.region(pose, Astra.LightState.REVERSE);
        assertSame(normal, sprites.region(pose), "region(pose) remains the normal sheet");
        assertSame(normal, sprites.region(pose, Astra.LightState.NORMAL));
        assertSame(braking, sprites.region(pose, Astra.LightState.BRAKING));
        assertNotSame(normal.getTexture(), braking.getTexture(), "separate preloaded textures");
        assertNotSame(normal.getTexture(), reverse.getTexture(), "reverse is a separate texture");
        assertNotSame(braking.getTexture(), reverse.getTexture());
        for (com.badlogic.gdx.graphics.g2d.TextureRegion cell
            : new com.badlogic.gdx.graphics.g2d.TextureRegion[] {normal, braking, reverse}) {
          assertEquals(normal.getRegionWidth(), cell.getRegionWidth(), "same cell width");
          assertEquals(normal.getRegionHeight(), cell.getRegionHeight(), "same cell height");
          assertEquals(normal.getU(), cell.getU(), 1e-6f, "same region U");
          assertEquals(normal.getV(), cell.getV(), 1e-6f, "same region V");
        }
        assertEquals(AstraSpriteSheet.CELL_WIDTH, normal.getRegionWidth());
        assertEquals(AstraSpriteSheet.CELL_HEIGHT, normal.getRegionHeight());
      }
      assertTrue(sprites.layout().scaleWorldPerPixel() > 0f, "scale preserved");
    } finally {
      sprites.dispose();
    }
  }
}
