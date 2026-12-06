package com.davidpe.overdriverally.domain.minimap;

/** Immutable finite point in world coordinates (Y-up). */
public record MinimapWorldPoint(float x, float y) {
  public MinimapWorldPoint {
    if (!Float.isFinite(x) || !Float.isFinite(y)) {
      throw new IllegalArgumentException("Minimap point coordinates must be finite");
    }
  }
}
