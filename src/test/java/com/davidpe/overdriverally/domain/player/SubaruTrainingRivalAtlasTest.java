package com.davidpe.overdriverally.domain.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.player.Astra.SteeringPose;
import com.davidpe.overdriverally.domain.player.AstraSpriteLayout.VisibleBoundsPx;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/** Pixel contract for the rival-only PO Subaru art and its deterministic derived light/suspension sets. */
class SubaruTrainingRivalAtlasTest {
  private static final int CELL = AstraSpriteSheet.CELL_WIDTH;
  private static final int[][] BOUNDS = {
      {205, 48, 518, 668}, {199, 48, 524, 669}, {198, 48, 525, 668},
  };
  private static final BufferedImage[] SHEETS = {
      load(AstraSpriteSheet.SUBARU_IMPREZA_GC8_TRAINING_RIVAL.normalPath()),
      load(AstraSpriteSheet.SUBARU_IMPREZA_GC8_TRAINING_RIVAL.brakingPath()),
      load(AstraSpriteSheet.SUBARU_IMPREZA_GC8_TRAINING_RIVAL.reversePath()),
      load(AstraSpriteSheet.SUBARU_IMPREZA_GC8_TRAINING_RIVAL.rollLeftPath()),
      load(AstraSpriteSheet.SUBARU_IMPREZA_GC8_TRAINING_RIVAL.rollRightPath()),
      load(AstraSpriteSheet.SUBARU_IMPREZA_GC8_TRAINING_RIVAL.noseDivePath()),
  };

  @Test
  void allSixSheetsHaveRegisteredThreePoseRgbaAtlases() {
    for (BufferedImage sheet : SHEETS) {
      assertEquals(CELL * 3, sheet.getWidth());
      assertEquals(CELL, sheet.getHeight());
      assertEquals(4, sheet.getColorModel().getNumComponents());
    }
    AstraSpriteLayout layout = AstraSpriteLayout.measuredSubaru();
    for (SteeringPose pose : SteeringPose.values()) {
      VisibleBoundsPx actual = visibleBounds(SHEETS[0], pose.ordinal());
      int[] expected = BOUNDS[pose.ordinal()];
      assertEquals(expected[0], actual.minX());
      assertEquals(expected[1], actual.minY());
      assertEquals(expected[2], actual.maxX());
      assertEquals(expected[3], actual.maxY());
      assertEquals(362f, (actual.minX() + actual.maxX() + 1) / 2f, 1.5f,
          "all steering poses share the horizontal pivot");
      assertEquals(358.5f, (actual.minY() + actual.maxY() + 1) / 2f, 1.0f,
          "all steering poses share the vertical pivot");
      assertTrue(actual.heightPx() >= 620 && actual.heightPx() <= 622);
      assertEquals(layout.visibleBoundsPx(pose), actual);
    }
    assertEquals(AstraSpriteLayout.measured().scaleWorldPerPixel(), layout.scaleWorldPerPixel(),
        1e-6f, "Subaru keeps the existing 64-world-unit render length");
    assertEquals(2, AstraSpriteSheet.SUBARU_IMPREZA_GC8_TRAINING_RIVAL.lampBoxes().length);
    assertEquals(225, AstraSpriteSheet.SUBARU_IMPREZA_GC8_TRAINING_RIVAL.lampBoxes()[0][0]);
    assertEquals(498, AstraSpriteSheet.SUBARU_IMPREZA_GC8_TRAINING_RIVAL.lampBoxes()[1][2]);
  }

  @Test
  void originalSubaruSteeringPosesRemainDistinctAndBlue() {
    for (int pose = 1; pose < 3; pose++) {
      assertTrue(differences(SHEETS[0], 0, pose) > 10_000,
          "authored steering pose " + pose + " must be retained");
    }
    int hood = SHEETS[0].getRGB(CELL + 362, 230);
    assertTrue(blue(hood) > red(hood), "the original GC8 blue body must remain blue");
  }

