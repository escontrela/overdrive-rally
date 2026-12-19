import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import javax.imageio.ImageIO;

/**
 * Deterministic MINI John Cooper Works asset preparation (OVE-178, PO supplied combined sheet).
 *
 * <p>Input is the single PO combined sheet (1536x1024 RGBA, actual alpha preserved: max alpha
 * 254, background alpha 0): front view top-left, side view bottom-left with the nose to the
 * left, and the top view occupying the right side nose-up. The committed source is
 * {@code src/main/resources/assets/images/vehicles/mini-john-cooper-works-source-sheet-v1.png}
 * (sha256 651075a051cac4c288789a2cf91c29e00ab029a7cfb1893c6888de4e5b5e66e8); {@code
 * /tmp/overdrive-mini-assets/sheet.png} from the PO generation is accepted as an alternative.
 * Pass either the sheet path or a directory containing {@code sheet.png} as argument 0.
 * Source files are never modified; the SHA-256 is printed for identity.
 *
 * <p>Split regions use the measured empty separator bands of the sheet (alpha &gt;= 16 runs):
 * front x[252,733] y[61,454], side x[39,968] y[562,947] (the side view crosses the horizontal
 * midline and ends at x=968, so its split extends to x=1000), top x[1003,1479] y[31,1001] nose
 * up. The generator verifies those bounds and fails loudly if the sheet changes.
 *
 * <p>Outputs (all derived from the single top view base, one coherent body render, as in
 * {@code PrepareAudiQ3Assets}):
 * <ul>
 *   <li>Garage front/side cutouts trimmed to the alpha&gt;=16 silhouette (+4 px padding):
 *       {@code mini-john-cooper-works-front-v1.png}, {@code mini-john-cooper-works-side-v1.png}
 *       (black three-door hatch, black wheels with red calipers/accents, as photographed).</li>
 *   <li>Six 2172x724 driving atlases {@code mini-john-cooper-works-sprite-sheet-*-v1.png}
 *       (normal, braking, reverse, roll-left, roll-right, nose-dive), each with
 *       STRAIGHT/LEFT/RIGHT cells in a 724x724 cell. The top view is scaled so its visible
 *       length is 621 px (the shared 64-world-unit scale of Astra/Porsche/Audi), centred at
 *       the cell pivot column (visible x[209,513] in the base cell; the widest rows are the
 *       mirrors at y285-288). Steering poses are synthesised per set from that set's own
 *       straight cell so the canonical body lighting never changes between poses: only the
 *       measured dark front-tire bands are rotated by 16 degrees about their wheel centres
 *       and every other pixel is the set's straight body (left/right are pixel-identical
 *       outside the front-wheel zones).</li>
 * </ul>
 *
 * <p>Measured on the scaled base cell (alpha &gt;= 16): front-wheel arch plateau at y156-196
 * (left edge x=223, right edge x=498), giving wheel centre row y=176; the visible dark tire
 * band sits just inside the highlighted fender edge (row 176: left band x234-245, right band
 * x477-487), giving wheel centres (239,176) and (482,176). Rear-lamp red clusters (r&gt;100
 * and r&gt;g+40, components of at least 10 px) measure left x[249,272] y[605,631] and right
 * x[452,472] y[605,631]; the published lamp boxes add a 14 px halo margin. Unlike the white
 * Audi, the black MINI body is itself dark, so the tire core is measured as the dark band
 * 6-26 px inward from the silhouette edge per row (not a background-touching component), and
 * the virtual tire patch spreads that band's per-row tread colour across a full tire width
 * from the measured silhouette edge; inside the wheel zone it replaces the straight band
 * where it lands and protrudes outside the silhouette, never clearing bodywork to
 * transparency.
 *
 * <pre>
 *   java scripts/PrepareMiniAssets.java [/tmp/overdrive-mini-assets]
 * </pre>
 */
public final class PrepareMiniAssets {

  private static final int CELL = 724;
  private static final int CELLS = 3;
  private static final int VISIBLE_HEIGHT = 621;
  private static final int TOP_Y = 48;
  private static final int ALPHA_VISIBLE = 16;

