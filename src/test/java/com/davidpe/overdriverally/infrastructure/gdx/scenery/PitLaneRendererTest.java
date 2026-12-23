package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Color;
import com.davidpe.overdriverally.domain.collision.Aabb;
import com.davidpe.overdriverally.domain.track.PitLaneLayout;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.infrastructure.gdx.HeadlessGdx;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** OVE-144: cached pit-lane meshes, culling, layout fidelity, empty opt-out and lifecycle. */
final class PitLaneRendererTest {

  @BeforeAll
  static void install() {
    HeadlessGdx.install();
  }

  @AfterAll
  static void restore() {
    HeadlessGdx.restore();
  }

  @Test
  void cachesLaneBuildingsAndMarkingsInBoundedChunks() {
    PitLaneLayout layout = TrackDefinition.FIRST_CIRCUIT.pitLane();
    PitLaneRenderer renderer = new PitLaneRenderer(layout, TerrainMaterial.RALLY_FINE);
    try {
      assertEquals(6, renderer.buildingCount());
      assertEquals(layout.sampleCount() * 2, renderer.laneBandVertexCount(),
          "two band-edge vertices per lane sample");
      assertTrue(renderer.cachedChunkCount() >= 7, "lane plus buildings plus markings cached");
      assertTrue(renderer.cachedVertexCount() > 500,
          "roofs, bands, doors, stalls and blocks are cached geometry");
      for (TrackMesh mesh : renderer.cachedMeshes()) {
        assertTrue(mesh.vertexCount() > 0);
        assertTrue(mesh.vertexCount() <= PitLaneRenderer.MAX_CHUNK_VERTICES,
            "each draw stays safely inside the owned PolygonSpriteBatch");
        assertTrue(mesh.triangleCount() > 0);
      }
    } finally {
      renderer.dispose();
    }
  }

  @Test
  void onlyTheTwoServiceableStallsHaveTheActualSelectedCarLiveries() {
    var rival = com.davidpe.overdriverally.application.garage.CarCatalog.trainingRival();
    for (var player : com.davidpe.overdriverally.application.garage.CarCatalog.production().cars()) {
      PitLaneRenderer renderer = new PitLaneRenderer(TrackDefinition.FIRST_CIRCUIT.pitLane(),
          TerrainMaterial.RALLY_FINE, player.livery(), rival.livery());
      try {
        assertEquals(4, vertexCount(renderer.cachedMarkingMeshes(),
            PitLaneRenderer.packedLivery(player.livery())), "one player stripe for " + player.id());
        assertEquals(4, vertexCount(renderer.cachedMarkingMeshes(),
            PitLaneRenderer.packedLivery(rival.livery())), "one distinct Subaru stripe");
        assertTrue(vertexCount(renderer.cachedMeshes(), PitLaneRenderer.packedLivery(player.livery())) > 4,
            "assigned player garage trim uses the same livery");
        assertTrue(vertexCount(renderer.cachedMeshes(), PitLaneRenderer.packedLivery(rival.livery())) > 4,
            "assigned rival garage trim uses the same livery");
      } finally { renderer.dispose(); }
    }
  }

  @Test
  void paintsFourAdvisoryParkingCornersInEachServiceableStall() {
    var definition = TrackDefinition.FIRST_CIRCUIT;
    var renderer = new PitLaneRenderer(definition.pitLane(), TerrainMaterial.RALLY_FINE);
    try {
      assertEquals(64, vertexCount(renderer.cachedMarkingMeshes(), PitLaneRenderer.PARKING_GUIDE),
          "two stalls, four corners each, two quads per corner");
      var stalls = com.davidpe.overdriverally.domain.track.PracticeTrackPitStalls
          .create(definition.track(), definition.pitLane());
      int[] counts = new int[stalls.size()];
      for (TrackMesh mesh : renderer.cachedMarkingMeshes()) {
        float[] vertices = mesh.rawVertices();
        for (int i = 0; i < vertices.length; i += TrackMesh.FLOATS_PER_VERTEX) {
          if (Float.floatToRawIntBits(vertices[i + 2])
              != Float.floatToRawIntBits(PitLaneRenderer.PARKING_GUIDE)) continue;
          assertTrue(definition.pitLane().isDrivable(vertices[i], vertices[i + 1]),
              "guidance paint never extends into the grass at a tapered bay");
          for (int j = 0; j < stalls.size(); j++) {
            var stall = stalls.get(j);
            double angle = Math.toRadians(stall.headingDegrees());
            float dx = vertices[i] - stall.position().x(), dy = vertices[i + 1] - stall.position().y();
            double along = Math.abs(dx * Math.sin(angle) + dy * Math.cos(angle));
            double across = Math.abs(dx * Math.cos(angle) - dy * Math.sin(angle));
            if (along <= stall.halfLength() && across <= stall.halfWidth()) counts[j]++;
          }
        }
      }
      for (int count : counts) assertEquals(32, count, "guide stays inside its own stall");
    } finally { renderer.dispose(); }
  }

