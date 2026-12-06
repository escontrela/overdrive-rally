package com.davidpe.overdriverally.domain.track;

import com.davidpe.overdriverally.domain.collision.CollisionSolver;
import com.davidpe.overdriverally.domain.collision.DynamicBody;
import com.davidpe.overdriverally.domain.collision.ObstacleMaterial;
import com.davidpe.overdriverally.domain.collision.TrackObstacle;
import java.util.List;
import java.util.Objects;

/**
 * Mutable session state of one placed cone. The immutable {@link ConePlacement} remains the single
 * source for its original position and footprint; this class adds only the flight, topple and roll
 * state that the fixed-step simulation owns.
 *
 * <p>First impact converts the upright cone into AIRBORNE: horizontal velocity comes from the
 * generic impulse and a positive vertical velocity produces the visible parabola. Landing turns it
 * into TOPPLED and quickly stops it. A later impact on a TOPPLED/RESTING cone starts ROLLING;
 * ground friction and damping bring it to RESTING. A reset restores the original placement.
 */
public final class ConeBody {

    /** Small prop mass, world mass units. Astra is intentionally much heavier. */
    public static final float MASS = 2.2f;
    /** Rotational inertia of the small square footprint, world mass units. */
    public static final float INERTIA = 0.16f;
    /** Restitution and friction of the cone against the car and static solids. */
    public static final ObstacleMaterial MATERIAL = new ObstacleMaterial(0.25f, 0.45f);
    /** Visual gravity for the flight parabola, world units per second squared. */
    public static final float GRAVITY = 760f;
    /** Air drag applied to horizontal flight velocity. */
    public static final float AIR_DRAG = 0.7f;
    /** Maximum horizontal speed after a first launch. */
    public static final float MAX_LAUNCH_SPEED = 330f;
    /** Maximum horizontal speed after a second impact. */
    public static final float MAX_ROLL_SPEED = 260f;
    /** Ground deceleration of a landed cone before a second hit. */
    public static final float TOPPLED_DECELERATION = 520f;
    /** Ground deceleration while rolling. */
    public static final float ROLLING_DECELERATION = 210f;
    /** Speed below which a grounded cone is considered at rest. */
    public static final float REST_SPEED = 7f;
    /** Minimum vertical launch speed, world units per second. */
    public static final float MIN_LIFT_SPEED = 140f;
    /** Maximum vertical launch speed, world units per second. */
    public static final float MAX_LIFT_SPEED = 340f;

    private final ConePlacement placement;
    private final DynamicBody body;
    private ConeState state;
    private float height;
    private float verticalVelocity;
    private float spinDegrees;
    private float spinVelocityDegrees;
    private float tiltDegrees;

    public ConeBody(ConePlacement placement) {
        this.placement = Objects.requireNonNull(placement, "placement");
        this.body = new DynamicBody(placement.id(),
                new CollisionSolver.BodyShape(ConePlacement.HALF_EXTENT,
                        ConePlacement.HALF_EXTENT),
                MATERIAL, MASS, INERTIA, placement.centerX(), placement.centerY(),
                placement.headingDegrees());
        reset();
    }

    public ConePlacement placement() {
        return placement;
    }

    public DynamicBody body() {
        return body;
    }

    public ConeState state() {
        return state;
    }

    public float x() {
        return body.x();
    }

    public float y() {
        return body.y();
    }

    public float height() {
        return height;
    }

    public float verticalVelocity() {
        return verticalVelocity;
    }

    public float headingDegrees() {
        return body.headingDegrees();
    }

    public float spinDegrees() {
        return spinDegrees;
    }

    public float spinVelocityDegrees() {
        return spinVelocityDegrees;
    }

    public float tiltDegrees() {
        return tiltDegrees;
    }

    public float speed() {
        return (float) Math.hypot(body.velocityX(), body.velocityY());
    }

    /** True while the car may collide with this cone. An airborne cone is above the car. */
    public boolean collidableWithCar() {
        return state == ConeState.UPRIGHT || state == ConeState.TOPPLED
                || state == ConeState.ROLLING || state == ConeState.RESTING;
    }

    /**
     * Applies the generic pair result to the cone state. The pair solver has already changed the
     * body velocity/position; this method only chooses the prop state and clamps the visual launch.
     * It never runs if the pair was separating, so no per-frame jitter impulse can accumulate.
     */
    public void applyCarImpulse(CollisionSolver.PairResult result) {
        Objects.requireNonNull(result, "result");
        if (!result.collided() || !result.impulseApplied()) {
            return;
        }
        if (state == ConeState.UPRIGHT) {
            launch();
        } else if (state == ConeState.TOPPLED || state == ConeState.RESTING) {
            startRolling();
        } else if (state == ConeState.ROLLING) {
            clampGroundVelocity(MAX_ROLL_SPEED);
        }
    }

