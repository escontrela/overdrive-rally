package com.davidpe.overdriverally.domain.track;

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
  void rejectsNonFiniteCoordinates() {
    assertThrows(IllegalArgumentException.class, () -> SURFACE.isAsphaltLike(Float.NaN, 0f));
    assertThrows(IllegalArgumentException.class, () -> SURFACE.isAsphaltLike(0f, Float.POSITIVE_INFINITY));
    assertThrows(IllegalArgumentException.class, () -> SURFACE.isKerb(Float.NEGATIVE_INFINITY, 0f));
    assertThrows(NullPointerException.class, () -> new TrackSurface(null));
  }
}
