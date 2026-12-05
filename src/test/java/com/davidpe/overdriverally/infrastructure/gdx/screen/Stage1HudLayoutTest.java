package com.davidpe.overdriverally.infrastructure.gdx.screen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.davidpe.overdriverally.domain.player.DrivingTuning;
import com.davidpe.overdriverally.infrastructure.gdx.HeadlessGdx;
import com.davidpe.overdriverally.infrastructure.gdx.VirtualScreenSize;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class Stage1HudLayoutTest {

  private static final float EPS = 1e-4f;

  @BeforeAll
  static void installHeadlessGlobals() { HeadlessGdx.install(); }

  @AfterAll
  static void restoreGlobals() { HeadlessGdx.restore(); }

  @Test
  void compactDashboardFitsAtBottomLeftAndStaysSmall() {
    assertTrue(Stage1HudLayout.fitsVirtualScreen());
    assertTrue(Stage1HudLayout.WIDTH < VirtualScreenSize.WIDTH / 2f);
    assertTrue(Stage1HudLayout.HEIGHT < 70f);
    assertTrue(Stage1HudLayout.GEAR_BOX_WIDTH > 20f);
    assertTrue(Stage1HudLayout.gearBoxFitsPanel());
    assertTrue(Stage1HudLayout.METER_X > Stage1HudLayout.DIVIDER_X);
    assertTrue(Stage1HudLayout.DIVIDER_TOP < Stage1HudLayout.BOTTOM + Stage1HudLayout.HEIGHT);
    assertTrue(Stage1HudLayout.METER_X + Stage1HudLayout.METER_WIDTH
        < Stage1HudLayout.LEFT + Stage1HudLayout.WIDTH);
  }

  @Test
  void arcadeSpeedScaleProducesReadableKmhAndClampsReverseToZero() {
    assertEquals(0, Stage1HudReadout.speedKmh(0f));
    assertEquals(110, Stage1HudReadout.speedKmh(500f));
    assertEquals(143, Stage1HudReadout.speedKmh(650f));
    assertEquals(200, Stage1HudReadout.speedKmh(DrivingTuning.MAX_ENGINE_SPEED));
    assertEquals(0, Stage1HudReadout.speedKmh(-12f));
  }

  @Test
  void hudViewportIsExactAt4x3() {
    OrthographicCamera camera = new OrthographicCamera();
    FitViewport viewport = hudViewport(camera);
    viewport.update(800, 600, true);
    assertViewport(viewport, 0, 0, 800, 600);
    assertEquals(1f, camera.zoom, 0f);
  }

  @Test
  void hudViewportIsExactAt4x3_1024x768() {
    FitViewport viewport = hudViewport(new OrthographicCamera());
    viewport.update(1024, 768, true);
    assertViewport(viewport, 0, 0, 1024, 768);
  }

  @Test
  void hudViewportPillarboxesAt16x9() {
    FitViewport viewport = hudViewport(new OrthographicCamera());
    viewport.update(1280, 720, true);
    assertViewport(viewport, 160, 0, 960, 720);
  }

  @Test
  void hudViewportPillarboxesAt16x9_1920x1080() {
    FitViewport viewport = hudViewport(new OrthographicCamera());
    viewport.update(1920, 1080, true);
    assertViewport(viewport, 240, 0, 1440, 1080);
  }

  private static FitViewport hudViewport(OrthographicCamera camera) {
    camera.setToOrtho(false, VirtualScreenSize.WIDTH, VirtualScreenSize.HEIGHT);
    return new FitViewport(VirtualScreenSize.WIDTH, VirtualScreenSize.HEIGHT, camera);
  }

  private static void assertViewport(FitViewport viewport, int x, int y, int width, int height) {
    assertEquals(x, viewport.getScreenX());
    assertEquals(y, viewport.getScreenY());
    assertEquals(width, viewport.getScreenWidth());
    assertEquals(height, viewport.getScreenHeight());
    assertEquals(VirtualScreenSize.WIDTH, viewport.getWorldWidth(), EPS);
    assertEquals(VirtualScreenSize.HEIGHT, viewport.getWorldHeight(), EPS);
  }
}
