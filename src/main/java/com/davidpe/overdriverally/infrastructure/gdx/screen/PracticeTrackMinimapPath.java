package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.davidpe.overdriverally.domain.minimap.ClosedTrackPath;
import com.davidpe.overdriverally.domain.minimap.MinimapWorldBounds;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.TrackBounds;
import java.util.Objects;

/**
 * Data adapter from the active {@link PracticeTrack} to the generic minimap contract.
 *
 * <p>It reads the authoritative closed centerline samples and asphalt bounds directly, without
 * copying the point list into a second editable source of truth. Primitive accessors keep the
 * per-frame projection path allocation-free. This adapter belongs to the Stage 1 integration; the
 * widget itself never references Practice Track.
 */
final class PracticeTrackMinimapPath implements ClosedTrackPath {
  private final PracticeTrack track;
  private final MinimapWorldBounds bounds;

  PracticeTrackMinimapPath(PracticeTrack track) {
    this.track = Objects.requireNonNull(track, "track");
    TrackBounds trackBounds = track.bounds();
    this.bounds = new MinimapWorldBounds(trackBounds.minX(), trackBounds.minY(),
        trackBounds.maxX(), trackBounds.maxY());
  }

  @Override
  public int pointCount() {
    return track.sampleCount();
  }

  @Override
  public float pointX(int index) {
    return track.centerlineXAt(index);
  }

  @Override
  public float pointY(int index) {
    return track.centerlineYAt(index);
  }

  @Override
  public MinimapWorldBounds bounds() {
    return bounds;
  }
}
