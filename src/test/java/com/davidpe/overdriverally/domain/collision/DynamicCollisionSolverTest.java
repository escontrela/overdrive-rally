package com.davidpe.overdriverally.domain.collision;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * OVE-105: finite-mass bodies share the generic broad/narrow phase and response. Static obstacles
 * keep infinite mass and exactly the tested behaviour of OVE-95.
 */
class DynamicCollisionSolverTest {

    private static final float H = 1f / 120f;
    private static final CollisionSolver SOLVER = new CollisionSolver();
    private static final CollisionSolver.BodyShape CAR = new CollisionSolver.BodyShape(32f, 17f);
    private static final CollisionSolver.BodyShape CONE =
            new CollisionSolver.BodyShape(6.5f, 6.5f);
    private static final ObstacleMaterial CONE_MATERIAL = new ObstacleMaterial(0.25f, 0.45f);
    private static final ObstacleMaterial CAR_MATERIAL = new ObstacleMaterial(0f, 0.1f);
    private static final ObstacleMaterial WALL_MATERIAL = new ObstacleMaterial(0.2f, 0.4f);

    @Test
    void finiteMassesMoveTheLightConeMuchMoreThanTheCar() {
        DynamicBody cone = new DynamicBody("cone", CONE, CONE_MATERIAL, 2.2f, 0.16f,
                0f, 0f, 90f);
        CollisionSolver.PairResult result = SOLVER.resolvePair(
                new CollisionSolver.Pose(-80f, 0f, 90f),
                new CollisionSolver.Pose(-20f, 0f, 90f),
                600f, 0f, CAR, 1_150f, CAR_MATERIAL, cone, H);

        assertTrue(result.collided());
        assertTrue(result.impulseApplied());
        assertTrue(cone.velocityX() > 200f, "the cone receives most of the momentum change");
        assertTrue(result.velocityX() < 600f, "the car loses a small amount of speed");
        assertTrue(600f - result.velocityX() < 25f, "the car barely slows down");
        assertTrue(cone.velocityX() > (600f - result.velocityX()) * 20f,
                "the mass ratio clearly favours the cone");
        assertTrue(result.normalX() < -0.9f, "normal points from the cone toward the car");
    }

    @Test
    void alreadySeparatingPairGetsNoImpulse() {
        DynamicBody cone = new DynamicBody("cone", CONE, CONE_MATERIAL, 2.2f, 0.16f,
                0f, 0f, 90f);
        cone.setVelocity(500f, 0f);
        CollisionSolver.PairResult result = SOLVER.resolvePair(
                new CollisionSolver.Pose(-20f, 0f, 90f),
                new CollisionSolver.Pose(-10f, 0f, 90f),
                200f, 0f, CAR, 1_150f, CAR_MATERIAL, cone, H);

        assertTrue(result.collided(), "the overlapping pair is still reported");
        assertFalse(result.impulseApplied(), "no impulse is added while separating");
        assertEquals(500f, cone.velocityX(), 1e-3f);
        assertEquals(200f, result.velocityX(), 1e-3f);
    }

    @Test
    void obliquePairKeepsTangentialMotionAndNeverAddsEnergy() {
        DynamicBody cone = new DynamicBody("cone", CONE, CONE_MATERIAL, 2.2f, 0.16f,
                0f, 0f, 45f);
        float beforeEnergy = 0.5f * 1_150f * (500f * 500f + 500f * 500f);
        CollisionSolver.PairResult result = SOLVER.resolvePair(
                new CollisionSolver.Pose(-60f, -60f, 45f),
                new CollisionSolver.Pose(-10f, -10f, 45f),
                500f, 500f, CAR, 1_150f, CAR_MATERIAL, cone, H);
        float afterEnergy = 0.5f * 1_150f * (result.velocityX() * result.velocityX()
                + result.velocityY() * result.velocityY())
                + 0.5f * 2.2f * (cone.velocityX() * cone.velocityX()
                + cone.velocityY() * cone.velocityY());

        assertTrue(result.collided());
        assertTrue(result.impulseApplied());
        assertTrue(cone.velocityY() > 0f, "tangential motion survives");
        assertTrue(afterEnergy <= beforeEnergy + 1e-3f, "no energy is created in the pair");
        assertTrue(result.velocityX() < 500f || result.velocityY() < 500f,
                "the car reacts to the normal impulse");
    }

