package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.utils.Disposable;

/** Screen-owned repeating terrain textures. Create after the GL context is available. */
public final class TerrainTextures implements Disposable {
    public static final float TILE_SIZE = 512f;
    private final Texture grass;
    private final Texture asphalt;

    public TerrainTextures() {
        grass = load("assets/images/terrain/grass-02.png");
        try {
            asphalt = load("assets/images/terrain/asphalt-01.png");
        } catch (RuntimeException | Error failure) {
            // release already-created grass without masking the asphalt load failure
            try {
                grass.dispose();
            } catch (RuntimeException | Error ignored) {
                /* preserve original failure */
            }
            throw failure;
        }
    }

    private static Texture load(String path) {
        Texture texture = new Texture(path);
        // if configuring the just-created texture fails, dispose it, preserving original failure
        try {
            texture.setWrap(Texture.TextureWrap.Repeat, Texture.TextureWrap.Repeat);
            texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
            return texture;
        } catch (RuntimeException | Error failure) {
            try {
                texture.dispose();
            } catch (RuntimeException | Error ignored) {
                /* preserve original failure */
            }
            throw failure;
        }
    }

    public Texture grass() { return grass; }
    public Texture asphalt() { return asphalt; }

    @Override
    public void dispose() {
        // release both owned textures even if one disposal fails
        RuntimeException first = null;
        try {
            asphalt.dispose();
        } catch (RuntimeException e) {
            first = e;
        }
        try {
            grass.dispose();
        } catch (RuntimeException e) {
            if (first == null) first = e;
        }
        if (first != null) throw first;
    }
}
