import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.HexFormat;
import javax.imageio.ImageIO;

/**
 * Deterministic preparation of the PO-supplied blue Subaru Impreza GC8/22B rival atlas.
 *
 * <p>The source already contains the three intended STRAIGHT/LEFT/RIGHT poses in a 2172x724
 * RGBA strip. This script preserves those poses, uniformly scales their alpha-visible bounds to
 * the shared 621px / 64-world-unit vehicle length and registers each visible centre at the common
 * cell pivot (362,358.5). It derives braking/reverse variants only in the two measured rear-lamp
 * masks, then makes the three subtle suspension atlases from those registered normal poses.
 *
 * <p>Run from the repository root with an optional source path argument, or use the committed
 * original under src/main/resources/assets/images/vehicles.
 */
public final class PrepareSubaruTrainingRivalAssets {
  private static final int CELL = 724;
  private static final int CELLS = 3;
  private static final int VISIBLE_LENGTH = 621;
  private static final int PIVOT_X = 362;
  private static final double PIVOT_Y = 358.5;
  private static final int ALPHA_VISIBLE = 8;
  private static final String DIR = "src/main/resources/assets/images/vehicles/";
  private static final String SOURCE = DIR + "subaru-impreza-gc8-blue-normal-source-v1.png";
  private static final String PREFIX = "subaru-impreza-gc8-training-rival-";
  private static final String EXPECTED_SHA =
      "d4e71395c84fdb8556cd1b529e08b8409b73a84762cb5a012b6eabc36356e838";
  // Inclusive boxes, cell PNG coordinates. Mirrored around x=361.5, enclosing each rear lamp and
  // an 8px interpolation/halo margin. The generator checks that each box contains a red lamp.
  static final int[][] LAMP_BOXES = {{225, 565, 309, 631}, {414, 565, 498, 631}};

  private PrepareSubaruTrainingRivalAssets() {}

  public static void main(String[] args) throws Exception {
    File sourceFile = new File(args.length == 0 ? SOURCE : args[0]);
    String digest = sha256(sourceFile);
    if (!EXPECTED_SHA.equals(digest)) {
      throw new IllegalStateException("source SHA-256 changed: " + digest);
    }
    BufferedImage source = ImageIO.read(sourceFile);
    requireAtlas(source, "source");
    if (source.getType() != BufferedImage.TYPE_4BYTE_ABGR
        && source.getColorModel().getNumComponents() != 4) {
      throw new IllegalStateException("source must be RGBA");
    }

    BufferedImage normal = normalize(source);
    BufferedImage braking = lit(normal, true);
    BufferedImage reverse = lit(normal, false);
    BufferedImage rollLeft = suspension(normal, -1);
    BufferedImage rollRight = suspension(normal, 1);
    BufferedImage noseDive = noseDive(normal);
    BufferedImage[] output = {normal, braking, reverse, rollLeft, rollRight, noseDive};
    String[] names = {"normal", "braking", "reverse", "roll-left", "roll-right", "nose-dive"};
    for (int i = 0; i < output.length; i++) {
      File target = new File(DIR + PREFIX + names[i] + "-v1.png");
      ImageIO.write(output[i], "png", target);
      System.out.printf("%s bytes=%d sha256=%s%n", target, target.length(), sha256(target));
    }
    verify(normal, braking, reverse, rollLeft, rollRight, noseDive);
  }

  private static BufferedImage normalize(BufferedImage source) {
    BufferedImage out = new BufferedImage(CELL * CELLS, CELL, BufferedImage.TYPE_INT_ARGB);
    int[] reference = bounds(source, 0);
    double scale = (double) VISIBLE_LENGTH / (reference[3] - reference[1] + 1);
    for (int pose = 0; pose < CELLS; pose++) {
      int[] b = bounds(source, pose);
      int width = b[2] - b[0] + 1;
      int height = b[3] - b[1] + 1;
      int dstW = (int) Math.round(width * scale);
      int dstH = (int) Math.round(height * scale);
      int dstX = (int) Math.round(PIVOT_X - dstW / 2.0);
      int dstY = (int) Math.round(PIVOT_Y - dstH / 2.0);
      Graphics2D g = out.createGraphics();
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      g.drawImage(source, pose * CELL + dstX, dstY, pose * CELL + dstX + dstW, dstY + dstH,
          pose * CELL + b[0], b[1], pose * CELL + b[2] + 1, b[3] + 1, null);
      g.dispose();
      System.out.printf("pose %d sourceBounds=%s outputBounds=%s%n", pose,
          java.util.Arrays.toString(b), java.util.Arrays.toString(bounds(out, pose)));
    }
    return out;
  }

