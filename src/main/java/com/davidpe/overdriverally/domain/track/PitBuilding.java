package com.davidpe.overdriverally.domain.track;

import com.davidpe.overdriverally.domain.collision.Aabb;
import com.davidpe.overdriverally.domain.collision.ConvexPolygon;
import com.davidpe.overdriverally.domain.collision.ObstacleMaterial;
import com.davidpe.overdriverally.domain.collision.StaticObstacle;
import com.davidpe.overdriverally.domain.collision.TrackObstacle;
import java.util.List;
import java.util.Objects;

/**
 * One reusable pit building module (caseta) on a circuit (OVE-139/OVE-144).
 *
 * <p>It implements {@link TrackObstacle} with a single oriented rectangular footprint, following
 * the same contract as the grandstands: {@code TrackDefinition} publishes the modules among its
 * obstacles, the generic solver resolves contacts against the solid building, and the renderer
 * draws roof and facade from the same centre, heading and dimensions. {@code colourSlot} is the
 * renderer's palette index for the module's identity stripe; the domain never decides colours.
 * {@code progress} and {@code lateralOffset} keep the track placement traceable.
 */
public final class PitBuilding implements TrackObstacle {

    /** Masonry contact: light bounce, firm tangential scrub. */
    public static final ObstacleMaterial MATERIAL = new ObstacleMaterial(0.15f, 0.50f);

    private final String id;
    private final int moduleIndex;
    private final int colourSlot;
    private final float progress;
    private final float lateralOffset;
    private final float centerX;
    private final float centerY;
    private final float headingDegrees;
    private final float widthAlong;
    private final float depthAcross;
    private final List<ConvexPolygon> pieces;
    private final Aabb bounds;

    public PitBuilding(String id, int moduleIndex, int colourSlot, float progress,
            float lateralOffset, float centerX, float centerY, float headingDegrees,
            float widthAlong, float depthAcross) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("PitBuilding requires a non-blank id");
        }
        if (moduleIndex < 0 || colourSlot < 0) {
            throw new IllegalArgumentException("moduleIndex and colourSlot must be >= 0");
        }
        requireFinite(progress, "progress");
        requireFinite(lateralOffset, "lateralOffset");
        requireFinite(centerX, "centerX");
        requireFinite(centerY, "centerY");
        requireFinite(headingDegrees, "headingDegrees");
        requirePositive(widthAlong, "widthAlong");
        requirePositive(depthAcross, "depthAcross");
        this.id = id;
        this.moduleIndex = moduleIndex;
        this.colourSlot = colourSlot;
        this.progress = progress;
        this.lateralOffset = lateralOffset;
        this.centerX = centerX;
        this.centerY = centerY;
        this.headingDegrees = headingDegrees;
        this.widthAlong = widthAlong;
        this.depthAcross = depthAcross;
        ConvexPolygon footprint = StaticObstacle.rectanglePiece(centerX, centerY, headingDegrees,
                widthAlong, depthAcross);
        this.pieces = List.of(footprint);
        this.bounds = footprint.bounds();
    }

    @Override public String id() { return id; }
    @Override public ObstacleMaterial material() { return MATERIAL; }
    @Override public List<ConvexPolygon> pieces() { return pieces; }
    @Override public Aabb bounds() { return bounds; }
    @Override public float minimumThickness() { return Math.min(widthAlong, depthAcross); }

    public int moduleIndex() { return moduleIndex; }
    public int colourSlot() { return colourSlot; }
    public float progress() { return progress; }
    public float lateralOffset() { return lateralOffset; }
    public float centerX() { return centerX; }
    public float centerY() { return centerY; }
    /** Direction of the width axis, degrees clockwise from +Y (car convention). */
    public float headingDegrees() { return headingDegrees; }
    /** Frontage along the track, world units. */
    public float widthAlong() { return widthAlong; }
    /** Depth away from the apron, world units. */
    public float depthAcross() { return depthAcross; }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof PitBuilding that)) {
            return false;
        }
        return id.equals(that.id) && moduleIndex == that.moduleIndex
                && colourSlot == that.colourSlot
                && Float.compare(progress, that.progress) == 0
                && Float.compare(lateralOffset, that.lateralOffset) == 0
                && Float.compare(centerX, that.centerX) == 0
                && Float.compare(centerY, that.centerY) == 0
                && Float.compare(headingDegrees, that.headingDegrees) == 0
                && Float.compare(widthAlong, that.widthAlong) == 0
                && Float.compare(depthAcross, that.depthAcross) == 0;
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, moduleIndex, colourSlot, progress, lateralOffset, centerX,
                centerY, headingDegrees, widthAlong, depthAcross);
    }

    @Override
    public String toString() {
        return "PitBuilding[" + id + ", module " + moduleIndex + ", (" + centerX + ", "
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
