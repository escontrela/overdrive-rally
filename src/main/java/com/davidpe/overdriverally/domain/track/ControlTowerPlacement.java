package com.davidpe.overdriverally.domain.track;

import com.davidpe.overdriverally.domain.collision.Aabb;
import com.davidpe.overdriverally.domain.collision.ConvexPolygon;
import com.davidpe.overdriverally.domain.collision.ObstacleMaterial;
import com.davidpe.overdriverally.domain.collision.TrackObstacle;
import com.davidpe.overdriverally.domain.collision.Vec2;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Immutable placement of one elevated control tower on a circuit (OVE-160/OVE-161). It
 * implements {@link TrackObstacle} following the same contract as the pit buildings and
 * grandstands: {@code TrackDefinition} publishes the placements among its obstacles, the
 * generic solver resolves contacts on the solid footprint, and the renderer draws the sprite
 * from the same centre, rotation and drawn size. No new collision or timing rule is introduced;
 * the tower sits entirely off the drivable route (see {@link PracticeTrackControlTowers}).
 *
 * <p><b>Footprint.</b> One stadium (elongated oval: straight long sides, semicircular ends)
 * approximating the visible silhouette of the {@link ControlTowerVariant} sprite, derived from
 * the drawn rectangle through the variant's measured visible fractions. The stadium is a
 * single strictly-convex piece (24 boundary points, no collinear vertices on the straights),
 * so renderer, solver and clearance validation share exactly the same geometry. The concrete
 * columns baked into the art protrude a few world units beyond the long sides; the stadium
 * depth spans the full visible height, so those protrusions stay inside the footprint band
 * along the straight section.
 *
 * <p><b>Orientation.</b> {@code headingDegrees} is the direction of the long axis in the car
 * convention (clockwise from {@code +Y}), used for the footprint. {@code spriteRotationDegrees}
 * is the {@code SpriteBatch} convention (counter-clockwise from {@code +X}) used only for
 * drawing; the planner derives it from the track tangent and the placement side so the glazed
 * frontage (the sprite's local {@code -Y} side) faces the track. {@code mirrored} flips the
 * sprite in its local long axis, moving the exterior stair to the opposite end; twin towers
 * use opposite values so they are not exact copies. {@code progress} and
 * {@code lateralOffset} keep the track placement traceable (signed lateral: positive toward
 * the outside of the loop, negative toward the infield).
 */
public final class ControlTowerPlacement implements TrackObstacle {

    /** Masonry contact: light bounce, firm tangential scrub, like the pit buildings. */
    public static final ObstacleMaterial MATERIAL = new ObstacleMaterial(0.15f, 0.50f);

    /** Boundary points per semicircular end of the stadium footprint. */
    private static final int CAP_STEPS = 12;

    private final String id;
    private final ControlTowerVariant variant;
    private final float progress;
    private final float lateralOffset;
    private final float centerX;
    private final float centerY;
    private final float headingDegrees;
    private final float spriteRotationDegrees;
    private final boolean mirrored;
    private final float drawnLength;
    private final float drawnDepth;
    private final float footprintLength;
    private final float footprintDepth;
    private final List<ConvexPolygon> pieces;
    private final Aabb bounds;
    private final Aabb visualBounds;

    public ControlTowerPlacement(String id, ControlTowerVariant variant, float progress,
            float lateralOffset, float centerX, float centerY, float headingDegrees,
            float spriteRotationDegrees, boolean mirrored, float drawnLength,
            float drawnDepth) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("ControlTowerPlacement requires a non-blank id");
        }
        this.id = id;
        this.variant = Objects.requireNonNull(variant, "variant");
        requireFinite(progress, "progress");
        requireFinite(lateralOffset, "lateralOffset");
        requireFinite(centerX, "centerX");
        requireFinite(centerY, "centerY");
        requireFinite(headingDegrees, "headingDegrees");
        requireFinite(spriteRotationDegrees, "spriteRotationDegrees");
        requirePositive(drawnLength, "drawnLength");
        requirePositive(drawnDepth, "drawnDepth");
        if (Math.abs(drawnLength / drawnDepth - variant.aspectRatio()) > 0.02f) {
            throw new IllegalArgumentException("drawn sprite rectangle must keep the "
                    + variant.id() + " aspect ratio " + variant.aspectRatio()
                    + ": " + drawnLength + "x" + drawnDepth);
        }
        this.progress = progress;
        this.lateralOffset = lateralOffset;
        this.centerX = centerX;
        this.centerY = centerY;
        this.headingDegrees = headingDegrees;
        this.spriteRotationDegrees = spriteRotationDegrees;
        this.mirrored = mirrored;
        this.drawnLength = drawnLength;
        this.drawnDepth = drawnDepth;
        this.footprintLength = drawnLength * variant.visibleWidthFraction();
        this.footprintDepth = drawnDepth * variant.visibleHeightFraction();
        if (footprintLength < footprintDepth) {
            throw new IllegalArgumentException("footprint must be elongated along its axis: "
                    + footprintLength + "x" + footprintDepth);
        }
        ConvexPolygon stadium = stadiumPiece(centerX, centerY, headingDegrees,
                footprintLength, footprintDepth);
        this.pieces = List.of(stadium);
        this.bounds = stadium.bounds();
        this.visualBounds = rotatedRectBounds(centerX, centerY, spriteRotationDegrees,
                drawnLength, drawnDepth);
    }

    @Override public String id() { return id; }
    @Override public ObstacleMaterial material() { return MATERIAL; }
    @Override public List<ConvexPolygon> pieces() { return pieces; }
    @Override public Aabb bounds() { return bounds; }
    @Override public float minimumThickness() { return footprintDepth; }

    public ControlTowerVariant variant() { return variant; }
    public float progress() { return progress; }
    public float lateralOffset() { return lateralOffset; }
    public float centerX() { return centerX; }
    public float centerY() { return centerY; }
    /** Direction of the long axis, degrees clockwise from {@code +Y} (car convention). */
    public float headingDegrees() { return headingDegrees; }
    /** Sprite rotation, degrees counter-clockwise from {@code +X} (SpriteBatch convention). */
    public float spriteRotationDegrees() { return spriteRotationDegrees; }
    /** True when the sprite is flipped in its local long axis (stair at the opposite end). */
    public boolean mirrored() { return mirrored; }
    /** Full drawn sprite rectangle length along the long axis, world units. */
    public float drawnLength() { return drawnLength; }
    /** Full drawn sprite rectangle depth across the long axis, world units. */
    public float drawnDepth() { return drawnDepth; }
    /** Solid stadium footprint length along the long axis, world units. */
    public float footprintLength() { return footprintLength; }
    /** Solid stadium footprint depth across the long axis, world units. */
    public float footprintDepth() { return footprintDepth; }

    /** Axis-aligned bounds of the rotated full sprite rectangle; used for renderer culling. */
    public Aabb visualBounds() { return visualBounds; }

    /**
     * Stadium boundary as one convex polygon: straight long sides joined by semicircular caps
     * sampled every {@code 180/CAP_STEPS} degrees. Axes follow
     * {@link com.davidpe.overdriverally.domain.collision.StaticObstacle#rectanglePiece}:
     * {@code along} is the heading direction and {@code right} its clockwise normal.
     */
    static ConvexPolygon stadiumPiece(float centerX, float centerY, float headingDegrees,
            float length, float depth) {
        double radians = Math.toRadians(headingDegrees);
        Vec2 along = new Vec2((float) Math.sin(radians), (float) Math.cos(radians));
        Vec2 right = new Vec2((float) Math.cos(radians), (float) -Math.sin(radians));
        Vec2 centre = new Vec2(centerX, centerY);
        float radius = depth / 2f;
        float capOffset = length / 2f - radius;
        List<Vec2> points = new ArrayList<>(2 * (CAP_STEPS + 1));
        // Near cap (forward end): polar angles -90..+90 through the forward tip.
        for (int i = 0; i <= CAP_STEPS; i++) {
            double angle = Math.toRadians(-90.0 + 180.0 * i / CAP_STEPS);
            points.add(stadiumPoint(centre, along, right, capOffset, radius, angle));
        }
        // Far cap: polar angles 105..255 (endpoints are the straight-side joins).
        for (int i = 1; i < CAP_STEPS; i++) {
            double angle = Math.toRadians(90.0 + 180.0 * i / CAP_STEPS);
            points.add(stadiumPoint(centre, along, right, -capOffset, radius, angle));
        }
        return new ConvexPolygon(points);
    }

    private static Vec2 stadiumPoint(Vec2 centre, Vec2 along, Vec2 right, float capOffset,
            float radius, double angle) {
        float u = capOffset + radius * (float) Math.cos(angle);
        float v = radius * (float) Math.sin(angle);
        return centre.add(along.scale(u)).add(right.scale(v));
    }

    private static Aabb rotatedRectBounds(float centerX, float centerY, float rotationDegrees,
            float length, float depth) {
        double radians = Math.toRadians(rotationDegrees);
        Vec2 axisX = new Vec2((float) Math.cos(radians), (float) Math.sin(radians));
        Vec2 axisY = new Vec2((float) -Math.sin(radians), (float) Math.cos(radians));
        Vec2 centre = new Vec2(centerX, centerY);
        float halfLength = length / 2f;
        float halfDepth = depth / 2f;
        float minX = Float.MAX_VALUE;
        float minY = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE;
        float maxY = -Float.MAX_VALUE;
        for (float sx : new float[] {-1f, 1f}) {
            for (float sy : new float[] {-1f, 1f}) {
                Vec2 corner = centre.add(axisX.scale(sx * halfLength))
                        .add(axisY.scale(sy * halfDepth));
                minX = Math.min(minX, corner.x());
                maxX = Math.max(maxX, corner.x());
                minY = Math.min(minY, corner.y());
                maxY = Math.max(maxY, corner.y());
            }
        }
        return new Aabb(minX, minY, maxX, maxY);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof ControlTowerPlacement that)) {
            return false;
        }
        return id.equals(that.id) && variant == that.variant
                && Float.compare(progress, that.progress) == 0
                && Float.compare(lateralOffset, that.lateralOffset) == 0
                && Float.compare(centerX, that.centerX) == 0
                && Float.compare(centerY, that.centerY) == 0
                && Float.compare(headingDegrees, that.headingDegrees) == 0
                && Float.compare(spriteRotationDegrees, that.spriteRotationDegrees) == 0
                && mirrored == that.mirrored
                && Float.compare(drawnLength, that.drawnLength) == 0
                && Float.compare(drawnDepth, that.drawnDepth) == 0;
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, variant, progress, lateralOffset, centerX, centerY,
                headingDegrees, spriteRotationDegrees, mirrored, drawnLength, drawnDepth);
    }

    @Override
    public String toString() {
        return "ControlTowerPlacement[" + id + ", " + variant + ", (" + centerX + ", "
                + centerY + ")]";
    }

    private static void requireFinite(float value, String name) {
        if (!Float.isFinite(value)) {
            throw new IllegalArgumentException(name + " must be finite: " + value);
        }
    }

    private static void requirePositive(float value, String name) {
        if (!Float.isFinite(value) || value <= 0f) {
            throw new IllegalArgumentException(name + " must be positive finite: " + value);
        }
    }
}
