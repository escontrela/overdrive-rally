package com.davidpe.overdriverally.domain.minimap;

import java.util.List;
import java.util.Objects;

/**
 * Immutable closed path backed by copied primitive arrays.
 *
 * <p>Use this for synthetic layouts, tests and future circuits that do not already expose a closed
 * centerline. The active Practice Track uses an adapter over its authoritative samples instead of
 * copying them. Construction validates empty, degenerate, non-finite and out-of-bounds geometry.
 */
public final class StaticClosedTrackPath implements ClosedTrackPath {
  private static final float AREA_EPSILON = 1.0e-5f;

  private final float[] xs;
  private final float[] ys;
  private final MinimapWorldBounds bounds;

  public StaticClosedTrackPath(List<MinimapWorldPoint> points) {
    this(points, tightBounds(points));
  }

  public StaticClosedTrackPath(List<MinimapWorldPoint> points, MinimapWorldBounds bounds) {
    Objects.requireNonNull(points, "points");
    this.bounds = Objects.requireNonNull(bounds, "bounds");
    if (points.size() < 3) {
      throw new IllegalArgumentException("A closed minimap path requires at least three points");
    }
    this.xs = new float[points.size()];
    this.ys = new float[points.size()];
    for (int i = 0; i < points.size(); i++) {
      MinimapWorldPoint point = Objects.requireNonNull(points.get(i), "path point");
      xs[i] = point.x();
      ys[i] = point.y();
    }
    validatePath();
  }

  @Override
  public int pointCount() {
    return xs.length;
  }

  @Override
  public float pointX(int index) {
    return xs[index];
  }

  @Override
  public float pointY(int index) {
    return ys[index];
  }

  @Override
  public MinimapWorldBounds bounds() {
    return bounds;
  }

  private void validatePath() {
    double twiceArea = 0d;
    boolean hasDistinctPoint = false;
    float firstX = xs[0];
    float firstY = ys[0];
    for (int i = 0; i < xs.length; i++) {
      float x = xs[i];
      float y = ys[i];
      int next = (i + 1) % xs.length;
      if (x < bounds.minX() || x > bounds.maxX() || y < bounds.minY() || y > bounds.maxY()) {
        throw new IllegalArgumentException("Minimap bounds must contain every path point");
      }
      if (x != firstX || y != firstY) {
        hasDistinctPoint = true;
      }
      twiceArea += (double) x * ys[next] - (double) xs[next] * y;
    }
    if (!hasDistinctPoint || Math.abs(twiceArea) <= AREA_EPSILON) {
      throw new IllegalArgumentException("A closed minimap path must enclose a non-zero area");
    }
  }

  private static MinimapWorldBounds tightBounds(List<MinimapWorldPoint> points) {
    Objects.requireNonNull(points, "points");
    if (points.size() < 3) {
      throw new IllegalArgumentException("A closed minimap path requires at least three points");
    }
    float minX = Float.MAX_VALUE;
    float minY = Float.MAX_VALUE;
    float maxX = -Float.MAX_VALUE;
    float maxY = -Float.MAX_VALUE;
    for (int i = 0; i < points.size(); i++) {
      MinimapWorldPoint point = Objects.requireNonNull(points.get(i), "path point");
      minX = Math.min(minX, point.x());
      minY = Math.min(minY, point.y());
      maxX = Math.max(maxX, point.x());
      maxY = Math.max(maxY, point.y());
    }
    return new MinimapWorldBounds(minX, minY, maxX, maxY);
  }
}
