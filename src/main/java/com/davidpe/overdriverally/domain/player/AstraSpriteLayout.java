package com.davidpe.overdriverally.domain.player;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Objects;

/**
 * Pure layout math for Astra's three-pose sprite sheet.
 *
 * <p>Separates PNG pixel space from world units. The sheet is {@code cellWidthPx × cellHeightPx}
 * pixels per cell with transparent margins; each pose keeps its full cell. A single uniform scale
 * is derived from the visible (non-transparent) length of {@link Astra.SteeringPose#STRAIGHT}
 * so that STRAIGHT's visible length becomes {@link #TARGET_VISIBLE_LENGTH_WORLD} world units;
 * width follows proportion and is NOT forced. The same scale and the same shared pivot are used
 * for all three poses, so switching pose never moves the car. Nothing is inverted: no X/Y flip,
 * no per-pose recentering, no separate X/Y scale.
 *
 * <p>Coordinate conventions: cell pixels are PNG space (x right, y down, cell origin top-left,
 * inclusive bounds); world is y-up. {@link #originOffsetXWorld()}/{@link #originOffsetYWorld()}
 * give the cell bottom-left relative to Astra's model position; {@link #pivotWorldX()}/
 * {@link #pivotWorldY()} give the shared pivot relative to the cell bottom-left. The shared pivot
 * sits on the visible center of STRAIGHT and equals Astra's model position.
 *
 * <p>Per-pose visible bounds are measured OFFLINE once from the PNG; they are never scanned per
 * frame. Visible pixels are those with alpha &gt;= {@link #ALPHA_VISIBLE_THRESHOLD}; lower-alpha
 * pixels are treated as transparent noise (sparse specks; no strays outside the car at or above
 * the threshold). Core car pixels are ~alpha 253; anti-aliased edges are kept.
 */
public final class AstraSpriteLayout {

  /** World length of STRAIGHT's visible (non-transparent) car; proportion preserved. */
  public static final float TARGET_VISIBLE_LENGTH_WORLD = 64.0f;

  /** Approximate expected world width of STRAIGHT; proportion preserved, not forced. */
  public static final float APPROX_TARGET_VISIBLE_WIDTH_WORLD = 34.0f;

  /** A pixel counts as visible car when its alpha is &gt;= this value; lower is transparent noise. */
  public static final int ALPHA_VISIBLE_THRESHOLD = 8;

  /** Shared pivot reference pose; STRAIGHT on entry. */
  public static final Astra.SteeringPose REFERENCE_POSE = Astra.SteeringPose.STRAIGHT;

  /** Straight orientation, no art inversion; Astra faces up-screen (+Y). */
  public static final float ORIENTATION_UP_SCREEN_DEGREES = 0.0f;

  /** Inclusive visible (alpha &gt;= threshold) bounds within a cell, PNG pixel space (x right, y down). */
  public record VisibleBoundsPx(int minX, int minY, int maxX, int maxY) {
    public VisibleBoundsPx {
      if (minX < 0 || minY < 0 || maxX < minX || maxY < minY) {
        throw new IllegalArgumentException("Visible bounds must be non-negative and ordered");
      }
    }

    public int widthPx() { return maxX - minX + 1; }
    public int heightPx() { return maxY - minY + 1; }
    public double centerXPx() { return (minX + maxX + 1) / 2.0; }
    public double centerYPx() { return (minY + maxY + 1) / 2.0; }
    public int leftMarginPx() { return minX; }
    public int rightMarginPx(int cellWidthPx) { return cellWidthPx - 1 - maxX; }
    public int topMarginPx() { return minY; }
    public int bottomMarginPx(int cellHeightPx) { return cellHeightPx - 1 - maxY; }
  }

