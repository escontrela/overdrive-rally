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
    // beyond the newer asphalt 97 + kerb 12 band is grass
    float beyond = TRACK.halfWidth() + TrackSurface.KERB_WIDTH + 100f;
    assertFalse(SURFACE.isAsphaltLike(center.x() + leftX * beyond, center.y() + leftY * beyond));
    assertFalse(SURFACE.isAsphaltLike(center.x() - leftX * beyond, center.y() - leftY * beyond));
    assertFalse(SURFACE.isAsphaltLike(10000f, 10000f), "far outside");
  }

  @Test
  void kerbBandSitsJustOutsideBothAsphaltEdges() {
    TrackPoint center = TRACK.pointAt(0f);
    TrackPoint tangent = TRACK.tangentAt(0f);
    float leftX = -tangent.y();
    float leftY = tangent.x();
    float half = TRACK.halfWidth();
    float kerb = TrackSurface.KERB_WIDTH;
    for (float sign : new float[] {1f, -1f}) {
      // inside the asphalt edge: asphalt, not kerb
      assertTrue(SURFACE.isAsphaltLike(center.x() + sign * leftX * (half - 1f),
          center.y() + sign * leftY * (half - 1f)));
      assertFalse(SURFACE.isKerb(center.x() + sign * leftX * (half - 1f),
          center.y() + sign * leftY * (half - 1f)));
      // exact edge: asphalt-like, laterally within the documented <= 1 unit tolerance
      float edgeX = center.x() + sign * leftX * half;
      float edgeY = center.y() + sign * leftY * half;
      assertTrue(SURFACE.isAsphaltLike(edgeX, edgeY));
      assertEquals(half, Math.abs(TRACK.lateralDistanceAt(edgeX, edgeY)), 1f);
      // kerb band (half, half + kerb]
      float kerbMiddle = half + kerb / 2f;
      assertTrue(SURFACE.isKerb(center.x() + sign * leftX * kerbMiddle,
          center.y() + sign * leftY * kerbMiddle));
      assertTrue(SURFACE.isAsphaltLike(center.x() + sign * leftX * kerbMiddle,
          center.y() + sign * leftY * kerbMiddle));
      // outer kerb edge: within the documented <= 1 unit tolerance of half + kerb
      float outer = half + kerb;
      float outerX = center.x() + sign * leftX * outer;
      float outerY = center.y() + sign * leftY * outer;
      assertEquals(outer, Math.abs(TRACK.lateralDistanceAt(outerX, outerY)), 1f);
      // beyond the kerb: grass
      float beyond = outer + 1f;
      assertFalse(SURFACE.isKerb(center.x() + sign * leftX * beyond, center.y() + sign * leftY * beyond));
      assertFalse(SURFACE.isAsphaltLike(center.x() + sign * leftX * beyond,
          center.y() + sign * leftY * beyond));
    }
  }

  @Test
  void classifiesAsphaltKerbAndGrassAcrossTheWholeRouteIncludingSeam() {
    float length = TRACK.centerlineLength();
    // meta/straight, S01 chicane, S03 arm, U turn, top straight and the closure itself
    float[] progresses = {0f, 1736f + 100f, 3541f + 60f, 12951f + 500f, 10764f + 200f, length - 1f, length};
    float half = TRACK.halfWidth();
    float kerb = TrackSurface.KERB_WIDTH;
    for (float progress : progresses) {
      TrackPoint center = TRACK.pointAt(progress);
      TrackPoint tangent = TRACK.tangentAt(progress);
      float leftX = -tangent.y();
      float leftY = tangent.x();
      for (float sign : new float[] {1f, -1f}) {
        // tolerance <= 1: asphalt edge at exactly half, kerb edge at exactly half + kerb
        assertTrue(SURFACE.isAsphaltLike(center.x() + sign * leftX * half,
            center.y() + sign * leftY * half), "asphalt edge at progress " + progress);
        assertFalse(SURFACE.isKerb(center.x() + sign * leftX * (half - 1f),
            center.y() + sign * leftY * (half - 1f)));
        assertTrue(SURFACE.isKerb(center.x() + sign * leftX * (half + kerb / 2f),
            center.y() + sign * leftY * (half + kerb / 2f)),
            "kerb band at progress " + progress);
        // the lateral distance is measured to the discrete polyline, so the exact boundary
        // is only asserted within the agreed <= 1 world unit tolerance
        assertTrue(SURFACE.isKerb(center.x() + sign * leftX * (half + kerb - 1f),
            center.y() + sign * leftY * (half + kerb - 1f)),
            "kerb just inside its outer edge at progress " + progress);
        assertFalse(SURFACE.isAsphaltLike(center.x() + sign * leftX * (half + kerb + 1f),
            center.y() + sign * leftY * (half + kerb + 1f)),
            "grass just beyond the kerb at progress " + progress);
      }
    }
  }

  @Test
  void pointBetweenTheParallelArmsIsGrass() {
    // S00 bottom straight and the S08 arm: the midpoint stays far from both after the route scale.
    float x = 1200f * PracticeTrack.ROUTE_SCALE;
    float y = -1200f * PracticeTrack.ROUTE_SCALE;
    assertFalse(SURFACE.isAsphaltLike(x, y), "between the arms is grass");
    assertFalse(SURFACE.isKerb(x, y));
    assertTrue(Math.abs(TRACK.lateralDistanceAt(x, y)) > 200f, "far from both arms");
  }

  @Test
  void classificationIsAPureFunctionOfWorldPosition() {
    // The API receives only world coordinates - no camera or zoom state - so the same point
    // classifies identically on every query. Just outside the asphalt edge, within the kerb.
    TrackPoint meta = TRACK.pointAt(0f);
    float x = meta.x();
    float y = meta.y() - (TRACK.halfWidth() + 1f);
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
