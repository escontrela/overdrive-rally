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
            grass.dispose();
            throw failure;
        }
    }

    private static Texture load(String path) {
        Texture texture = new Texture(path);
        texture.setWrap(Texture.TextureWrap.Repeat, Texture.TextureWrap.Repeat);
        texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        return texture;
    }

    public Texture grass() { return grass; }
    public Texture asphalt() { return asphalt; }

    @Override
    public void dispose() {
        asphalt.dispose();
        grass.dispose();
    }
}
