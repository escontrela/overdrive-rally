package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The grass UV must match the asphalt world-space convention and stay camera-invariant. The test
 * verifies the exact scalar helpers ({@code worldU}/{@code worldV}) that {@code render()} calls
 * inside {@code SpriteBatch.draw}, so the coverage is not disconnected from the real render path.
 */
class PracticeTrackTerrainRendererTest {

  private static final float TILE = TerrainTextures.TILE_SIZE;

  @Test
  void grassWorldUvMatchesAsphaltAndIsCameraInvariant() {
    // worldU(x)=x/tile, worldV(y)=-y/tile (same as the asphalt vertices u=x/tile, v=-y/tile).
    assertEquals(0f, PracticeTrackTerrainRenderer.worldV(0f, TILE), 1e-6f);
    assertEquals(-512f / TILE, PracticeTrackTerrainRenderer.worldV(512f, TILE), 1e-6f);
    assertEquals(512f / TILE, PracticeTrackTerrainRenderer.worldU(512f, TILE), 1e-6f);

    // v decreases as y grows: a vertical flip (v = +y/tile) would fail this assertion.
    assertTrue(PracticeTrackTerrainRenderer.worldV(-50f, TILE) > PracticeTrackTerrainRenderer.worldV(50f, TILE),
        "v must decrease as world y grows (not flipped)");

    // Two OVERLAPPING framings that both contain the world point (400, -50):
    //   A: left=-100, bottom=-100, size=800 -> [-100,700] x [-100,700]
    //   B: left=200, bottom=-300, size=800 -> [200,1000] x [-300,500]
    // The render builds each quad's corners as worldU(left), worldV(bottom), worldU(left+size),
    // worldV(bottom+size). Interpolate the SAME world point through both framings using those exact
    // helpers: the UV must be identical (camera-invariant) and equal to (x/tile, -y/tile).
    float x = 400f, y = -50f;
    float[] a = quadUv(-100f, -100f, 800f);
    float[] b = quadUv(200f, -300f, 800f);

    float ua = interpolateU(a, -100f, 800f, x);
    float va = interpolateV(a, -100f, 800f, y);
    float ub = interpolateU(b, 200f, 800f, x);
    float vb = interpolateV(b, -300f, 800f, y);

    assertEquals(x / TILE, ua, 1e-4f);
    assertEquals(-y / TILE, va, 1e-4f);
    assertEquals(ua, ub, 1e-4f, "u invariant for the same world point across overlapping framings");
    assertEquals(va, vb, 1e-4f, "v invariant for the same world point across overlapping framings");
  }

  /** Quad corner UVs exactly as {@code render()} computes them, via the shared scalar helpers. */
  private static float[] quadUv(float left, float bottom, float size) {
    return new float[] {
      PracticeTrackTerrainRenderer.worldU(left, TILE),
      PracticeTrackTerrainRenderer.worldV(bottom, TILE),
      PracticeTrackTerrainRenderer.worldU(left + size, TILE),
      PracticeTrackTerrainRenderer.worldV(bottom + size, TILE)
    };
  }

  private static float interpolateU(float[] uv, float left, float size, float x) {
    return uv[0] + (x - left) / size * (uv[2] - uv[0]);
  }

  private static float interpolateV(float[] uv, float bottom, float size, float y) {
    return uv[1] + (y - bottom) / size * (uv[3] - uv[1]);
  }
}
