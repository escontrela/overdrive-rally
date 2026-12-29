package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Matrix4;
import com.davidpe.overdriverally.domain.race.StartLightSignal;

/** Shared lens art for the physical gantry, emissive night lenses and off-camera repeat. */
public final class StartSignalRenderer {
  static final float RIM_RADIUS = 9.5f;
  private static final Color RIM = new Color(.22f, .25f, .29f, 1f);
  private static final Color DARK = new Color(.09f, .10f, .11f, 1f);
  private static final Color AMBER = new Color(1f, .65f, .06f, 1f);
  private static final Color RED = new Color(1f, .12f, .08f, 1f);
  private static final Color GREEN = new Color(.13f, .93f, .32f, 1f);
  private static final Color HOUSING = new Color(.035f, .05f, .075f, 1f);

  private StartSignalRenderer() { }

  static void drawLens(ShapeRenderer shapes, float x, float y, StartLightSignal signal, int index) {
    shapes.setColor(RIM);
    shapes.circle(x, y, RIM_RADIUS, 16);
    if (index < signal.litCount()) drawLitLens(shapes, x, y, signal);
    else {
      shapes.setColor(DARK);
      shapes.circle(x, y, 7.3f, 16);
    }
  }

  static void drawLitLens(ShapeRenderer shapes, float x, float y, StartLightSignal signal) {
    shapes.setColor(litColor(signal));
    shapes.circle(x, y, 7.3f, 16);
  }

  static Color litColor(StartLightSignal signal) {
    return switch (signal.aspect()) {
      case AMBER -> AMBER;
      case RED -> RED;
      case GREEN -> GREEN;
      case DARK -> DARK;
    };
  }

  /** Temporary visual repeat only if the physical lenses cannot all be seen.
   * Keep the green visible briefly after the shared clock releases the field. */
  public static boolean repeatNeeded(boolean competitive, boolean fullyVisible, double elapsed) {
    return competitive && !fullyVisible && elapsed < .75;
  }

  public static void drawRepeat(ShapeRenderer shapes, Matrix4 projection,
      float x, float y, StartLightSignal signal) {
    shapes.setProjectionMatrix(projection);
    Color old = shapes.getColor();
    float r = old.r, g = old.g, b = old.b, a = old.a;
    shapes.begin(ShapeRenderer.ShapeType.Filled);
    try {
      shapes.setColor(HOUSING);
      shapes.rect(x - 58f, y - 14f, 116f, 28f);
      for (int i = 0; i < StartLightSignal.LAMP_COUNT; i++)
        drawLens(shapes, x + (i - 2) * 21f, y, signal, i);
    } finally {
      shapes.end();
      shapes.setColor(r, g, b, a);
    }
  }
}