  private static int vertexCount(List<TrackMesh> meshes, float packedColor) {
    int count = 0;
    int colorOffset = 2;
    int bits = Float.floatToRawIntBits(packedColor);
    for (TrackMesh mesh : meshes) {
      float[] vertices = mesh.rawVertices();
      for (int vertex = 0; vertex < mesh.vertexCount(); vertex++) {
        if (Float.floatToRawIntBits(vertices[vertex * TrackMesh.FLOATS_PER_VERTEX + colorOffset])
            == bits) count++;
      }
    }
    return count;
  }

  @Test
  void cullsBuildingsByBoundsAndDrawsCachedChunks() {
    PitLaneRenderer renderer = new PitLaneRenderer(TrackDefinition.FIRST_CIRCUIT.pitLane(),
        TerrainMaterial.RALLY_FINE);
    try {
      OrthographicCamera camera = new OrthographicCamera();
      camera.setToOrtho(false, 800f, 600f);
      Aabb first = renderer.buildingBounds().get(2);
      camera.position.set(first.centerX(), first.centerY(), 0f);
      camera.update();
      renderer.render(camera);
      assertTrue(renderer.visibleBuildingCount() >= 1);
      assertTrue(renderer.drawnChunkCount() >= 1);

      camera.position.set(1_000_000f, 1_000_000f, 0f);
      camera.update();
      renderer.render(camera);
      assertEquals(0, renderer.visibleBuildingCount());
    } finally {
      renderer.dispose();
    }
  }

  @Test
  void laneVerticesStayInsideTheLayoutBand() {
    PitLaneLayout layout = TrackDefinition.FIRST_CIRCUIT.pitLane();
    PitLaneRenderer renderer = new PitLaneRenderer(layout, TerrainMaterial.RALLY_FINE);
    try {
      // The first cached mesh is the textured lane band.
      TrackMesh band = renderer.cachedMeshes().get(0);
      assertEquals(renderer.laneBandVertexCount(), band.vertexCount());
      float[] vertices = band.rawVertices();
      int floats = TrackMesh.FLOATS_PER_VERTEX;
      for (int i = 0; i < band.vertexCount(); i++) {
        float x = vertices[i * floats];
        float y = vertices[i * floats + 1];
        float lateral = layout.track().lateralDistanceAt(x, y);
        assertTrue(Math.abs(lateral) <= 600f,
            "lane vertex lateral " + lateral + " escapes the pit band corridor");
      }
    } finally {
      renderer.dispose();
    }
  }

  @Test
  void bandEndpointsMatchMainCrossSectionAtForkAndMerge() {
    // OVE-144 seam: the rendered lane band must end flush with the main asphalt
    // cross-section at both anchors — no square shoulder past the main edges.
    PitLaneLayout layout = TrackDefinition.FIRST_CIRCUIT.pitLane();
    PitLaneRenderer renderer = new PitLaneRenderer(layout, TerrainMaterial.RALLY_FINE);
    try {
      TrackMesh band = renderer.cachedMeshes().get(0);
      float[] vertices = band.rawVertices();
      int floats = TrackMesh.FLOATS_PER_VERTEX;
      float mainHalf = layout.track().halfWidth();
      int last = layout.sampleCount() - 1;
      for (int sample : new int[] {0, last}) {
        float towardLateral = lateralOf(layout, vertices, floats, sample * 2);
        float awayLateral = lateralOf(layout, vertices, floats, sample * 2 + 1);
        assertEquals(mainHalf, towardLateral, 0.5f,
            "toward band vertex at sample " + sample + " flush with main edge");
        assertEquals(-mainHalf, awayLateral, 0.5f,
            "away band vertex at sample " + sample + " flush with main edge");
      }
    } finally {
      renderer.dispose();
    }
  }

  private static float lateralOf(PitLaneLayout layout, float[] vertices, int floats, int vertex) {
    float x = vertices[vertex * floats];
    float y = vertices[vertex * floats + 1];
    return layout.track().lateralDistanceAt(x, y);
  }

  @Test
  void emptyLayoutRendersNothingAndDisposesIdempotently() {
    PitLaneRenderer renderer = new PitLaneRenderer(
        PitLaneLayout.empty(TrackDefinition.FIRST_CIRCUIT.track()), TerrainMaterial.RALLY_FINE);
    assertEquals(0, renderer.buildingCount());
    assertEquals(0, renderer.laneBandVertexCount());
    OrthographicCamera camera = new OrthographicCamera();
    camera.setToOrtho(false, 800f, 600f);
    camera.update();
    renderer.render(camera); // no-op, must not throw
    renderer.dispose();
    renderer.dispose(); // idempotent
    assertThrows(IllegalStateException.class, () -> renderer.render(camera));
  }
}
