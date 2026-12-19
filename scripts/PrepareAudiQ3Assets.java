import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import javax.imageio.ImageIO;

/**
 * Deterministic Audi Q3 Sportback asset preparation (OVE-172, PO supplied art).
 *
 * <p>Inputs (PO-generated, in {@code /tmp/overdrive-audi-assets/} unless a directory is passed
 * as argument 0): {@code front.png}, {@code side.png} (transparent garage cutouts) and
 * {@code top.png} (top view on transparent background). Source files are never modified;
 * their SHA-256 hashes are printed for identity.
 *
 * <p>Outputs (all derived from the single top-view base, one coherent body render):
 * <ul>
 *   <li>Garage front/side cutouts trimmed to the alpha&gt;=16 silhouette (+4 px padding):
 *       {@code audi-q3-sportback-front-v1.png}, {@code audi-q3-sportback-side-v1.png}.</li>
 *   <li>Six 2172x724 driving atlases {@code audi-q3-sportback-sprite-sheet-*-v1.png}
 *       (normal, braking, reverse, roll-left, roll-right, nose-dive), each with
 *       STRAIGHT/LEFT/RIGHT cells in a 724x724 cell. The top view is scaled so its visible
 *       length is 621 px (the shared 64-world-unit scale of Astra/Porsche), centred at the
 *       cell pivot column. Steering poses are synthesised per set from that set's own
 *       straight cell: only the dark front-tire cores (components touching the silhouette
 *       background) are rotated by 16 degrees about their wheel centres; every other pixel
 *       is the set's straight body, so poses are pixel-identical outside the front-wheel
 *       zones. Braking/reverse atlases differ from normal only inside the two rear-lamp
 *       boxes. Suspension sets are smooth displacement transforms (lateral shear for roll,
 *       vertical compression toward the rear for nose-dive) of the same base with the lamp
 *       boxes restored pixel-identical, so lit-lamp patches compose at unchanged alignment.</li>
 * </ul>
 *
 * <pre>
 *   java scripts/PrepareAudiQ3Assets.java [/tmp/overdrive-audi-assets]
 * </pre>
 */
public final class PrepareAudiQ3Assets {

  private static final int CELL = 724;
  private static final int CELLS = 3;
  private static final int VISIBLE_HEIGHT = 621;
  private static final int TOP_Y = 48;
  private static final int ALPHA_VISIBLE = 16;

  /** Rear lamp boxes {x0,y0,x1,y1} inclusive: the measured red lamp clusters in the base
   *  cell (left x[247,304] y[582,635], right x[419,476] y[581,635]) plus a 12 px halo margin. */
  private static final int[][] LAMP_BOXES = {
      {235, 570, 316, 647},
      {407, 569, 488, 647},
  };

  /** Front tire patch rectangles {x0,y0,x1,y1} inclusive and wheel centres, measured on the
   *  base cell (visible tire slivers at the fender edges, y roughly 125..225). */
  private static final int[][] TIRE_PATCHES = {
      {213, 120, 255, 230},
      {468, 120, 510, 230},
  };
  private static final double[][] WHEEL_CENTRES = {
      {236, 175},
      {487, 175},
  };
  /** Front-wheel zones: the only area where LEFT/RIGHT may differ from STRAIGHT. */
  private static final int[][] WHEEL_ZONES = {
      {205, 115, 258, 235},
      {465, 115, 518, 235},
  };
  private static final double STEER_DEGREES = 16.0;
  private static final int TIRE_MAX_RGB = 100;
  /** Half-length of the visible tire along the car axis (tire diameter at this scale). */
  private static final int TIRE_HALF_LENGTH = 48;

  private static final String GARAGE_DIR = "src/main/resources/assets/images/ui/garage/";
  private static final String VEHICLE_DIR = "src/main/resources/assets/images/vehicles/";
  private static final String FRONT_OUT = "audi-q3-sportback-front-v1.png";
  private static final String SIDE_OUT = "audi-q3-sportback-side-v1.png";

