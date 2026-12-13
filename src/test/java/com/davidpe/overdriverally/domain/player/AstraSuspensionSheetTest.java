package com.davidpe.overdriverally.domain.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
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

/**
 * OVE-155/156 six-set contract: three base sets (existing, unchanged) plus three auxiliary
 * suspension sets of exactly three steering poses each, selected as a single pose per frame.
 */
class AstraSuspensionSheetTest {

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
  void diveRollLeftAndRollRightSelectDominantAxis() {
    assertEquals(FrameSet.NOSE_DIVE, Astra.suspensionSet(-0.8f, 0.1f, null));
    assertEquals(FrameSet.ROLL_LEFT, Astra.suspensionSet(0f, 0.8f, null));
    assertEquals(FrameSet.ROLL_RIGHT, Astra.suspensionSet(0.1f, -0.8f, null));
    assertEquals(FrameSet.NOSE_DIVE, Astra.suspensionSet(-0.9f, 0.4f, null),
        "pitch and roll may coexist: the dominant axis wins");
    assertNull(Astra.suspensionSet(0.5f, 0.1f, null),
        "squat (positive pitch) has no auxiliary set");
    assertNull(Astra.suspensionSet(0f, 0f, null), "neutral draws the base sprite only");
  }

  @Test
  void hysteresisRetainsPreviousSetWithinExitBand() {
    assertEquals(FrameSet.ROLL_LEFT,
        Astra.suspensionSet(0f, 0.30f, FrameSet.ROLL_LEFT),
        "0.30 is above the 0.24 exit band");
    assertNull(Astra.suspensionSet(0f, 0.10f, FrameSet.ROLL_LEFT),
        "0.10 is below the exit band");
    assertEquals(FrameSet.NOSE_DIVE,
        Astra.suspensionSet(-0.30f, 0f, FrameSet.NOSE_DIVE));
  }

  @Test
  void auxiliarySheetsLoadAsSinglePoseSetsWhenPresent() {
    AstraSuspensionSheet sheet = AstraSuspensionSheet.tryLoad();
    assertTrue(sheet.available(),
        "orchestrator-generated auxiliary sheets load in the gameplay classpath");
    for (FrameSet set : FrameSet.values()) {
      for (Astra.SteeringPose pose : Astra.SteeringPose.values()) {
        assertTrue(sheet.region(set, pose) != null, set + "/" + pose + " frame present");
      }
    }
    sheet.dispose();
    sheet.dispose();
    assertFalse(sheet.available(), "dispose is idempotent");
  }

  @Test
  void auxiliaryPathsKeepBaseAtlasesAndProductIdentity() {
    assertTrue(AstraSuspensionSheet.ROLL_LEFT_INTERNAL_PATH.endsWith("astra-suspension-roll-left-v1.png"));
    assertTrue(AstraSuspensionSheet.ROLL_RIGHT_INTERNAL_PATH.endsWith("astra-suspension-roll-right-v1.png"));
    assertTrue(AstraSuspensionSheet.NOSE_DIVE_INTERNAL_PATH.endsWith("astra-suspension-nose-dive-v1.png"));
    assertEquals("assets/images/vehicles/astra-sprite-sheet-v1.png",
        AstraSpriteSheet.INTERNAL_PATH, "base normal set unchanged");
    assertEquals(3, AstraSuspensionSheet.FrameSet.values().length,
        "exactly three auxiliary sets (roll left, roll right, nose dive)");
  }
}
