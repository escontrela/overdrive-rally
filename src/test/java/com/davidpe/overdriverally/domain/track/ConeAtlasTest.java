package com.davidpe.overdriverally.domain.track;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/** OVE-106: the original cone atlas has real alpha and four legible state rows. */
class ConeAtlasTest {

    @Test
    void atlasDimensionsAndEveryStateRowCarryTransparentArt() throws Exception {
        BufferedImage sheet = load(ConeSpriteSheet.INTERNAL_PATH);
        assertEquals(256, sheet.getWidth());
        assertEquals(256, sheet.getHeight());
        assertTrue(sheet.getColorModel().hasAlpha(), "the atlas has an alpha channel");

        for (int row = 0; row < ConeSpriteSheet.ROWS; row++) {
            int visiblePixels = 0;
            for (int frame = 0; frame < ConeSpriteSheet.COLUMNS; frame++) {
                int cellVisible = 0;
                int minX = frame * ConeSpriteSheet.CELL_WIDTH;
                int minY = row * ConeSpriteSheet.CELL_HEIGHT;
                for (int y = 0; y < ConeSpriteSheet.CELL_HEIGHT; y++) {
                    for (int x = 0; x < ConeSpriteSheet.CELL_WIDTH; x++) {
                        int alpha = sheet.getRGB(minX + x, minY + y) >>> 24;
                        if (alpha > 8) {
                            cellVisible++;
                        }
                        if (x < 2 || y < 2 || x >= ConeSpriteSheet.CELL_WIDTH - 2
                                || y >= ConeSpriteSheet.CELL_HEIGHT - 2) {
                            assertEquals(0, alpha, "cell border stays fully transparent");
                        }
                    }
                }
                assertTrue(cellVisible > 200,
                        "row " + row + " frame " + frame + " has visible art");
                assertTrue((sheet.getRGB(minX + 32, minY + 32) >>> 24) > 200,
                        "the cone silhouette is opaque at the cell centre");
                visiblePixels += cellVisible;
            }
            assertTrue(visiblePixels > 1_000, "state row " + row + " is populated");
        }
    }

    /**
     * Regression for the TL review: the upright cone must be a circular top-down cone, never an
     * opaque square plate inside the cell. Every pixel outside the soft-shadow radius is alpha 0.
     */
    @Test
    void uprightCellsHaveTransparentBackgroundOutsideTheCircularSilhouette() throws Exception {
        BufferedImage sheet = load(ConeSpriteSheet.INTERNAL_PATH);
        for (int frame = 0; frame < ConeSpriteSheet.COLUMNS; frame++) {
            int minX = frame * ConeSpriteSheet.CELL_WIDTH;
            int minY = 0;
            int[] corners = {
                sheet.getRGB(minX, minY),
                sheet.getRGB(minX + ConeSpriteSheet.CELL_WIDTH - 1, minY),
                sheet.getRGB(minX, minY + ConeSpriteSheet.CELL_HEIGHT - 1),
                sheet.getRGB(minX + ConeSpriteSheet.CELL_WIDTH - 1,
                        minY + ConeSpriteSheet.CELL_HEIGHT - 1),
            };
            for (int corner : corners) {
                assertEquals(0, corner >>> 24, "every cell corner is transparent");
            }
            for (int y = 0; y < ConeSpriteSheet.CELL_HEIGHT; y++) {
                for (int x = 0; x < ConeSpriteSheet.CELL_WIDTH; x++) {
                    float dx = x - 32f;
                    float dy = y - 32f;
                    if (Math.hypot(dx, dy) > 28f) {
                        assertEquals(0, sheet.getRGB(minX + x, minY + y) >>> 24,
                                "no square plate or opaque background outside the cone");
                    }
                }
            }
        }
    }

    private static BufferedImage load(String resource) throws Exception {
        try (InputStream input = ConeAtlasTest.class.getClassLoader()
                .getResourceAsStream(resource)) {
            if (input == null) {
                throw new IllegalStateException("missing resource " + resource);
            }
            return ImageIO.read(input);
        }
    }
}
