package com.davidpe.overdriverally.domain.minimap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class MinimapWorldBoundsTest {

  @Test
  void exposesFiniteDimensionsAndCenter() {
    MinimapWorldBounds bounds = new MinimapWorldBounds(-100f, -50f, 300f, 150f);

    assertEquals(400f, bounds.width(), 0f);
    assertEquals(200f, bounds.height(), 0f);
    assertEquals(100f, bounds.centerX(), 0f);
    assertEquals(50f, bounds.centerY(), 0f);
  }

  @Test
  void rejectsNonFiniteCoordinates() {
    assertThrows(IllegalArgumentException.class,
        () -> new MinimapWorldBounds(Float.NaN, 0f, 1f, 1f));
    assertThrows(IllegalArgumentException.class,
        () -> new MinimapWorldBounds(0f, Float.POSITIVE_INFINITY, 1f, 1f));
    assertThrows(IllegalArgumentException.class,
        () -> new MinimapWorldBounds(0f, 0f, Float.NEGATIVE_INFINITY, 1f));
    assertThrows(IllegalArgumentException.class,
        () -> new MinimapWorldBounds(0f, 0f, 1f, Float.NaN));
  }

  @Test
  void rejectsEmptyOrInvertedBoxes() {
    assertThrows(IllegalArgumentException.class,
        () -> new MinimapWorldBounds(0f, 0f, 0f, 10f));
    assertThrows(IllegalArgumentException.class,
        () -> new MinimapWorldBounds(0f, 0f, 10f, 0f));
    assertThrows(IllegalArgumentException.class,
        () -> new MinimapWorldBounds(10f, 0f, 0f, 10f));
    assertThrows(IllegalArgumentException.class,
        () -> new MinimapWorldBounds(0f, 10f, 10f, 0f));
  }

  @Test
  void rejectsOverflowingDimensionsEvenWhenCornersAreFinite() {
    assertThrows(IllegalArgumentException.class,
        () -> new MinimapWorldBounds(-Float.MAX_VALUE, 0f, Float.MAX_VALUE, 10f));
    assertThrows(IllegalArgumentException.class,
        () -> new MinimapWorldBounds(0f, -Float.MAX_VALUE, 10f, Float.MAX_VALUE));
  }
}
