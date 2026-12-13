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
 * OVE-155 pixel validation of the three orchestrator-generated auxiliary sets
 * (ROLL_LEFT/ROLL_RIGHT/NOSE_DIVE): exact 2172x724 RGBA canvases, three registered cells in
 * STRAIGHT/LEFT/RIGHT order with base-aligned silhouettes, steering-varying wheels, distinct
 * body tilt and unlit lamps (lit lamps are composed from the base sets at draw time).
 */
class AstraSuspensionAtlasTest {

  private static final int CELL = AstraSpriteSheet.CELL_WIDTH;
  private static final int CELLS = AstraSpriteSheet.FRAME_COUNT;
  private static final String[] AUX_PATHS = {
      AstraSuspensionSheet.ROLL_LEFT_INTERNAL_PATH,
      AstraSuspensionSheet.ROLL_RIGHT_INTERNAL_PATH,
      AstraSuspensionSheet.NOSE_DIVE_INTERNAL_PATH,
  };

  private final BufferedImage base = load(AstraSpriteSheet.INTERNAL_PATH);
  private final BufferedImage braking = load(AstraSpriteSheet.BRAKING_INTERNAL_PATH);

  @Test
  void auxiliarySheetsAre2172x724Rgba() {
    for (String path : AUX_PATHS) {
      BufferedImage image = load(path);
      assertEquals(CELL * CELLS, image.getWidth(), path + " width");
      assertEquals(CELL, image.getHeight(), path + " height");
      assertEquals(6, image.getType(), path + " TYPE_INT_ARGB (8-bit RGBA)");
    }
  }

  @Test
  void silhouettesStayRegisteredToTheBasePoses() {
    AstraSpriteLayout layout = AstraSpriteLayout.measured();
    for (String path : AUX_PATHS) {
      BufferedImage image = load(path);
      for (SteeringPose pose : SteeringPose.values()) {
        VisibleBoundsPx expected = layout.visibleBoundsPx(pose);
        VisibleBoundsPx actual = visibleBounds(image, pose.ordinal());
        double centerDx = Math.abs(actual.centerXPx() - expected.centerXPx());
        double centerDy = Math.abs(actual.centerYPx() - expected.centerYPx());
        assertTrue(centerDx <= 45.0 && centerDy <= 45.0,
            path + " " + pose + " center drift dx=" + centerDx + " dy=" + centerDy
                + " expected=" + expected + " actual=" + actual);
        assertTrue(Math.abs(actual.widthPx() - expected.widthPx()) <= 70
                && Math.abs(actual.heightPx() - expected.heightPx()) <= 70,
            path + " " + pose + " size drift expected=" + expected + " actual=" + actual);
      }
    }
  }

  @Test
  void steeringVariesBetweenCellsAndBodyTiltDiffersFromBase() {
    for (String path : AUX_PATHS) {
      BufferedImage image = load(path);
      long straightVsLeft = differingPixels(image, 0, image, 1);
      long straightVsRight = differingPixels(image, 0, image, 2);
      assertTrue(straightVsLeft > 500 && straightVsRight > 500,
          path + " steering cells must differ (wheels): " + straightVsLeft + "/" + straightVsRight);
      for (int cell = 0; cell < CELLS; cell++) {
        long vsBase = differingPixels(image, cell, base, cell);
        assertTrue(vsBase > 5000,
            path + " cell " + cell + " must carry its own body tilt vs base: " + vsBase);
      }
    }
  }

  @Test
  void auxiliaryLampsStayUnlitVersusTheBrakingSheet() {
    for (String path : AUX_PATHS) {
      BufferedImage image = load(path);
      for (int cell = 0; cell < CELLS; cell++) {
        for (int[] box : AstraSpriteSheet.LAMP_BOXES) {
          long auxRed = redDominance(image, cell, box);
          long brakingRed = redDominance(braking, cell, box);
          assertTrue(auxRed <= brakingRed,
              path + " cell " + cell + " lamps must stay unlit vs braking sheet: auxRed="
                  + auxRed + " brakingRed=" + brakingRed);
        }
      }
    }
  }

  private static long differingPixels(BufferedImage a, int cellA, BufferedImage b, int cellB) {
    long diff = 0;
    int offA = cellA * CELL;
    int offB = cellB * CELL;
    for (int y = 0; y < CELL; y++) {
      for (int x = 0; x < CELL; x++) {
        if (a.getRGB(offA + x, y) != b.getRGB(offB + x, y)) {
          diff++;
        }
      }
    }
    return diff;
  }

  private static long redDominance(BufferedImage image, int cell, int[] box) {
    int offsetX = cell * CELL;
    long total = 0;
    for (int y = box[1]; y <= box[3]; y++) {
      for (int x = box[0]; x <= box[2]; x++) {
        int argb = image.getRGB(offsetX + x, y);
        total += Math.max(0, red(argb) - Math.max(green(argb), blue(argb)));
      }
    }
    return total;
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

  private static BufferedImage load(String path) {
    try (InputStream in = AstraSuspensionSheet.class.getClassLoader().getResourceAsStream(path)) {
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
