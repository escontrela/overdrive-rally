package com.davidpe.overdriverally.domain.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.player.Astra.SteeringPose;
import com.davidpe.overdriverally.domain.player.AstraSpriteLayout.VisibleBoundsPx;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/**
 * OVE-114 pixel contract: the production reverse sheet is the exact normal atlas outside the
 * three local lamp/halo rectangles, keeps original alpha everywhere, preserves the original
 * silhouette/pivot, and turns every rear lamp white in all three poses.
 */
class AstraReverseAtlasTest {

  private static final int CELL = AstraSpriteSheet.CELL_WIDTH;
  private static final int CELLS = AstraSpriteSheet.FRAME_COUNT;

  // Same masks documented and used by scripts/ComposeAstraReverseAtlas.java.
  private static final int[] LEFT_LAMP = {215, 533, 318, 645};
  private static final int[] RIGHT_LAMP = {402, 531, 510, 643};
  private static final int[] CENTER_LAMP = {318, 531, 406, 583};

  private final BufferedImage normal = load(AstraSpriteSheet.INTERNAL_PATH);
  private final BufferedImage braking = load(AstraSpriteSheet.BRAKING_INTERNAL_PATH);
  private final BufferedImage reverse = load(AstraSpriteSheet.REVERSE_INTERNAL_PATH);

  @Test
  void productionReverseAtlasIs2172x724RgbaInStraightLeftRightOrder() throws Exception {
    for (BufferedImage image : new BufferedImage[] {normal, reverse}) {
      assertEquals(CELL * CELLS, image.getWidth());
      assertEquals(CELL, image.getHeight());
      assertEquals(6, image.getType(), "TYPE_INT_ARGB (8-bit RGBA)");
    }
    assertEquals(3, Astra.SteeringPose.values().length);
  }

  @Test
  void originalAlphaIsPreservedEverywhere() {
    int mismatches = 0;
    for (int y = 0; y < CELL; y++) {
      for (int x = 0; x < CELL * CELLS; x++) {
        if (alpha(normal.getRGB(x, y)) != alpha(reverse.getRGB(x, y))) {
          mismatches++;
        }
      }
    }
    assertEquals(0, mismatches, "reverse atlas must keep the original alpha bit-for-bit");
  }

  @Test
  void everyPixelOutsideTheLocalLampRegionsIsByteIdenticalToNormal() {
    int changedOutside = 0;
    for (int cell = 0; cell < CELLS; cell++) {
      int offsetX = cell * CELL;
      for (int y = 0; y < CELL; y++) {
        for (int x = 0; x < CELL; x++) {
          if (!insideAllowedRegion(x, y)
              && normal.getRGB(offsetX + x, y) != reverse.getRGB(offsetX + x, y)) {
            changedOutside++;
          }
        }
      }
    }
    assertEquals(0, changedOutside, "no car geometry may change outside lamp/halo regions");
  }

  @Test
  void everyLampChangesInEveryPose() {
    for (int cell = 0; cell < CELLS; cell++) {
      int offsetX = cell * CELL;
      for (int[] box : new int[][] {LEFT_LAMP, RIGHT_LAMP, CENTER_LAMP}) {
        int changed = 0;
        for (int y = box[1]; y <= box[3]; y++) {
          for (int x = box[0]; x <= box[2]; x++) {
            if (normal.getRGB(offsetX + x, y) != reverse.getRGB(offsetX + x, y)) {
              changed++;
            }
          }
        }
        assertTrue(changed > 100,
            "pose " + cell + " lamp " + box[0] + "," + box[1] + " must show a reverse change");
      }
    }
  }

  @Test
  void reverseLampsAreWhiteInsteadOfRedInEveryPose() {
    for (int cell = 0; cell < CELLS; cell++) {
      int offsetX = cell * CELL;
      for (int[] box : new int[][] {LEFT_LAMP, RIGHT_LAMP, CENTER_LAMP}) {
        int brakingRedDominant = 0;
        int reverseRedDominant = 0;
        int reverseBrightWhite = 0;
        for (int y = box[1]; y <= box[3]; y++) {
          for (int x = box[0]; x <= box[2]; x++) {
            int before = braking.getRGB(offsetX + x, y);
            int after = reverse.getRGB(offsetX + x, y);
            if (redDominant(before)) brakingRedDominant++;
            if (redDominant(after)) reverseRedDominant++;
            if (red(after) > 180 && green(after) > 180 && blue(after) > 180) {
              reverseBrightWhite++;
            }
          }
        }
        assertTrue(reverseRedDominant < brakingRedDominant,
            "red dominance must drop in every reverse lamp region");
        assertTrue(reverseBrightWhite > 100,
            "every reverse lamp must contain a visible white core");
      }
    }
  }

  @Test
  void visibleBoundsPivotAndScaleRemainTheOriginalOnes() {
    AstraSpriteLayout layout = AstraSpriteLayout.measured();
    for (SteeringPose pose : SteeringPose.values()) {
      VisibleBoundsPx expected = layout.visibleBoundsPx(pose);
      assertEquals(expected, visibleBounds(normal, pose.ordinal()),
          "original measured bounds for " + pose);
      assertEquals(expected, visibleBounds(reverse, pose.ordinal()),
          "reverse atlas must keep the " + pose + " silhouette");
    }
    assertEquals(64.0f, layout.visibleLengthWorld(SteeringPose.STRAIGHT), 1e-4f);
  }

  private static VisibleBoundsPx visibleBounds(BufferedImage image, int cell) {
    int offsetX = cell * CELL;
    int minX = CELL;
    int minY = CELL;
    int maxX = -1;
    int maxY = -1;
    for (int y = 0; y < CELL; y++) {
      for (int x = 0; x < CELL; x++) {
        if (alpha(image.getRGB(offsetX + x, y)) >= AstraSpriteLayout.ALPHA_VISIBLE_THRESHOLD) {
          minX = Math.min(minX, x);
          minY = Math.min(minY, y);
          maxX = Math.max(maxX, x);
          maxY = Math.max(maxY, y);
        }
      }
    }
    return new VisibleBoundsPx(minX, minY, maxX, maxY);
  }

  private static boolean redDominant(int argb) {
    return red(argb) > green(argb) + 20 && red(argb) > blue(argb) + 20;
  }

  private static boolean insideAllowedRegion(int x, int y) {
    return inside(LEFT_LAMP, x, y) || inside(RIGHT_LAMP, x, y) || inside(CENTER_LAMP, x, y);
  }

  private static boolean inside(int[] box, int x, int y) {
    return x >= box[0] && x <= box[2] && y >= box[1] && y <= box[3];
  }

  private static BufferedImage load(String path) {
    try (InputStream in = AstraSpriteSheet.class.getClassLoader().getResourceAsStream(path)) {
      if (in == null) {
        throw new IllegalStateException("missing test resource " + path);
      }
      return ImageIO.read(in);
    } catch (Exception e) {
      throw new IllegalStateException("cannot read " + path, e);
    }
  }

  private static int alpha(int argb) { return (argb >>> 24) & 0xFF; }
  private static int red(int argb) { return (argb >> 16) & 0xFF; }
  private static int green(int argb) { return (argb >> 8) & 0xFF; }
  private static int blue(int argb) { return argb & 0xFF; }
}
