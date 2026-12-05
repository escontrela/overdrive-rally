package com.davidpe.overdriverally.domain.track;

import java.util.Objects;

/**
 * Pure, GL-free surface classification for a {@link PracticeTrack}: drivable asphalt (including
 * the kerb "piano" bands) versus grass. Reuses the authoritative centerline geometry without
 * duplicating any boundary or a second circuit.
 *
 * <p><b>Kerbs.</b> A kerb is a band of width {@link #KERB_WIDTH} immediately outside each asphalt
 * edge, on both sides of the centerline: lateral distance in {@code (halfWidth, halfWidth +
 * KERB_WIDTH]}. Kerbs count as asphalt for driving. {@link #KERB_WIDTH} is shared with the
 * renderer so the visual and physical kerb agree. The per-section kerb policy of the new layout
 * belongs to OVE-66.
 */
public final class TrackSurface {

  /** Kerb band width, world units; shared with the renderer. */
  public static final float KERB_WIDTH = 12f;

  private final PracticeTrack track;

  public TrackSurface(PracticeTrack track) {
    this.track = Objects.requireNonNull(track, "track");
  }

  public PracticeTrack track() {
    return track;
  }

  /** True if the point is drivable: on the asphalt band or on a kerb band. */
  public boolean isAsphaltLike(float x, float y) {
    if (!Float.isFinite(x) || !Float.isFinite(y)) {
      throw new IllegalArgumentException("surface coordinates must be finite");
    }
    return Math.abs(track.lateralDistanceAt(x, y)) <= track.halfWidth() + KERB_WIDTH;
  }

  /** True if the point lies on a kerb band (strictly outside the asphalt edges). */
  public boolean isKerb(float x, float y) {
    if (!Float.isFinite(x) || !Float.isFinite(y)) {
      throw new IllegalArgumentException("surface coordinates must be finite");
    }
    float lateral = Math.abs(track.lateralDistanceAt(x, y));
    return lateral > track.halfWidth() && lateral <= track.halfWidth() + KERB_WIDTH;
  }
}
