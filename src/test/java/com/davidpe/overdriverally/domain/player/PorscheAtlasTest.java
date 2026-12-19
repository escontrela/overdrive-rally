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
 * OVE-175 pixel contract for the published Porsche atlases (commit ed7a62e): six 2172x724 RGBA
 * sheets, three registered cells each, braking/reverse differences confined to the published
 * lamp boxes, suspension sets that keep those lamp housings unlit, and silhouettes registered
 * to the normal poses.
 */
class PorscheAtlasTest {

  private static final int CELL = AstraSpriteSheet.CELL_WIDTH;
  private static final int CELLS = AstraSpriteSheet.FRAME_COUNT;
  private static final int[][] EXPECTED_BOUNDS = {
      {220, 48, 502, 668},
      {216, 48, 507, 668},
      {217, 48, 505, 668},
  };

  private final BufferedImage normal = load(AstraSpriteSheet.PORSCHE.normalPath());
  private final BufferedImage braking = load(AstraSpriteSheet.PORSCHE.brakingPath());
  private final BufferedImage reverse = load(AstraSpriteSheet.PORSCHE.reversePath());

  private static final BufferedImage[] ALL = new BufferedImage[6];

  static {
    ALL[0] = load(AstraSpriteSheet.PORSCHE.normalPath());
    ALL[1] = load(AstraSpriteSheet.PORSCHE.brakingPath());
    ALL[2] = load(AstraSpriteSheet.PORSCHE.reversePath());
    ALL[3] = load(AstraSpriteSheet.PORSCHE.rollLeftPath());
    ALL[4] = load(AstraSpriteSheet.PORSCHE.rollRightPath());
    ALL[5] = load(AstraSpriteSheet.PORSCHE.noseDivePath());
  }

  @Test
  void allSixPorscheSheetsAre2172x724Rgba() {
    String[] paths = {
        AstraSpriteSheet.PORSCHE.normalPath(), AstraSpriteSheet.PORSCHE.brakingPath(),
        AstraSpriteSheet.PORSCHE.reversePath(), AstraSpriteSheet.PORSCHE.rollLeftPath(),
        AstraSpriteSheet.PORSCHE.rollRightPath(), AstraSpriteSheet.PORSCHE.noseDivePath(),
    };
    for (int i = 0; i < ALL.length; i++) {
      assertEquals(CELL * CELLS, ALL[i].getWidth(), paths[i] + " width");
      assertEquals(CELL, ALL[i].getHeight(), paths[i] + " height");
      assertEquals(6, ALL[i].getType(), paths[i] + " TYPE_INT_ARGB (8-bit RGBA)");
    }
  }

  @Test
  void silhouettesMatchThePublishedBoundsAtAlpha16() {
    for (BufferedImage image : ALL) {
      for (int cell = 0; cell < CELLS; cell++) {
        int[] expected = EXPECTED_BOUNDS[cell];
        VisibleBoundsPx actual = visibleBounds(image, cell, 16);
        assertEquals(expected[0], actual.minX(), "minX cell " + cell);
        assertEquals(expected[1], actual.minY(), "minY cell " + cell);
        assertEquals(expected[2], actual.maxX(), "maxX cell " + cell);
        assertEquals(expected[3], actual.maxY(), "maxY cell " + cell);
      }
    }
    AstraSpriteLayout layout = AstraSpriteLayout.measuredPorsche();
    for (SteeringPose pose : SteeringPose.values()) {
      int[] expected = EXPECTED_BOUNDS[pose.ordinal()];
      VisibleBoundsPx bounds = layout.visibleBoundsPx(pose);
      assertEquals(expected[0], bounds.minX());
      assertEquals(expected[2], bounds.maxX());
    }
    assertEquals(AstraSpriteLayout.measured().scaleWorldPerPixel(),
        layout.scaleWorldPerPixel(), 1e-6f,
        "same 621 px visible height, so the shared 64-unit scale is unchanged");
  }

  @Test
  void steeringCellsDifferAndSuspensionTiltDiffersFromBase() {
    for (BufferedImage image : ALL) {
      assertTrue(differingPixels(image, 0, image, 1) > 500, "left pose differs from straight");
      assertTrue(differingPixels(image, 0, image, 2) > 500, "right pose differs from straight");
    }
    BufferedImage[] suspension = {ALL[3], ALL[4], ALL[5]};
    for (BufferedImage image : suspension) {
      for (int cell = 0; cell < CELLS; cell++) {
        assertTrue(differingPixels(image, cell, normal, cell) > 5000,
            "suspension set cell " + cell + " must carry its own body tilt");
      }
    }
  }

  @Test
  void brakingAndReverseDifferencesStayInsideThePublishedLampBoxes() {
    int[][] boxes = AstraSpriteSheet.PORSCHE.lampBoxes();
    assertEquals(2, boxes.length);
    assertEquals(245, boxes[0][0]);
    assertEquals(567, boxes[0][1]);
    assertEquals(287, boxes[0][2]);
    assertEquals(606, boxes[0][3]);
    assertEquals(436, boxes[1][0]);
    assertEquals(478, boxes[1][2]);

    for (BufferedImage lit : new BufferedImage[] {braking, reverse}) {
      for (int cell = 0; cell < CELLS; cell++) {
        long outside = differingOutsideBoxes(lit, normal, cell, boxes);
        assertEquals(0, outside, "lit differences must be confined to the lamp boxes");
        for (int[] box : boxes) {
          assertTrue(differingInBox(lit, normal, cell, box) > 100,
              "each lamp box must actually light up");
        }
      }
    }
  }

