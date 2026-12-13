package com.davidpe.overdriverally.infrastructure.gdx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.GdxNativesLoader;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.davidpe.overdriverally.infrastructure.gdx.CameraFraming.Framing;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import java.lang.reflect.Proxy;
import org.junit.jupiter.api.Test;

/**
 * OVE-12 pure framing for spawn (450,-80), FitViewport 800x600, all five levels: car at 50%
 * horizontal / 35% vertical; north up; no mutation. No LibGDX GL context required.
 */
class CameraFramingTest {

  private static final float SPAWN_X = 450f;
  private static final float SPAWN_Y = -80f;
  private static final float VIEWPORT_W = 800f;
  private static final float VIEWPORT_H = 600f;
  private static final float EPS = 1e-4f;

  // ---- global LibGDX state isolation: save/restore; pure tests stay headless ----

  private static Graphics previousGraphics;
  private static GL20 previousGl;
  private static int windowWidth = 800;
  private static int windowHeight = 600;

  @BeforeAll
  static void installHeadlessGlobals() {
    GdxNativesLoader.load(); // Matrix4.prj etc.; no GL context needed
    previousGraphics = Gdx.graphics;
    previousGl = Gdx.gl;
    windowWidth = 800;
    windowHeight = 600;
    Gdx.graphics = (Graphics) Proxy.newProxyInstance(
        Graphics.class.getClassLoader(), new Class<?>[] {Graphics.class},
        (proxy, method, args) -> {
          // mutable window size; Camera.unproject reads Gdx.graphics.getHeight()
          if (method.getName().equals("getWidth")) return windowWidth;
          if (method.getName().equals("getHeight")) return windowHeight;
          return defaultValue(method.getReturnType());
        });
    // no-op GL stub so FitViewport.update(...)->apply() (glViewport) works headless
    Gdx.gl = (GL20) Proxy.newProxyInstance(
        GL20.class.getClassLoader(), new Class<?>[] {GL20.class},
        (proxy, method, args) -> defaultValue(method.getReturnType()));
  }

  @AfterAll
  static void restoreGlobals() {
    Gdx.graphics = previousGraphics;
    Gdx.gl = previousGl;
  }

  private static Object defaultValue(Class<?> r) {
    if (!r.isPrimitive()) return null;
    if (r == boolean.class) return false;
    if (r == void.class) return null;
    if (r == int.class || r == long.class || r == short.class || r == byte.class) return 0;
    if (r == float.class) return 0f;
    if (r == double.class) return 0d;
    if (r == char.class) return (char) 0;
    return null;
  }

  // ---- pure calculation; exact values per level ----

  @Test
  void pureCalcSpawn450Neg80Viewport800x600ThreeLevels() {
    // Cercana z=1 -> visibleHeight=600 -> cameraY=-80+0.15*600=10
    Framing cercana = CameraFraming.frame(SPAWN_X, SPAWN_Y, VIEWPORT_W, VIEWPORT_H, CameraDistance.CERCANA);
    assertEquals(450f, cercana.cameraX(), 0.0f, "cameraX=spawnX (50% horizontal)");
    assertEquals(10f, cercana.cameraY(), EPS, "Cercana cameraY=10");
    assertEquals(1.0f, cercana.zoom(), 0.0f);

    // Media z=1.125 -> visibleHeight=675 -> cameraY=-80+0.15*675=21.25
    Framing media = CameraFraming.frame(SPAWN_X, SPAWN_Y, VIEWPORT_W, VIEWPORT_H, CameraDistance.MEDIA);
    assertEquals(450f, media.cameraX(), 0.0f);
    assertEquals(21.25f, media.cameraY(), EPS, "Media cameraY=21.25");
    assertEquals(1.125f, media.zoom(), 0.0f);

    // Lejana z=1.25 -> visibleHeight=750 -> cameraY=-80+0.15*750=32.5
    Framing lejana = CameraFraming.frame(SPAWN_X, SPAWN_Y, VIEWPORT_W, VIEWPORT_H, CameraDistance.LEJANA);
    assertEquals(450f, lejana.cameraX(), 0.0f);
    assertEquals(32.5f, lejana.cameraY(), EPS, "Lejana cameraY=32.5");
    assertEquals(1.25f, lejana.zoom(), 0.0f);

    // Ultra lejana z=1.375 -> visibleHeight=825 -> cameraY=-80+0.15*825=43.75
    Framing ultra = CameraFraming.frame(SPAWN_X, SPAWN_Y, VIEWPORT_W, VIEWPORT_H, CameraDistance.ULTRA_LEJANA);
    assertEquals(450f, ultra.cameraX(), 0.0f);
    assertEquals(43.75f, ultra.cameraY(), EPS, "Ultra lejana cameraY=43.75");
    assertEquals(1.375f, ultra.zoom(), 0.0f);

    // Extrema lejana z=1.5 (OVE-148) -> visibleHeight=900 -> cameraY=-80+0.15*900=55
    Framing extrema = CameraFraming.frame(SPAWN_X, SPAWN_Y, VIEWPORT_W, VIEWPORT_H, CameraDistance.EXTREMA_LEJANA);
    assertEquals(450f, extrema.cameraX(), 0.0f);
    assertEquals(55f, extrema.cameraY(), EPS, "Extrema lejana cameraY=55");
    assertEquals(1.5f, extrema.zoom(), 0.0f);
  }

