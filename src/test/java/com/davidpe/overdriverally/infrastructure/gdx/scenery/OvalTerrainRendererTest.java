package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** OVE-24: grass world-space UV must match the asphalt convention and stay camera-invariant. */
class OvalTerrainRendererTest {

  private static final float TILE = TerrainTextures.TILE_SIZE;

  @Test
  void grassUvMatchesAsphaltConventionAndIsCameraInvariant() {
    // Grass UV must equal the asphalt convention u = x/tile, v = -y/tile. For a quad spanning
    // [left, left+size] x [bottom, bottom+size], the bottom-left corner is (left, bottom) and the
    // top-right corner is (left+size, bottom+size).
    float left = -600f, bottom = -400f, size = 1600f;
    float[] uv = OvalTerrainRenderer.grassUv(left, bottom, size, TILE);

    // bottom-left corner -> (left/tile, -bottom/tile)
    assertEquals(left / TILE, uv[0], 1e-6f);
    assertEquals(-bottom / TILE, uv[1], 1e-6f);
    // top-right corner -> ((left+size)/tile, -(bottom+size)/tile)
    assertEquals((left + size) / TILE, uv[2], 1e-6f);
    assertEquals(-(bottom + size) / TILE, uv[3], 1e-6f);

    // The vertical slope of v vs world y must be -1/tile (decreasing v as y grows), not flipped.
    assertEquals(-size / TILE, uv[3] - uv[1], 1e-6f);
    // The horizontal slope of u vs world x is +1/tile.
    assertEquals(size / TILE, uv[2] - uv[0], 1e-6f);

    // Camera invariance: a different camera framing (different left/bottom/size) keeps the same
    // slope, so the same world point maps to the same UV in both framings.
    float left2 = 100f, bottom2 = 900f, size2 = 1200f;
    float[] uv2 = OvalTerrainRenderer.grassUv(left2, bottom2, size2, TILE);
    assertEquals(-size2 / TILE, uv2[3] - uv2[1], 1e-6f, "vertical slope unchanged");
    assertEquals(size2 / TILE, uv2[2] - uv2[0], 1e-6f, "horizontal slope unchanged");
    assertEquals(left2 / TILE, uv2[0], 1e-6f);
    assertEquals(-bottom2 / TILE, uv2[1], 1e-6f);
  }
}
