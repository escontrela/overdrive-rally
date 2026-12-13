package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.davidpe.overdriverally.domain.minimap.ClosedTrackPath;
import com.davidpe.overdriverally.domain.minimap.MinimapWorldBounds;
import com.davidpe.overdriverally.domain.track.PitLaneLayout;
import java.util.Objects;

/**
 * Data adapter from a {@link PitLaneLayout} to the generic minimap contract (OVE-146).
 *
 * <p>It exposes the sampled pit centreline (fork to merge, driving order) as an open spur
 * polyline for {@link com.davidpe.overdriverally.infrastructure.gdx.ui.TrackMinimap}: the widget
 * draws it in order without a closing segment, with the main circuit's uniform projection, so the
 * parallel route appears inside the loop silhouette without changing its scale. The single
 * vehicle marker is driven by the car's world pose as usual. Bounds cover the sampled band.
 */
final class PitLaneMinimapPath implements ClosedTrackPath {

  private final PitLaneLayout layout;
  private final MinimapWorldBounds bounds;

  PitLaneMinimapPath(PitLaneLayout layout) {
    this.layout = Objects.requireNonNull(layout, "layout");
    if (layout.isEmpty() || layout.sampleCount() == 0) {
      throw new IllegalArgumentException("an empty pit lane has no minimap spur");
    }
    float margin = Math.max(layout.config().laneInnerHalfWidth(),
        layout.config().laneOuterHalfWidth()) + 20f;
    float minX = Float.MAX_VALUE;
    float minY = Float.MAX_VALUE;
    float maxX = -Float.MAX_VALUE;
    float maxY = -Float.MAX_VALUE;
    for (int i = 0; i < layout.sampleCount(); i++) {
      minX = Math.min(minX, layout.centreXAt(i));
      minY = Math.min(minY, layout.centreYAt(i));
      maxX = Math.max(maxX, layout.centreXAt(i));
      maxY = Math.max(maxY, layout.centreYAt(i));
    }
    this.bounds = new MinimapWorldBounds(minX - margin, minY - margin, maxX + margin,
        maxY + margin);
  }

  @Override
  public int pointCount() {
    return layout.sampleCount();
  }

  @Override
  public float pointX(int index) {
    return layout.centreXAt(index);
  }

  @Override
  public float pointY(int index) {
    return layout.centreYAt(index);
  }

  @Override
  public MinimapWorldBounds bounds() {
    return bounds;
  }
}
