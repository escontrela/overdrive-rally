package com.davidpe.overdriverally.infrastructure.gdx.screen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.davidpe.overdriverally.infrastructure.gdx.HeadlessGdx;
import com.davidpe.overdriverally.infrastructure.gdx.VirtualScreenSize;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * OVE-29: HUD layout stays in discrete top/bottom margins of the 800x600 virtual space, and the
 * {@link FitViewport} maps that space correctly at 4:3 and 16:9 without moving the text.
 */
class Stage1HudLayoutTest {

  private static final float EPS = 1e-4f;

  @BeforeAll
  static void installHeadlessGlobals() {
    HeadlessGdx.install();
  }

  @AfterAll
  static void restoreGlobals() {
    HeadlessGdx.restore();
  }

  @Test
  void allAnchorsStayInsideTheVirtualScreen() {
    for (Stage1HudLayout.Anchor anchor : anchors()) {
      assertTrue(anchor.x() >= 0f && anchor.x() <= VirtualScreenSize.WIDTH,
          "anchor x inside 0..800: " + anchor);
      assertTrue(anchor.baselineY() >= 0f && anchor.baselineY() <= VirtualScreenSize.HEIGHT,
          "anchor y inside 0..600: " + anchor);
    }
  }

  @Test
  void topInformationLivesInTheTopMargin() {
    for (Stage1HudLayout.Anchor anchor : List.of(
        Stage1HudLayout.TITLE, Stage1HudLayout.CAMERA, Stage1HudLayout.ZOOM,
        Stage1HudLayout.CONTROLS_GAS, Stage1HudLayout.CONTROLS_STEER)) {
      assertTrue(anchor.baselineY() >= VirtualScreenSize.HEIGHT * 0.80f,
          "top block above 80% height: " + anchor);
    }
  }

  @Test
  void speedAndExitLiveInTheBottomMargin() {
    assertTrue(Stage1HudLayout.SPEED.baselineY() <= VirtualScreenSize.HEIGHT * 0.16f,
        "speed in the bottom margin");
    assertTrue(Stage1HudLayout.PROMPT.baselineY() <= VirtualScreenSize.HEIGHT * 0.08f,
        "exit prompt on the lower edge");
    assertTrue(Stage1HudLayout.ENGINE.baselineY() < Stage1HudLayout.SPEED.baselineY(),
        "motor readout sits below speed");
    assertTrue(Stage1HudLayout.ENGINE_METER_Y + Stage1HudLayout.ENGINE_METER_HEIGHT
        < Stage1HudLayout.ENGINE.baselineY(), "meter remains below its text");
    assertTrue(Stage1HudLayout.ENGINE_METER_X + Stage1HudLayout.ENGINE_METER_WIDTH
        < Stage1HudLayout.RIGHT_X - 100f, "meter stays clear of the exit prompt");
    assertTrue(Stage1HudLayout.SPEED.baselineY() > Stage1HudLayout.PROMPT.baselineY(),
        "speed sits above the exit prompt");
  }

  @Test
  void leftAndRightBlocksUseDiscreteMargins() {
    assertEquals(Stage1HudLayout.LEFT_X, Stage1HudLayout.TITLE.x(), 0f);
    assertEquals(Stage1HudLayout.LEFT_X, Stage1HudLayout.CAMERA.x(), 0f);
    assertEquals(Stage1HudLayout.LEFT_X, Stage1HudLayout.SPEED.x(), 0f);
    assertEquals(Stage1HudLayout.LEFT_X, Stage1HudLayout.ENGINE.x(), 0f);
    assertEquals(Stage1HudLayout.Align.LEFT, Stage1HudLayout.TITLE.align());
    assertEquals(Stage1HudLayout.Align.LEFT, Stage1HudLayout.CAMERA.align());
    assertEquals(Stage1HudLayout.Align.LEFT, Stage1HudLayout.SPEED.align());
    assertEquals(Stage1HudLayout.Align.LEFT, Stage1HudLayout.ENGINE.align());

    assertEquals(Stage1HudLayout.RIGHT_X, Stage1HudLayout.ZOOM.x(), 0f);
    assertEquals(Stage1HudLayout.RIGHT_X, Stage1HudLayout.CONTROLS_GAS.x(), 0f);
    assertEquals(Stage1HudLayout.RIGHT_X, Stage1HudLayout.CONTROLS_STEER.x(), 0f);
    assertEquals(Stage1HudLayout.RIGHT_X, Stage1HudLayout.PROMPT.x(), 0f);
    assertEquals(Stage1HudLayout.Align.RIGHT, Stage1HudLayout.ZOOM.align());
    assertEquals(Stage1HudLayout.Align.RIGHT, Stage1HudLayout.CONTROLS_GAS.align());
    assertEquals(Stage1HudLayout.Align.RIGHT, Stage1HudLayout.CONTROLS_STEER.align());
    assertEquals(Stage1HudLayout.Align.RIGHT, Stage1HudLayout.PROMPT.align());
  }

