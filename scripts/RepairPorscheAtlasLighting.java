import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;

/**
 * OVE-172 deterministic Porsche lighting-flicker repair.
 *
 * <p>Diagnosis: in every published Porsche atlas the LEFT and RIGHT steering cells were
 * separately lit renders — the whole front clip (hood, headlights, fenders) differs from
 * STRAIGHT by ~53k pixels, so the body visibly flickers whenever the steering pose changes.
 * Repair: the STRAIGHT cell of each set is the canonical body. For LEFT/RIGHT we copy the
 * straight cell exactly and apply <b>only</b> the original turned-cell pixels inside a
 * front-wheel mask (dark tire core touching the silhouette background, plus the alpha
 * silhouette difference, dilated by 3 px, confined to the two front-wheel zones). No blending
 * of differently lit body renders, no regenerated body art: every output pixel is an exact
 * source pixel from the same atlas (straight outside the masks, turned inside them), lamp
 * regions are never touched (zones end at y=246, lamps sit at y>=567), and the straight cell
 * of every set is written back pixel-identical.
 *
 * <p>Run from the repository root (writes the six atlases in place; {@code git} retains the
 * pre-repair sources):
 * <pre>
 *   java scripts/RepairPorscheAtlasLighting.java          # repair in place
 *   java scripts/RepairPorscheAtlasLighting.java check    # report only, no writes
 * </pre>
 */
public final class RepairPorscheAtlasLighting {

  private static final int CELL = 724;
  private static final int CELLS = 3;
  private static final int ALPHA_VISIBLE = 16;
  private static final int TIRE_MAX_RGB = 80;
  private static final int DILATE = 3;

  /** Front-wheel zones {x0,y0,x1,y1} inclusive, measured from the published silhouettes
   *  (turned tires protrude to x=216 left / x=507 right around y=110..235; headlights and
   *  side intakes lie outside or are filtered out as non-silhouette components). */
  private static final int[][] ZONES = {
      {204, 100, 251, 246},
      {471, 100, 518, 246},
  };

  private static final String[] ATLAS = {
      "porsche-911-carrera-sprite-sheet-v1.png",
      "porsche-911-carrera-sprite-sheet-braking-v1.png",
      "porsche-911-carrera-sprite-sheet-reverse-v1.png",
      "porsche-911-carrera-sprite-sheet-roll-left-v1.png",
      "porsche-911-carrera-sprite-sheet-roll-right-v1.png",
      "porsche-911-carrera-sprite-sheet-nose-dive-v1.png",
  };

  private static final String DIR = "src/main/resources/assets/images/vehicles/";

  public static void main(String[] args) throws Exception {
    boolean checkOnly = args.length > 0 && args[0].equals("check");
    for (String name : ATLAS) {
      File file = new File(DIR + name);
      BufferedImage image = ImageIO.read(file);
      if (image.getWidth() != CELL * CELLS || image.getHeight() != CELL) {
        throw new IllegalStateException(name + " must be 2172x724");
      }
      int[][] repaired = repair(image);
      // Verify the contract before writing anything for this atlas.
      verify(image, repaired, name);
      if (!checkOnly) {
        BufferedImage out = new BufferedImage(CELL * CELLS, CELL, BufferedImage.TYPE_INT_ARGB);
        for (int cell = 0; cell < CELLS; cell++) {
          for (int y = 0; y < CELL; y++) {
            for (int x = 0; x < CELL; x++) {
              out.setRGB(cell * CELL + x, y, repaired[cell][y * CELL + x]);
            }
          }
        }
        ImageIO.write(out, "png", file);
      }
      System.out.println(name + (checkOnly ? " check-ok" : " repaired"));
    }
  }

  /** Returns repaired cell pixel arrays [cell][y*724+x] (ARGB). */
  private static int[][] repair(BufferedImage image) {
    int[][] cells = new int[CELLS][CELL * CELL];
    for (int c = 0; c < CELLS; c++) {
      for (int y = 0; y < CELL; y++) {
        for (int x = 0; x < CELL; x++) {
          cells[c][y * CELL + x] = image.getRGB(c * CELL + x, y);
        }
      }
    }
    int[] straight = cells[0];
    for (int pose = 1; pose < CELLS; pose++) {
      int[] turned = cells[pose];
      boolean[] mask = frontWheelMask(straight, turned);
      for (int i = 0; i < mask.length; i++) {
        cells[pose][i] = mask[i] ? turned[i] : straight[i];
      }
      // Outside the mask the repaired pose is the canonical straight body, pixel for pixel.
      long inside = 0;
      for (int i = 0; i < mask.length; i++) {
        if (mask[i]) inside++;
      }
      System.out.printf("  pose %d: mask pixels=%d%n", pose, inside);
    }
    return cells;
  }

