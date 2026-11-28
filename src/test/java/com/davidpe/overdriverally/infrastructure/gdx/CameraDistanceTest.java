package com.davidpe.overdriverally.infrastructure.gdx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** OVE-50 four bounded in-memory camera levels; exact factors; no wrap; Cercana default. */
class CameraDistanceTest {

  @Test
  void exactlyFourLevelsOrderedClosestToFarthest() {
    CameraDistance[] values = CameraDistance.values();
    assertEquals(4, values.length, "exactly four levels");
    assertEquals(CameraDistance.CERCANA, values[0]);
    assertEquals(CameraDistance.MEDIA, values[1]);
    assertEquals(CameraDistance.LEJANA, values[2]);
    assertEquals(CameraDistance.ULTRA_LEJANA, values[3]);
  }

  @Test
  void exactZoomFactorsOneOne125One25AndOne375() {
    assertEquals(1.0f, CameraDistance.CERCANA.zoomFactor(), 0.0f, "Cercana = 1");
    assertEquals(1.125f, CameraDistance.MEDIA.zoomFactor(), 0.0f, "Media = 1.125");
    assertEquals(1.25f, CameraDistance.LEJANA.zoomFactor(), 0.0f, "Lejana = 1.25");
    assertEquals(1.375f, CameraDistance.ULTRA_LEJANA.zoomFactor(), 0.0f, "Ultra lejana = 1.375");
  }

  @Test
  void ultraLejanaHasReadableDisplayName() {
    assertEquals("ULTRA LEJANA", CameraDistance.ULTRA_LEJANA.displayName());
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
    assertSame(CameraDistance.ULTRA_LEJANA, CameraDistance.ULTRA_LEJANA.zoomOut(), "no wrap at Ultra lejana");
  }

  @Test
  void pageDownAcercaOneLevelNoWrap() {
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
  }
}
