package com.davidpe.overdriverally.domain.track;

import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Disposable;

/**
 * Loads and owns the original four-state cone atlas. It contains only reusable prop art and knows
 * nothing about Practice Track, the session or the camera.
 *
 * <p>The sheet is 256x256 RGBA with four 64x64 cells per row: upright, airborne/toppled-in-flight,
 * toppled/resting and rolling. The texture is uploaded once by the owner, regions are cached and
 * {@link #dispose()} releases the single texture. Rendering never creates a texture or pixmap.
 */
public final class ConeSpriteSheet implements Disposable {

    public static final String INTERNAL_PATH =
            "assets/images/tracks/cone-sprite-sheet-v1.png";
    public static final int CELL_WIDTH = 64;
    public static final int CELL_HEIGHT = 64;
    public static final int COLUMNS = 4;
    public static final int ROWS = 4;
    /** Drawn cell size in world units; the visible cone is smaller than Astra's 34-unit width. */
    public static final float DRAWN_CELL_WORLD = 18f;

    private final Texture texture;
    private final TextureRegion[][] cells;

    public ConeSpriteSheet() {
        Texture created = null;
        TextureRegion[][] createdCells;
        try {
            created = new Texture(INTERNAL_PATH);
            if (created.getWidth() != CELL_WIDTH * COLUMNS
                    || created.getHeight() != CELL_HEIGHT * ROWS) {
                throw new IllegalStateException("Cone sprite sheet must be 256x256 pixels");
            }
            created.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
            created.setWrap(Texture.TextureWrap.ClampToEdge, Texture.TextureWrap.ClampToEdge);
            createdCells = TextureRegion.split(created, CELL_WIDTH, CELL_HEIGHT);
            if (createdCells.length < ROWS) {
                throw new IllegalStateException("Cone sprite sheet is missing state rows");
            }
            for (int row = 0; row < ROWS; row++) {
                if (createdCells[row] == null || createdCells[row].length < COLUMNS) {
                    throw new IllegalStateException("Cone sprite sheet is missing state frames");
                }
            }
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
        this.cells = createdCells;
    }

    /** Region for a runtime state and animation frame; RESTING reuses the toppled row. */
    public TextureRegion region(ConeState state, int frame) {
        int row = switch (state) {
            case UPRIGHT -> 0;
            case AIRBORNE -> 1;
            case TOPPLED, RESTING -> 2;
            case ROLLING -> 3;
        };
        int column = Math.floorMod(frame, COLUMNS);
        return cells[row][column];
    }

    public Texture texture() {
        return texture;
    }

    @Override
    public void dispose() {
        texture.dispose();
    }
}
