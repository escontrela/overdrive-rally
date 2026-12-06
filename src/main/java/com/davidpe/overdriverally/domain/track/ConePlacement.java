package com.davidpe.overdriverally.domain.track;

import com.davidpe.overdriverally.domain.collision.Aabb;
import java.util.Objects;

/**
 * Immutable placement of one training cone on a circuit. It stores only circuit data: stable id,
 * group id, arc progress, lateral offset, world centre and orientation. The mutable flight,
 * topple and roll state belongs to the session, never to this definition.
 *
 * <p>Positive lateral offset is left of travel, the outside of the clockwise Practice Track. The
 * same instance feeds collision and rendering, so the physical footprint and the sprite cannot
 * drift apart.
 */
public record ConePlacement(String id, String groupId, float progress, float lateralOffset,
        float centerX, float centerY, float headingDegrees) {

    /** Half extent of the square base footprint, world units. */
    public static final float HALF_EXTENT = 6.5f;

    public ConePlacement {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("ConePlacement requires a non-blank id");
        }
        if (groupId == null || groupId.isBlank()) {
            throw new IllegalArgumentException("ConePlacement requires a non-blank groupId");
        }
        requireFinite(progress, "progress");
        requireFinite(lateralOffset, "lateralOffset");
        requireFinite(centerX, "centerX");
        requireFinite(centerY, "centerY");
        requireFinite(headingDegrees, "headingDegrees");
    }

    /** World AABB of the heading-aligned square base footprint. */
    public Aabb bounds() {
        double radians = Math.toRadians(headingDegrees);
        float extentX = HALF_EXTENT * (float) (Math.abs(Math.sin(radians))
                + Math.abs(Math.cos(radians)));
        float extentY = HALF_EXTENT * (float) (Math.abs(Math.cos(radians))
                + Math.abs(Math.sin(radians)));
        return new Aabb(centerX - extentX, centerY - extentY,
                centerX + extentX, centerY + extentY);
    }

    /** Unit forward vector of the placement orientation. */
    public float forwardX() {
        return (float) Math.sin(Math.toRadians(headingDegrees));
    }

    /** Unit forward vector of the placement orientation. */
    public float forwardY() {
        return (float) Math.cos(Math.toRadians(headingDegrees));
    }

    private static void requireFinite(float value, String name) {
        if (!Float.isFinite(value)) {
            throw new IllegalArgumentException(name + " must be finite");
        }
    }
}
