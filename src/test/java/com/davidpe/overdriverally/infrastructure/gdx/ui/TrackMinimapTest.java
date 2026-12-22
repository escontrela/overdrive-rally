package com.davidpe.overdriverally.infrastructure.gdx.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.graphics.OrthographicCamera;
import com.davidpe.overdriverally.domain.minimap.MinimapWorldPoint;
import com.davidpe.overdriverally.domain.minimap.StaticClosedTrackPath;
import com.davidpe.overdriverally.infrastructure.gdx.HeadlessGdx;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class TrackMinimapTest {
  private static final float EPS = 1e-4f;

  @BeforeAll
  static void installHeadlessGlobals() {
    HeadlessGdx.install();
  }

  @AfterAll
  static void restoreHeadlessGlobals() {
    HeadlessGdx.restore();
  }

  @Test
  void anchorsToUpperRightAndProjectsEveryPointInsidePaddingAt800x600() {
    StaticClosedTrackPath path = rectangle(-100f, -50f, 100f, 50f);
    TrackMinimap minimap = new TrackMinimap(path, 800f, 600f);
    try {
      assertEquals(800f - TrackMinimap.EDGE_MARGIN - TrackMinimap.PANEL_WIDTH,
          minimap.panelX(), EPS);
      assertEquals(600f - TrackMinimap.EDGE_MARGIN - TrackMinimap.PANEL_HEIGHT,
          minimap.panelY(), EPS);
      assertTrue(minimap.panelX() >= 0f);
      assertTrue(minimap.panelX() + TrackMinimap.PANEL_WIDTH <= 800f);
      assertTrue(minimap.panelY() + TrackMinimap.PANEL_HEIGHT <= 600f);
      assertPathInside(minimap, path);
    } finally {
      minimap.dispose();
    }
  }

  @Test
  void resizeKeepsUpperRightAnchorAndWholeLoopAt1280x720() {
    StaticClosedTrackPath path = rectangle(-100f, -50f, 100f, 50f);
    TrackMinimap minimap = new TrackMinimap(path, 800f, 600f);
    try {
      minimap.resize(1280f, 720f);

      assertEquals(1280f - TrackMinimap.EDGE_MARGIN - TrackMinimap.PANEL_WIDTH,
          minimap.panelX(), EPS);
      assertEquals(720f - TrackMinimap.EDGE_MARGIN - TrackMinimap.PANEL_HEIGHT,
          minimap.panelY(), EPS);
      assertEquals(1280f, minimap.viewportWidth(), EPS);
      assertEquals(720f, minimap.viewportHeight(), EPS);
      assertPathInside(minimap, path);
    } finally {
      minimap.dispose();
    }
  }

  @Test
  void sameWidgetAcceptsSecondSyntheticGeometryWithoutInternalChanges() {
    StaticClosedTrackPath first = rectangle(-100f, -50f, 100f, 50f);
    StaticClosedTrackPath second = ellipse(64, 300f, 10f);
    TrackMinimap minimap = new TrackMinimap(first, 800f, 600f);
    try {
      float panelX = minimap.panelX();
      float firstSpan = minimap.projectedX(100f) - minimap.projectedX(-100f);

      minimap.setPath(second);

      assertEquals(panelX, minimap.panelX(), EPS, "layout is not rebuilt by setPath");
      assertNotEquals(firstSpan, minimap.projectedX(100f) - minimap.projectedX(-100f), EPS,
          "the new authoritative geometry drives a new uniform projection");
      assertPathInside(minimap, second);
    } finally {
      minimap.dispose();
    }
  }

  @Test
  void markerReadsTheSuppliedPoseAndUsesTheSameProjection() {
    StaticClosedTrackPath path = rectangle(-100f, -50f, 100f, 50f);
    TrackMinimap minimap = new TrackMinimap(path, 800f, 600f);
    try {
      minimap.updateVehicle(0f, 0f, 0f);

      assertEquals(0f, minimap.vehicleX(), 0f);
      assertEquals(0f, minimap.vehicleY(), 0f);
      assertEquals(0f, minimap.headingDegrees(), 0f);
      assertEquals(minimap.panelX() + TrackMinimap.PANEL_WIDTH / 2f,
          minimap.projectedVehicleX(), EPS);
      assertEquals(minimap.panelY() + TrackMinimap.PANEL_HEIGHT / 2f,
          minimap.projectedVehicleY(), EPS);

      minimap.updateVehicle(-100f, 50f, 90f);
      assertEquals(minimap.projectedX(-100f), minimap.projectedVehicleX(), EPS);
      assertEquals(minimap.projectedY(50f), minimap.projectedVehicleY(), EPS);
      assertEquals(90f, minimap.headingDegrees(), EPS);
    } finally {
      minimap.dispose();
    }
  }

  @Test
  void rivalMarkerHasIndependentProjectedPositionAndCanBeRemoved() {
    var path = rectangle(-100f, -50f, 100f, 50f);
    TrackMinimap minimap = new TrackMinimap(path, 800f, 600f);
    try {
      minimap.updateVehicle(-100f, -50f, 0f);
      minimap.updateRival(100f, 50f);
      assertTrue(minimap.rivalVisible());
      assertEquals(100f, minimap.rivalX(), 0f);
      assertEquals(50f, minimap.rivalY(), 0f);
      assertEquals(minimap.projectedX(100f), minimap.projectedRivalX(), EPS);
      assertEquals(minimap.projectedY(50f), minimap.projectedRivalY(), EPS);
      assertNotEquals(minimap.projectedVehicleX(), minimap.projectedRivalX(), EPS,
          "rival and player occupy distinct map markers wherever their positions differ");
      minimap.clearRival();
      assertFalse(minimap.rivalVisible());
    } finally {
      minimap.dispose();
    }
  }

  @Test
  void rejectsInvalidPoseViewportAndUseAfterDispose() {
    StaticClosedTrackPath path = rectangle(-100f, -50f, 100f, 50f);
    TrackMinimap minimap = new TrackMinimap(path, 800f, 600f);

    assertThrows(IllegalArgumentException.class,
        () -> minimap.updateVehicle(Float.NaN, 0f, 0f));
    assertThrows(IllegalArgumentException.class,
        () -> minimap.updateVehicle(0f, Float.POSITIVE_INFINITY, 0f));
    assertThrows(IllegalArgumentException.class,
        () -> minimap.updateVehicle(0f, 0f, Float.NEGATIVE_INFINITY));
    assertThrows(IllegalArgumentException.class, () -> minimap.resize(Float.NaN, 600f));
    assertThrows(IllegalArgumentException.class, () -> minimap.resize(200f, 600f));
    assertThrows(IllegalArgumentException.class, () -> minimap.resize(800f, 160f));

    minimap.dispose();
    minimap.dispose();
    assertThrows(IllegalStateException.class, () -> minimap.updateVehicle(0f, 0f, 0f));
    assertThrows(IllegalStateException.class, () -> minimap.resize(800f, 600f));
    assertThrows(IllegalStateException.class, () -> minimap.setPath(path));
    assertThrows(IllegalStateException.class,
        () -> minimap.render(new OrthographicCamera()));
  }

  @Test
  void renderUsesTheHudCameraAndLeavesTheWidgetReusable() {
    StaticClosedTrackPath path = rectangle(-100f, -50f, 100f, 50f);
    TrackMinimap minimap = new TrackMinimap(path, 800f, 600f);
    OrthographicCamera camera = new OrthographicCamera();
    camera.setToOrtho(false, 800f, 600f);
    camera.update();
    try {
      minimap.updateVehicle(10f, -5f, 45f);
      minimap.render(camera);
      minimap.render(camera);
      assertEquals(10f, minimap.vehicleX(), 0f);
    } finally {
      minimap.dispose();
    }
  }

  @Test
  void spurDrawsUnderTheMainProjectionWithoutChangingScale() {
    StaticClosedTrackPath main = rectangle(-100f, -50f, 100f, 50f);
    TrackMinimap minimap = new TrackMinimap(main, 800f, 600f);
    OrthographicCamera camera = new OrthographicCamera();
    camera.setToOrtho(false, 800f, 600f);
    camera.update();
    try {
      assertFalse(minimap.hasSpurPath());
      float spanBefore = minimap.projectedX(100f) - minimap.projectedX(-100f);
      // Open spur inside the main bounds (a parallel-route centreline stand-in).
      minimap.setSpurPath(rectangle(-60f, -20f, 60f, -5f));
      assertTrue(minimap.hasSpurPath());
      float spanAfter = minimap.projectedX(100f) - minimap.projectedX(-100f);
      assertEquals(spanBefore, spanAfter, EPS,
          "attaching the spur must not rescale the main loop");
      minimap.updateVehicle(0f, -12f, 270f);
      assertEquals(minimap.projectedX(0f), minimap.projectedVehicleX(), EPS,
          "the single marker keeps following the car pose inside the spur area");
      minimap.render(camera);
      minimap.render(camera);
      // Detaching restores spur-free rendering; swapping the main path keeps the spur.
      minimap.setSpurPath(null);
      assertFalse(minimap.hasSpurPath());
      minimap.setSpurPath(ellipse(16, 40f, 10f));
      minimap.setPath(rectangle(-80f, -40f, 80f, 40f));
      assertTrue(minimap.hasSpurPath(), "setPath preserves the attached spur");
      minimap.render(camera);
    } finally {
      minimap.dispose();
    }
  }

  @Test
  void spurAfterDisposeIsRejected() {
    TrackMinimap minimap = new TrackMinimap(rectangle(-100f, -50f, 100f, 50f), 800f, 600f);
    minimap.dispose();
    assertThrows(IllegalStateException.class,
        () -> minimap.setSpurPath(rectangle(-10f, -10f, 10f, 10f)));
  }

  private static void assertPathInside(TrackMinimap minimap, StaticClosedTrackPath path) {
    float left = minimap.panelX() + TrackMinimap.PATH_PADDING;
    float right = minimap.panelX() + TrackMinimap.PANEL_WIDTH - TrackMinimap.PATH_PADDING;
    float bottom = minimap.panelY() + TrackMinimap.PATH_PADDING;
    float top = minimap.panelY() + TrackMinimap.PANEL_HEIGHT - TrackMinimap.PATH_PADDING;
    for (int i = 0; i < path.pointCount(); i++) {
      float x = minimap.projectedX(path.pointX(i));
      float y = minimap.projectedY(path.pointY(i));
      assertTrue(x >= left - EPS && x <= right + EPS, "point x inside minimap padding");
      assertTrue(y >= bottom - EPS && y <= top + EPS, "point y inside minimap padding");
    }
  }

  private static StaticClosedTrackPath rectangle(float minX, float minY, float maxX, float maxY) {
    return new StaticClosedTrackPath(List.of(
        new MinimapWorldPoint(minX, minY),
        new MinimapWorldPoint(maxX, minY),
        new MinimapWorldPoint(maxX, maxY),
        new MinimapWorldPoint(minX, maxY)));
  }

  private static StaticClosedTrackPath ellipse(int points, float radiusX, float radiusY) {
    List<MinimapWorldPoint> samples = new ArrayList<>(points);
    for (int i = 0; i < points; i++) {
      double angle = Math.PI * 2d * i / points;
      samples.add(new MinimapWorldPoint(
          (float) Math.cos(angle) * radiusX, (float) Math.sin(angle) * radiusY));
    }
    return new StaticClosedTrackPath(samples);
  }
}
