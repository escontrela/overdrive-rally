package com.davidpe.overdriverally.domain.track;

import java.util.Objects;

/**
 * Pure, GL-free surface classification for a {@link PracticeTrack}: drivable asphalt (including
 * the kerb "piano" bands) versus sand runoff and grass. Reuses the authoritative centerline
 * geometry without duplicating any boundary or a second circuit. Lap coverage and gate rules
 * keep using only {@link #isAsphaltLike}: sand counts as off-track exactly like grass there, so
 * the sand bands (OVE-132) cannot change timing, records or sector validation.
 *
 * <p><b>Kerbs.</b> A kerb is a band of width {@link #KERB_WIDTH} immediately outside each asphalt
 * edge, on both sides of the centerline: lateral distance in {@code (halfWidth, halfWidth +
 * KERB_WIDTH]}. Kerbs count as asphalt for driving. {@link #KERB_WIDTH} is shared with the
 * renderer so the visual and physical kerb agree. The per-section kerb policy of the new layout
 * belongs to OVE-66.
 *
 * <p><b>Sand.</b> {@link #isSand(float, float)} delegates to the circuit's {@link SandRunoff},
 * whose inner edge is the outer kerb edge. The single-argument constructor keeps the historic
 * grass-only behaviour with an empty runoff.
 *
 * <p><b>Pit lane (OVE-142).</b> {@link #isPitLane(float, float)} delegates to the circuit's
 * {@link PitLaneLayout} band (circulation lane plus apron). {@link #isAsphaltLike} deliberately
 * keeps meaning "main asphalt or kerb" so trees, cones and panels retain their contract;
 * {@link #isDrivableAsphalt(float, float)} is the union the wheel sampler and lap coverage use.
 * Surfaces built without a pit lane keep the historic behaviour exactly.
 */
public final class TrackSurface {

  /** Kerb band width, world units; shared with the renderer. */
  public static final float KERB_WIDTH = 12f;

  private final PracticeTrack track;
  private final SandRunoff sand;
  private final PitLaneLayout pitLane;

  public TrackSurface(PracticeTrack track) {
    this(track, SandRunoff.empty(Objects.requireNonNull(track, "track")),
        PitLaneLayout.empty(Objects.requireNonNull(track, "track")));
  }

  public TrackSurface(PracticeTrack track, SandRunoff sand) {
    this(track, sand, PitLaneLayout.empty(Objects.requireNonNull(track, "track")));
  }

  public TrackSurface(PracticeTrack track, SandRunoff sand, PitLaneLayout pitLane) {
    this.track = Objects.requireNonNull(track, "track");
    this.sand = Objects.requireNonNull(sand, "sand");
    this.pitLane = Objects.requireNonNull(pitLane, "pitLane");
    if (sand.track() != track) {
      throw new IllegalArgumentException("sand runoff belongs to a different track");
    }
    if (pitLane.track() != track) {
      throw new IllegalArgumentException("pit lane belongs to a different track");
    }
  }

  public PracticeTrack track() {
    return track;
  }

  /** The sand geometry consulted by {@link #isSand(float, float)} (empty when opted out). */
  public SandRunoff sand() {
    return sand;
  }

  /** The pit-lane geometry consulted by {@link #isPitLane(float, float)} (empty when opted out). */
  public PitLaneLayout pitLane() {
    return pitLane;
  }

  /** Canonical progress shared by lap coverage and relative race-time comparisons. */
  public float canonicalProgressAt(float x, float y) {
    return sampleProgress(x, y).canonicalProgress();
  }

  public record ProgressSample(float canonicalProgress, boolean drivable) {}
  /** Progress and route membership from a single main-track projection. */
  public ProgressSample sampleProgress(float x, float y) {
    if (isPitLane(x, y)) return new ProgressSample(pitLane.canonicalProgressAt(x, y), true);
    var projection = track.projectionAt(x, y);
    return new ProgressSample(projection.progress(),
        Math.abs(projection.lateralDistance()) <= track.halfWidth() + KERB_WIDTH);
  }

  /** True if the point is drivable: on the asphalt band or on a kerb band. */
  public boolean isAsphaltLike(float x, float y) {
    if (!Float.isFinite(x) || !Float.isFinite(y)) {
      throw new IllegalArgumentException("surface coordinates must be finite");
    }
    return Math.abs(track.lateralDistanceAt(x, y)) <= track.halfWidth() + KERB_WIDTH;
  }

  /** True if the point lies in a sand runoff band (beyond the kerb, inside the sand edge). */
  public boolean isSand(float x, float y) {
    if (!Float.isFinite(x) || !Float.isFinite(y)) {
      throw new IllegalArgumentException("surface coordinates must be finite");
    }
    return sand.isSand(x, y);
  }

  /**
   * True if the point lies in the drivable pit band (circulation lane plus apron, OVE-142).
   * The band overlaps the main asphalt at the fork/merge ramps by construction.
   */
  public boolean isPitLane(float x, float y) {
    if (!Float.isFinite(x) || !Float.isFinite(y)) {
      throw new IllegalArgumentException("surface coordinates must be finite");
    }
    return pitLane.isDrivable(x, y);
  }

  /**
   * True if the point drives as asphalt: main asphalt/kerb or the pit band. This is the union
   * the wheel sampler (grip) and lap coverage use; {@link #isAsphaltLike} keeps its narrower
   * main-track meaning for placement validation.
   */
  public boolean isDrivableAsphalt(float x, float y) {
    return isAsphaltLike(x, y) || isPitLane(x, y);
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