  /**
   * Lighting-flicker repair contract (scripts/RepairPorscheAtlasLighting.java): in every one
   * of the six sets the LEFT/RIGHT cells equal the set's canonical STRAIGHT cell pixel for
   * pixel outside the front-wheel zones, the turned tires still differ inside them, and the
   * lamp boxes are identical across poses (alignment unchanged). Before the repair each
   * turned pose differed from straight by ~53k pixels across the whole front clip.
   */
  @Test
  void turnedPosesArePixelIdenticalToStraightOutsideFrontWheelZones() {
    int[][] zones = {{204, 100, 251, 246}, {471, 100, 518, 246}};
    for (BufferedImage image : ALL) {
      for (int pose = 1; pose < CELLS; pose++) {
        long outside = 0;
        long inside = 0;
        for (int y = 0; y < CELL; y++) {
          for (int x = 0; x < CELL; x++) {
            if (image.getRGB(x, y) == image.getRGB(pose * CELL + x, y)) continue;
            if (inZones(x, y, zones)) {
              inside++;
            } else {
              outside++;
            }
          }
        }
        assertEquals(0, outside,
            "pose " + pose + " must match straight outside the front-wheel zones");
        assertTrue(inside > 1000, "turned front wheels must still differ inside the zones");
      }
      for (int[] box : AstraSpriteSheet.PORSCHE.lampBoxes()) {
        for (int pose = 1; pose < CELLS; pose++) {
          assertEquals(0, differingAcrossCells(image, 0, pose, box),
              "lamp box pixels must be identical across poses");
        }
      }
    }
  }

  private static boolean inZones(int x, int y, int[][] zones) {
    for (int[] zone : zones) {
      if (x >= zone[0] && x <= zone[2] && y >= zone[1] && y <= zone[3]) return true;
    }
    return false;
  }

  @Test
  void suspensionLampHousingsMatchNormalSoPatchesComposeCleanly() {
    int[][] boxes = AstraSpriteSheet.PORSCHE.lampBoxes();
    for (BufferedImage image : new BufferedImage[] {ALL[3], ALL[4], ALL[5]}) {
      for (int cell = 0; cell < CELLS; cell++) {
        for (int[] box : boxes) {
          assertEquals(0, differingInBox(image, normal, cell, box),
              "suspension lamps stay unlit; lit patches are composed from the base sets");
        }
      }
    }
  }

  private static long differingOutsideBoxes(BufferedImage a, BufferedImage b, int cell,
      int[][] boxes) {
    long diff = 0;
    int offsetX = cell * CELL;
    for (int y = 0; y < CELL; y++) {
      for (int x = 0; x < CELL; x++) {
        if (a.getRGB(offsetX + x, y) == b.getRGB(offsetX + x, y)) continue;
        boolean inside = false;
        for (int[] box : boxes) {
          if (x >= box[0] && x <= box[2] && y >= box[1] && y <= box[3]) {
            inside = true;
            break;
          }
        }
        if (!inside) diff++;
      }
    }
    return diff;
  }

  private static long differingInBox(BufferedImage a, BufferedImage b, int cell, int[] box) {
    long diff = 0;
    int offsetX = cell * CELL;
    for (int y = box[1]; y <= box[3]; y++) {
      for (int x = box[0]; x <= box[2]; x++) {
        if (a.getRGB(offsetX + x, y) != b.getRGB(offsetX + x, y)) diff++;
      }
    }
    return diff;
  }

  private static long differingAcrossCells(BufferedImage image, int cellA, int cellB, int[] box) {
    long diff = 0;
    for (int y = box[1]; y <= box[3]; y++) {
      for (int x = box[0]; x <= box[2]; x++) {
        if (image.getRGB(cellA * CELL + x, y) != image.getRGB(cellB * CELL + x, y)) diff++;
      }
    }
    return diff;
  }

  private static long differingPixels(BufferedImage a, int cellA, BufferedImage b, int cellB) {
    long diff = 0;
    int offA = cellA * CELL;
    int offB = cellB * CELL;
    for (int y = 0; y < CELL; y++) {
      for (int x = 0; x < CELL; x++) {
        if (a.getRGB(offA + x, y) != b.getRGB(offB + x, y)) diff++;
      }
    }
    return diff;
  }

  private static VisibleBoundsPx visibleBounds(BufferedImage image, int cell, int threshold) {
    int offsetX = cell * CELL;
    int minX = CELL;
    int minY = CELL;
    int maxX = -1;
    int maxY = -1;
    for (int y = 0; y < CELL; y++) {
      for (int x = 0; x < CELL; x++) {
        if (alpha(image.getRGB(offsetX + x, y)) >= threshold) {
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
    try (InputStream in = PorscheAtlasTest.class.getClassLoader().getResourceAsStream(path)) {
      if (in == null) throw new IllegalStateException("missing test resource " + path);
      return ImageIO.read(in);
    } catch (Exception e) {
      throw new IllegalStateException("cannot read " + path, e);
    }
  }

  private static int alpha(int argb) { return (argb >>> 24) & 0xFF; }
}