    @Test
    void lightBodyDoesNotTunnelThroughAThinStaticWallAtTwoHundredKilometresPerHour() {
        StaticObstacle wall = StaticObstacle.rectangle(
                "thin-wall", WALL_MATERIAL, 5f, 0f, 0f, 300f, 1f);
        DynamicBody cone = new DynamicBody("cone", CONE, CONE_MATERIAL, 2.2f, 0.16f,
                -10f, 0f, 90f);
        cone.setVelocity(909f, 0f);

        CollisionSolver.DynamicStep step = SOLVER.resolveAgainstStatics(cone,
                List.of(wall), 1f / 60f);

        assertTrue(step.collided(), "the wall was detected");
        assertTrue(cone.x() + CONE.halfLength() <= 4.51f,
                "the body stops before the thin wall at maximum arcade speed");
        assertTrue(cone.velocityX() < 0f, "the normal velocity is reversed");
        assertTrue(Float.isFinite(cone.x()) && Float.isFinite(cone.y()));
    }

    @Test
    void staticContactUsesInfiniteMassAndNeverMovesTheObstacle() {
        StaticObstacle wall = StaticObstacle.rectangle(
                "wall", WALL_MATERIAL, 40f, 0f, 0f, 200f, 20f);
        Aabb before = wall.bounds();
        DynamicBody cone = new DynamicBody("cone", CONE, CONE_MATERIAL, 2.2f, 0.16f,
                -20f, 0f, 90f);
        cone.setVelocity(400f, 100f);

        SOLVER.resolveAgainstStatics(cone, List.of(wall), 0.2f);

        assertEquals(before, wall.bounds(), "the static obstacle remains unchanged");
        assertTrue(cone.x() + CONE.halfLength() <= 30.02f, "the body stays outside the face");
        assertTrue(Float.isFinite(cone.velocityX()) && Float.isFinite(cone.velocityY()));
    }

    @Test
    void coneImpactCostsTheCarFarLessSpeedThanAGrandstandImpact() {
        StaticObstacle grandstand = StaticObstacle.rectangle(
                "grandstand", WALL_MATERIAL, 40f, 0f, 0f, 200f, 20f);
        CollisionSolver.Result solid = SOLVER.resolve(
                new CollisionSolver.Pose(-50f, 0f, 90f),
                new CollisionSolver.Pose(130f, 0f, 90f),
                900f, 0f, CAR, List.of(grandstand), 0.2f);
        float solidSpeed = (float) Math.hypot(solid.velocityX(), solid.velocityY());

        DynamicBody cone = new DynamicBody("cone", CONE, CONE_MATERIAL, 2.2f, 0.16f,
                0f, 0f, 90f);
        CollisionSolver.PairResult pair = SOLVER.resolvePair(
                new CollisionSolver.Pose(-80f, 0f, 90f),
                new CollisionSolver.Pose(-20f, 0f, 90f),
                900f, 0f, CAR, 1_150f, CAR_MATERIAL, cone, H);
        float coneSpeed = (float) Math.hypot(pair.velocityX(), pair.velocityY());

        assertTrue(solidSpeed < 900f * 0.5f, "a grandstand impact removes most speed");
        assertTrue(coneSpeed > 900f * 0.95f, "a cone impact keeps almost all speed");
        assertTrue(coneSpeed > solidSpeed * 2f, "the cone response is clearly lighter");
    }

    @Test
    void sameFiniteMassInputsProduceTheSameResult() {
        CollisionSolver.Pose start = new CollisionSolver.Pose(-80f, 0f, 90f);
        CollisionSolver.Pose candidate = new CollisionSolver.Pose(-20f, 0f, 90f);
        DynamicBody firstCone = new DynamicBody("cone", CONE, CONE_MATERIAL, 2.2f, 0.16f,
                0f, 0f, 90f);
        DynamicBody secondCone = new DynamicBody("cone", CONE, CONE_MATERIAL, 2.2f, 0.16f,
                0f, 0f, 90f);

        CollisionSolver.PairResult first = SOLVER.resolvePair(start, candidate, 600f, 0f,
                CAR, 1_150f, CAR_MATERIAL, firstCone, H);
        CollisionSolver.PairResult second = SOLVER.resolvePair(start, candidate, 600f, 0f,
                CAR, 1_150f, CAR_MATERIAL, secondCone, H);

        assertEquals(first, second);
        assertEquals(firstCone.velocityX(), secondCone.velocityX(), 0f);
    }
}
