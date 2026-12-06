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
 * OVE-100/102 pixel contract: the production braking sheet is the exact normal atlas outside the
 * three local lamp/halo rectangles, keeps the original alpha everywhere, and still changes every
 * lamp in all three poses.
 */
class AstraBrakingAtlasTest {

  private static final int CELL = AstraSpriteSheet.CELL_WIDTH;
  private static final int CELLS = AstraSpriteSheet.FRAME_COUNT;

  // Same masks documented and used by scripts/ComposeAstraBrakingAtlas.java.
  private static final int[] LEFT_LAMP = {215, 533, 318, 645};
  private static final int[] RIGHT_LAMP = {402, 531, 510, 643};
  private static final int[] CENTER_LAMP = {318, 531, 406, 583};

  private final BufferedImage original = load(AstraSpriteSheet.INTERNAL_PATH);
  private final BufferedImage braking = load(AstraSpriteSheet.BRAKING_INTERNAL_PATH);

  @Test
  void productionAtlasesAre2172x724RgbaInStraightLeftRightOrder() throws Exception {
    for (BufferedImage image : new BufferedImage[] {original, braking}) {
      assertEquals(CELL * CELLS, image.getWidth());
      assertEquals(CELL, image.getHeight());
      assertEquals(6, image.getType(), "TYPE_INT_ARGB (8-bit RGBA)");
    }
    assertEquals(AstraSpriteSheet.CELL_WIDTH, 724);
    assertEquals(AstraSpriteSheet.CELL_HEIGHT, 724);
    assertEquals(3, Astra.SteeringPose.values().length);
    assertEquals(SteeringPose.STRAIGHT, Astra.SteeringPose.values()[0]);
    assertEquals(SteeringPose.LEFT, Astra.SteeringPose.values()[1]);
    assertEquals(SteeringPose.RIGHT, Astra.SteeringPose.values()[2]);
  }

  @Test
  void originalAlphaIsPreservedEverywhere() {
    int mismatches = 0;
    for (int y = 0; y < CELL; y++) {
      for (int x = 0; x < CELL * CELLS; x++) {
        if (alpha(original.getRGB(x, y)) != alpha(braking.getRGB(x, y))) {
          mismatches++;
        }
      }
    }
    assertEquals(0, mismatches, "braking atlas must keep the original alpha bit-for-bit");
  }

  @Test
  void everyPixelOutsideTheLocalLampRegionsIsByteIdentical() {
    int changedOutside = 0;
    for (int cell = 0; cell < CELLS; cell++) {
      int offsetX = cell * CELL;
      for (int y = 0; y < CELL; y++) {
        for (int x = 0; x < CELL; x++) {
          if (!insideAllowedRegion(x, y)
              && original.getRGB(offsetX + x, y) != braking.getRGB(offsetX + x, y)) {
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
            if (original.getRGB(offsetX + x, y) != braking.getRGB(offsetX + x, y)) {
              changed++;
            }
          }
        }
        assertTrue(changed > 100,
            "pose " + cell + " lamp " + box[0] + "," + box[1] + " must show a lit change");
      }
    }
  }

  @Test
  void lampCoresAreBrighterRedAndHotterInTheBrakingSheet() {
    for (int cell = 0; cell < CELLS; cell++) {
      int offsetX = cell * CELL;
      for (int[] box : new int[][] {LEFT_LAMP, RIGHT_LAMP, CENTER_LAMP}) {
        int originalRed = 0;
        int brakingRed = 0;
        int originalHot = 0;
        int brakingHot = 0;
        for (int y = box[1]; y <= box[3]; y++) {
          for (int x = box[0]; x <= box[2]; x++) {
            int before = original.getRGB(offsetX + x, y);
            int after = braking.getRGB(offsetX + x, y);
            originalRed += Math.max(0, red(before) - Math.max(green(before), blue(before)));
            brakingRed += Math.max(0, red(after) - Math.max(green(after), blue(after)));
            if (luminance(before) > 190 && red(before) > 180) {
              originalHot++;
            }
            if (luminance(after) > 190 && red(after) > 180) {
              brakingHot++;
            }
          }
        }
        assertTrue(brakingRed > originalRed,
            "braking red-dominance must increase in every lamp region");
        assertTrue(brakingHot > originalHot,
            "braking hot core must be more luminous in every lamp region");
      }
    }
  }

  @Test
  void visibleBoundsPivotAndScaleRemainTheOriginalOnes() {
    AstraSpriteLayout layout = AstraSpriteLayout.measured();
    for (SteeringPose pose : SteeringPose.values()) {
      VisibleBoundsPx expected = layout.visibleBoundsPx(pose);
      assertEquals(expected, visibleBounds(original, pose.ordinal()),
          "original measured bounds for " + pose);
      assertEquals(expected, visibleBounds(braking, pose.ordinal()),
          "braking atlas must keep the " + pose + " silhouette");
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
  private static double luminance(int argb) {
    return 0.2126 * red(argb) + 0.7152 * green(argb) + 0.0722 * blue(argb);
  }
}