  /** Sheet split regions {x0,y0,x1,y1} exclusive end, chosen inside the measured empty bands. */
  private static final int[][] SPLITS = {
      {0, 0, 800, 512},     // front (top-left)
      {0, 512, 1000, 1024}, // side (bottom-left, nose left; crosses x=768 up to x=968)
      {1000, 0, 1536, 1024} // top (right, nose up)
  };
  /** Measured alpha&gt;=16 bounds {minX,minY,maxX,maxY} of each split region in sheet pixels. */
  private static final int[][] EXPECTED_SOURCE_BOUNDS = {
      {252, 61, 733, 454},
      {39, 562, 968, 947},
      {1003, 31, 1479, 1001},
  };

  /** Rear lamp boxes {x0,y0,x1,y1} inclusive: measured red clusters (left x[249,272]
   *  y[605,631], right x[452,472] y[605,631]) plus a 14 px halo margin. */
  private static final int[][] LAMP_BOXES = {
      {235, 591, 286, 645},
      {438, 591, 486, 645},
  };

  /** Front tire patch rectangles {x0,y0,x1,y1} inclusive and wheel centres, measured on the
   *  base cell (fender edge at x223/x498 on the arch plateau y156-196, dark tire band just
   *  inside it; centre row y176). */
  private static final int[][] TIRE_PATCHES = {
      {223, 121, 265, 231},
      {456, 121, 498, 231},
  };
  private static final double[][] WHEEL_CENTRES = {
      {239, 176},
      {482, 176},
  };
  /** Front-wheel zones: the only area where LEFT/RIGHT may differ from STRAIGHT. */
  private static final int[][] WHEEL_ZONES = {
      {205, 116, 275, 236},
      {446, 116, 516, 236},
  };
  private static final double STEER_DEGREES = 16.0;
  /** Dark tire-band threshold: the band measures maxRGB ~6-12 against the ~55-100 fender edge. */
  private static final int TIRE_MAX_RGB = 40;
  /** Measured band extent inward from the silhouette edge, in px: at the centre row the dark
   *  band runs x234-245 from the x223 edge (inward 11-22); margins are added on both sides. */
  private static final int TIRE_BAND_MIN_INWARD = 6;
  private static final int TIRE_BAND_MAX_INWARD = 26;
  /** Half-length of the visible tire along the car axis (tire diameter at this scale). */
  private static final int TIRE_HALF_LENGTH = 48;

  private static final String GARAGE_DIR = "src/main/resources/assets/images/ui/garage/";
  private static final String VEHICLE_DIR = "src/main/resources/assets/images/vehicles/";
  private static final String FRONT_OUT = "mini-john-cooper-works-front-v1.png";
  private static final String SIDE_OUT = "mini-john-cooper-works-side-v1.png";
  private static final String COMMITTED_SHEET =
      VEHICLE_DIR + "mini-john-cooper-works-source-sheet-v1.png";

