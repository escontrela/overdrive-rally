package com.davidpe.overdriverally.domain.minimap;

import java.util.Objects;

/** Reusable, uniform world-to-panel transform. Y remains up; instances are updated on layout only. */
public final class MinimapProjection {
  private final MinimapWorldBounds worldBounds;
  private float scale;
  private float worldCenterX;
  private float worldCenterY;
  private float panelCenterX;
  private float panelCenterY;

  public MinimapProjection(MinimapWorldBounds worldBounds) {
    this.worldBounds = Objects.requireNonNull(worldBounds, "worldBounds");
  }

  /** Sets an inset panel content box; path bounds are uniformly fitted and centered inside it. */
  public void layout(float x, float y, float width, float height, float padding) {
    if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(width)
        || !Float.isFinite(height) || !Float.isFinite(padding)
        || width <= 0f || height <= 0f || padding < 0f
        || width <= padding * 2f || height <= padding * 2f) {
      throw new IllegalArgumentException("Minimap panel and padding must have positive finite space");
    }
    float innerWidth = width - padding * 2f;
    float innerHeight = height - padding * 2f;
    scale = Math.min(innerWidth / worldBounds.width(), innerHeight / worldBounds.height());
    if (!Float.isFinite(scale) || scale <= 0f) {
      throw new IllegalArgumentException("Minimap projection scale must be positive and finite");
    }
    worldCenterX = worldBounds.centerX();
    worldCenterY = worldBounds.centerY();
    panelCenterX = x + width * 0.5f;
    panelCenterY = y + height * 0.5f;
  }

  public float projectX(float worldX) {
    return panelCenterX + (worldX - worldCenterX) * scale;
  }

  public float projectY(float worldY) {
    return panelCenterY + (worldY - worldCenterY) * scale;
  }

  public float scale() { return scale; }

  /** Clockwise-from-north heading to Y-up minimap forward vector. */
  public static float headingForwardX(float headingDegrees) {
    requireFiniteHeading(headingDegrees);
    return (float) Math.sin(Math.toRadians(headingDegrees));
  }

  public static float headingForwardY(float headingDegrees) {
    requireFiniteHeading(headingDegrees);
    return (float) Math.cos(Math.toRadians(headingDegrees));
  }

  private static void requireFiniteHeading(float headingDegrees) {
    if (!Float.isFinite(headingDegrees)) {
      throw new IllegalArgumentException("Minimap heading must be finite");
    }
  }
}
