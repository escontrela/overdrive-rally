import java.awt.image.BufferedImage;
import java.io.File;
import java.security.MessageDigest;
import java.util.HexFormat;
import javax.imageio.ImageIO;

/**
 * OVE-114 deterministic reverse-light atlas compositor.
 *
 * <p>Starts from the EXACT normal Astra atlas ({@code astra-sprite-sheet-v1.png}) and writes a white
 * reverse-lamp variant only inside the same three local lamp/halo rectangles used by the approved
 * brake-light composite. Every pixel outside those rectangles, and the whole alpha channel, stays
 * byte-identical to the normal atlas. The AI image draft
 * {@code exec-442581ec-...png} was inspected and rejected because its alpha, silhouette and cell
 * bounds differ; this script is the authoritative reproducible source.
 *
 * <p>The approved braking atlas ({@code astra-sprite-sheet-braking-v1.png}, itself the deterministic
 * composite of the PO-approved {@code astra-sprite-sheet-braking-v2.png}) is used as the light
 * intensity mask: only pixels it actually changed versus the normal atlas are converted. No car
 * body, grille, glass, wheel, shadow or transparency is touched.
 *
 * <p>Run from the repository root:
 * <pre>
 *   java scripts/ComposeAstraReverseAtlas.java
 * </pre>
 *
 * Output: {@code src/main/resources/assets/images/vehicles/astra-sprite-sheet-reverse-v1.png}.
 */
public final class ComposeAstraReverseAtlas {

  private static final int CELL = 724;
  private static final int CELLS = 3;

  /**
   * Same allowed rectangles as {@link ComposeAstraBrakingAtlas} (x0, y0, x1, y1; inclusive, PNG
   * space y-down): each lateral tail lamp plus its short halo and the central third lamp plus halo.
   */
  static final int[] LEFT_LAMP = {215, 533, 318, 645};
  static final int[] RIGHT_LAMP = {402, 531, 510, 643};
  static final int[] CENTER_LAMP = {318, 531, 406, 583};

  /** Per-channel difference below LOW is left untouched; HIGH is a fully lit lamp pixel. */
  private static final int LOW = 6;
  private static final int HIGH = 36;

  private static final String NORMAL =
      "src/main/resources/assets/images/vehicles/astra-sprite-sheet-v1.png";
  private static final String BRAKING =
      "src/main/resources/assets/images/vehicles/astra-sprite-sheet-braking-v1.png";
  private static final String PRODUCTION =
      "src/main/resources/assets/images/vehicles/astra-sprite-sheet-reverse-v1.png";

  private ComposeAstraReverseAtlas() {}

  public static void main(String[] args) throws Exception {
    BufferedImage original = ImageIO.read(new File(NORMAL));
    BufferedImage braking = ImageIO.read(new File(BRAKING));
    requireAtlas(original, "normal");
    requireAtlas(braking, "braking");

    BufferedImage output = new BufferedImage(original.getWidth(), original.getHeight(),
        BufferedImage.TYPE_INT_ARGB);
    for (int y = 0; y < original.getHeight(); y++) {
      for (int x = 0; x < original.getWidth(); x++) {
        output.setRGB(x, y, original.getRGB(x, y));
      }
    }

    int changed = 0;
    for (int cell = 0; cell < CELLS; cell++) {
      int offsetX = cell * CELL;
      for (int[] box : new int[][] {LEFT_LAMP, RIGHT_LAMP, CENTER_LAMP}) {
        for (int y = box[1]; y <= box[3]; y++) {
          for (int x = box[0]; x <= box[2]; x++) {
            int px = offsetX + x;
            int before = original.getRGB(px, y);
            if (alpha(before) < 8) {
              continue; // never add car pixels or alter transparent margins
            }
            int lamp = braking.getRGB(px, y);
            int delta = maxRgbDelta(before, lamp);
            if (delta <= LOW) {
              continue; // the brake compositor left this pixel untouched
            }
            double t = Math.min(1.0, (delta - LOW) / (double) (HIGH - LOW));
            double weight = t * t * (3.0 - 2.0 * t); // smoothstep: no hard box seam
            // The braking atlas supplies the lit-pixel brightness so the white core and the short
            // halo keep the approved lamp shape instead of a flat white rectangle.
            int hottest = Math.max(red(lamp), Math.max(green(lamp), blue(lamp)));
            double hot = clamp01((hottest - 40.0) / 200.0);
            int target = (int) Math.round(120.0 + 135.0 * hot);
            int targetBlue = Math.min(255, target + 15);
            int r = blend(red(before), target, weight);
            int g = blend(green(before), target, weight);
            int b = blend(blue(before), targetBlue, weight);
            // Preserve the ORIGINAL alpha bit-for-bit.
            output.setRGB(px, y, (before & 0xFF000000) | (r << 16) | (g << 8) | b);
            changed++;
          }
        }
      }
    }

    ImageIO.write(output, "png", new File(PRODUCTION));
    verify(original, output);
    System.out.printf("OVE-114 composed %s: %d changed RGB pixels, %d bytes, sha256=%s%n",
        PRODUCTION, changed, new File(PRODUCTION).length(), sha256(new File(PRODUCTION)));
  }