  @Test
  void fractionsAreHalfHorizontalAnd35Vertical() {
    assertEquals(0.5f, CameraFraming.HORIZONTAL_FRACTION, 0.0f);
    assertEquals(0.35f, CameraFraming.VERTICAL_FRACTION, 0.0f);
  }

  @Test
  void pureCalcIsDeterministicAndDoesNotMutateSpawnOrModel() {
    Vector3 spawn = new Vector3(SPAWN_X, SPAWN_Y, 0f);
    float sx = spawn.x;
    float sy = spawn.y;
    float sz = spawn.z;

    Framing a = CameraFraming.frame(spawn.x, spawn.y, VIEWPORT_W, VIEWPORT_H, CameraDistance.LEJANA);
    Framing b = CameraFraming.frame(spawn.x, spawn.y, VIEWPORT_W, VIEWPORT_H, CameraDistance.LEJANA);

    assertEquals(a, b, "pure: same inputs same output");
    assertEquals(sx, spawn.x, 0.0f, "spawn.x unchanged");
    assertEquals(sy, spawn.y, 0.0f, "spawn.y unchanged");
    assertEquals(sz, spawn.z, 0.0f, "spawn.z unchanged");
    assertEquals(SPAWN_X, sx, 0.0f);
    assertEquals(SPAWN_Y, sy, 0.0f);
  }

  // ---- apply to a real camera (no GL needed for math) ----

  @Test
  void appliedCameraIsNorthUpTopDownNoYawAndDoesNotMutateSpawn() {
    for (CameraDistance level : CameraDistance.values()) {
      OrthographicCamera camera = newCamera800x600();
      Vector3 spawn = new Vector3(SPAWN_X, SPAWN_Y, 0f);

      Framing f = CameraFraming.apply(spawn.x, spawn.y, VIEWPORT_W, VIEWPORT_H, camera, level);

      assertNotNull(f);
      // north up
      assertEquals(0f, camera.up.x, 0.0f, level + " up.x");
      assertEquals(1f, camera.up.y, 0.0f, level + " up.y (north up)");
      assertEquals(0f, camera.up.z, 0.0f, level + " up.z");
      // top-down, no yaw
      assertEquals(0f, camera.direction.x, 0.0f, level + " dir.x");
      assertEquals(0f, camera.direction.y, 0.0f, level + " dir.y");
      assertEquals(-1f, camera.direction.z, 0.0f, level + " dir.z (looking straight down)");
      // zoom applied to world camera only
      assertEquals(level.zoomFactor(), camera.zoom, 0.0f, level + " camera.zoom");
      // spawn / model not mutated
      assertEquals(SPAWN_X, spawn.x, 0.0f, "spawn.x unchanged");
      assertEquals(SPAWN_Y, spawn.y, 0.0f, "spawn.y unchanged");
      assertEquals(0f, spawn.z, 0.0f, "spawn.z unchanged");
    }
  }

  // ---- project / unproject: car at 50% horizontal / 35% vertical; bars excluded ----

  @Test
  void projectSpawnTo50Horizontal35VerticalAndUnprojectInsideViewportAllLevels() {
    for (CameraDistance level : CameraDistance.values()) {
      OrthographicCamera camera = newCamera800x600();
      FitViewport viewport = new FitViewport(VIEWPORT_W, VIEWPORT_H, camera);
      viewport.setScreenBounds(0, 0, 800, 600); // usable area; letterbox bars excluded

      CameraFraming.apply(SPAWN_X, SPAWN_Y, VIEWPORT_W, VIEWPORT_H, camera, level);

      // project world spawn -> screen (LibGDX project origin bottom-left, within usable viewport)
      Vector3 screen = viewport.project(new Vector3(SPAWN_X, SPAWN_Y, 0f));
      assertEquals(400f, screen.x, EPS, level + " project x = 50% horizontal");
      assertEquals(210f, screen.y, EPS, level + " project y = 35% vertical (origin bottom-left)");
      assertEquals(0.5f * viewport.getScreenWidth(), screen.x, EPS, level + " 50% of usable width");
      assertEquals(CameraFraming.VERTICAL_FRACTION * viewport.getScreenHeight(), screen.y, EPS,
          level + " 35% of usable height");
      // screen point inside usable area, excluding bars
      assertTrue(screen.x >= viewport.getScreenX() && screen.x <= viewport.getScreenX() + viewport.getScreenWidth());
      assertTrue(screen.y >= viewport.getScreenY() && screen.y <= viewport.getScreenY() + viewport.getScreenHeight());

      // unproject a screen point (LibGDX unproject origin top-left) inside usable area -> original spawn.
      // car at 50% horizontal + 35% from bottom == 65% from top -> yTop = screenHeight - 210.
      Vector3 screenTopLeft = new Vector3(screen.x, viewport.getScreenY() + viewport.getScreenHeight()
          - (screen.y - viewport.getScreenY()), 0f);
      Vector3 back = viewport.unproject(screenTopLeft);
      assertEquals(SPAWN_X, back.x, EPS, level + " unproject x");
      assertEquals(SPAWN_Y, back.y, EPS, level + " unproject y");
    }
  }