  private static BufferedImage lit(BufferedImage normal, boolean braking) {
    BufferedImage out = copy(normal);
    for (int pose = 0; pose < CELLS; pose++) {
      int offset = pose * CELL;
      for (int lamp = 0; lamp < LAMP_BOXES.length; lamp++) {
        int[] box = LAMP_BOXES[lamp];
        boolean[] core = new boolean[CELL * CELL];
        for (int y = box[1]; y <= box[3]; y++) {
          for (int x = box[0]; x <= box[2]; x++) {
            int p = normal.getRGB(offset + x, y);
            if (alpha(p) >= ALPHA_VISIBLE && red(p) > 105 && red(p) > green(p) + 38
                && red(p) > blue(p) + 24) {
              // Reverse lights occupy the inward third of each existing lamp cluster. Braking
              // brightens the full pair. This preserves the authored normal atlas pixels.
              boolean inwardThird = lamp == 0 ? x >= 280 : x <= 443;
              if (braking || inwardThird) core[y * CELL + x] = true;
            }
          }
        }
        int coreCount = count(core);
        if (coreCount < (braking ? 100 : 35)) {
          throw new IllegalStateException("rear lamp mask too small: pose=" + pose + " lamp=" + lamp
              + " pixels=" + coreCount);
        }
        boolean[] halo = dilate(core, box, 2);
        for (int y = box[1]; y <= box[3]; y++) {
          for (int x = box[0]; x <= box[2]; x++) {
            int index = y * CELL + x;
            int before = normal.getRGB(offset + x, y);
            if (!halo[index] || alpha(before) < ALPHA_VISIBLE) continue;
            boolean hot = core[index];
            int amount = hot ? 255 : 155;
            int r = hot ? Math.max(amount, red(before)) : Math.max(amount, red(before));
            int g = braking ? (hot ? Math.min(150, Math.max(35, green(before) + 45)) : 25)
                : (hot ? Math.max(205, green(before)) : 120);
            int b = braking ? (hot ? Math.min(105, Math.max(20, blue(before) + 25)) : 8)
                : (hot ? Math.max(225, blue(before)) : 165);
            out.setRGB(offset + x, y, (before & 0xff000000) | (r << 16) | (g << 8) | b);
          }
        }
      }
    }
    return out;
  }

  private static BufferedImage suspension(BufferedImage normal, int direction) {
    BufferedImage out = new BufferedImage(normal.getWidth(), CELL, BufferedImage.TYPE_INT_ARGB);
    for (int pose = 0; pose < CELLS; pose++) {
      int offset = pose * CELL;
      for (int y = 0; y < CELL; y++) {
        double t = Math.max(0, Math.min(1, (y - 48) / (double) VISIBLE_LENGTH));
        double dx = direction * 5.0 * (1.0 - t);
        for (int x = 0; x < CELL; x++) out.setRGB(offset + x, y,
            sample(normal, offset, x - dx, y));
      }
      restoreLamps(out, normal, offset);
    }
    return out;
  }

  private static BufferedImage noseDive(BufferedImage normal) {
    BufferedImage out = new BufferedImage(normal.getWidth(), CELL, BufferedImage.TYPE_INT_ARGB);
    for (int pose = 0; pose < CELLS; pose++) {
      int offset = pose * CELL;
      for (int y = 0; y < CELL; y++) {
        double t = Math.max(0, Math.min(1, (y - 48) / (double) VISIBLE_LENGTH));
        double dy = 6.0 * (1.0 - t) * (1.0 - t);
        for (int x = 0; x < CELL; x++) out.setRGB(offset + x, y,
            sample(normal, offset, x, y - dy));
      }
      restoreLamps(out, normal, offset);
    }
    return out;
  }

  private static void restoreLamps(BufferedImage target, BufferedImage normal, int offset) {
    for (int[] box : LAMP_BOXES) for (int y = box[1]; y <= box[3]; y++)
      for (int x = box[0]; x <= box[2]; x++) target.setRGB(offset + x, y, normal.getRGB(offset + x, y));
  }

