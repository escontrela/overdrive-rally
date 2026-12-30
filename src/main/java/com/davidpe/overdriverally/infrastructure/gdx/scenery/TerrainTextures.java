package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.utils.Disposable;
import java.util.Objects;

/** Screen-owned repeating terrain textures loaded from a reusable {@link TerrainMaterial}. */
public final class TerrainTextures implements Disposable {
    private final TerrainMaterial material;
    private final Texture grass;
    private final Texture asphalt;
    private final Texture sand;

    /** Uses the current Practice Track fine material for convenience. */
    public TerrainTextures() {
        this(TerrainMaterial.RALLY_FINE);
    }

    public TerrainTextures(TerrainMaterial material) {
        this.material = Objects.requireNonNull(material, "material");
        Texture createdGrass = null;
        Texture createdAsphalt = null;
        Texture createdSand = null;
        try {
            createdGrass = load(material.grassPath(), TerrainMaterial.URBAN.grassPath().equals(material.grassPath()));
            // The new power-of-two dry asphalt tile uses trilinear minification. Keep custom
            // and legacy textures on the previous filtering path.
            createdAsphalt = load(material.asphaltPath(),
                    TerrainMaterial.RALLY_FINE.asphaltPath().equals(material.asphaltPath()));
            createdSand = load(material.sandPath());
        } catch (RuntimeException | Error failure) {
            // release every already-created texture without masking the original failure
            disposeQuietly(createdSand);
            disposeQuietly(createdAsphalt);
            disposeQuietly(createdGrass);
            throw failure;
        }
        this.grass = createdGrass;
        this.asphalt = createdAsphalt;
        this.sand = createdSand;
    }

    private static Texture load(String path) { return load(path, false); }

    private static Texture load(String path, boolean mipmapped) {
        Texture texture = new Texture(com.badlogic.gdx.Gdx.files.internal(path), mipmapped);
        // if configuring the just-created texture fails, dispose it, preserving original failure
        try {
            texture.setWrap(Texture.TextureWrap.Repeat, Texture.TextureWrap.Repeat);
            texture.setFilter(mipmapped ? Texture.TextureFilter.MipMapLinearLinear : Texture.TextureFilter.Linear,
                    Texture.TextureFilter.Linear);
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
    public float sandTileSize() { return material.sandTileSize(); }
    public Texture grass() { return grass; }
    public Texture asphalt() { return asphalt; }
    public Texture sand() { return sand; }

    @Override
    public void dispose() {
        // release every owned texture even if one disposal fails
        RuntimeException first = null;
        first = disposeCollecting(first, sand);
        first = disposeCollecting(first, asphalt);
        first = disposeCollecting(first, grass);
        if (first != null) throw first;
    }

    private static RuntimeException disposeCollecting(RuntimeException first, Texture texture) {
        if (texture == null) return first;
        try {
            texture.dispose();
        } catch (RuntimeException e) {
            return first == null ? e : first;
        }
        return first;
    }

    private static void disposeQuietly(Texture texture) {
        if (texture == null) return;
        try {
            texture.dispose();
        } catch (RuntimeException | Error ignored) {
            /* preserve original failure */
        }
    }
}