  /** Front-wheel mask for one turned pose against the canonical straight cell. */
  private static boolean[] frontWheelMask(int[] straight, int[] turned) {
    boolean[] mask = new boolean[CELL * CELL];
    for (int[] zone : ZONES) {
      boolean[] coreStraight = silhouetteTireCore(straight, zone);
      boolean[] coreTurned = silhouetteTireCore(turned, zone);
      for (int y = zone[1]; y <= zone[3]; y++) {
        for (int x = zone[0]; x <= zone[2]; x++) {
          int i = y * CELL + x;
          boolean silhouetteDiff =
              (alpha(straight[i]) >= ALPHA_VISIBLE) != (alpha(turned[i]) >= ALPHA_VISIBLE);
          if (coreStraight[i] || coreTurned[i] || silhouetteDiff) {
            mask[i] = true;
          }
        }
      }
    }
    // Dilate by DILATE px (Chebyshev) to cover anti-aliased tire edges, still inside zones.
    boolean[] dilated = new boolean[CELL * CELL];
    for (int y = 0; y < CELL; y++) {
      for (int x = 0; x < CELL; x++) {
        if (!mask[y * CELL + x]) continue;
        for (int dy = -DILATE; dy <= DILATE; dy++) {
          for (int dx = -DILATE; dx <= DILATE; dx++) {
            int nx = x + dx;
            int ny = y + dy;
            if (nx < 0 || ny < 0 || nx >= CELL || ny >= CELL) continue;
            if (!inZones(nx, ny)) continue;
            dilated[ny * CELL + nx] = true;
          }
        }
      }
    }
    return dilated;
  }

  private static boolean inZones(int x, int y) {
    for (int[] zone : ZONES) {
      if (x >= zone[0] && x <= zone[2] && y >= zone[1] && y <= zone[3]) return true;
    }
    return false;
  }

  /**
   * Dark-tire pixels inside the zone whose connected component touches transparent background
   * (the visible tire at the silhouette edge). Interior dark body details (intake slats,
   * lamps) never touch background and are excluded, keeping their canonical straight pixels.
   */
  private static boolean[] silhouetteTireCore(int[] cell, int[] zone) {
    boolean[] candidate = new boolean[CELL * CELL];
    for (int y = zone[1]; y <= zone[3]; y++) {
      for (int x = zone[0]; x <= zone[2]; x++) {
        int argb = cell[y * CELL + x];
        if (alpha(argb) >= ALPHA_VISIBLE && maxRgb(argb) < TIRE_MAX_RGB) {
          candidate[y * CELL + x] = true;
        }
      }
    }
    boolean[] kept = new boolean[CELL * CELL];
    boolean[] seen = new boolean[CELL * CELL];
    int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    for (int y = zone[1]; y <= zone[3]; y++) {
      for (int x = zone[0]; x <= zone[2]; x++) {
        int start = y * CELL + x;
        if (!candidate[start] || seen[start]) continue;
        List<Integer> component = new ArrayList<>();
        boolean touchesBackground = false;
        ArrayDeque<Integer> stack = new ArrayDeque<>();
        stack.push(start);
        seen[start] = true;
        while (!stack.isEmpty()) {
          int i = stack.pop();
          component.add(i);
          int cx = i % CELL;
          int cy = i / CELL;
          for (int[] d : dirs) {
            int nx = cx + d[0];
            int ny = cy + d[1];
            if (nx < 0 || ny < 0 || nx >= CELL || ny >= CELL) continue;
            int ni = ny * CELL + nx;
            if (alpha(cell[ni]) < ALPHA_VISIBLE) touchesBackground = true;
            if (candidate[ni] && !seen[ni]
                && nx >= zone[0] && nx <= zone[2] && ny >= zone[1] && ny <= zone[3]) {
              seen[ni] = true;
              stack.push(ni);
            }
          }
        }
        if (touchesBackground) {
          for (int i : component) kept[i] = true;
        }
      }
    }
    return kept;
  }

  private static void verify(BufferedImage original, int[][] repaired, String name) {
    // Straight cell must be pixel-identical to the source straight cell.
    for (int y = 0; y < CELL; y++) {
      for (int x = 0; x < CELL; x++) {
        if (repaired[0][y * CELL + x] != original.getRGB(x, y)) {
          throw new IllegalStateException(name + ": straight cell changed");
        }
      }
    }
    // Outside the front-wheel zones every pose must equal the canonical straight cell.
    for (int pose = 1; pose < CELLS; pose++) {
      long diffOutside = 0;
      for (int y = 0; y < CELL; y++) {
        for (int x = 0; x < CELL; x++) {
          if (inZones(x, y)) continue;
          if (repaired[pose][y * CELL + x] != repaired[0][y * CELL + x]) diffOutside++;
        }
      }
      if (diffOutside != 0) {
        throw new IllegalStateException(
            name + " pose " + pose + ": " + diffOutside + " differing pixels outside zones");
      }
    }
  }

  private static int alpha(int argb) { return (argb >>> 24) & 0xFF; }

  private static int maxRgb(int argb) {
    int r = (argb >>> 16) & 0xFF;
    int g = (argb >>> 8) & 0xFF;
    int b = argb & 0xFF;
    return Math.max(r, Math.max(g, b));
  }
}
