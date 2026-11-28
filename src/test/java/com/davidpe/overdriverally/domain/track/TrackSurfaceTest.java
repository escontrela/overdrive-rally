package com.davidpe.overdriverally.domain.track;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** OVE-19: pure surface classification (asphalt + kerbs treated as asphalt vs grass), no GL. */
class TrackSurfaceTest {

  private static final OvalTrack TRACK = OvalTrack.FIRST_CIRCUIT;
  private static final TrackSurface SURFACE = new TrackSurface(TRACK);

  @Test
  void asphaltOnStraightAndCurveIsAsphaltLike() {
    assertTrue(SURFACE.isAsphaltLike(450f, 0f), "right straight centerline");
    assertTrue(SURFACE.isAsphaltLike(0f, 900f + 450f), "top curve centerline");
    assertTrue(SURFACE.isAsphaltLike(0f, -900f - 450f), "bottom curve centerline");
  }

  @Test
  void grassOutsideIsNotAsphaltLike() {
    assertFalse(SURFACE.isAsphaltLike(700f, 0f), "beyond outer edge on straight");
    assertFalse(SURFACE.isAsphaltLike(0f, 0f), "infield center");
  }

  @Test
  void kerbOnCurveCountsAsAsphaltLike() {
    // outer kerb on top curve: radial (530, 542] from (0, 900)
    assertTrue(SURFACE.isKerb(0f, 900f + 536f), "outer kerb");
    assertTrue(SURFACE.isAsphaltLike(0f, 900f + 536f));
    // inner kerb on top curve: radial [358, 370) from (0, 900)
    assertTrue(SURFACE.isKerb(0f, 900f + 364f), "inner kerb");
    assertTrue(SURFACE.isAsphaltLike(0f, 900f + 364f));
    // beyond the kerb band -> grass
    assertFalse(SURFACE.isAsphaltLike(0f, 900f + 600f), "beyond outer kerb");
    assertFalse(SURFACE.isAsphaltLike(0f, 900f + 300f), "inside inner kerb (infield)");
  }

  @Test
  void kerbDoesNotExtendOntoStraights() {
    assertFalse(SURFACE.isKerb(542f, 0f), "no kerb on straight beyond outer radius");
    assertFalse(SURFACE.isAsphaltLike(542f, 0f));
  }

  @Test
  void exactEdgesAreAsphaltLike() {
    assertTrue(SURFACE.isAsphaltLike(530f, 0f), "outer edge on straight (inclusive)");
    assertTrue(SURFACE.isAsphaltLike(370f, 0f), "inner edge on straight (inclusive)");
  }

  @Test
  void kerbStartsAtCurveJunction() {
    // just above the straight top (y=900) on the outer edge: kerb band begins
    assertTrue(SURFACE.isKerb(530f, 905f));
    assertTrue(SURFACE.isAsphaltLike(530f, 905f));
    // just below (still straight region): asphalt, still drivable, no kerb
    assertFalse(SURFACE.isKerb(530f, 895f));
    assertTrue(SURFACE.isAsphaltLike(530f, 895f));
  }
}