  public static void main(String[] args) throws Exception {
    String sheetPath = resolveSheetPath(args.length > 0 ? args[0] : COMMITTED_SHEET);
    BufferedImage sheet = read(sheetPath);
    byte[] bytes = Files.readAllBytes(new File(sheetPath).toPath());
    System.out.println("source sheet " + sheetPath + " sha256="
        + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)));
    if (sheet.getWidth() != 1536 || sheet.getHeight() != 1024) {
      throw new IllegalStateException(
          "expected the 1536x1024 PO sheet, got " + sheet.getWidth() + "x" + sheet.getHeight());
    }

    BufferedImage[] parts = new BufferedImage[3];
    String[] partNames = {"front", "side", "top"};
    for (int i = 0; i < 3; i++) {
      int[] split = SPLITS[i];
      parts[i] = sheet.getSubimage(split[0], split[1], split[2] - split[0], split[3] - split[1]);
      int[] bounds = silhouetteBoundsForImage(parts[i]);
      int[] expected = EXPECTED_SOURCE_BOUNDS[i];
      int[] actual = {bounds[0] + split[0], bounds[1] + split[1], bounds[2] + split[0],
          bounds[3] + split[1]};
      System.out.printf("%s sheet bounds x[%d,%d] y[%d,%d]%n", partNames[i],
          actual[0], actual[2], actual[1], actual[3]);
      if (actual[0] != expected[0] || actual[1] != expected[1] || actual[2] != expected[2]
          || actual[3] != expected[3]) {
        throw new IllegalStateException(partNames[i] + " bounds changed: expected "
            + java.util.Arrays.toString(expected) + " got " + java.util.Arrays.toString(actual)
            + "; re-measure the split regions, tire patches and lamp boxes before regenerating");
      }
    }

    writePng(trimToSilhouette(parts[0], 4), GARAGE_DIR + FRONT_OUT);
    writePng(trimToSilhouette(parts[1], 4), GARAGE_DIR + SIDE_OUT);
    System.out.println("wrote garage front/side cutouts");

    int[] base = buildBaseCell(parts[2]);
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
        "mini-john-cooper-works-sprite-sheet-v1.png",
        "mini-john-cooper-works-sprite-sheet-braking-v1.png",
        "mini-john-cooper-works-sprite-sheet-reverse-v1.png",
        "mini-john-cooper-works-sprite-sheet-roll-left-v1.png",
        "mini-john-cooper-works-sprite-sheet-roll-right-v1.png",
        "mini-john-cooper-works-sprite-sheet-nose-dive-v1.png",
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
      } else if (s >= 3) {
        printBounds(names[s] + " STRAIGHT", straight);
        printBounds(names[s] + " LEFT", left);
        printBounds(names[s] + " RIGHT", right);
      }
      writeAtlas(new int[][] {straight, left, right}, VEHICLE_DIR + names[s]);
      System.out.println("wrote " + names[s]);
    }
  }

  private static String resolveSheetPath(String argument) {
    File file = new File(argument);
    if (file.isDirectory()) {
      return new File(file, "sheet.png").getPath();
    }
    return argument;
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

  /** Steering pose: straight body with only the rotated front-tire bands changed. */
  private static int[] steerPose(int[] straight, int direction) {
    int[] out = straight.clone();
    double angle = Math.toRadians(direction * STEER_DEGREES);
    for (int side = 0; side < 2; side++) {
      int[] rect = TIRE_PATCHES[side];
      boolean[] core = tireCore(straight, rect, side);
      // Patch: a virtual full-width tire built from the straight band's per-row tread
      // colours (the top view only shows a thin sliver of the real tire; the rest sits
      // under the fender). Rotated under the restored body below, only the protruding
      // angled ends show outside the silhouette.
      BufferedImage patch = virtualTirePatch(straight, side, core);
      BufferedImage layer = new BufferedImage(CELL, CELL, BufferedImage.TYPE_INT_ARGB);
      Graphics2D g = layer.createGraphics();
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      AffineTransform transform = AffineTransform.getRotateInstance(
          angle, WHEEL_CENTRES[side][0], WHEEL_CENTRES[side][1]);
      g.drawImage(patch, transform, null);
      g.dispose();
      // Composite inside this side's wheel zone only: the rotated tire replaces the measured
      // straight tire band where it lands and protrudes outside the silhouette at its turned
      // ends; every other pixel (fender edge included) is the straight body pixel-for-pixel.
      // The black body is never cleared to transparency, so no arch notch can appear.
      int[] zone = WHEEL_ZONES[side];
      for (int y = zone[1]; y <= zone[3]; y++) {
        for (int x = zone[0]; x <= zone[2]; x++) {
          int i = y * CELL + x;
          int tire = layer.getRGB(x, y);
          if (alpha(tire) > 0 && (core[i] || alpha(straight[i]) < ALPHA_VISIBLE)) {
            out[i] = compositeOver(alpha(straight[i]) < ALPHA_VISIBLE ? 0 : straight[i], tire);
          }
        }
      }
    }
    return out;
  }

  /**
   * Virtual tire patch for one side: per-row tread colour sampled from the straight tire
   * band, spread across a full tire width (26 px) from the measured silhouette edge, with a
   * tread shading gradient and tapered ends. Left side grows inward (+x); the right side is
   * its mirror.
   */
  private static BufferedImage virtualTirePatch(int[] straight, int side, boolean[] core) {
    int rectX0 = TIRE_PATCHES[side][0];
    int rectX1 = TIRE_PATCHES[side][2];
    int centreY = (int) WHEEL_CENTRES[side][1];
    int y0 = centreY - TIRE_HALF_LENGTH;
    int y1 = centreY + TIRE_HALF_LENGTH;
    int width = 26;
    // Per-row silhouette edge and mean tread colour from the core; nearest-row fill for gaps.
    int[] outer = new int[CELL];
    int[][] mean = new int[CELL][3];
    boolean[] has = new boolean[CELL];
    for (int y = y0; y <= y1; y++) {
      long r = 0;
      long g = 0;
      long b = 0;
      int n = 0;
      int edge = side == 0 ? silhouetteEdgeX(straight, y, true)
          : silhouetteEdgeX(straight, y, false);
      for (int x = rectX0; x <= rectX1; x++) {
        int i = y * CELL + x;
        if (!core[i]) continue;
        r += red(straight[i]);
        g += green(straight[i]);
        b += blue(straight[i]);
        n++;
      }
      if (n > 0 && edge >= 0) {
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

  /** First visible silhouette pixel of the row from the given side, or -1 when the row is empty. */
  private static int silhouetteEdgeX(int[] cell, int y, boolean fromLeft) {
    if (fromLeft) {
      for (int x = 0; x < CELL; x++) {
        if (alpha(cell[y * CELL + x]) >= ALPHA_VISIBLE) return x;
      }
    } else {
      for (int x = CELL - 1; x >= 0; x--) {
        if (alpha(cell[y * CELL + x]) >= ALPHA_VISIBLE) return x;
      }
    }
    return -1;
  }

  /**
   * Dark front-tire band on this side: dark visible pixels (maxRGB &lt; {@link #TIRE_MAX_RGB})
   * inside the patch rectangle, within the tire diameter around the wheel centre and between
   * {@link #TIRE_BAND_MIN_INWARD} and {@link #TIRE_BAND_MAX_INWARD} px inward from the
   * silhouette edge. The black body is dark too, so the band is delimited by edge distance
   * rather than by a background-touching component (the Audi white-body rule); rows without
   * an edge contribute nothing.
   */
  private static boolean[] tireCore(int[] cell, int[] rect, int side) {
    boolean[] core = new boolean[CELL * CELL];
    int centreY = (int) WHEEL_CENTRES[side][1];
    for (int y = rect[1]; y <= rect[3]; y++) {
      if (y < centreY - TIRE_HALF_LENGTH || y > centreY + TIRE_HALF_LENGTH) continue;
      int edge = side == 0 ? silhouetteEdgeX(cell, y, true) : silhouetteEdgeX(cell, y, false);
      if (edge < 0) continue;
      for (int x = rect[0]; x <= rect[2]; x++) {
        int inward = side == 0 ? x - edge : edge - x;
        if (inward < TIRE_BAND_MIN_INWARD || inward > TIRE_BAND_MAX_INWARD) continue;
        int argb = cell[y * CELL + x];
        if (alpha(argb) >= ALPHA_VISIBLE && maxRgb(argb) < TIRE_MAX_RGB) {
          core[y * CELL + x] = true;
        }
      }
    }
    return core;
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
    int minX = Integer.MAX_VALUE;
    int minY = Integer.MAX_VALUE;
    int maxX = -1;
    int maxY = -1;
    for (int y = 0; y < CELL; y++) {
      for (int x = 0; x < CELL; x++) {
        if (alpha(argb[y * CELL + x]) >= ALPHA_VISIBLE) {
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
