package com.davidpe.overdriverally.infrastructure.gdx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** OVE-50/OVE-148 six bounded camera levels; exact factors; no wrap; Cercana default. */
class CameraDistanceTest {

  @Test
  void exactlySixLevelsOrderedClosestToFarthest() {
    CameraDistance[] values = CameraDistance.values();
    assertEquals(6, values.length);
    assertEquals(CameraDistance.CERCANA, values[0]);
    assertEquals(CameraDistance.MEDIA, values[1]);
    assertEquals(CameraDistance.LEJANA, values[2]);
    assertEquals(CameraDistance.ULTRA_LEJANA, values[3]);
    assertEquals(CameraDistance.EXTREMA_LEJANA, values[4]);
    assertEquals(CameraDistance.ULTRA_EXTREMA, values[5]);
  }

  @Test
  void exactZoomFactorsOneOne125One25One375AndOne5() {
    assertEquals(1.0f, CameraDistance.CERCANA.zoomFactor(), 0.0f, "Cercana = 1");
    assertEquals(1.125f, CameraDistance.MEDIA.zoomFactor(), 0.0f, "Media = 1.125");
    assertEquals(1.25f, CameraDistance.LEJANA.zoomFactor(), 0.0f, "Lejana = 1.25");
    assertEquals(1.375f, CameraDistance.ULTRA_LEJANA.zoomFactor(), 0.0f, "Ultra lejana = 1.375");
    assertEquals(1.5f, CameraDistance.EXTREMA_LEJANA.zoomFactor(), 0.0f, "Extrema lejana = 1.5");
    assertEquals(2.5f, CameraDistance.ULTRA_EXTREMA.zoomFactor(), 0.0f);
  }

  @Test
  void ultraLejanaHasReadableDisplayName() {
    assertEquals("ULTRA LEJANA", CameraDistance.ULTRA_LEJANA.displayName());
  }

  @Test
  void extremaLejanaHasReadableDisplayName() {
    assertEquals("EXTREMA LEJANA", CameraDistance.EXTREMA_LEJANA.displayName());
  }

  @Test
  void cercanaIsDefault() {
    assertSame(CameraDistance.CERCANA, CameraDistance.DEFAULT);
    assertEquals(1.0f, CameraDistance.DEFAULT.zoomFactor(), 0.0f);
  }

  @Test
  void pageUpAlejaOneLevelNoWrap() {
    assertSame(CameraDistance.MEDIA, CameraDistance.CERCANA.zoomOut());
    assertSame(CameraDistance.LEJANA, CameraDistance.MEDIA.zoomOut());
    assertSame(CameraDistance.ULTRA_LEJANA, CameraDistance.LEJANA.zoomOut());
    assertSame(CameraDistance.EXTREMA_LEJANA, CameraDistance.ULTRA_LEJANA.zoomOut());
    assertSame(CameraDistance.ULTRA_EXTREMA, CameraDistance.EXTREMA_LEJANA.zoomOut());
    assertSame(CameraDistance.ULTRA_EXTREMA, CameraDistance.ULTRA_EXTREMA.zoomOut());
  }

  @Test
  void pageDownAcercaOneLevelNoWrap() {
    assertSame(CameraDistance.EXTREMA_LEJANA, CameraDistance.ULTRA_EXTREMA.zoomIn());
    assertSame(CameraDistance.ULTRA_LEJANA, CameraDistance.EXTREMA_LEJANA.zoomIn());
    assertSame(CameraDistance.LEJANA, CameraDistance.ULTRA_LEJANA.zoomIn());
    assertSame(CameraDistance.MEDIA, CameraDistance.LEJANA.zoomIn());
    assertSame(CameraDistance.CERCANA, CameraDistance.MEDIA.zoomIn());
    assertSame(CameraDistance.CERCANA, CameraDistance.CERCANA.zoomIn(), "no wrap at Cercana");
  }

  @Test
  void levelsAreMonotonic() {
    assertTrue(CameraDistance.CERCANA.zoomFactor() < CameraDistance.MEDIA.zoomFactor());
    assertTrue(CameraDistance.MEDIA.zoomFactor() < CameraDistance.LEJANA.zoomFactor());
    assertTrue(CameraDistance.LEJANA.zoomFactor() < CameraDistance.ULTRA_LEJANA.zoomFactor());
    assertTrue(CameraDistance.ULTRA_LEJANA.zoomFactor() < CameraDistance.EXTREMA_LEJANA.zoomFactor());
    assertTrue(CameraDistance.EXTREMA_LEJANA.zoomFactor() < CameraDistance.ULTRA_EXTREMA.zoomFactor());
  }
}
