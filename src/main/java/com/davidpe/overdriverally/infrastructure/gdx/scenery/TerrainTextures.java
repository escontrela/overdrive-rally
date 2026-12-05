package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.utils.Disposable;
import java.util.Objects;

/** Screen-owned repeating terrain textures loaded from a reusable {@link TerrainMaterial}. */
public final class TerrainTextures implements Disposable {
    private final TerrainMaterial material;
    private final Texture grass;
    private final Texture asphalt;

    /** Uses the current Practice Track fine material for convenience. */
    public TerrainTextures() {
        this(TerrainMaterial.RALLY_FINE);
    }

    public TerrainTextures(TerrainMaterial material) {
        this.material = Objects.requireNonNull(material, "material");
        grass = load(material.grassPath());
        try {
            asphalt = load(material.asphaltPath());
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

    public TerrainMaterial material() { return material; }
    public float tileSize() { return material.tileSize(); }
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
