package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.PolygonSpriteBatch;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.infrastructure.gdx.HeadlessGdx;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The grass UV must match the asphalt world-space convention and stay camera-invariant. The test
 * verifies the exact scalar helpers ({@code worldU}/{@code worldV}) that {@code render()} calls
 * inside {@code SpriteBatch.draw}, so the coverage is not disconnected from the real render path.
 */
class PracticeTrackTerrainRendererTest {

  private static final float TILE = TerrainMaterial.RALLY_FINE.tileSize();

  @BeforeAll
  static void installHeadlessGlobals() {
    HeadlessGdx.install();
  }

  @AfterAll
  static void restoreHeadlessGlobals() {
    HeadlessGdx.restore();
  }

  /**
   * Regression for the runtime AIOOBE: the 1024-segment asphalt mesh has 2048 vertices, more than
   * the LibGDX default batch capacity of 2000. A single {@code draw(...)} call cannot be split by
   * an internal flush, so the batch must be sized for it. This exercises the real
   * {@link PolygonSpriteBatch} vertex copy with a no-op GL context.
   */
  @Test
  void asphaltMeshOf1024SegmentsDrawsWithoutVertexBufferOverflow() {
    PracticeTrack track = PracticeTrack.FIRST_CIRCUIT;
    TrackMesh asphalt = PracticeTrackGeometry.asphaltMesh(track,
        PracticeTrackTerrainRenderer.ASPHALT_SEGMENTS, TILE, Color.WHITE_FLOAT_BITS);

    assertEquals(PracticeTrackTerrainRenderer.ASPHALT_SEGMENTS * 2, asphalt.vertexCount(),
        "two vertices per asphalt segment");
    // The LibGDX default PolygonSpriteBatch holds 2000 vertices: the crash was here.
    assertTrue(asphalt.vertexCount() > 2000, "the default batch is too small");
    assertTrue(asphalt.vertexCount() <= PracticeTrackTerrainRenderer.BATCH_VERTICES,
        "batch holds one asphalt draw: " + asphalt.vertexCount());

    PolygonSpriteBatch batch =
        new PolygonSpriteBatch(PracticeTrackTerrainRenderer.BATCH_VERTICES);
    Pixmap pixmap = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
    Texture texture = new Texture(pixmap);
    try {
      batch.begin();
      batch.draw(texture, asphalt.rawVertices(), 0, asphalt.rawVertices().length,
          asphalt.rawTriangles(), 0, asphalt.rawTriangles().length);
      batch.end();
      // PolygonSpriteBatch counts index slots here (six per quad), not triangles.
      assertEquals(asphalt.rawTriangles().length, batch.maxTrianglesInBatch);
    } finally {
      texture.dispose();
      batch.dispose();
      pixmap.dispose();
    }
  }

  /** Each kerb strip and the finish line must fit one draw of the shared solid batch. */
  @Test
  void everySolidMeshFitsTheBatchCapacity() {
    PracticeTrack track = PracticeTrack.FIRST_CIRCUIT;
    PolygonSpriteBatch solid = new PolygonSpriteBatch(PracticeTrackTerrainRenderer.BATCH_VERTICES);
    Pixmap pixmap = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
    Texture pixel = new Texture(pixmap);
    try {
      solid.begin();
      for (KerbStrip kerb : PracticeTrackGeometry.kerbStrips(
          track, PracticeTrackTerrainRenderer.KERB_WIDTH,
          PracticeTrackTerrainRenderer.STRAIGHT_EDGE_WIDTH,
          PracticeTrackTerrainRenderer.KERB_BLOCK_SIZE)) {
        TrackMesh mesh = kerb.mesh();
        assertTrue(mesh.vertexCount() <= PracticeTrackTerrainRenderer.BATCH_VERTICES,
            "kerb strip fits: " + mesh.vertexCount());
        solid.draw(pixel, mesh.rawVertices(), 0, mesh.rawVertices().length,
            mesh.rawTriangles(), 0, mesh.rawTriangles().length);
      }
      TrackMesh finish = PracticeTrackGeometry.finishMesh(
          TrackDefinition.FIRST_CIRCUIT.finishLine(),
          PracticeTrackTerrainRenderer.FINISH_DEPTH, PracticeTrackTerrainRenderer.FINISH_COLUMNS,
          PracticeTrackTerrainRenderer.FINISH_ROWS);
      assertTrue(finish.vertexCount() <= PracticeTrackTerrainRenderer.BATCH_VERTICES);
      solid.draw(pixel, finish.rawVertices(), 0, finish.rawVertices().length,
          finish.rawTriangles(), 0, finish.rawTriangles().length);
      solid.end();
    } finally {
      pixel.dispose();
      solid.dispose();
      pixmap.dispose();
    }
  }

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