  private final int cellWidthPx;
  private final int cellHeightPx;
  private final Map<Astra.SteeringPose, VisibleBoundsPx> bounds;
  private final float scaleWorldPerPixel;
  private final float pivotPxX;
  private final float pivotPxY;
  private final float pivotWorldX;
  private final float pivotWorldY;
  private final float originOffsetXWorld;
  private final float originOffsetYWorld;
  private final float drawnCellWidthWorld;
  private final float drawnCellHeightWorld;

  public AstraSpriteLayout(int cellWidthPx, int cellHeightPx, Map<Astra.SteeringPose, VisibleBoundsPx> bounds) {
    if (cellWidthPx <= 0 || cellHeightPx <= 0) {
      throw new IllegalArgumentException("Cell size must be positive");
    }
    this.cellWidthPx = cellWidthPx;
    this.cellHeightPx = cellHeightPx;
    this.bounds = new EnumMap<>(Astra.SteeringPose.class);
    for (Astra.SteeringPose pose : Astra.SteeringPose.values()) {
      VisibleBoundsPx b = Objects.requireNonNull(bounds.get(pose), "missing bounds for " + pose);
      if (b.maxX() >= cellWidthPx || b.maxY() >= cellHeightPx) {
        throw new IllegalArgumentException("Visible bounds exceed cell for " + pose);
      }
      this.bounds.put(pose, b);
    }
    if (!this.bounds.keySet().containsAll(EnumSet.allOf(Astra.SteeringPose.class))) {
      throw new IllegalArgumentException("All poses required");
    }

    VisibleBoundsPx reference = this.bounds.get(REFERENCE_POSE);
    int referenceLengthPx = reference.heightPx();
    if (referenceLengthPx <= 0) {
      throw new IllegalArgumentException("Reference pose has no visible length");
    }
    this.scaleWorldPerPixel = TARGET_VISIBLE_LENGTH_WORLD / referenceLengthPx;

    // Shared pivot: visible center of the reference pose, in cell pixels (PNG space, y down).
    this.pivotPxX = (float) reference.centerXPx();
    this.pivotPxY = (float) reference.centerYPx();
    // World y-up offset of pivot from the cell bottom-left.
    this.pivotWorldX = pivotPxX * scaleWorldPerPixel;
    this.pivotWorldY = (cellHeightPx - pivotPxY) * scaleWorldPerPixel;
    this.originOffsetXWorld = -pivotWorldX;
    this.originOffsetYWorld = -pivotWorldY;
    this.drawnCellWidthWorld = cellWidthPx * scaleWorldPerPixel;
    this.drawnCellHeightWorld = cellHeightPx * scaleWorldPerPixel;
  }

  /**
   * Layout measured offline from {@code astra-sprite-sheet-v1.png} (2172x724, three 724x724 cells,
   * 8-bit RGBA) at {@link #ALPHA_VISIBLE_THRESHOLD}. Pixel data is not modified; PNG is unchanged.
   */
  public static AstraSpriteLayout measured() {
    int cell = AstraSpriteSheet.CELL_WIDTH;
    Map<Astra.SteeringPose, VisibleBoundsPx> measured = new EnumMap<>(Astra.SteeringPose.class);
    // STRAIGHT cell 0: x[200,523] y[48,668]
    measured.put(Astra.SteeringPose.STRAIGHT, new VisibleBoundsPx(200, 48, 523, 668));
    // LEFT cell 1: x[187,533] y[48,668]
    measured.put(Astra.SteeringPose.LEFT, new VisibleBoundsPx(187, 48, 533, 668));
    // RIGHT cell 2: x[191,535] y[48,668]
    measured.put(Astra.SteeringPose.RIGHT, new VisibleBoundsPx(191, 48, 535, 668));
    return new AstraSpriteLayout(cell, AstraSpriteSheet.CELL_HEIGHT, measured);
  }

