package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import java.util.Objects;

/**
 * Reusable terrain material configuration. It names the grass/asphalt/runoff assets, their UV tile sizes and the
 * visual dust palette for each runoff material; a future circuit can supply its own instance without changing
 * the renderer or the track domain. Sand (OVE-132) reuses the OVE-133 fine yellow texture with
 * its own smaller 96-unit tile suggested in {@code assets/images/terrain/SAND.md}: world-space
 * UVs keep the grain scale constant at every camera zoom.
 */
public record TerrainMaterial(String grassPath, String asphaltPath, float tileSize,
    String sandPath, float sandTileSize, DustColor runoffDust) {

  /** World size of one grass/asphalt texture tile, in world units. */
  public static final float DEFAULT_TILE_SIZE = 512f;

  /** World size of one sand texture tile, in world units (OVE-133 starting point). */
  public static final float DEFAULT_SAND_TILE_SIZE = 96f;

  /** Immutable dust tint and opacity scale; the trail still controls the lifetime fade. */
  public record DustColor(float red, float green, float blue, float opacityScale) {
    public DustColor(float red, float green, float blue) {
      this(red, green, blue, 1f);
    }
    public DustColor {
      if (!validChannel(red) || !validChannel(green) || !validChannel(blue) || !validChannel(opacityScale)) {
        throw new IllegalArgumentException("Invalid runoff dust color or opacity");
      }
    }

    public float renderedAlpha(float trailAlpha) {
      return trailAlpha * opacityScale;
    }

    private static boolean validChannel(float value) {
      return Float.isFinite(value) && value >= 0f && value <= 1f;
    }
  }

  /** Preserve OVE-141's warm Monza dust exactly; gravel uses a cooler neutral shade. */
  public static final DustColor SAND_DUST = new DustColor(0.74f, 0.56f, 0.30f);
  public static final DustColor GRAVEL_DUST = new DustColor(0.43f, 0.44f, 0.45f, 0.65f);

  /** Current Practice Track material: fine grass and asphalt textures plus fine yellow sand. */
  public static final TerrainMaterial RALLY_FINE = new TerrainMaterial(
      "assets/images/terrain/grass-rally-fine-v1.png",
      "assets/images/terrain/asphalt-rally-dry-v2.png",
      DEFAULT_TILE_SIZE,
      "assets/images/terrain/sand-yellow-fine-v1.png",
      DEFAULT_SAND_TILE_SIZE, SAND_DUST);

  /** Visual paving outside the race surface, with grey gravel runoff. */
  public static final TerrainMaterial PAVED = new TerrainMaterial(
      "assets/images/terrain/concrete-fine-v1.png", RALLY_FINE.asphaltPath(),
      DEFAULT_TILE_SIZE, "assets/images/terrain/gravel-grey-fine-v1.png", DEFAULT_SAND_TILE_SIZE, GRAVEL_DUST);

  /** Arteixo's original warm concrete slab tile; distinct from Spa's existing surface. */
  public static final TerrainMaterial URBAN = new TerrainMaterial(
      "assets/images/terrain/urban-concrete-v1.png", RALLY_FINE.asphaltPath(),
      DEFAULT_TILE_SIZE, PAVED.sandPath(), DEFAULT_SAND_TILE_SIZE, GRAVEL_DUST);

  public static TerrainMaterial forCircuit(com.davidpe.overdriverally.domain.track.TrackDefinition circuit) {
    return switch(circuit.sceneryConfiguration().landscape().theme()) {
      case PAVED -> PAVED;
      case URBAN -> URBAN;
      case GRASS -> RALLY_FINE;
    };
  }
  /** Legacy material constructor defaults to the original warm sand dust. */
  public TerrainMaterial(String grassPath, String asphaltPath, float tileSize,
      String sandPath, float sandTileSize) {
    this(grassPath, asphaltPath, tileSize, sandPath, sandTileSize, SAND_DUST);
  }

  public TerrainMaterial {
    Objects.requireNonNull(runoffDust, "runoffDust");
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
