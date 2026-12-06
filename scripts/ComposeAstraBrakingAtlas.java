import java.awt.image.BufferedImage;
import java.io.File;
import java.security.MessageDigest;
import java.util.HexFormat;
import javax.imageio.ImageIO;

/**
 * OVE-100 deterministic atlas compositor.
 *
 * <p>Starts from the EXACT normal Astra atlas and copies ONLY the approved v2 brake-light regions
 * onto it. All pixels outside the three local lamp/halo rectangles per cell, and the whole alpha
 * channel, stay byte-identical to the original. No resizing, no repainting of the car.
 *
 * <p>Run from the repository root:
 * <pre>
 *   java scripts/ComposeAstraBrakingAtlas.java
 * </pre>
 *
 * <p>Inputs:
 * <ul>
 *   <li>{@code src/main/resources/assets/images/vehicles/astra-sprite-sheet-v1.png} (normal)</li>
 *   <li>{@code src/main/resources/assets/images/vehicles/astra-sprite-sheet-braking-v2.png}
 *       (PO-approved generated source)</li>
 * </ul>
 * Output: the production braking sister atlas
 * {@code src/main/resources/assets/images/vehicles/astra-sprite-sheet-braking-v1.png}.
 */
public final class ComposeAstraBrakingAtlas {

  private static final int CELL = 724;
  private static final int CELLS = 3;

  /**
   * Local allowed rectangles in cell pixels (x0, y0, x1, y1; inclusive, PNG space y-down).
   * These cover each tail lamp plus its short soft halo, and the central third brake lamp plus
   * halo. They are intentionally identical for the three poses: the art shifts only a few pixels.
   */
  static final int[] LEFT_LAMP = {215, 533, 318, 645};
  static final int[] RIGHT_LAMP = {402, 531, 510, 643};
  static final int[] CENTER_LAMP = {318, 531, 406, 583};

  /** Per-channel difference below LOW is left untouched; HIGH reaches full v2 colour. */
  private static final int LOW = 6;
  private static final int HIGH = 36;

  private static final String ORIGINAL =
      "src/main/resources/assets/images/vehicles/astra-sprite-sheet-v1.png";
  private static final String APPROVED_SOURCE =
      "src/main/resources/assets/images/vehicles/astra-sprite-sheet-braking-v2.png";
  private static final String PRODUCTION =
      "src/main/resources/assets/images/vehicles/astra-sprite-sheet-braking-v1.png";

  private ComposeAstraBrakingAtlas() {}

  public static void main(String[] args) throws Exception {
    BufferedImage original = ImageIO.read(new File(ORIGINAL));
    BufferedImage source = ImageIO.read(new File(APPROVED_SOURCE));
    requireAtlas(original, "normal");
    requireAtlas(source, "approved braking source");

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
            int after = source.getRGB(px, y);
            int delta = maxRgbDelta(before, after);
            if (delta <= LOW) {
              continue; // identical / imperceptible: keep the exact original pixel
            }
            double t = Math.min(1.0, (delta - LOW) / (double) (HIGH - LOW));
            double weight = t * t * (3.0 - 2.0 * t); // smoothstep: no hard box seam
            int r = blend(red(before), red(after), weight);
            int g = blend(green(before), green(after), weight);
            int b = blend(blue(before), blue(after), weight);
            // Preserve the ORIGINAL alpha bit-for-bit.
            output.setRGB(px, y, (before & 0xFF000000) | (r << 16) | (g << 8) | b);
            changed++;
          }
        }
      }
    }

    ImageIO.write(output, "png", new File(PRODUCTION));
    verify(original, output);
    System.out.printf("OVE-100 composed %s: %d changed RGB pixels, %d bytes, sha256=%s%n",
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
    System.out.println("OVE-100 invariants: alpha identical; 0 changed pixels outside lamp regions");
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
