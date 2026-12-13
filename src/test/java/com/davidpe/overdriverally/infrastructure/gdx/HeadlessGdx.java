package com.davidpe.overdriverally.infrastructure.gdx;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Files;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.utils.GdxNativesLoader;
import java.lang.reflect.Proxy;
import java.nio.IntBuffer;

/**
 * Test-only LibGDX globals for pure viewport/layout checks.
 *
 * <p>{@code FitViewport.update(...)} calls {@code glViewport} through {@code HdpiUtils}, so a real
 * GL context is not available in a unit test. This utility installs a no-op {@link GL20} proxy and a
 * mutable {@link Graphics} proxy, then restores the previous globals. It never touches product code.
 */
public final class HeadlessGdx {

  private static Files previousFiles;
  private static Graphics previousGraphics;
  private static GL20 previousGl;
  private static GL20 previousGl20;
  private static Application previousApp;
  private static int windowWidth = 800;
  private static int windowHeight = 600;

  private HeadlessGdx() {}

  /** Installs the no-op globals; call once from {@code @BeforeAll}. */
  public static void install() {
    GdxNativesLoader.load();
    previousFiles = Gdx.files;
    previousGraphics = Gdx.graphics;
    previousGl = Gdx.gl;
    previousGl20 = Gdx.gl20;
    previousApp = Gdx.app;
    // ShaderProgram keeps its managed instances in a map keyed by the Application instance.
    Gdx.app = (Application) Proxy.newProxyInstance(
        Application.class.getClassLoader(), new Class<?>[] {Application.class},
        (proxy, method, args) -> defaultValue(method.getReturnType()));
    // File-backed textures by internal path resolve against the test classpath (target/classes).
    Gdx.files = new com.badlogic.gdx.backends.lwjgl3.Lwjgl3Files();
    Gdx.graphics = (Graphics) Proxy.newProxyInstance(
        Graphics.class.getClassLoader(), new Class<?>[] {Graphics.class},
        (proxy, method, args) -> {
          if (method.getName().equals("getWidth")) return windowWidth;
          if (method.getName().equals("getHeight")) return windowHeight;
          return defaultValue(method.getReturnType());
        });
    GL20 gl = (GL20) Proxy.newProxyInstance(
        GL20.class.getClassLoader(), new Class<?>[] {GL20.class},
        (proxy, method, args) -> {
          // Enough of GL for ShaderProgram/PolygonSpriteBatch construction: report one created
          // object and a successful compile/link with zero active uniforms and attributes.
          switch (method.getName()) {
            case "glCreateShader":
            case "glCreateProgram":
              return 1;
            case "glGetShaderiv":
            case "glGetProgramiv": {
              IntBuffer out = (IntBuffer) args[2];
              int pname = (Integer) args[1];
              boolean status = pname == GL20.GL_COMPILE_STATUS || pname == GL20.GL_LINK_STATUS;
              out.put(0, status ? 1 : 0);
              return null;
            }
            default:
              return defaultValue(method.getReturnType());
          }
        });
    Gdx.gl = gl;
    Gdx.gl20 = gl;
  }

  /** Restores the globals saved by {@link #install()}; call from {@code @AfterAll}. */
  public static void restore() {
    Gdx.files = previousFiles;
    Gdx.graphics = previousGraphics;
    Gdx.gl = previousGl;
    Gdx.gl20 = previousGl20;
    Gdx.app = previousApp;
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