  private static void verify(BufferedImage original, BufferedImage output) {
    if (output.getWidth() != CELL * CELLS || output.getHeight() != CELL) {
      throw new IllegalStateException("output must be 2172x724");
    }
    int outside = 0;
    int alphaMismatch = 0;
    for (int cell = 0; cell < CELLS; cell++) {
      int offsetX = cell * CELL;
      for (int y = 0; y < CELL; y++) {
        for (int x = 0; x < CELL; x++) {
          int px = offsetX + x;
          int before = original.getRGB(px, y);
          int after = output.getRGB(px, y);
          if (alpha(before) != alpha(after)) {
            alphaMismatch++;
          }
          if (!insideAllowedRegion(x, y)) {
            if (before != after) {
              outside++;
            }
          }
        }
      }
    }
    if (alphaMismatch != 0) {
      throw new IllegalStateException("alpha changed at " + alphaMismatch + " pixels");
    }
    if (outside != 0) {
      throw new IllegalStateException("pixels outside allowed light regions changed: " + outside);
    }
    System.out.println(
        "OVE-114 invariants: alpha identical; 0 changed pixels outside lamp regions");
  }

  private static boolean insideAllowedRegion(int x, int y) {
    return inside(LEFT_LAMP, x, y) || inside(RIGHT_LAMP, x, y) || inside(CENTER_LAMP, x, y);
  }

  private static boolean inside(int[] box, int x, int y) {
    return x >= box[0] && x <= box[2] && y >= box[1] && y <= box[3];
  }

  private static void requireAtlas(BufferedImage image, String label) {
    if (image.getWidth() != CELL * CELLS || image.getHeight() != CELL) {
      throw new IllegalStateException(label + " atlas must be 2172x724, got "
          + image.getWidth() + "x" + image.getHeight());
    }
  }

  private static int maxRgbDelta(int a, int b) {
    return Math.max(Math.abs(red(a) - red(b)),
        Math.max(Math.abs(green(a) - green(b)), Math.abs(blue(a) - blue(b))));
  }

  private static int blend(int from, int to, double weight) {
    return (int) Math.round(from * (1.0 - weight) + to * weight);
  }

  private static double clamp01(double value) {
    return Math.max(0.0, Math.min(1.0, value));
  }

  private static int alpha(int argb) { return (argb >>> 24) & 0xFF; }
  private static int red(int argb) { return (argb >> 16) & 0xFF; }
  private static int green(int argb) { return (argb >> 8) & 0xFF; }
  private static int blue(int argb) { return argb & 0xFF; }

  private static String sha256(File file) throws Exception {
    MessageDigest digest = MessageDigest.getInstance("SHA-256");
    try (var in = new java.io.FileInputStream(file)) {
      byte[] buffer = new byte[8192];
      int read;
      while ((read = in.read(buffer)) != -1) {
        digest.update(buffer, 0, read);
      }
    }
    return HexFormat.of().formatHex(digest.digest());
  }
}
