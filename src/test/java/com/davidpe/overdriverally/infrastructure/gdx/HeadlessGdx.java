package com.davidpe.overdriverally.infrastructure.gdx;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.utils.GdxNativesLoader;
import java.lang.reflect.Proxy;

/**
 * Test-only LibGDX globals for pure viewport/layout checks.
 *
 * <p>{@code FitViewport.update(...)} calls {@code glViewport} through {@code HdpiUtils}, so a real
 * GL context is not available in a unit test. This utility installs a no-op {@link GL20} proxy and a
 * mutable {@link Graphics} proxy, then restores the previous globals. It never touches product code.
 */
public final class HeadlessGdx {

  private static Graphics previousGraphics;
  private static GL20 previousGl;
  private static int windowWidth = 800;
  private static int windowHeight = 600;

  private HeadlessGdx() {}

  /** Installs the no-op globals; call once from {@code @BeforeAll}. */
  public static void install() {
    GdxNativesLoader.load();
    previousGraphics = Gdx.graphics;
    previousGl = Gdx.gl;
    Gdx.graphics = (Graphics) Proxy.newProxyInstance(
        Graphics.class.getClassLoader(), new Class<?>[] {Graphics.class},
        (proxy, method, args) -> {
          if (method.getName().equals("getWidth")) return windowWidth;
          if (method.getName().equals("getHeight")) return windowHeight;
          return defaultValue(method.getReturnType());
        });
    Gdx.gl = (GL20) Proxy.newProxyInstance(
        GL20.class.getClassLoader(), new Class<?>[] {GL20.class},
        (proxy, method, args) -> defaultValue(method.getReturnType()));
  }

  /** Restores the globals saved by {@link #install()}; call from {@code @AfterAll}. */
  public static void restore() {
    Gdx.graphics = previousGraphics;
    Gdx.gl = previousGl;
  }

  /** Changes the simulated window size read by {@code Gdx.graphics.getWidth/getHeight}. */
  public static void windowSize(int width, int height) {
    windowWidth = width;
    windowHeight = height;
  }

  private static Object defaultValue(Class<?> type) {
    if (!type.isPrimitive()) return null;
    if (type == boolean.class) return false;
    if (type == void.class) return null;
    if (type == int.class || type == long.class || type == short.class || type == byte.class) {
      return 0;
    }
    if (type == float.class) return 0f;
    if (type == double.class) return 0d;
    if (type == char.class) return (char) 0;
    return null;
  }
}
