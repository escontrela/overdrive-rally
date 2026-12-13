import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import javax.imageio.ImageIO;

/**
 * Prepares the generated OVE-160 control-tower sprite for in-game use. Run from the repository
 * root: {@code java scripts/prepare_control_tower_oval_asset.java}.
 *
 * <p>The generator matte carries coloured stray pixels (pure red/yellow) at alpha &le; 2 across
 * the transparent padding. They are invisible when correctly composited, but texture filtering
 * and minification can smear their RGB into the silhouette edge as a faint halo. This script
 * zeroes the RGB of every pixel with alpha &le; 10 (keeping its alpha value) and rewrites the
 * same PNG in place through a temporary file. Every pixel with alpha &gt; 10 — the whole visible
 * tower, including its measured silhouette fractions in {@code ControlTowerVariant} — is left
 * byte-identical. The script is idempotent.
 */
public final class PrepareControlTowerOvalAsset {

    private static final Path ASSET = Path.of(
            "src/main/resources/assets/images/tracks/monza/control-towers/control-tower-oval-v1.png");
    private static final int ALPHA_SILHOUETTE_THRESHOLD = 10;

    private PrepareControlTowerOvalAsset() {
    }

    public static void main(String[] args) throws Exception {
        BufferedImage image = ImageIO.read(ASSET.toFile());
        if (image == null) {
            throw new IllegalStateException("cannot read " + ASSET);
        }
        int cleaned = 0;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int argb = image.getRGB(x, y);
                int alpha = (argb >>> 24) & 0xff;
                if (alpha <= ALPHA_SILHOUETTE_THRESHOLD && (argb & 0x00ffffff) != 0) {
                    image.setRGB(x, y, alpha << 24);
                    cleaned++;
                }
            }
        }
        Path temporary = ASSET.resolveSibling(ASSET.getFileName() + ".tmp.png");
        try {
            if (!ImageIO.write(image, "png", temporary.toFile())) {
                throw new IllegalStateException("PNG writer unavailable");
            }
            Files.move(temporary, ASSET, StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
        System.out.println("OVE-160 control tower asset: cleaned " + cleaned
                + " low-alpha coloured strays in " + ASSET + " ("
                + image.getWidth() + "x" + image.getHeight() + ")");
    }
}
