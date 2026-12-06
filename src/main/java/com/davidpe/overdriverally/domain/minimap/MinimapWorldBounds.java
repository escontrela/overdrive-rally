package com.davidpe.overdriverally.domain.minimap;

/** Finite, non-degenerate axis-aligned world bounds for a minimap path. */
public record MinimapWorldBounds(float minX, float minY, float maxX, float maxY) {
  public MinimapWorldBounds {
    if (!Float.isFinite(minX) || !Float.isFinite(minY)
        || !Float.isFinite(maxX) || !Float.isFinite(maxY)) {
      throw new IllegalArgumentException("Minimap bounds must be finite");
    }
    if (maxX <= minX || maxY <= minY
        || !Float.isFinite(maxX - minX) || !Float.isFinite(maxY - minY)) {
      throw new IllegalArgumentException("Minimap bounds must have finite positive dimensions");
    }
  }

  public float width() { return maxX - minX; }
  public float height() { return maxY - minY; }
  public float centerX() { return minX + width() * 0.5f; }
  public float centerY() { return minY + height() * 0.5f; }
}
