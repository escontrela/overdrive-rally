package com.davidpe.overdriverally.domain.collision;

/**
 * Surface response of a static obstacle. Restitution and friction are dimensionless and bounded to
 * {@code [0, 1]}; the solver never lets a collision add energy.
 */
public record ObstacleMaterial(float restitution, float friction) {

    public ObstacleMaterial {
        requireUnitInterval(restitution, "restitution");
        requireUnitInterval(friction, "friction");
    }

    private static void requireUnitInterval(float value, String name) {
        if (!Float.isFinite(value) || value < 0f || value > 1f) {
            throw new IllegalArgumentException(name + " must be finite in [0, 1]");
        }
    }
}
