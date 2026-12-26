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

    /** Symmetric contact material: both bodies contribute elasticity and friction. */
    public ObstacleMaterial mixedWith(ObstacleMaterial other) {
        java.util.Objects.requireNonNull(other, "other contact material");
        return new ObstacleMaterial((restitution + other.restitution()) * 0.5f,
                (friction + other.friction()) * 0.5f);
    }

    /** Linear interpolation of two bounded authored material responses. */
    public ObstacleMaterial blendToward(ObstacleMaterial other, float fraction) {
        java.util.Objects.requireNonNull(other, "other contact material");
        requireUnitInterval(fraction, "fraction");
        return new ObstacleMaterial(restitution + (other.restitution() - restitution) * fraction,
                friction + (other.friction() - friction) * fraction);
    }

    private static void requireUnitInterval(float value, String name) {
        if (!Float.isFinite(value) || value < 0f || value > 1f) {
            throw new IllegalArgumentException(name + " must be finite in [0, 1]");
        }
    }
}
