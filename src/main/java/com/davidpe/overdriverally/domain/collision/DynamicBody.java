package com.davidpe.overdriverally.domain.collision;

import java.util.Objects;

/**
 * Generic finite-mass rigid body footprint used by {@link CollisionSolver}.
 *
 * <p>It is deliberately free of LibGDX, Practice Track and prop-specific knowledge. A cone, a
 * barrel or any other small movable prop can own one. The body keeps only the state the solver
 * needs: an oriented box footprint, world pose, linear velocity, angular velocity, mass, inertia
 * and surface material. Geometry is immutable; only the pose and velocities are mutable.
 *
 * <p>Static obstacles (grandstands, walls) keep their existing {@link TrackObstacle} contract and
 * behave as infinite mass. This class is only for bodies whose velocity may change.
 */
public final class DynamicBody {

    private final String id;
    private final CollisionSolver.BodyShape shape;
    private final ObstacleMaterial material;
    private final float mass;
    private final float inertia;

    private float x;
    private float y;
    private float headingDegrees;
    private float velocityX;
    private float velocityY;
    private float angularVelocityDegrees;

    public DynamicBody(String id, CollisionSolver.BodyShape shape, ObstacleMaterial material,
            float mass, float inertia, float x, float y, float headingDegrees) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("DynamicBody requires a non-blank id");
        }
        this.id = id;
        this.shape = Objects.requireNonNull(shape, "shape");
        this.material = Objects.requireNonNull(material, "material");
        if (!Float.isFinite(mass) || mass <= 0f) {
            throw new IllegalArgumentException("DynamicBody mass must be positive finite");
        }
        if (!Float.isFinite(inertia) || inertia <= 0f) {
            throw new IllegalArgumentException("DynamicBody inertia must be positive finite");
        }
        this.mass = mass;
        this.inertia = inertia;
        setPose(x, y, headingDegrees);
    }

    public String id() {
        return id;
    }

    public CollisionSolver.BodyShape shape() {
        return shape;
    }

    public ObstacleMaterial material() {
        return material;
    }

    public float mass() {
        return mass;
    }

    public float inverseMass() {
        return 1f / mass;
    }

    public float inertia() {
        return inertia;
    }

    public float inverseInertia() {
        return 1f / inertia;
    }

    public float x() {
        return x;
    }

    public float y() {
        return y;
    }

    public float headingDegrees() {
        return headingDegrees;
    }

    public float velocityX() {
        return velocityX;
    }

    public float velocityY() {
        return velocityY;
    }

    public float angularVelocityDegrees() {
        return angularVelocityDegrees;
    }

    public void setPose(float x, float y, float headingDegrees) {
        requireFinite(x, "x");
        requireFinite(y, "y");
        requireFinite(headingDegrees, "headingDegrees");
        this.x = x;
        this.y = y;
        this.headingDegrees = normalizeDegrees(headingDegrees);
    }

    public void setVelocity(float velocityX, float velocityY) {
        requireFinite(velocityX, "velocityX");
        requireFinite(velocityY, "velocityY");
        this.velocityX = velocityX;
        this.velocityY = velocityY;
    }

    public void setAngularVelocityDegrees(float angularVelocityDegrees) {
        requireFinite(angularVelocityDegrees, "angularVelocityDegrees");
        this.angularVelocityDegrees = angularVelocityDegrees;
    }

    public void applyVelocityChange(float deltaX, float deltaY) {
        setVelocity(velocityX + deltaX, velocityY + deltaY);
    }

    public void advanceVelocity(float deltaX, float deltaY) {
        applyVelocityChange(deltaX, deltaY);
    }

    /** World bounds of the current oriented box footprint. */
    public Aabb bounds() {
        float radians = (float) Math.toRadians(headingDegrees);
        float forwardX = (float) Math.sin(radians);
        float forwardY = (float) Math.cos(radians);
        float rightX = (float) Math.cos(radians);
        float rightY = (float) -Math.sin(radians);
        float extentX = shape.halfLength() * Math.abs(forwardX)
                + shape.halfWidth() * Math.abs(rightX);
        float extentY = shape.halfLength() * Math.abs(forwardY)
                + shape.halfWidth() * Math.abs(rightY);
        return new Aabb(x - extentX, y - extentY, x + extentX, y + extentY);
    }

    /** Smallest full thickness of the footprint, used by continuous detection. */
    public float minimumThickness() {
        return shape.minimumThickness();
    }

    public CollisionSolver.Pose pose() {
        return new CollisionSolver.Pose(x, y, headingDegrees);
    }

    private static void requireFinite(float value, String name) {
        if (!Float.isFinite(value)) {
            throw new IllegalArgumentException(name + " must be finite");
        }
    }

    private static float normalizeDegrees(float degrees) {
        float value = degrees % 360f;
        return value < 0f ? value + 360f : value;
    }
}
