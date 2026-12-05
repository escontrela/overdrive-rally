package com.davidpe.overdriverally.domain.minimap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class MinimapProjectionTest {
  private static final float EPS = 1e-4f;

  @Test
  void fitsUniformlyCenteredWithPaddingAt4x3() {
    MinimapWorldBounds bounds = new MinimapWorldBounds(-100f, -50f, 100f, 50f);
    MinimapProjection projection = new MinimapProjection(bounds);
    projection.layout(40f, 30f, 300f, 200f, 20f);

    assertEquals(1.3f, projection.scale(), EPS);
    assertEquals(190f, projection.projectX(0f), EPS);
    assertEquals(130f, projection.projectY(0f), EPS);
    assertEquals(60f, projection.projectX(-100f), EPS);
    assertEquals(65f, projection.projectY(-50f), EPS);
    assertEquals(320f, projection.projectX(100f), EPS);
    assertEquals(195f, projection.projectY(50f), EPS);
    assertInside(projection, bounds, 40f, 30f, 300f, 200f, 20f);
  }

  @Test
  void fitsUniformlyCenteredWithPaddingAt16x9() {
    MinimapWorldBounds bounds = new MinimapWorldBounds(-100f, -50f, 100f, 50f);
    MinimapProjection projection = new MinimapProjection(bounds);
    projection.layout(0f, 0f, 1280f, 720f, 16f);

    assertEquals(6.24f, projection.scale(), EPS);
    assertEquals(640f, projection.projectX(0f), EPS);
    assertEquals(360f, projection.projectY(0f), EPS);
    assertInside(projection, bounds, 0f, 0f, 1280f, 720f, 16f);
    assertEquals(2f, projectedWidth(projection, bounds) / projectedHeight(projection, bounds), EPS);
  }

  @Test
  void preservesWorldAspectInsteadOfStretchingToPanel() {
    MinimapWorldBounds wide = new MinimapWorldBounds(-500f, -10f, 500f, 10f);
    MinimapProjection projection = new MinimapProjection(wide);
    projection.layout(0f, 0f, 200f, 200f, 10f);

    float width = projectedWidth(projection, wide);
    float height = projectedHeight(projection, wide);
    assertEquals(50f, width / height, EPS);
    assertEquals(180f, width, EPS, "width-limited axis fills the padded panel");
    assertTrue(height < 180f, "the other axis keeps its aspect and stays centered");
    assertEquals(100f, projection.projectX(0f), EPS);
    assertEquals(100f, projection.projectY(0f), EPS);
    assertInside(projection, wide, 0f, 0f, 200f, 200f, 10f);
  }

  @Test
  void rejectsInvalidLayoutValues() {
    MinimapProjection projection = new MinimapProjection(new MinimapWorldBounds(0f, 0f, 10f, 10f));

    assertThrows(IllegalArgumentException.class,
        () -> projection.layout(Float.NaN, 0f, 100f, 100f, 5f));
    assertThrows(IllegalArgumentException.class,
        () -> projection.layout(0f, Float.POSITIVE_INFINITY, 100f, 100f, 5f));
    assertThrows(IllegalArgumentException.class,
        () -> projection.layout(0f, 0f, 0f, 100f, 5f));
    assertThrows(IllegalArgumentException.class,
        () -> projection.layout(0f, 0f, 100f, -1f, 5f));
    assertThrows(IllegalArgumentException.class,
        () -> projection.layout(0f, 0f, 100f, 100f, -1f));
    assertThrows(IllegalArgumentException.class,
        () -> projection.layout(0f, 0f, 10f, 100f, 5f));
    assertThrows(IllegalArgumentException.class,
        () -> projection.layout(0f, 0f, 100f, 10f, 5f));
    assertThrows(IllegalArgumentException.class,
        () -> projection.layout(0f, 0f, 100f, 100f, Float.NaN));
  }

  @Test
  void headingUsesClockwiseFromNorthInWorldUpPanelCoordinates() {
    assertVector(0f, 0f, 1f);
    assertVector(45f, 0.70710677f, 0.70710677f);
    assertVector(90f, 1f, 0f);
    assertVector(180f, 0f, -1f);
    assertVector(270f, -1f, 0f);
    assertVector(359f, -0.017452406f, 0.9998477f);
  }

  @Test
  void rejectsNonFiniteHeading() {
    assertThrows(IllegalArgumentException.class,
        () -> MinimapProjection.headingForwardX(Float.NaN));
    assertThrows(IllegalArgumentException.class,
        () -> MinimapProjection.headingForwardY(Float.POSITIVE_INFINITY));
  }

  private static void assertVector(float heading, float expectedX, float expectedY) {
    assertEquals(expectedX, MinimapProjection.headingForwardX(heading), EPS);
    assertEquals(expectedY, MinimapProjection.headingForwardY(heading), EPS);
  }

  private static float projectedWidth(MinimapProjection projection, MinimapWorldBounds bounds) {
    return projection.projectX(bounds.maxX()) - projection.projectX(bounds.minX());
  }

  private static float projectedHeight(MinimapProjection projection, MinimapWorldBounds bounds) {
    return projection.projectY(bounds.maxY()) - projection.projectY(bounds.minY());
  }

  private static void assertInside(MinimapProjection projection, MinimapWorldBounds bounds,
      float x, float y, float width, float height, float padding) {
    float left = projection.projectX(bounds.minX());
    float right = projection.projectX(bounds.maxX());
    float bottom = projection.projectY(bounds.minY());
    float top = projection.projectY(bounds.maxY());
    assertTrue(left >= x + padding - EPS);
    assertTrue(right <= x + width - padding + EPS);
    assertTrue(bottom >= y + padding - EPS);
    assertTrue(top <= y + height - padding + EPS);
    assertEquals(bounds.width() / bounds.height(), (right - left) / (top - bottom), EPS,
        "projected world box keeps uniform world scale in both axes");
  }
}
