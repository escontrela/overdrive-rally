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
                        if (x == 0 || y == 0) {
                            assertEquals(0, alpha, "cell margins stay transparent");
                        }
                    }
                }
                assertTrue(cellVisible > 200,
                        "row " + row + " frame " + frame + " has visible art");
                visiblePixels += cellVisible;
            }
            assertTrue(visiblePixels > 1_000, "state row " + row + " is populated");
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
