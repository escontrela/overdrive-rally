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
  void loadsBothAtlasesAndSelectsNormalOrBrakingPerPose() {
    AstraSpriteSheet sprites = new AstraSpriteSheet();
    try {
      assertEquals(AstraSpriteLayout.measured().pivotPxX(), sprites.layout().pivotPxX(), 1e-4f);
      assertEquals(AstraSpriteLayout.measured().pivotPxY(), sprites.layout().pivotPxY(), 1e-4f);
      assertEquals(AstraSpriteSheet.CELL_WIDTH, sprites.region(Astra.SteeringPose.STRAIGHT).getRegionWidth());

      for (Astra.SteeringPose pose : Astra.SteeringPose.values()) {
        var normal = sprites.region(pose, false);
        var braking = sprites.region(pose, true);
        assertSame(normal, sprites.region(pose), "region(pose) remains the normal sheet");
        assertNotSame(normal.getTexture(), braking.getTexture(), "separate preloaded textures");
        assertEquals(normal.getRegionWidth(), braking.getRegionWidth(), "same cell width");
        assertEquals(normal.getRegionHeight(), braking.getRegionHeight(), "same cell height");
        assertEquals(normal.getU(), braking.getU(), 1e-6f, "same region U");
        assertEquals(normal.getV(), braking.getV(), 1e-6f, "same region V");
        assertEquals(AstraSpriteSheet.CELL_WIDTH, normal.getRegionWidth());
        assertEquals(AstraSpriteSheet.CELL_HEIGHT, normal.getRegionHeight());
      }
      assertTrue(sprites.layout().scaleWorldPerPixel() > 0f, "scale preserved");
    } finally {
      sprites.dispose();
    }
  }
}
