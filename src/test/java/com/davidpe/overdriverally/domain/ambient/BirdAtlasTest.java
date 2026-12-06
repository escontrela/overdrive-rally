package com.davidpe.overdriverally.domain.ambient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/** OVE-110: the original bird atlas has real alpha and four distinct, legible wing poses. */
class BirdAtlasTest {

    @Test
    void atlasDimensionsAndEveryWingPoseCarryTransparentArt() throws Exception {
        BufferedImage sheet = load(BirdSpriteSheet.INTERNAL_PATH);
        assertEquals(BirdSpriteSheet.CELL_WIDTH * BirdSpriteSheet.FRAME_COUNT, sheet.getWidth());
        assertEquals(BirdSpriteSheet.CELL_HEIGHT, sheet.getHeight());
        assertTrue(sheet.getColorModel().hasAlpha(), "the atlas has a real alpha channel");

        Set<Integer> poseSignatures = new HashSet<>();
        int extendedWidth = 0;
        int foldedWidth = 0;
        for (int frame = 0; frame < BirdSpriteSheet.FRAME_COUNT; frame++) {
            int originX = frame * BirdSpriteSheet.CELL_WIDTH;
            int visible = 0;
            int minX = Integer.MAX_VALUE;
            int maxX = -1;
            int signature = 17;
            for (int y = 0; y < BirdSpriteSheet.CELL_HEIGHT; y++) {
                for (int x = 0; x < BirdSpriteSheet.CELL_WIDTH; x++) {
                    int alpha = sheet.getRGB(originX + x, y) >>> 24;
                    if (x < 2 || y < 2 || x >= BirdSpriteSheet.CELL_WIDTH - 2
                            || y >= BirdSpriteSheet.CELL_HEIGHT - 2) {
                        assertEquals(0, alpha, "cell border stays fully transparent");
                    }
                    if (alpha > 8) {
                        visible++;
                        minX = Math.min(minX, x);
                        maxX = Math.max(maxX, x);
                    }
                    signature = signature * 31 + (alpha > 8 ? 1 : 0);
                }
            }
            assertTrue(visible > 800, "pose " + frame + " has a populated silhouette");
            assertTrue((sheet.getRGB(originX + 64, 64) >>> 24) > 200,
                    "the body is opaque at the cell centre");
            poseSignatures.add(signature);
            if (frame == 0) {
                extendedWidth = maxX - minX + 1;
            } else if (frame == 2) {
                foldedWidth = maxX - minX + 1;
            }
        }
        assertEquals(BirdSpriteSheet.FRAME_COUNT, poseSignatures.size(),
                "every wing pose is a distinct silhouette");
        assertTrue(extendedWidth > foldedWidth + 25,
                "extended wings are clearly wider than the folded pose");
    }

    private static BufferedImage load(String resource) throws Exception {
        try (InputStream input = BirdAtlasTest.class.getClassLoader()
                .getResourceAsStream(resource)) {
            if (input == null) {
                throw new IllegalStateException("missing resource " + resource);
            }
            return ImageIO.read(input);
        }
    }
}
