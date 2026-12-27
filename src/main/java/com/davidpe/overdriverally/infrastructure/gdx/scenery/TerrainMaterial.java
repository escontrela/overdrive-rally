package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import java.util.Objects;

/**
 * Reusable terrain material configuration. It only names the grass/asphalt/sand assets and the
 * world size of their UV tiles; a future circuit can supply its own instance without changing
 * the renderer or the track domain. Sand (OVE-132) reuses the OVE-133 fine yellow texture with
 * its own smaller 96-unit tile suggested in {@code assets/images/terrain/SAND.md}: world-space
 * UVs keep the grain scale constant at every camera zoom.
 */
public record TerrainMaterial(String grassPath, String asphaltPath, float tileSize,
    String sandPath, float sandTileSize) {

  /** World size of one grass/asphalt texture tile, in world units. */
  public static final float DEFAULT_TILE_SIZE = 512f;

  /** World size of one sand texture tile, in world units (OVE-133 starting point). */
  public static final float DEFAULT_SAND_TILE_SIZE = 96f;

  /** Current Practice Track material: fine grass and asphalt textures plus fine yellow sand. */
  public static final TerrainMaterial RALLY_FINE = new TerrainMaterial(
      "assets/images/terrain/grass-rally-fine-v1.png",
      "assets/images/terrain/asphalt-rally-fine-v1.png",
      DEFAULT_TILE_SIZE,
      "assets/images/terrain/sand-yellow-fine-v1.png",
      DEFAULT_SAND_TILE_SIZE);

  /** Visual paving outside the race surface, using the same asphalt and sand elsewhere. */
  public static final TerrainMaterial PAVED = new TerrainMaterial(
      "assets/images/terrain/concrete-fine-v1.png", RALLY_FINE.asphaltPath(),
      DEFAULT_TILE_SIZE, "assets/images/terrain/gravel-grey-fine-v1.png", DEFAULT_SAND_TILE_SIZE);

  public static TerrainMaterial forCircuit(com.davidpe.overdriverally.domain.track.TrackDefinition circuit) {
    return circuit.sceneryConfiguration().landscape().theme()
        == com.davidpe.overdriverally.domain.track.CircuitLandscape.GroundTheme.PAVED
        ? PAVED : RALLY_FINE;
  }
  public TerrainMaterial {
    grassPath = requirePath(grassPath, "grassPath");
    asphaltPath = requirePath(asphaltPath, "asphaltPath");
    sandPath = requirePath(sandPath, "sandPath");
    if (!(tileSize > 0f) || !Float.isFinite(tileSize)) {
      throw new IllegalArgumentException("tileSize must be positive finite");
    }
    if (!(sandTileSize > 0f) || !Float.isFinite(sandTileSize)) {
      throw new IllegalArgumentException("sandTileSize must be positive finite");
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
