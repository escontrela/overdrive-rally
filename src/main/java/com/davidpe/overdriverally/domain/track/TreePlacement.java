package com.davidpe.overdriverally.domain.track;

import com.davidpe.overdriverally.domain.collision.Aabb;
import com.davidpe.overdriverally.domain.collision.ConvexPolygon;
import com.davidpe.overdriverally.domain.collision.ObstacleMaterial;
import com.davidpe.overdriverally.domain.collision.StaticObstacle;
import com.davidpe.overdriverally.domain.collision.TrackObstacle;
import java.util.List;
import java.util.Objects;

/**
 * Immutable placement of one decorative tree on a circuit (OVE-138). It implements
 * {@link com.davidpe.overdriverally.domain.collision.TrackObstacle} with a small square trunk
 * footprint, following the same contract as the grandstands: {@code TrackDefinition} publishes the
 * placements among its obstacles, the generic solver resolves contacts against the trunk, and the
 * renderer draws the canopy sprite from the same centre, rotation and drawn size. The canopy is
 * never inferred from PNG pixels at runtime; every radius below is derived from the measured
 * silhouette fraction of the {@link TreeVariant} plus {@link #CLEAR_MARGIN}.
 *
 * <p>{@code rotationDegrees} is a plain sprite spin (counter-clockwise in world XY, the
 * {@code SpriteBatch} convention) and {@code drawnSize} is the world size of the square sprite.
 * The visible footprint of a placement is the disc of {@link #exclusionRadius()} around the
 * centre: visible canopy and baked shadow, rotated to any angle, plus the clear margin that the
 * planner keeps on green grass.
 */
public final class TreePlacement implements TrackObstacle {

    /** Collision response of a trunk: a modest bounce and moderate friction, like timber. */
    public static final ObstacleMaterial MATERIAL = new ObstacleMaterial(0.20f, 0.50f);

    /** Side of the square trunk footprint, world units. */
    public static final float TRUNK_SIZE = 18f;

    /**
     * Clear grass margin added beyond the farthest visible canopy/shadow pixel, world units. It
     * also covers the near-invisible alpha halo (alpha &le; 10) measured outside the silhouette
     * bounding boxes of the three prepared PNGs.
     */
    public static final float CLEAR_MARGIN = 60f;

    private final String id;
    private final TreeVariant variant;
    private final String groupId;
    private final float centerX;
    private final float centerY;
    private final float rotationDegrees;
    private final float drawnSize;
    private final List<ConvexPolygon> pieces;
    private final Aabb bounds;
    private final Aabb visualBounds;

    public TreePlacement(String id, TreeVariant variant, String groupId, float centerX,
            float centerY, float rotationDegrees, float drawnSize) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("TreePlacement requires a non-blank id");
        }
        this.id = id;
        this.variant = Objects.requireNonNull(variant, "variant");
        if (groupId == null || groupId.isBlank()) {
            throw new IllegalArgumentException("TreePlacement requires a non-blank group id");
        }
        this.groupId = groupId;
        requireFinite(centerX, "centerX");
        requireFinite(centerY, "centerY");
        requireFinite(rotationDegrees, "rotationDegrees");
        requireFinite(drawnSize, "drawnSize");
        if (drawnSize <= 0f) {
            throw new IllegalArgumentException("drawnSize must be positive");
        }
        this.centerX = centerX;
        this.centerY = centerY;
        this.rotationDegrees = rotationDegrees;
        this.drawnSize = drawnSize;
        ConvexPolygon trunk = StaticObstacle.rectanglePiece(centerX, centerY, rotationDegrees,
                TRUNK_SIZE, TRUNK_SIZE);
        this.pieces = List.of(trunk);
        this.bounds = trunk.bounds();
        double radians = Math.toRadians(rotationDegrees);
        float visualHalf = drawnSize / 2f
                * ((float) Math.abs(Math.cos(radians)) + (float) Math.abs(Math.sin(radians)));
        this.visualBounds = new Aabb(centerX - visualHalf, centerY - visualHalf,
                centerX + visualHalf, centerY + visualHalf);
    }

    @Override public String id() { return id; }
    @Override public ObstacleMaterial material() { return MATERIAL; }
    @Override public List<ConvexPolygon> pieces() { return pieces; }
    @Override public Aabb bounds() { return bounds; }
    @Override public float minimumThickness() { return TRUNK_SIZE; }

    public TreeVariant variant() { return variant; }
    public String groupId() { return groupId; }
    public float centerX() { return centerX; }
    public float centerY() { return centerY; }
    public float rotationDegrees() { return rotationDegrees; }
    public float drawnSize() { return drawnSize; }

    /** Axis-aligned bounds of the rotated sprite square; used for renderer culling. */
    public Aabb visualBounds() { return visualBounds; }

    /** Radius of the visible canopy plus baked shadow, world units, valid at any rotation. */
    public float canopyRadius() {
        return drawnSize * variant.canopyRadiusFraction();
    }

    /** Visible footprint radius plus {@link #CLEAR_MARGIN}: the disc the planner keeps on grass. */
    public float exclusionRadius() {
        return canopyRadius() + CLEAR_MARGIN;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof TreePlacement that)) {
            return false;
        }
        return id.equals(that.id) && variant == that.variant && groupId.equals(that.groupId)
                && Float.compare(centerX, that.centerX) == 0
                && Float.compare(centerY, that.centerY) == 0
                && Float.compare(rotationDegrees, that.rotationDegrees) == 0
                && Float.compare(drawnSize, that.drawnSize) == 0;
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, variant, groupId, centerX, centerY, rotationDegrees, drawnSize);
    }

    @Override
    public String toString() {
        return "TreePlacement[" + id + ", " + variant + ", (" + centerX + ", " + centerY + ")]";
    }

    private static void requireFinite(float value, String name) {
        if (!Float.isFinite(value)) {
            throw new IllegalArgumentException(name + " must be finite");
        }
    }
}