  private static int sample(BufferedImage image, int offset, double x, double y) {
    if (x < 0 || y < 0 || x > CELL - 1 || y > CELL - 1) return 0;
    int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y);
    int x1 = Math.min(CELL - 1, x0 + 1), y1 = Math.min(CELL - 1, y0 + 1);
    double fx = x - x0, fy = y - y0;
    int c00 = image.getRGB(offset + x0, y0), c10 = image.getRGB(offset + x1, y0);
    int c01 = image.getRGB(offset + x0, y1), c11 = image.getRGB(offset + x1, y1);
    int result = 0;
    for (int shift : new int[] {24, 16, 8, 0}) {
      double a = ((c00 >>> shift) & 255) * (1 - fx) + ((c10 >>> shift) & 255) * fx;
      double b = ((c01 >>> shift) & 255) * (1 - fx) + ((c11 >>> shift) & 255) * fx;
      result |= (int) Math.round(a * (1 - fy) + b * fy) << shift;
    }
    return result;
  }

  private static boolean[] dilate(boolean[] core, int[] box, int radius) {
    boolean[] out = new boolean[core.length];
    for (int y = box[1]; y <= box[3]; y++) for (int x = box[0]; x <= box[2]; x++) {
      if (!core[y * CELL + x]) continue;
      for (int dy = -radius; dy <= radius; dy++) for (int dx = -radius; dx <= radius; dx++) {
        int nx = x + dx, ny = y + dy;
        if (nx >= box[0] && nx <= box[2] && ny >= box[1] && ny <= box[3]) out[ny * CELL + nx] = true;
      }
    }
    return out;
  }

  private static int[] bounds(BufferedImage image, int cell) {
    int minX = CELL, minY = CELL, maxX = -1, maxY = -1;
    for (int y = 0; y < CELL; y++) for (int x = 0; x < CELL; x++)
      if (alpha(image.getRGB(cell * CELL + x, y)) >= ALPHA_VISIBLE) {
        minX = Math.min(minX, x); minY = Math.min(minY, y);
        maxX = Math.max(maxX, x); maxY = Math.max(maxY, y);
      }
    if (maxX < 0) throw new IllegalStateException("empty visible cell " + cell);
    return new int[] {minX, minY, maxX, maxY};
  }

  private static void verify(BufferedImage normal, BufferedImage braking, BufferedImage reverse,
      BufferedImage rollLeft, BufferedImage rollRight, BufferedImage noseDive) {
    for (BufferedImage image : new BufferedImage[] {normal, braking, reverse, rollLeft, rollRight, noseDive}) {
      requireAtlas(image, "derived atlas");
    }
    for (int pose = 0; pose < CELLS; pose++) {
      int[] b = bounds(normal, pose);
      int width = b[2] - b[0] + 1, height = b[3] - b[1] + 1;
      double cx = (b[0] + b[2] + 1) / 2.0, cy = (b[1] + b[3] + 1) / 2.0;
      if (Math.abs(cx - PIVOT_X) > 1.5 || Math.abs(cy - PIVOT_Y) > 1.5 || Math.abs(height - 621) > 2) {
        throw new IllegalStateException("normal pose alignment changed: " + java.util.Arrays.toString(b));
      }
      if (width < 280 || width > 360) throw new IllegalStateException("Subaru width outside shared footprint");
      verifyLights(normal, braking, pose, true);
      verifyLights(normal, reverse, pose, false);
      for (BufferedImage lit : new BufferedImage[] {braking, reverse}) {
        for (int y = 0; y < CELL; y++) for (int x = 0; x < CELL; x++) {
          int a = normal.getRGB(pose * CELL + x, y), c = lit.getRGB(pose * CELL + x, y);
          if (alpha(a) != alpha(c)) throw new IllegalStateException("lamp composite changed alpha");
          if (a != c && !insideLamp(x, y)) throw new IllegalStateException("light changed outside mask");
        }
      }
    }
    System.out.println("Subaru atlas invariants: registered poses, shared length, symmetric lamp masks, alpha preserved");
  }

  private static void verifyLights(BufferedImage normal, BufferedImage lit, int pose, boolean braking) {
    for (int lamp = 0; lamp < LAMP_BOXES.length; lamp++) {
      int[] box = LAMP_BOXES[lamp];
      int changed = 0;
      for (int y = box[1]; y <= box[3]; y++) for (int x = box[0]; x <= box[2]; x++)
        if (normal.getRGB(pose * CELL + x, y) != lit.getRGB(pose * CELL + x, y)) changed++;
      if (changed < (braking ? 100 : 35)) throw new IllegalStateException("lamp mask did not light");
    }
  }

  private static boolean insideLamp(int x, int y) {
    for (int[] b : LAMP_BOXES) if (x >= b[0] && x <= b[2] && y >= b[1] && y <= b[3]) return true;
    return false;
  }
  private static int count(boolean[] mask) { int n = 0; for (boolean b : mask) if (b) n++; return n; }
  private static int alpha(int c) { return c >>> 24 & 255; }
  private static int red(int c) { return c >>> 16 & 255; }
  private static int green(int c) { return c >>> 8 & 255; }
  private static int blue(int c) { return c & 255; }
  private static BufferedImage copy(BufferedImage in) {
    BufferedImage out = new BufferedImage(in.getWidth(), in.getHeight(), BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = out.createGraphics(); g.drawImage(in, 0, 0, null); g.dispose(); return out;
  }
  private static void requireAtlas(BufferedImage image, String label) {
    if (image == null || image.getWidth() != CELL * CELLS || image.getHeight() != CELL)
      throw new IllegalStateException(label + " must be 2172x724 RGBA");
  }
  private static String sha256(File file) throws Exception {
    MessageDigest d = MessageDigest.getInstance("SHA-256");
    return HexFormat.of().formatHex(d.digest(Files.readAllBytes(file.toPath())));
  }
}