  @Test
  void brakeAndReverseMasksChangeOnlyTheTwoRealTailLampAreas() {
    int[][] boxes = AstraSpriteSheet.SUBARU_IMPREZA_GC8_TRAINING_RIVAL.lampBoxes();
    for (int pose = 0; pose < 3; pose++) {
      for (int mode = 1; mode <= 2; mode++) {
        for (int y = 0; y < CELL; y++) for (int x = 0; x < CELL; x++) {
          int normal = SHEETS[0].getRGB(pose * CELL + x, y);
          int lit = SHEETS[mode].getRGB(pose * CELL + x, y);
          assertEquals(alpha(normal), alpha(lit), "lights preserve authored alpha");
          if (normal != lit) assertTrue(insideAny(boxes, x, y), "lights stay inside their masks");
        }
        for (int[] box : boxes) assertTrue(differencesInBox(SHEETS[mode], SHEETS[0], pose, box) >= 35,
            "both rear lamp housings must light for mode " + mode);
      }
    }
    int[] left = boxes[0], right = boxes[1];
    assertEquals(CELL - 1 - left[2], right[0], "tail-lamp masks mirror about the car centre");
    assertEquals(CELL - 1 - left[0], right[2], "tail-lamp masks mirror about the car centre");
  }

  @Test
  void suspensionAtlasesKeepLampHousingAndAddSeparateBodyPoses() {
    int[][] boxes = AstraSpriteSheet.SUBARU_IMPREZA_GC8_TRAINING_RIVAL.lampBoxes();
    for (int mode = 3; mode < SHEETS.length; mode++) for (int pose = 0; pose < 3; pose++) {
      assertTrue(differences(SHEETS[mode], pose, SHEETS[0], pose) > 500,
          "suspension atlas carries a body pose");
      for (int[] box : boxes) assertEquals(0, differencesInBox(SHEETS[mode], SHEETS[0], pose, box),
          "unlit housing must align for runtime lamp patches");
    }
  }

  private static boolean insideAny(int[][] boxes, int x, int y) {
    for (int[] b : boxes) if (x >= b[0] && x <= b[2] && y >= b[1] && y <= b[3]) return true;
    return false;
  }
  private static int differencesInBox(BufferedImage a, BufferedImage b, int pose, int[] box) {
    int count = 0;
    for (int y = box[1]; y <= box[3]; y++) for (int x = box[0]; x <= box[2]; x++)
      if (a.getRGB(pose * CELL + x, y) != b.getRGB(pose * CELL + x, y)) count++;
    return count;
  }
  private static int differences(BufferedImage a, int poseA, int poseB) {
    return differences(a, poseA, SHEETS[0], poseB);
  }
  private static int differences(BufferedImage a, int poseA, BufferedImage b, int poseB) {
    int count = 0;
    for (int y = 0; y < CELL; y++) for (int x = 0; x < CELL; x++)
      if (a.getRGB(poseA * CELL + x, y) != b.getRGB(poseB * CELL + x, y)) count++;
    return count;
  }
  private static VisibleBoundsPx visibleBounds(BufferedImage image, int pose) {
    int minX = CELL, minY = CELL, maxX = -1, maxY = -1;
    for (int y = 0; y < CELL; y++) for (int x = 0; x < CELL; x++)
      if (alpha(image.getRGB(pose * CELL + x, y)) >= AstraSpriteLayout.ALPHA_VISIBLE_THRESHOLD) {
        minX = Math.min(minX, x); minY = Math.min(minY, y);
        maxX = Math.max(maxX, x); maxY = Math.max(maxY, y);
      }
    return new VisibleBoundsPx(minX, minY, maxX, maxY);
  }
  private static BufferedImage load(String path) {
    try (InputStream in = SubaruTrainingRivalAtlasTest.class.getClassLoader().getResourceAsStream(path)) {
      if (in == null) throw new IllegalStateException("missing test resource " + path);
      return ImageIO.read(in);
    } catch (Exception e) { throw new IllegalStateException("cannot read " + path, e); }
  }
  private static int alpha(int c) { return c >>> 24 & 255; }
  private static int red(int c) { return c >>> 16 & 255; }
  private static int blue(int c) { return c & 255; }
}