  @Test
  void worldZoomDoesNotChangeCarScreenFraction() {
    float[] lastX = new float[1];
    float[] lastY = new float[1];
    for (CameraDistance level : CameraDistance.values()) {
      OrthographicCamera camera = newCamera800x600();
      FitViewport viewport = new FitViewport(VIEWPORT_W, VIEWPORT_H, camera);
      viewport.setScreenBounds(0, 0, 800, 600);
      CameraFraming.apply(SPAWN_X, SPAWN_Y, VIEWPORT_W, VIEWPORT_H, camera, level);
      Vector3 screen = viewport.project(new Vector3(SPAWN_X, SPAWN_Y, 0f));
      assertEquals(400f, screen.x, EPS, level + " always 50% horizontal regardless of zoom");
      assertEquals(210f, screen.y, EPS, level + " always 35% vertical regardless of zoom");
      lastX[0] = screen.x;
      lastY[0] = screen.y;
    }
    assertEquals(400f, lastX[0], EPS);
    assertEquals(210f, lastY[0], EPS);
  }


  // ---- deterministic 16:9 window: FitViewport letterbox bars excluded ----

  @Test
  void letterbox16x9ExcludesBarsSpawn50Width35HeightAllLevels() {
    // 16:9 window 1280x720 over 800x600 virtual FitViewport -> scale 1.2 -> 960x720 centered,
    // 160px side bars; total window height 720.
    windowWidth = 1280;
    windowHeight = 720;
    try {
      for (CameraDistance level : CameraDistance.values()) {
        OrthographicCamera camera = newCamera800x600();
        FitViewport viewport = new FitViewport(VIEWPORT_W, VIEWPORT_H, camera);
        viewport.update(1280, 720, false); // deterministic letterbox; GL stubbed headless

        int sx = viewport.getScreenX();
        int sy = viewport.getScreenY();
        int sw = viewport.getScreenWidth();
        int sh = viewport.getScreenHeight();
        // usable viewport 960x720 centered, side bars excluded
        assertEquals(960, sw, level + " usable width");
        assertEquals(720, sh, level + " usable height");
        assertEquals(160, sx, level + " centered horizontally, left bar");
        assertEquals(0, sy, level + " no vertical bar");

        CameraFraming.apply(SPAWN_X, SPAWN_Y, VIEWPORT_W, VIEWPORT_H, camera, level);

        Vector3 screen = viewport.project(new Vector3(SPAWN_X, SPAWN_Y, 0f));
        // car at 50% width / 35% height WITHIN usable bounds, excluding bars
        assertEquals(sx + 0.5f * sw, screen.x, EPS, level + " 50% width within usable viewport");
        assertEquals(sy + CameraFraming.VERTICAL_FRACTION * sh, screen.y, EPS,
            level + " 35% height within usable viewport");
        assertTrue(screen.x > sx && screen.x < sx + sw, level + " not in side bar");
        assertTrue(screen.y >= sy && screen.y <= sy + sh, level + " within vertical bounds");

        // unproject back to spawn (LibGDX unproject origin top-left; uses total window height)
        Vector3 screenTopLeft = new Vector3(screen.x, sy + sh - (screen.y - sy), 0f);
        Vector3 back = viewport.unproject(screenTopLeft);
        assertEquals(SPAWN_X, back.x, EPS, level + " letterbox unproject x");
        assertEquals(SPAWN_Y, back.y, EPS, level + " letterbox unproject y");
      }
    } finally {
      windowWidth = 800;
      windowHeight = 600;
    }
  }

  private static OrthographicCamera newCamera800x600() {
    OrthographicCamera camera = new OrthographicCamera();
    camera.setToOrtho(false, VIEWPORT_W, VIEWPORT_H); // 800x600 world, north up
    return camera;
  }
}
