package com.davidpe.overdriverally.domain.ambient;

import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Disposable;

/**
 * Loads and owns the original top-down bird atlas.
 *
 * <p>The committed sheet is 512×128 px, 8-bit RGBA, with four 128×128 transparent cells in one row:
 * wings fully extended, mid down-stroke, folded and mid up-stroke. The silhouette is authored in
 * this repository (see {@code scripts/generate_bird_sprite_sheet.java}); no art is copied from
 * another game. The texture is uploaded once and only cached regions are read while rendering.
 */
public final class BirdSpriteSheet implements Disposable {

    public static final String INTERNAL_PATH =
            "assets/images/ambient/bird-sprite-sheet-v1.png";
    public static final int CELL_WIDTH = 128;
    public static final int CELL_HEIGHT = 128;
    public static final int FRAME_COUNT = BirdAnimation.WING_POSES;
    public static final float DRAWN_CELL_WORLD = 52f;

    private final Texture texture;
    private final TextureRegion[] frames;
    private boolean disposed;

    public BirdSpriteSheet() {
        Texture created = null;
        TextureRegion[] createdFrames;
        try {
            created = new Texture(INTERNAL_PATH);
            if (created.getWidth() != CELL_WIDTH * FRAME_COUNT
                    || created.getHeight() != CELL_HEIGHT) {
                throw new IllegalStateException("Bird sprite sheet must be 512x128 pixels");
            }
            created.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
            created.setWrap(Texture.TextureWrap.ClampToEdge, Texture.TextureWrap.ClampToEdge);
            TextureRegion[][] cells = TextureRegion.split(created, CELL_WIDTH, CELL_HEIGHT);
            if (cells.length < 1 || cells[0] == null || cells[0].length < FRAME_COUNT) {
                throw new IllegalStateException("Bird sprite sheet is missing wing poses");
            }
            createdFrames = new TextureRegion[FRAME_COUNT];
            System.arraycopy(cells[0], 0, createdFrames, 0, FRAME_COUNT);
        } catch (RuntimeException | Error failure) {
            if (created != null) {
                try {
                    created.dispose();
                } catch (RuntimeException | Error ignored) {
                    // Preserve the original construction failure.
                }
            }
            throw failure;
        }
        this.texture = created;
        this.frames = createdFrames;
    }

    public TextureRegion region(int frame) {
        return frames[Math.floorMod(frame, FRAME_COUNT)];
    }

    public Texture texture() {
        return texture;
    }

    @Override
    public void dispose() {
        if (disposed) {
            return;
        }
        disposed = true;
        texture.dispose();
    }
}