  /**
   * Layout measured offline from {@code porsche-911-carrera-sprite-sheet-v1.png} (OVE-175
   * contract, alpha &gt;= 16, inclusive bounds). The visible height is the same 621 px as Astra,
   * so the uniform scale (64 world units for STRAIGHT) and the shared pivot row are identical;
   * only the pivot column moves to the Porsche's narrower silhouette. Physics footprint is
   * unchanged (it derives from the Astra layout in the session).
   */
  public static AstraSpriteLayout measuredPorsche() {
    int cell = AstraSpriteSheet.CELL_WIDTH;
    Map<Astra.SteeringPose, VisibleBoundsPx> measured = new EnumMap<>(Astra.SteeringPose.class);
    // STRAIGHT cell 0: x[220,502] y[48,668]
    measured.put(Astra.SteeringPose.STRAIGHT, new VisibleBoundsPx(220, 48, 502, 668));
    // LEFT cell 1: x[216,507] y[48,668]
    measured.put(Astra.SteeringPose.LEFT, new VisibleBoundsPx(216, 48, 507, 668));
    // RIGHT cell 2: x[217,505] y[48,668]
    measured.put(Astra.SteeringPose.RIGHT, new VisibleBoundsPx(217, 48, 505, 668));
    return new AstraSpriteLayout(cell, AstraSpriteSheet.CELL_HEIGHT, measured);
  }

  /**
   * Layout measured offline from {@code audi-q3-sportback-sprite-sheet-v1.png} (OVE-172,
   * alpha &gt;= 16, inclusive bounds), generated deterministically by
   * {@code scripts/PrepareAudiQ3Assets.java} from the single PO top view scaled to the same
   * 621 px visible height, so the shared 64-unit scale is unchanged. All three poses share
   * the silhouette bounds (mirrors are the widest points; turned tires stay inside them).
   */
  public static AstraSpriteLayout measuredAudi() {
    int cell = AstraSpriteSheet.CELL_WIDTH;
    Map<Astra.SteeringPose, VisibleBoundsPx> measured = new EnumMap<>(Astra.SteeringPose.class);
    // STRAIGHT cell 0: x[213,510] y[48,668]
    measured.put(Astra.SteeringPose.STRAIGHT, new VisibleBoundsPx(213, 48, 510, 668));
    // LEFT cell 1: x[213,510] y[48,668]
    measured.put(Astra.SteeringPose.LEFT, new VisibleBoundsPx(213, 48, 510, 668));
    // RIGHT cell 2: x[213,510] y[48,668]
    measured.put(Astra.SteeringPose.RIGHT, new VisibleBoundsPx(213, 48, 510, 668));
    return new AstraSpriteLayout(cell, AstraSpriteSheet.CELL_HEIGHT, measured);
  }

  /**
   * Layout measured offline from {@code mini-john-cooper-works-sprite-sheet-v1.png} (OVE-178,
   * alpha &gt;= 16, inclusive bounds), generated deterministically by
   * {@code scripts/PrepareMiniAssets.java} from the PO combined sheet's top view scaled to the
   * same 621 px visible height, so the shared 64-unit scale is unchanged. All three poses
   * share the silhouette bounds (mirrors are the widest points at x[209,513]; turned tires
   * stay inside them).
   */
  public static AstraSpriteLayout measuredMini() {
    int cell = AstraSpriteSheet.CELL_WIDTH;
    Map<Astra.SteeringPose, VisibleBoundsPx> measured = new EnumMap<>(Astra.SteeringPose.class);
    // STRAIGHT cell 0: x[209,513] y[48,668]
    measured.put(Astra.SteeringPose.STRAIGHT, new VisibleBoundsPx(209, 48, 513, 668));
    // LEFT cell 1: x[209,513] y[48,668]
    measured.put(Astra.SteeringPose.LEFT, new VisibleBoundsPx(209, 48, 513, 668));
    // RIGHT cell 2: x[209,513] y[48,668]
    measured.put(Astra.SteeringPose.RIGHT, new VisibleBoundsPx(209, 48, 513, 668));
    return new AstraSpriteLayout(cell, AstraSpriteSheet.CELL_HEIGHT, measured);
  }

