package com.davidpe.overdriverally.domain.minimap;

/**
 * Immutable, read-only contract for a closed circuit path in world coordinates.
 *
 * <p>Points are indexed in driving order and the final point connects back to the first. The
 * contract exposes primitive coordinates so a renderer can project every point without creating
 * objects or temporary arrays per frame. Implementations must be backed by authoritative track
 * geometry; {@code bounds()} must contain every point and describe a finite, non-degenerate box.
 */
public interface ClosedTrackPath {
  int pointCount();

  float pointX(int index);

  float pointY(int index);

  MinimapWorldBounds bounds();
}