  @Test
  void noAnchorSitsOnThePlayfieldCentre() {
    float centreX = VirtualScreenSize.WIDTH / 2f;
    float centreY = VirtualScreenSize.HEIGHT / 2f;
    for (Stage1HudLayout.Anchor anchor : anchors()) {
      float dx = Math.abs(anchor.x() - centreX);
      float dy = Math.abs(anchor.baselineY() - centreY);
      assertTrue(dx > 100f || dy > 150f,
          "HUD anchor must stay out of the playable centre: " + anchor);
    }
  }

  @Test
  void topAndBottomBlocksAreClearlySeparated() {
    assertTrue(Stage1HudLayout.TOP_LINE_3 - Stage1HudLayout.BOTTOM_SPEED_BASELINE > 300f,
        "a wide empty band is kept over the track");
  }

  @Test
  void titleCameraAndControlsAreVerticallyOrdered() {
    assertTrue(Stage1HudLayout.TITLE.baselineY() > Stage1HudLayout.CAMERA.baselineY());
    assertTrue(Stage1HudLayout.ZOOM.baselineY() > Stage1HudLayout.CONTROLS_GAS.baselineY());
    assertTrue(Stage1HudLayout.CONTROLS_GAS.baselineY() > Stage1HudLayout.CONTROLS_STEER.baselineY());
  }

  @Test
  void hudViewportIsExactAt4x3() {
    OrthographicCamera camera = new OrthographicCamera();
    FitViewport viewport = hudViewport(camera);
    viewport.update(800, 600, true);
    assertViewport(viewport, 0, 0, 800, 600);
    assertEquals(1f, camera.zoom, 0f, "HUD camera stays zoom 1");
  }

  @Test
  void hudViewportIsExactAt4x3_1024x768() {
    OrthographicCamera camera = new OrthographicCamera();
    FitViewport viewport = hudViewport(camera);
    viewport.update(1024, 768, true);
    assertViewport(viewport, 0, 0, 1024, 768);
    assertEquals(1f, camera.zoom, 0f);
  }

  @Test
  void hudViewportPillarboxesAt16x9() {
    OrthographicCamera camera = new OrthographicCamera();
    FitViewport viewport = hudViewport(camera);
    viewport.update(1280, 720, true);
    // 800x600 fitted into 1280x720: scale 1.2 -> 960x720, 160 px bars on each side.
    assertViewport(viewport, 160, 0, 960, 720);
    assertEquals(1f, camera.zoom, 0f, "HUD camera stays zoom 1");
  }

  @Test
  void hudViewportPillarboxesAt16x9_1920x1080() {
    FitViewport viewport = hudViewport();
    viewport.update(1920, 1080, true);
    // 800x600 fitted into 1920x1080: scale 1.8 -> 1440x1080, 240 px bars on each side.
    assertViewport(viewport, 240, 0, 1440, 1080);
  }

  private static FitViewport hudViewport() {
    return hudViewport(new OrthographicCamera());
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

  private static List<Stage1HudLayout.Anchor> anchors() {
    return List.of(
        Stage1HudLayout.TITLE, Stage1HudLayout.CAMERA, Stage1HudLayout.ZOOM,
        Stage1HudLayout.CONTROLS_GAS, Stage1HudLayout.CONTROLS_STEER,
        Stage1HudLayout.SPEED, Stage1HudLayout.ENGINE, Stage1HudLayout.PROMPT);
  }
}
