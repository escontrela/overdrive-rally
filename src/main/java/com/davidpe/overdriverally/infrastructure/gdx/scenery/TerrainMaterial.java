package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import java.util.Objects;

/**
 * Reusable terrain material configuration. It only names the grass/asphalt assets and the world
 * size of one UV tile; a future circuit can supply its own instance without changing the renderer
 * or the track domain.
 */
public record TerrainMaterial(String grassPath, String asphaltPath, float tileSize) {

  /** World size of one texture tile, in world units. */
  public static final float DEFAULT_TILE_SIZE = 512f;

  /** Current Practice Track material: fine grass and asphalt textures. */
  public static final TerrainMaterial RALLY_FINE = new TerrainMaterial(
      "assets/images/terrain/grass-rally-fine-v1.png",
      "assets/images/terrain/asphalt-rally-fine-v1.png",
      DEFAULT_TILE_SIZE);

  public TerrainMaterial {
    grassPath = requirePath(grassPath, "grassPath");
    asphaltPath = requirePath(asphaltPath, "asphaltPath");
    if (!(tileSize > 0f) || !Float.isFinite(tileSize)) {
      throw new IllegalArgumentException("tileSize must be positive finite");
    }
  }

  private static String requirePath(String path, String name) {
    Objects.requireNonNull(path, name);
    if (path.isBlank()) {
      throw new IllegalArgumentException(name + " must not be blank");
    }
    return path;
  }
}
