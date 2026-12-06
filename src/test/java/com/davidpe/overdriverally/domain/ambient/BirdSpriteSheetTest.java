package com.davidpe.overdriverally.domain.ambient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.badlogic.gdx.Files;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.davidpe.overdriverally.infrastructure.gdx.HeadlessGdx;
import java.io.File;
import java.lang.reflect.Proxy;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** OVE-110: the bird atlas is uploaded once and exposes all four cached poses. */
class BirdSpriteSheetTest {

    private static Files previousFiles;

    @BeforeAll
    static void installHeadlessGlobals() {
        HeadlessGdx.install();
        previousFiles = Gdx.files;
        Gdx.files = (Files) Proxy.newProxyInstance(
                Files.class.getClassLoader(), new Class<?>[] {Files.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("internal") && args != null && args.length == 1) {
                        return new FileHandle(new File("src/main/resources", (String) args[0]));
                    }
                    return null;
                });
    }

    @AfterAll
    static void restoreHeadlessGlobals() {
        Gdx.files = previousFiles;
        HeadlessGdx.restore();
    }

    @Test
    void loadsOneTextureAndSelectsEveryWingPose() {
        BirdSpriteSheet sprites = new BirdSpriteSheet();
        try {
            for (int frame = 0; frame < BirdSpriteSheet.FRAME_COUNT; frame++) {
                TextureRegion region = sprites.region(frame);
                assertEquals(BirdSpriteSheet.CELL_WIDTH, region.getRegionWidth());
                assertEquals(BirdSpriteSheet.CELL_HEIGHT, region.getRegionHeight());
                assertSame(sprites.texture(), region.getTexture());
            }
            assertEquals(sprites.region(0), sprites.region(BirdSpriteSheet.FRAME_COUNT),
                    "poses wrap deterministically");
            assertEquals(sprites.region(0), sprites.region(-BirdSpriteSheet.FRAME_COUNT));
        } finally {
            sprites.dispose();
            sprites.dispose();
        }
    }
}