  public static void main(String[] args) throws Exception {
    String sourceDir = args.length > 0 ? args[0] : "/tmp/overdrive-audi-assets";
    BufferedImage front = read(sourceDir + "/front.png");
    BufferedImage side = read(sourceDir + "/side.png");
    BufferedImage top = read(sourceDir + "/top.png");
    for (String p : new String[] {"front.png", "side.png", "top.png"}) {
      byte[] bytes = Files.readAllBytes(new File(sourceDir, p).toPath());
      System.out.println("source " + p + " sha256="
          + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)));
    }

    writePng(trimToSilhouette(front, 4), GARAGE_DIR + FRONT_OUT);
    writePng(trimToSilhouette(side, 4), GARAGE_DIR + SIDE_OUT);
    System.out.println("wrote garage front/side cutouts");

    int[] base = buildBaseCell(top);
    printBounds("base-straight", base);

    int[][] sets = {
        base,                                   // normal
        litVariant(base, true),                 // braking
        litVariant(base, false),                // reverse
        withLampBoxesRestored(roll(base, -1), base),  // roll-left set
        withLampBoxesRestored(roll(base, 1), base),   // roll-right set
        withLampBoxesRestored(noseDive(base), base),  // nose-dive set
    };
    String[] names = {
        "audi-q3-sportback-sprite-sheet-v1.png",
        "audi-q3-sportback-sprite-sheet-braking-v1.png",
        "audi-q3-sportback-sprite-sheet-reverse-v1.png",
        "audi-q3-sportback-sprite-sheet-roll-left-v1.png",
        "audi-q3-sportback-sprite-sheet-roll-right-v1.png",
        "audi-q3-sportback-sprite-sheet-nose-dive-v1.png",
    };
    for (int s = 0; s < sets.length; s++) {
      int[] straight = sets[s];
      int[] left = steerPose(straight, -1);
      int[] right = steerPose(straight, 1);
      verifyInvariance(straight, left, names[s] + " LEFT");
      verifyInvariance(straight, right, names[s] + " RIGHT");
      if (s == 0) {
        printBounds("normal LEFT", left);
        printBounds("normal RIGHT", right);
      }
      writeAtlas(new int[][] {straight, left, right}, VEHICLE_DIR + names[s]);
      System.out.println("wrote " + names[s]);
    }
  }

  /** Scales the top view's alpha silhouette to 621 px visible height, centred in the cell. */
  private static int[] buildBaseCell(BufferedImage top) {
    int[] bounds = silhouetteBoundsForImage(top);
    int cropW = bounds[2] - bounds[0] + 1;
    int cropH = bounds[3] - bounds[1] + 1;
    BufferedImage crop = top.getSubimage(bounds[0], bounds[1], cropW, cropH);
    int scaledW = Math.round(cropW * (float) VISIBLE_HEIGHT / cropH);
    BufferedImage cell = new BufferedImage(CELL, CELL, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = cell.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    g.drawImage(crop, (CELL - scaledW) / 2, TOP_Y, scaledW, VISIBLE_HEIGHT, null);
    g.dispose();
    System.out.printf("top silhouette %dx%d scaled to %dx%d%n", cropW, cropH, scaledW, VISIBLE_HEIGHT);
    return toArgb(cell);
  }

  private static BufferedImage trimToSilhouette(BufferedImage image, int padding) {
    int[] b = silhouetteBoundsForImage(image);
    int x0 = Math.max(0, b[0] - padding);
    int y0 = Math.max(0, b[1] - padding);
    int x1 = Math.min(image.getWidth() - 1, b[2] + padding);
    int y1 = Math.min(image.getHeight() - 1, b[3] + padding);
    return image.getSubimage(x0, y0, x1 - x0 + 1, y1 - y0 + 1);
  }

  /** Steering pose: straight body with only the rotated front-tire cores changed. */
  private static int[] steerPose(int[] straight, int direction) {
    int[] out = straight.clone();
    double angle = Math.toRadians(direction * STEER_DEGREES);
    for (int side = 0; side < 2; side++) {
      int[] rect = TIRE_PATCHES[side];
      boolean[] core = tireCore(straight, rect, (int) WHEEL_CENTRES[side][1]);
      // Clear the straight tire core (reveals background/arch behind the moved tire).
      for (int y = rect[1]; y <= rect[3]; y++) {
        for (int x = rect[0]; x <= rect[2]; x++) {
          if (core[y * CELL + x]) out[y * CELL + x] = 0;
        }
      }
      // Patch: a virtual full-width tire built from the straight sliver's per-row tread
      // colours (the top view only shows a thin sliver of the real tire; the rest sits
      // under the fender). Rotated under the restored body below, only the protruding
      // angled ends show outside the silhouette, as on the published Porsche poses.
      BufferedImage patch = virtualTirePatch(straight, side, core);
      BufferedImage layer = new BufferedImage(CELL, CELL, BufferedImage.TYPE_INT_ARGB);
      Graphics2D g = layer.createGraphics();
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      AffineTransform transform = AffineTransform.getRotateInstance(
          angle, WHEEL_CENTRES[side][0], WHEEL_CENTRES[side][1]);
      g.drawImage(patch, transform, null);
      g.dispose();
      // Composite the rotated tire UNDER the straight body inside this side's wheel zone:
      // the fender occludes the tire midsection (top view), while the turned ends protrude
      // outside the silhouette like the published Porsche turned wheels.
      int[] zone = WHEEL_ZONES[side];
      for (int y = zone[1]; y <= zone[3]; y++) {
        for (int x = zone[0]; x <= zone[2]; x++) {
          int i = y * CELL + x;
          int composited = compositeOver(out[i], layer.getRGB(x, y));
          out[i] = alpha(straight[i]) >= ALPHA_VISIBLE && !core[i] ? straight[i] : composited;
        }
      }
    }
    return out;
  }

  /**
   * Virtual tire patch for one side: per-row tread colour sampled from the straight tire
   * sliver core, spread across a full tire width (26 px) from the measured outer edge,
   * with a tread shading gradient and tapered ends. Left side grows inward (+x); the
   * right side is its mirror.
   */
  private static BufferedImage virtualTirePatch(int[] straight, int side, boolean[] core) {
    int rectX0 = TIRE_PATCHES[side][0];
    int rectX1 = TIRE_PATCHES[side][2];
    int centreY = (int) WHEEL_CENTRES[side][1];
    int y0 = centreY - TIRE_HALF_LENGTH;
    int y1 = centreY + TIRE_HALF_LENGTH;
    int width = 26;
    // Per-row outer edge and mean tread colour from the core; nearest-row fill for gaps.
    int[] outer = new int[CELL];
    int[][] mean = new int[CELL][3];
    boolean[] has = new boolean[CELL];
    for (int y = y0; y <= y1; y++) {
      long r = 0;
      long g = 0;
      long b = 0;
      int n = 0;
      int edge = side == 0 ? Integer.MAX_VALUE : Integer.MIN_VALUE;
      for (int x = rectX0; x <= rectX1; x++) {
        int i = y * CELL + x;
        if (!core[i]) continue;
        r += red(straight[i]);
        g += green(straight[i]);
        b += blue(straight[i]);
        n++;
        edge = side == 0 ? Math.min(edge, x) : Math.max(edge, x);
      }
      if (n > 0) {
        has[y] = true;
        outer[y] = edge;
        mean[y][0] = (int) Math.round((double) r / n);
        mean[y][1] = (int) Math.round((double) g / n);
        mean[y][2] = (int) Math.round((double) b / n);
      }
    }
    for (int y = y0; y <= y1; y++) {
      if (has[y]) continue;
      for (int d = 1; d < CELL; d++) {
        if (y - d >= y0 && has[y - d]) {
          has[y] = true;
          outer[y] = outer[y - d];
          mean[y] = mean[y - d].clone();
          break;
        }
        if (y + d <= y1 && has[y + d]) {
          has[y] = true;
          outer[y] = outer[y + d];
          mean[y] = mean[y + d].clone();
          break;
        }
      }
    }
    BufferedImage patch = new BufferedImage(CELL, CELL, BufferedImage.TYPE_INT_ARGB);
    double[] shade = {0.70, 0.82, 0.94, 1.05, 1.12, 1.08, 1.00, 0.92, 0.85, 0.82};
    for (int y = y0; y <= y1; y++) {
      if (!has[y]) continue;
      int endDist = Math.min(y - y0, y1 - y);
      double endFade = Math.min(1.0, 0.35 + endDist / 12.0);
      for (int dx = 0; dx < width; dx++) {
        int x = side == 0 ? outer[y] + dx : outer[y] - dx;
        if (x < 0 || x >= CELL) continue;
        double f = shade[Math.min(dx, shade.length - 1)] * endFade;
        if (dx >= shade.length) f *= Math.max(0.55, 1.0 - (dx - shade.length) * 0.03);
        int a = (int) Math.round(255 * endFade);
        patch.setRGB(x, y, argb(a,
            clamp255(mean[y][0] * f), clamp255(mean[y][1] * f), clamp255(mean[y][2] * f)));
      }
    }
    return patch;
  }

  private static int clamp255(double v) {
    return Math.max(0, Math.min(255, (int) Math.round(v)));
  }

  /** Dark tire core in the rect, trimmed to one tire diameter around the wheel centre:
   *  dark visible pixels in components touching background. */
  private static boolean[] tireCore(int[] cell, int[] rect, int centreY) {
    boolean[] candidate = new boolean[CELL * CELL];
    for (int y = rect[1]; y <= rect[3]; y++) {
      if (y < centreY - TIRE_HALF_LENGTH || y > centreY + TIRE_HALF_LENGTH) continue;
      for (int x = rect[0]; x <= rect[2]; x++) {
        int argb = cell[y * CELL + x];
        if (alpha(argb) >= ALPHA_VISIBLE && maxRgb(argb) < TIRE_MAX_RGB) {
          candidate[y * CELL + x] = true;
        }
      }
    }
    boolean[] kept = new boolean[CELL * CELL];
    boolean[] seen = new boolean[CELL * CELL];
    int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    for (int y = rect[1]; y <= rect[3]; y++) {
      for (int x = rect[0]; x <= rect[2]; x++) {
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
                && nx >= rect[0] && nx <= rect[2] && ny >= rect[1] && ny <= rect[3]) {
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

  private static boolean[] dilate(boolean[] mask, int[] rect, int radius) {
    boolean[] out = new boolean[CELL * CELL];
    for (int y = rect[1]; y <= rect[3]; y++) {
      for (int x = rect[0]; x <= rect[2]; x++) {
        if (!mask[y * CELL + x]) continue;
        for (int dy = -radius; dy <= radius; dy++) {
          for (int dx = -radius; dx <= radius; dx++) {
            int nx = x + dx;
            int ny = y + dy;
            if (nx >= rect[0] && nx <= rect[2] && ny >= rect[1] && ny <= rect[3]) {
              out[ny * CELL + nx] = true;
            }
          }
        }
      }
    }
    return out;
  }

  /** Braking (red core) or reverse (white core) lamps, confined to the lamp boxes. */
  private static int[] litVariant(int[] base, boolean braking) {
    int[] out = base.clone();
    for (int[] box : LAMP_BOXES) {
      boolean[] core = new boolean[CELL * CELL];
      for (int y = box[1]; y <= box[3]; y++) {
        for (int x = box[0]; x <= box[2]; x++) {
          int argb = base[y * CELL + x];
          int r = (argb >>> 16) & 0xFF;
          int g = (argb >>> 8) & 0xFF;
          core[y * CELL + x] = alpha(argb) >= ALPHA_VISIBLE && r > 100 && r > g + 40;
        }
      }
      boolean[] halo = dilate(core, box, 3);
      for (int y = box[1]; y <= box[3]; y++) {
        for (int x = box[0]; x <= box[2]; x++) {
          int i = y * CELL + x;
          int a = alpha(base[i]);
          if (core[i]) {
            out[i] = braking ? argb(a, 255, 45, 45) : argb(a, 255, 255, 255);
          } else if (halo[i] && a >= ALPHA_VISIBLE) {
            int r = red(base[i]);
            int g = green(base[i]);
            int b = blue(base[i]);
            out[i] = braking
                ? argb(a, mix(r, 255, 0.35), mix(g, 60, 0.35), mix(b, 60, 0.35))
                : argb(a, mix(r, 255, 0.35), mix(g, 255, 0.35), mix(b, 255, 0.35));
          }
        }
      }
    }
    return out;
  }

  /** Roll: lateral shear fading from the front (6 px) to the rear (0). */
  private static int[] roll(int[] base, int direction) {
    int[] out = new int[CELL * CELL];
    for (int y = 0; y < CELL; y++) {
      double fade = 1.0 - Math.max(0, Math.min(1, (y - TOP_Y) / (double) VISIBLE_HEIGHT));
      double dx = direction * 6.0 * fade;
      for (int x = 0; x < CELL; x++) {
        out[y * CELL + x] = sampleBilinear(base, x - dx, y);
      }
    }
    return out;
  }

  /** Nose-dive: the front of the body compresses toward the rear (up to 8 px at the nose). */
  private static int[] noseDive(int[] base) {
    int[] out = new int[CELL * CELL];
    for (int y = 0; y < CELL; y++) {
      double t = Math.max(0, Math.min(1, (y - TOP_Y) / (double) VISIBLE_HEIGHT));
      double dy = 8.0 * (1.0 - t) * (1.0 - t);
      for (int x = 0; x < CELL; x++) {
        out[y * CELL + x] = sampleBilinear(base, x, y - dy);
      }
    }
    return out;
  }

  private static int[] withLampBoxesRestored(int[] transformed, int[] base) {
    int[] out = transformed.clone();
    for (int[] box : LAMP_BOXES) {
      for (int y = box[1]; y <= box[3]; y++) {
        for (int x = box[0]; x <= box[2]; x++) {
          out[y * CELL + x] = base[y * CELL + x];
        }
      }
    }
    return out;
  }

  private static int sampleBilinear(int[] image, double sx, double sy) {
    if (sx < 0 || sy < 0 || sx > CELL - 1 || sy > CELL - 1) return 0;
    int x0 = (int) Math.floor(sx);
    int y0 = (int) Math.floor(sy);
    int x1 = Math.min(CELL - 1, x0 + 1);
    int y1 = Math.min(CELL - 1, y0 + 1);
    double fx = sx - x0;
    double fy = sy - y0;
    int a = 0;
    int r = 0;
    int g = 0;
    int b = 0;
    int[][] pts = {{x0, y0}, {x1, y0}, {x0, y1}, {x1, y1}};
    double[] wts = {(1 - fx) * (1 - fy), fx * (1 - fy), (1 - fx) * fy, fx * fy};
    for (int k = 0; k < 4; k++) {
      int argb = image[pts[k][1] * CELL + pts[k][0]];
      a += alpha(argb) * wts[k];
      r += red(argb) * wts[k];
      g += green(argb) * wts[k];
      b += blue(argb) * wts[k];
    }
    return argb((int) Math.round(a), (int) Math.round(r), (int) Math.round(g), (int) Math.round(b));
  }

  private static int compositeOver(int bottom, int top) {
    int ta = alpha(top);
    if (ta == 0) return bottom;
    if (ta == 255) return top;
    int ba = alpha(bottom);
    double tf = ta / 255.0;
    double bf = ba / 255.0 * (1 - tf);
    double oa = tf + bf;
    if (oa <= 0) return 0;
    int r = (int) Math.round((red(top) * tf + red(bottom) * bf) / oa);
    int g = (int) Math.round((green(top) * tf + green(bottom) * bf) / oa);
    int b = (int) Math.round((blue(top) * tf + blue(bottom) * bf) / oa);
    return argb((int) Math.round(oa * 255), r, g, b);
  }

  private static void verifyInvariance(int[] straight, int[] pose, String label) {
    for (int y = 0; y < CELL; y++) {
      for (int x = 0; x < CELL; x++) {
        if (inWheelZones(x, y)) continue;
        if (straight[y * CELL + x] != pose[y * CELL + x]) {
          throw new IllegalStateException(label + ": differs outside wheel zones at " + x + "," + y);
        }
      }
    }
  }

  private static boolean inWheelZones(int x, int y) {
    for (int[] zone : WHEEL_ZONES) {
      if (x >= zone[0] && x <= zone[2] && y >= zone[1] && y <= zone[3]) return true;
    }
    return false;
  }

  private static void printBounds(String label, int[] cell) {
    int[] b = silhouetteBoundsForCell(cell);
    System.out.printf("%s bounds x[%d,%d] y[%d,%d]%n", label, b[0], b[2], b[1], b[3]);
  }

  private static int[] silhouetteBoundsForCell(int[] argb) {
    int w = argb.length == CELL * CELL ? CELL : -1;
    // Width is carried by caller contexts below via image dimensions; cell arrays are square.
    int minX = Integer.MAX_VALUE;
    int minY = Integer.MAX_VALUE;
    int maxX = -1;
    int maxY = -1;
    int width = w > 0 ? w : 0;
    if (width == 0) throw new IllegalStateException("cell array expected");
    for (int y = 0; y < width; y++) {
      for (int x = 0; x < width; x++) {
        if (alpha(argb[y * width + x]) >= ALPHA_VISIBLE) {
          minX = Math.min(minX, x);
          maxX = Math.max(maxX, x);
          minY = Math.min(minY, y);
          maxY = Math.max(maxY, y);
        }
      }
    }
    return new int[] {minX, minY, maxX, maxY};
  }

  private static int[] silhouetteBoundsForImage(BufferedImage image) {
    int minX = Integer.MAX_VALUE;
    int minY = Integer.MAX_VALUE;
    int maxX = -1;
    int maxY = -1;
    for (int y = 0; y < image.getHeight(); y++) {
      for (int x = 0; x < image.getWidth(); x++) {
        if (alpha(image.getRGB(x, y)) >= ALPHA_VISIBLE) {
          minX = Math.min(minX, x);
          maxX = Math.max(maxX, x);
          minY = Math.min(minY, y);
          maxY = Math.max(maxY, y);
        }
      }
    }
    return new int[] {minX, minY, maxX, maxY};
  }

  private static int[] toArgb(BufferedImage image) {
    int w = image.getWidth();
    int h = image.getHeight();
    int[] out = new int[w * h];
    for (int y = 0; y < h; y++) {
      for (int x = 0; x < w; x++) {
        out[y * w + x] = image.getRGB(x, y);
      }
    }
    return out;
  }

  private static BufferedImage read(String path) throws Exception {
    BufferedImage image = ImageIO.read(new File(path));
    if (image == null) throw new IllegalStateException("cannot read " + path);
    return image;
  }

  private static void writePng(BufferedImage image, String path) throws Exception {
    BufferedImage out = new BufferedImage(image.getWidth(), image.getHeight(),
        BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = out.createGraphics();
    g.drawImage(image, 0, 0, null);
    g.dispose();
    if (!ImageIO.write(out, "png", new File(path))) {
      throw new IllegalStateException("cannot write " + path);
    }
  }

  private static void writeAtlas(int[][] cells, String path) throws Exception {
    BufferedImage out = new BufferedImage(CELL * CELLS, CELL, BufferedImage.TYPE_INT_ARGB);
    for (int c = 0; c < CELLS; c++) {
      for (int y = 0; y < CELL; y++) {
        for (int x = 0; x < CELL; x++) {
          out.setRGB(c * CELL + x, y, cells[c][y * CELL + x]);
        }
      }
    }
    if (!ImageIO.write(out, "png", new File(path))) {
      throw new IllegalStateException("cannot write " + path);
    }
  }

  private static int alpha(int argb) { return (argb >>> 24) & 0xFF; }
  private static int red(int argb) { return (argb >>> 16) & 0xFF; }
  private static int green(int argb) { return (argb >>> 8) & 0xFF; }
  private static int blue(int argb) { return argb & 0xFF; }

  private static int argb(int a, int r, int g, int b) {
    return ((a & 0xFF) << 24) | ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);
  }

  private static int mix(int from, int to, double t) {
    return (int) Math.round(from + (to - from) * t);
  }

  private static int maxRgb(int argb) {
    return Math.max(red(argb), Math.max(green(argb), blue(argb)));
  }
}
