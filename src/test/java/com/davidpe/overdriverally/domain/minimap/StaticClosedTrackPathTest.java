package com.davidpe.overdriverally.domain.minimap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class StaticClosedTrackPathTest {

  @Test
  void storesPointOrderAndComputesTightBounds() {
    StaticClosedTrackPath path = new StaticClosedTrackPath(List.of(
        new MinimapWorldPoint(-10f, -20f),
        new MinimapWorldPoint(30f, -20f),
        new MinimapWorldPoint(30f, 40f),
        new MinimapWorldPoint(-10f, 40f)));

    assertEquals(4, path.pointCount());
    assertEquals(-10f, path.pointX(0), 0f);
    assertEquals(-20f, path.pointY(0), 0f);
    assertEquals(30f, path.pointX(2), 0f);
    assertEquals(40f, path.pointY(3), 0f);
    assertEquals(new MinimapWorldBounds(-10f, -20f, 30f, 40f), path.bounds());
  }

  @Test
  void acceptsExplicitExpandedBoundsContainingEveryPoint() {
    MinimapWorldBounds bounds = new MinimapWorldBounds(-50f, -50f, 50f, 50f);
    StaticClosedTrackPath path = new StaticClosedTrackPath(List.of(
        new MinimapWorldPoint(-10f, -10f),
        new MinimapWorldPoint(10f, -10f),
        new MinimapWorldPoint(0f, 10f)), bounds);

    assertEquals(bounds, path.bounds());
  }

  @Test
  void copiesSourcePointsSoLaterMutationCannotChangeThePath() {
    List<MinimapWorldPoint> source = new ArrayList<>(List.of(
        new MinimapWorldPoint(0f, 0f),
        new MinimapWorldPoint(10f, 0f),
        new MinimapWorldPoint(0f, 10f)));
    StaticClosedTrackPath path = new StaticClosedTrackPath(source);

    source.set(0, new MinimapWorldPoint(1000f, 1000f));

    assertEquals(0f, path.pointX(0), 0f);
    assertEquals(0f, path.pointY(0), 0f);
  }

  @Test
  void rejectsNullEmptyAndTooFewPoints() {
    assertThrows(NullPointerException.class, () -> new StaticClosedTrackPath(null));
    assertThrows(IllegalArgumentException.class, () -> new StaticClosedTrackPath(List.of()));
    assertThrows(IllegalArgumentException.class, () -> new StaticClosedTrackPath(List.of(
        new MinimapWorldPoint(0f, 0f))));
    assertThrows(IllegalArgumentException.class, () -> new StaticClosedTrackPath(List.of(
        new MinimapWorldPoint(0f, 0f),
        new MinimapWorldPoint(10f, 10f))));
  }

  @Test
  void rejectsNullPointAndPointOutsideExplicitBounds() {
    assertThrows(IllegalArgumentException.class,
        () -> new MinimapWorldPoint(Float.NaN, 0f));
    assertThrows(IllegalArgumentException.class,
        () -> new MinimapWorldPoint(0f, Float.POSITIVE_INFINITY));
    assertThrows(NullPointerException.class, () -> new StaticClosedTrackPath(java.util.Arrays.asList(
        new MinimapWorldPoint(0f, 0f), null, new MinimapWorldPoint(10f, 10f))));

    MinimapWorldBounds tooSmall = new MinimapWorldBounds(0f, 0f, 10f, 10f);
    assertThrows(IllegalArgumentException.class, () -> new StaticClosedTrackPath(List.of(
        new MinimapWorldPoint(0f, 0f),
        new MinimapWorldPoint(20f, 0f),
        new MinimapWorldPoint(0f, 10f)), tooSmall));
  }

  @Test
  void rejectsZeroAreaAndAllIdenticalPoints() {
    MinimapWorldBounds roomy = new MinimapWorldBounds(-10f, -10f, 30f, 30f);
    assertThrows(IllegalArgumentException.class, () -> new StaticClosedTrackPath(List.of(
        new MinimapWorldPoint(0f, 0f),
        new MinimapWorldPoint(10f, 10f),
        new MinimapWorldPoint(20f, 20f)), roomy));

    assertThrows(IllegalArgumentException.class, () -> new StaticClosedTrackPath(List.of(
        new MinimapWorldPoint(5f, 5f),
        new MinimapWorldPoint(5f, 5f),
        new MinimapWorldPoint(5f, 5f)), roomy));
  }
}