    /** Advances one fixed step. Flight is integrated separately from the ground path. */
    public void advance(float dtSeconds, CollisionSolver collisions,
            List<? extends TrackObstacle> obstacles) {
        if (!Float.isFinite(dtSeconds) || dtSeconds <= 0f) {
            throw new IllegalArgumentException("dtSeconds must be positive finite");
        }
        Objects.requireNonNull(collisions, "collisions");
        Objects.requireNonNull(obstacles, "obstacles");
        spinDegrees += spinVelocityDegrees * dtSeconds;
        if (state == ConeState.AIRBORNE) {
            advanceAirborne(dtSeconds);
            return;
        }
        if (state == ConeState.UPRIGHT) {
            body.setVelocity(0f, 0f);
            return;
        }
        moveOnGround(dtSeconds, collisions, obstacles);
        applyGroundFriction(dtSeconds);
    }

    /** Restores the original placement, upright with no motion. */
    public void reset() {
        body.setPose(placement.centerX(), placement.centerY(), placement.headingDegrees());
        body.setVelocity(0f, 0f);
        body.setAngularVelocityDegrees(0f);
        state = ConeState.UPRIGHT;
        height = 0f;
        verticalVelocity = 0f;
        spinDegrees = 0f;
        spinVelocityDegrees = 0f;
        tiltDegrees = 0f;
    }

    private void launch() {
        clampGroundVelocity(MAX_LAUNCH_SPEED);
        float speed = speed();
        verticalVelocity = Math.min(MAX_LIFT_SPEED,
                Math.max(MIN_LIFT_SPEED, 130f + speed * 0.65f));
        height = 0.1f;
        spinVelocityDegrees = (body.velocityX() >= 0f ? 1f : -1f)
                * Math.min(900f, 220f + speed * 1.6f);
        state = ConeState.AIRBORNE;
        tiltDegrees = 24f;
    }

    private void startRolling() {
        clampGroundVelocity(MAX_ROLL_SPEED);
        float speed = speed();
        spinVelocityDegrees = (body.velocityX() >= 0f ? 1f : -1f)
                * Math.min(780f, 260f + speed * 1.8f);
        state = ConeState.ROLLING;
        height = 0f;
        verticalVelocity = 0f;
        tiltDegrees = 82f;
    }

    private void advanceAirborne(float dtSeconds) {
        height += verticalVelocity * dtSeconds;
        verticalVelocity -= GRAVITY * dtSeconds;
        tiltDegrees = Math.min(70f, 24f + (float) Math.abs(spinDegrees) * 0.03f);
        float damping = (float) Math.exp(-AIR_DRAG * dtSeconds);
        body.setVelocity(body.velocityX() * damping, body.velocityY() * damping);
        body.setPose(body.x() + body.velocityX() * dtSeconds,
                body.y() + body.velocityY() * dtSeconds,
                body.headingDegrees() + body.angularVelocityDegrees() * dtSeconds);
        if (height <= 0f) {
            land();
        }
    }

    private void land() {
        height = 0f;
        verticalVelocity = 0f;
        state = ConeState.TOPPLED;
        tiltDegrees = 80f;
        body.setVelocity(body.velocityX() * 0.25f, body.velocityY() * 0.25f);
        spinVelocityDegrees *= 0.35f;
        if (speed() < REST_SPEED) {
            rest();
        }
    }

    private void moveOnGround(float dtSeconds, CollisionSolver collisions,
            List<? extends TrackObstacle> obstacles) {
        body.setAngularVelocityDegrees(0f);
        if (collisions.couldHitStatics(body, obstacles, dtSeconds)) {
            collisions.resolveAgainstStatics(body, obstacles, dtSeconds);
        } else {
            body.setPose(body.x() + body.velocityX() * dtSeconds,
                    body.y() + body.velocityY() * dtSeconds, body.headingDegrees());
        }
    }

    private void applyGroundFriction(float dtSeconds) {
        float speed = speed();
        if (speed <= 0f) {
            rest();
            return;
        }
        float deceleration = state == ConeState.ROLLING
                ? ROLLING_DECELERATION : TOPPLED_DECELERATION;
        float nextSpeed = Math.max(0f, speed - deceleration * dtSeconds);
        if (nextSpeed <= REST_SPEED) {
            rest();
            return;
        }
        float scale = nextSpeed / speed;
        body.setVelocity(body.velocityX() * scale, body.velocityY() * scale);
        spinVelocityDegrees *= (float) Math.exp(-1.6f * dtSeconds);
        tiltDegrees = state == ConeState.ROLLING ? 84f : 80f;
    }

    private void rest() {
        body.setVelocity(0f, 0f);
        body.setAngularVelocityDegrees(0f);
        spinVelocityDegrees = 0f;
        state = ConeState.RESTING;
        tiltDegrees = 80f;
    }

    private void clampGroundVelocity(float maximum) {
        float speed = speed();
        if (speed > maximum) {
            float scale = maximum / speed;
            body.setVelocity(body.velocityX() * scale, body.velocityY() * scale);
        }
    }
}
