package com.davidpe.overdriverally.domain.track;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * OVE-65: pure surface classification (asphalt + kerbs treated as asphalt vs grass) over the
 * Practice Track; no GL.
 */
class TrackSurfaceTest {

  private static final PracticeTrack TRACK = PracticeTrack.FIRST_CIRCUIT;
  private static final TrackSurface SURFACE = new TrackSurface(TRACK);

  @Test
  void asphaltAlongTheWholeCenterlineIsAsphaltLike() {
    float length = TRACK.centerlineLength();
    for (int i = 0; i < 64; i++) {
      TrackPoint p = TRACK.pointAt(length * i / 64f);
      assertTrue(SURFACE.isAsphaltLike(p.x(), p.y()), "centerline at " + i);
      assertTrue(TRACK.isAsphalt(p.x(), p.y()));
      assertFalse(SURFACE.isKerb(p.x(), p.y()), "kerb only outside the asphalt");
    }
  }

  @Test
  void grassOutsideTheKerbBandIsNotAsphaltLike() {
    TrackPoint center = TRACK.pointAt(0f);
    TrackPoint tangent = TRACK.tangentAt(0f);
    float leftX = -tangent.y();
    float leftY = tangent.x();
    // 200 units away on both sides is grass (asphalt 80 + kerb 12)
    assertFalse(SURFACE.isAsphaltLike(center.x() + leftX * 200f, center.y() + leftY * 200f));
    assertFalse(SURFACE.isAsphaltLike(center.x() - leftX * 200f, center.y() - leftY * 200f));
    assertFalse(SURFACE.isAsphaltLike(10000f, 10000f), "far outside");
  }

  @Test
  void kerbBandSitsJustOutsideBothAsphaltEdges() {
    TrackPoint center = TRACK.pointAt(0f);
    TrackPoint tangent = TRACK.tangentAt(0f);
    float leftX = -tangent.y();
    float leftY = tangent.x();
    for (float sign : new float[] {1f, -1f}) {
      // inside the asphalt edge: asphalt, not kerb
      assertTrue(SURFACE.isAsphaltLike(center.x() + sign * leftX * 79f, center.y() + sign * leftY * 79f));
      assertFalse(SURFACE.isKerb(center.x() + sign * leftX * 79f, center.y() + sign * leftY * 79f));
      // exact edge: still asphalt, not kerb
      assertTrue(SURFACE.isAsphaltLike(center.x() + sign * leftX * 80f, center.y() + sign * leftY * 80f));
      assertFalse(SURFACE.isKerb(center.x() + sign * leftX * 80f, center.y() + sign * leftY * 80f));
      // kerb band (80, 92]
      assertTrue(SURFACE.isKerb(center.x() + sign * leftX * 86f, center.y() + sign * leftY * 86f));
      assertTrue(SURFACE.isAsphaltLike(center.x() + sign * leftX * 86f, center.y() + sign * leftY * 86f));
      assertTrue(SURFACE.isKerb(center.x() + sign * leftX * 92f, center.y() + sign * leftY * 92f));
      // beyond the kerb: grass
      assertFalse(SURFACE.isKerb(center.x() + sign * leftX * 93f, center.y() + sign * leftY * 93f));
      assertFalse(SURFACE.isAsphaltLike(center.x() + sign * leftX * 93f, center.y() + sign * leftY * 93f));
    }
  }

  @Test
  void classifiesAsphaltKerbAndGrassAcrossTheWholeRouteIncludingSeam() {
    float length = TRACK.centerlineLength();
    // meta/straight, S01 chicane, S03 arm, U turn, top straight and the closure itself
    float[] progresses = {0f, 1736f + 100f, 3541f + 60f, 12951f + 500f, 10764f + 200f, length - 1f, length};
    for (float progress : progresses) {
      TrackPoint center = TRACK.pointAt(progress);
      TrackPoint tangent = TRACK.tangentAt(progress);
      float leftX = -tangent.y();
      float leftY = tangent.x();
      for (float sign : new float[] {1f, -1f}) {
        // tolerance <= 1: asphalt edge at exactly 80, kerb edge at exactly 92
        assertTrue(SURFACE.isAsphaltLike(center.x() + sign * leftX * 80f, center.y() + sign * leftY * 80f),
            "asphalt edge at progress " + progress);
        assertFalse(SURFACE.isKerb(center.x() + sign * leftX * 79.5f, center.y() + sign * leftY * 79.5f));
        assertTrue(SURFACE.isKerb(center.x() + sign * leftX * 86f, center.y() + sign * leftY * 86f),
            "kerb band at progress " + progress);
        // the lateral distance is measured to the discrete polyline, so the exact 92 boundary
        // is only asserted within the agreed <= 1 world unit tolerance
        assertTrue(SURFACE.isKerb(center.x() + sign * leftX * 91.5f, center.y() + sign * leftY * 91.5f),
            "kerb just inside its outer edge at progress " + progress);
        assertFalse(SURFACE.isAsphaltLike(center.x() + sign * leftX * 92.5f, center.y() + sign * leftY * 92.5f),
            "grass just beyond the kerb at progress " + progress);
      }
    }
  }

  @Test
  void pointBetweenTheParallelArmsIsGrass() {
    // S00 at world y=-1560, S08 at world y=-840: the midpoint is 360 from each arm.
    float x = 1200f;
    float y = -1200f;
    assertFalse(SURFACE.isAsphaltLike(x, y), "between the arms is grass");
    assertFalse(SURFACE.isKerb(x, y));
    assertTrue(Math.abs(TRACK.lateralDistanceAt(x, y)) > 200f, "far from both arms");
    assertEquals(0f, TRACK.progressAt(x, y) == TRACK.progressAt(x, y) ? 0f : 1f, 0f, "deterministic");
  }

  @Test
  void classificationIsAPureFunctionOfWorldPosition() {
    // The API receives only world coordinates - no camera or zoom state - so the same point
    // classifies identically on every query.
    float x = 1080f;
    float y = -1641f;
    boolean first = SURFACE.isAsphaltLike(x, y);
    for (int i = 0; i < 10; i++) {
      assertEquals(first, SURFACE.isAsphaltLike(x, y));
      assertEquals(first, new TrackSurface(TRACK).isAsphaltLike(x, y));
    }
  }

  @Test
  void rejectsNonFiniteCoordinates() {
    assertThrows(IllegalArgumentException.class, () -> SURFACE.isAsphaltLike(Float.NaN, 0f));
    assertThrows(IllegalArgumentException.class, () -> SURFACE.isAsphaltLike(0f, Float.POSITIVE_INFINITY));
    assertThrows(IllegalArgumentException.class, () -> SURFACE.isKerb(Float.NEGATIVE_INFINITY, 0f));
    assertThrows(NullPointerException.class, () -> new TrackSurface(null));
  }
}
