package com.davidpe.overdriverally.domain.track;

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

/** OVE-106: the atlas is uploaded once and exposes every state/frame without per-frame loads. */
class ConeSpriteSheetTest {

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
    void loadsOneTextureAndSelectsStateRowsAndFrames() {
        ConeSpriteSheet sprites = new ConeSpriteSheet();
        try {
            for (ConeState state : ConeState.values()) {
                for (int frame = 0; frame < ConeSpriteSheet.COLUMNS; frame++) {
                    TextureRegion region = sprites.region(state, frame);
                    assertEquals(ConeSpriteSheet.CELL_WIDTH, region.getRegionWidth());
                    assertEquals(ConeSpriteSheet.CELL_HEIGHT, region.getRegionHeight());
                    assertSame(sprites.texture(), region.getTexture());
                }
            }
            assertEquals(sprites.region(ConeState.UPRIGHT, 0),
                    sprites.region(ConeState.UPRIGHT, 4),
                    "frames wrap deterministically");
        } finally {
            sprites.dispose();
        }
    }
}
