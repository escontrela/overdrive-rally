package com.davidpe.overdriverally.domain.track;

import java.util.Objects;

/**
 * Pure, GL-free surface classification for an {@link OvalTrack}: drivable asphalt (including the
 * kerb "piano" bands) versus grass. Reuses the authoritative {@link OvalTrack} geometry — radius,
 * width and straight length — without duplicating any boundary or a second circuit.
 *
 * <p><b>Kerbs (OVE-11).</b> A kerb is a curved band of radial width {@link #KERB_WIDTH} on both
 * edges of both semicircles, <em>outside</em> the asphalt: inner edge {@code [innerRadius -
 * KERB_WIDTH, innerRadius)} and outer edge {@code (outerRadius, outerRadius + KERB_WIDTH]}. Kerbs
 * exist only on the curves (no kerb on the straights) and count as asphalt for driving. {@link
 * #KERB_WIDTH} is shared with the renderer so the visual and physical kerb agree.
 */
public final class TrackSurface {

  /** Kerb band radial width, world units; shared with the renderer (OVE-11). */
  public static final float KERB_WIDTH = 12f;

  private final OvalTrack track;

  public TrackSurface(OvalTrack track) {
    this.track = Objects.requireNonNull(track, "track");
  }

  public OvalTrack track() {
    return track;
  }

  /** True if the point is drivable: on the asphalt band or on a kerb band. */
  public boolean isAsphaltLike(float x, float y) {
    if (!Float.isFinite(x) || !Float.isFinite(y)) {
      throw new IllegalArgumentException("surface coordinates must be finite");
    }
    return track.isAsphalt(x, y) || isKerb(x, y);
  }

  /**
   * True if the point lies on a kerb band (strictly outside the asphalt edges, on the curves).
   *
   * <p>The kerb bands cover the closed semicircle angle intervals ({@code [0, PI]} and {@code [PI,
   * 2*PI]}), so their endpoints sit exactly on the straights' junction line {@code y ==
   * ±halfStraight} and are included.
   */
  public boolean isKerb(float x, float y) {
    if (!Float.isFinite(x) || !Float.isFinite(y)) {
      throw new IllegalArgumentException("surface coordinates must be finite");
    }
    float halfStraight = track.straightHalfLength();
    float inner = track.innerRadius();
    float outer = track.outerRadius();
    if (y >= halfStraight) {
      return onKerbRing(x, y - halfStraight, inner, outer);
    }
    if (y <= -halfStraight) {
      return onKerbRing(x, y + halfStraight, inner, outer);
    }
    return false; // straights have no kerb
  }

  private static boolean onKerbRing(float x, float relY, float inner, float outer) {
    float r = (float) Math.hypot(x, relY);
    return (r >= inner - KERB_WIDTH && r < inner) || (r > outer && r <= outer + KERB_WIDTH);
  }
}
