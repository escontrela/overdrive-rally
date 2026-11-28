package com.davidpe.overdriverally.infrastructure.gdx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** OVE-12 three bounded in-memory camera levels; exact factors; no wrap; Cercana default. */
class CameraDistanceTest {

  @Test
  void exactlyThreeLevelsOrderedClosestToFarthest() {
    CameraDistance[] values = CameraDistance.values();
    assertEquals(3, values.length, "exactly three levels");
    assertEquals(CameraDistance.CERCANA, values[0]);
    assertEquals(CameraDistance.MEDIA, values[1]);
    assertEquals(CameraDistance.LEJANA, values[2]);
  }

  @Test
  void exactZoomFactorsOneOne125One25() {
    assertEquals(1.0f, CameraDistance.CERCANA.zoomFactor(), 0.0f, "Cercana = 1");
    assertEquals(1.125f, CameraDistance.MEDIA.zoomFactor(), 0.0f, "Media = 1.125");
    assertEquals(1.25f, CameraDistance.LEJANA.zoomFactor(), 0.0f, "Lejana = 1.25");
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
    assertSame(CameraDistance.LEJANA, CameraDistance.LEJANA.zoomOut(), "no wrap at Lejana");
  }

  @Test
  void pageDownAcercaOneLevelNoWrap() {
    assertSame(CameraDistance.MEDIA, CameraDistance.LEJANA.zoomIn());
    assertSame(CameraDistance.CERCANA, CameraDistance.MEDIA.zoomIn());
    assertSame(CameraDistance.CERCANA, CameraDistance.CERCANA.zoomIn(), "no wrap at Cercana");
  }

  @Test
  void levelsAreMonotonic() {
    assertTrue(CameraDistance.CERCANA.zoomFactor() < CameraDistance.MEDIA.zoomFactor());
    assertTrue(CameraDistance.MEDIA.zoomFactor() < CameraDistance.LEJANA.zoomFactor());
  }
}