  /**
   * OVE-199 rival-only Subaru Impreza GC8/22B, registered by
   * {@code scripts/PrepareSubaruTrainingRivalAssets.java}. The reference pose is 621px tall and
   * centred on the shared (362, 358.5) cell pivot; the slightly wider turned poses stay inside the
   * existing Astra collision footprint.
   */
  public static AstraSpriteLayout measuredSubaru() {
    int cell = AstraSpriteSheet.CELL_WIDTH;
    Map<Astra.SteeringPose, VisibleBoundsPx> measured = new EnumMap<>(Astra.SteeringPose.class);
    measured.put(Astra.SteeringPose.STRAIGHT, new VisibleBoundsPx(205, 48, 518, 668));
    measured.put(Astra.SteeringPose.LEFT, new VisibleBoundsPx(199, 48, 524, 669));
    measured.put(Astra.SteeringPose.RIGHT, new VisibleBoundsPx(198, 48, 525, 668));
    return new AstraSpriteLayout(cell, AstraSpriteSheet.CELL_HEIGHT, measured);
  }

  public int cellWidthPx() { return cellWidthPx; }
  public int cellHeightPx() { return cellHeightPx; }

  /** Uniform world units per PNG pixel; identical for X and Y and for all poses. */
  public float scaleWorldPerPixel() { return scaleWorldPerPixel; }

  public float drawnCellWidthWorld() { return drawnCellWidthWorld; }
  public float drawnCellHeightWorld() { return drawnCellHeightWorld; }

  /** Shared pivot X in cell pixels (PNG space); not the transparent-margin center. */
  public float pivotPxX() { return pivotPxX; }
  /** Shared pivot Y in cell pixels (PNG space, y down); not the transparent-margin center. */
  public float pivotPxY() { return pivotPxY; }

  /** Shared pivot X relative to cell bottom-left, world units. */
  public float pivotWorldX() { return pivotWorldX; }
  /** Shared pivot Y relative to cell bottom-left, world units (y-up). */
  public float pivotWorldY() { return pivotWorldY; }

  /** Cell bottom-left X relative to Astra's model position, world units. Same for all poses. */
  public float originOffsetXWorld() { return originOffsetXWorld; }
  /** Cell bottom-left Y relative to Astra's model position, world units. Same for all poses. */
  public float originOffsetYWorld() { return originOffsetYWorld; }

  public VisibleBoundsPx visibleBoundsPx(Astra.SteeringPose pose) {
    return bounds.get(Objects.requireNonNull(pose, "pose"));
  }

  public float visibleWidthWorld(Astra.SteeringPose pose) {
    return visibleBoundsPx(pose).widthPx() * scaleWorldPerPixel;
  }

  public float visibleLengthWorld(Astra.SteeringPose pose) {
    return visibleBoundsPx(pose).heightPx() * scaleWorldPerPixel;
  }

  /** Visible-center offset from the shared pivot, world X. Zero for STRAIGHT. */
  public float visibleCenterOffsetXWorld(Astra.SteeringPose pose) {
    return (float) ((visibleBoundsPx(pose).centerXPx() - pivotPxX) * scaleWorldPerPixel);
  }

  /** Visible-center offset from the shared pivot, world Y (y-up). Zero for STRAIGHT. */
  public float visibleCenterOffsetYWorld(Astra.SteeringPose pose) {
    return (float) ((pivotPxY - visibleBoundsPx(pose).centerYPx()) * scaleWorldPerPixel);
  }

  /** World X of the pose's visible center given the model position (no rotation). */
  public float visibleCenterWorldX(Astra.SteeringPose pose, float modelX) {
    return modelX + visibleCenterOffsetXWorld(pose);
  }

  /** World Y of the pose's visible center given the model position (no rotation). */
  public float visibleCenterWorldY(Astra.SteeringPose pose, float modelY) {
    return modelY + visibleCenterOffsetYWorld(pose);
  }
}
