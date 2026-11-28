package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** OVE-24: grass world-space UV must match the asphalt convention and stay camera-invariant. */
class OvalTerrainRendererTest {

  private static final float TILE = TerrainTextures.TILE_SIZE;

  @Test
  void grassUvSameWorldPointInTwoOverlappingFramings() {
    // Two OVERLAPPING framings whose quads both contain a shared world point.
    // A: left=-100, bottom=-100, size=800 -> [-100,700] x [-100,700]
    float[] a = new float[4];
    OvalTerrainRenderer.grassUv(-100f, -100f, 800f, TILE, a);
    // B: left=200, bottom=-300, size=800 -> [200,1000] x [-300,500]
    float[] b = new float[4];
    OvalTerrainRenderer.grassUv(200f, -300f, 800f, TILE, b);

    // The same world point (400, 0) lies inside both quads.
    float x = 400f, y = 0f;
    float ua = interpolateU(a, -100f, 800f, x);
    float va = interpolateV(a, -100f, 800f, y);
    float ub = interpolateU(b, 200f, 800f, x);
    float vb = interpolateV(b, -300f, 800f, y);

    // Same world point -> same UV in both framings (camera-invariant), equal to (x/tile, -y/tile).
    assertEquals(x / TILE, ua, 1e-4f);
    assertEquals(-y / TILE, va, 1e-4f);
    assertEquals(ua, ub, 1e-4f, "u invariant across overlapping framings");
    assertEquals(va, vb, 1e-4f, "v invariant across overlapping framings");

    // The vertical slope is -1/tile (v decreases as world y grows), i.e. not vertically flipped.
    assertEquals(-800f / TILE, a[3] - a[1], 1e-6f);
    assertEquals(800f / TILE, a[2] - a[0], 1e-6f);
  }

  private static float interpolateU(float[] uv, float left, float size, float x) {
    return uv[0] + (x - left) / size * (uv[2] - uv[0]);
  }

  private static float interpolateV(float[] uv, float bottom, float size, float y) {
    return uv[1] + (y - bottom) / size * (uv[3] - uv[1]);
  }
}
