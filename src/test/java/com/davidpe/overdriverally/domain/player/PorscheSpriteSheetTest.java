package com.davidpe.overdriverally.domain.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.Files;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.davidpe.overdriverally.domain.player.AstraSuspensionSheet.FrameSet;
import com.davidpe.overdriverally.infrastructure.gdx.HeadlessGdx;
import java.io.File;
import java.lang.reflect.Proxy;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** OVE-175: the Porsche art set loads through the same sheet classes as Astra, with its own
 * layout, lamp boxes and suspension sets, leaving the Astra defaults untouched. */
class PorscheSpriteSheetTest {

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
  void porscheSheetSelectsPosesAndLightsWithItsOwnLayoutAndLampPatches() {
    AstraSpriteSheet sprites = new AstraSpriteSheet(AstraSpriteSheet.PORSCHE);
    try {
      assertEquals(AstraSpriteLayout.measuredPorsche().pivotPxX(), sprites.layout().pivotPxX(), 1e-4f);
      assertEquals(2, sprites.lampBoxes().length);
      for (Astra.SteeringPose pose : Astra.SteeringPose.values()) {
        var normal = sprites.region(pose, Astra.LightState.NORMAL);
        var braking = sprites.region(pose, Astra.LightState.BRAKING);
        var reverse = sprites.region(pose, Astra.LightState.REVERSE);
        assertSame(normal, sprites.region(pose));
        assertNotSame(normal.getTexture(), braking.getTexture());
        assertNotSame(normal.getTexture(), reverse.getTexture());
        assertEquals(724, normal.getRegionWidth());
        assertEquals(724, normal.getRegionHeight());
        // Cached lit patches exist for both Porsche lamp boxes and no third box.
        assertTrue(sprites.lampPatch(pose, Astra.LightState.BRAKING, 0) != null);
        assertTrue(sprites.lampPatch(pose, Astra.LightState.REVERSE, 1) != null);
      }
      org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
          () -> sprites.lampPatch(Astra.SteeringPose.STRAIGHT, Astra.LightState.BRAKING, 2));
    } finally {
      sprites.dispose();
    }
  }

  @Test
  void porscheSuspensionSetsLoadAsThreePosesEach() {
    AstraSuspensionSheet sheet = AstraSuspensionSheet.tryLoad(AstraSpriteSheet.PORSCHE);
    assertTrue(sheet.available(), "Porsche auxiliary roll/nose sets load from the committed art");
    for (FrameSet set : FrameSet.values()) {
      for (Astra.SteeringPose pose : Astra.SteeringPose.values()) {
        assertTrue(sheet.region(set, pose) != null, set + "/" + pose + " frame present");
      }
    }
    sheet.dispose();
    sheet.dispose();
    assertFalse(sheet.available(), "dispose is idempotent, like the Astra sheet");
  }

  @Test
  void astraDefaultsStayTheHistoricalSets() {
    AstraSpriteSheet astra = new AstraSpriteSheet();
    try {
      assertSame(AstraSpriteSheet.ASTRA, astra.art());
      assertEquals(3, astra.lampBoxes().length);
    } finally {
      astra.dispose();
    }
    assertEquals(3, AstraSpriteSheet.LAMP_BOXES.length, "Astra keeps its three lamp boxes");
    assertEquals("assets/images/vehicles/astra-sprite-sheet-v1.png",
        AstraSpriteSheet.ASTRA.normalPath());
    assertEquals("assets/images/vehicles/porsche-911-carrera-sprite-sheet-v1.png",
        AstraSpriteSheet.PORSCHE.normalPath());
    assertTrue(AstraSpriteSheet.PORSCHE.rollLeftPath().endsWith("-roll-left-v1.png"));
    assertTrue(AstraSpriteSheet.PORSCHE.rollRightPath().endsWith("-roll-right-v1.png"));
    assertTrue(AstraSpriteSheet.PORSCHE.noseDivePath().endsWith("-nose-dive-v1.png"));
  }
}
