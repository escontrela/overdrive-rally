package com.davidpe.overdriverally.domain.track;

import com.davidpe.overdriverally.domain.collision.Aabb;
import com.davidpe.overdriverally.domain.collision.ConvexPolygon;
import com.davidpe.overdriverally.domain.collision.ObstacleMaterial;
import com.davidpe.overdriverally.domain.collision.StaticObstacle;
import com.davidpe.overdriverally.domain.collision.TrackObstacle;
import java.util.List;
import java.util.Objects;

/**
 * One low concrete separation block between the main straight and the pit lane (OVE-142).
 *
 * <p>Blocks repeat along the full-offset stretch of the lane and are absent at the entry and
 * exit ramps, so the accesses stay open while the strip between the two surfaces is physically
 * walled off elsewhere. The footprint is a single oriented rectangle shared by collision and
 * render, like every other static obstacle of the circuit.
 */
public final class PitSeparationBlock implements TrackObstacle {

    /** Concrete contact: firm bounce response with strong tangential scrub. */
    public static final ObstacleMaterial MATERIAL = new ObstacleMaterial(0.12f, 0.45f);

    private final String id;
    private final float progress;
    private final float lateralOffset;
    private final float centerX;
    private final float centerY;
    private final float headingDegrees;
    private final float lengthAlong;
    private final float thicknessAcross;
    private final List<ConvexPolygon> pieces;
    private final Aabb bounds;

    public PitSeparationBlock(String id, float progress, float lateralOffset, float centerX,
            float centerY, float headingDegrees, float lengthAlong, float thicknessAcross) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("PitSeparationBlock requires a non-blank id");
        }
        requireFinite(progress, "progress");
        requireFinite(lateralOffset, "lateralOffset");
        requireFinite(centerX, "centerX");
        requireFinite(centerY, "centerY");
        requireFinite(headingDegrees, "headingDegrees");
        requirePositive(lengthAlong, "lengthAlong");
        requirePositive(thicknessAcross, "thicknessAcross");
        this.id = id;
        this.progress = progress;
        this.lateralOffset = lateralOffset;
        this.centerX = centerX;
        this.centerY = centerY;
        this.headingDegrees = headingDegrees;
        this.lengthAlong = lengthAlong;
        this.thicknessAcross = thicknessAcross;
        ConvexPolygon footprint = StaticObstacle.rectanglePiece(centerX, centerY, headingDegrees,
                lengthAlong, thicknessAcross);
        this.pieces = List.of(footprint);
        this.bounds = footprint.bounds();
    }

    @Override public String id() { return id; }
    @Override public ObstacleMaterial material() { return MATERIAL; }
    @Override public List<ConvexPolygon> pieces() { return pieces; }
    @Override public Aabb bounds() { return bounds; }
    @Override public float minimumThickness() { return Math.min(lengthAlong, thicknessAcross); }

    public float progress() { return progress; }
    public float lateralOffset() { return lateralOffset; }
    public float centerX() { return centerX; }
    public float centerY() { return centerY; }
    /** Direction of the length axis, degrees clockwise from +Y (car convention). */
    public float headingDegrees() { return headingDegrees; }
    public float lengthAlong() { return lengthAlong; }
    public float thicknessAcross() { return thicknessAcross; }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof PitSeparationBlock that)) {
            return false;
        }
        return id.equals(that.id)
                && Float.compare(progress, that.progress) == 0
                && Float.compare(lateralOffset, that.lateralOffset) == 0
                && Float.compare(centerX, that.centerX) == 0
                && Float.compare(centerY, that.centerY) == 0
                && Float.compare(headingDegrees, that.headingDegrees) == 0
                && Float.compare(lengthAlong, that.lengthAlong) == 0
                && Float.compare(thicknessAcross, that.thicknessAcross) == 0;
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, progress, lateralOffset, centerX, centerY, headingDegrees,
                lengthAlong, thicknessAcross);
    }

    @Override
    public String toString() {
        return "PitSeparationBlock[" + id + ", (" + centerX + ", " + centerY + ")]";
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
