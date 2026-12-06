package com.davidpe.overdriverally.domain.collision;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.track.CurvedGrandstand;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * OVE-95: meaningful generic collision cases. The solver is pure, so every scenario runs without a
 * window or GL context.
 */
class CollisionSolverTest {

    private static final float H = 1f / 120f;
    private static final CollisionSolver SOLVER = new CollisionSolver();
    private static final CollisionSolver.BodyShape CAR =
            new CollisionSolver.BodyShape(32f, 17f);
    private static final ObstacleMaterial BOUNCE = new ObstacleMaterial(0.5f, 0f);
    private static final ObstacleMaterial GRIP = new ObstacleMaterial(0.2f, 0.3f);

    /** Vertical wall: face at x = 30, spans y in [-100, 100]. */
    private static final StaticObstacle WALL = StaticObstacle.rectangle(
            "wall", BOUNCE, 40f, 0f, 0f, 200f, 20f);

    @Test
    void freeMotionReturnsTheCandidateExactly() {
        CollisionSolver.Result result = SOLVER.resolve(
                new CollisionSolver.Pose(-200f, 0f, 90f),
                new CollisionSolver.Pose(-100f, 0f, 90f),
                900f, 0f, CAR, List.of(WALL), H);
        assertFalse(result.collided());
        assertEquals(-100f, result.pose().x(), 0f);
        assertEquals(0f, result.pose().y(), 0f);
        assertEquals(900f, result.velocityX(), 0f);
        assertEquals(0, result.iterations());
        assertEquals(1f, result.path().get(result.path().size() - 1).timeFraction(), 1e-6f);
    }

    @Test
    void frontalImpactStopsOutsideTheSolidAndLosesEnergy() {
        CollisionSolver.Result result = SOLVER.resolve(
                new CollisionSolver.Pose(-50f, 0f, 90f),
                new CollisionSolver.Pose(130f, 0f, 90f),
                900f, 0f, CAR, List.of(WALL), 0.2f);

        assertTrue(result.collided());
        assertTrue(result.pose().x() <= -2f, "the car never crosses the wall face at x=30");
        assertTrue(result.velocityX() < 0f, "the normal component is reversed");
        assertTrue(Math.abs(result.velocityX()) <= 900f, "restitution never adds energy");
        assertTrue(result.contacts().get(0).normalX() < -0.99f,
                "normal points from the obstacle toward the car");
        assertEquals(1f, result.path().get(result.path().size() - 1).timeFraction(), 1e-6f);
    }

    @Test
    void obliqueImpactReflectsTheNormalAndKeepsTangentialMotion() {
        CollisionSolver.Result result = SOLVER.resolve(
                new CollisionSolver.Pose(-100f, -100f, 45f),
                new CollisionSolver.Pose(35f, 35f, 45f),
                900f, 900f, CAR, List.of(WALL), 0.15f);

        assertTrue(result.collided());
        assertTrue(result.velocityX() < 0f, "normal X is reversed");
        assertTrue(result.velocityY() > 0f, "tangential Y survives the bounce");
        assertTrue(Math.hypot(result.velocityX(), result.velocityY()) <= 1272.8f,
                "no energy gain over the incoming diagonal speed");
    }

    @Test
    void parallelContactDoesNotApplyANormalImpulse() {
        // Exactly touching the wall face and sliding north along it.
        CollisionSolver.Result result = SOLVER.resolve(
                new CollisionSolver.Pose(-2f, -100f, 90f),
                new CollisionSolver.Pose(-2f, 20f, 90f),
                0f, 900f, CAR, List.of(WALL), 1f / 60f);
        assertEquals(0f, result.velocityX(), 1e-3f);
        assertEquals(900f, result.velocityY(), 1e-3f, "tangent motion is preserved");
    }

    @Test
    void separatingContactNeverGetsAnImpulse() {
        CollisionSolver.Result result = SOLVER.resolve(
                new CollisionSolver.Pose(-2f, 0f, 90f),
                new CollisionSolver.Pose(-12f, 0f, 90f),
                -100f, 0f, CAR, List.of(WALL), H);
        assertEquals(-100f, result.velocityX(), 0f);
        assertEquals(0f, result.velocityY(), 0f);
    }

    @Test
    void cornerRecoversFromTwoFacesWithoutEndingInside() {
        StaticObstacle vertical = StaticObstacle.rectangle(
                "vertical", GRIP, 40f, 0f, 0f, 400f, 20f);
        StaticObstacle horizontal = StaticObstacle.rectangle(
                "horizontal", GRIP, 0f, 40f, 90f, 400f, 20f);
        CollisionSolver.Result result = SOLVER.resolve(
                new CollisionSolver.Pose(20f, 10f, 0f),
                new CollisionSolver.Pose(20f, 10f, 0f),
                0f, 0f, CAR, List.of(vertical, horizontal), H);

        assertTrue(result.contacts().size() >= 2, "both faces contribute a contact");
        assertTrue(result.pose().x() + 17f <= 30.02f, "outside the vertical face");
        assertTrue(result.pose().y() + 32f <= 30.02f, "outside the horizontal face");
    }

    @Test
    void reverseMotionIntoAWallStillUsesTheSameNormalResponse() {
        // Heading west but moving east: reverse gear must not bypass the solid.
        CollisionSolver.Result result = SOLVER.resolve(
                new CollisionSolver.Pose(-10f, 0f, 270f),
                new CollisionSolver.Pose(170f, 0f, 270f),
                900f, 0f, CAR, List.of(WALL), 0.2f);
        assertTrue(result.collided());
        assertTrue(result.pose().x() <= -2f, "reverse motion also stops outside the wall");
        assertTrue(result.velocityX() < 0f, "reverse impact reflects the normal component");
    }

    @Test
    void maximumSpeedDoesNotTunnelThroughAThinWall() {
        StaticObstacle thin = StaticObstacle.rectangle(
                "thin", BOUNCE, 5f, 0f, 0f, 300f, 1f);
        // 200 km/h arcade speed, one 60 Hz render frame: 15.15 world units of travel.
        CollisionSolver.Result result = SOLVER.resolve(
                new CollisionSolver.Pose(-40f, 0f, 90f),
                new CollisionSolver.Pose(-24.85f, 0f, 90f),
                909f, 0f, CAR, List.of(thin), 1f / 60f);

        assertTrue(result.collided(), "the thin wall was detected");
        assertTrue(result.pose().x() <= -27.4f,
                "the car stops before its front reaches the wall at x=4.5");
        assertTrue(result.velocityX() < 0f);
    }

    @Test
    void hollowCurveInteriorIsFreeAndTheOuterBandIsSolid() {
        CurvedGrandstand curve = new CurvedGrandstand(
                "curve", GRIP, 0f, 0f, 0f, 500f, 600f, 0f, 90f, 4, 3, 50f);

        CollisionSolver.Result inside = SOLVER.resolve(
                new CollisionSolver.Pose(100f, 0f, 90f),
                new CollisionSolver.Pose(300f, 0f, 90f),
                1000f, 0f, CAR, List.of(curve), 0.2f);
        assertFalse(inside.collided(), "the annular hole is not a filled disc");

        CollisionSolver.Result outside = SOLVER.resolve(
                new CollisionSolver.Pose(400f, 0f, 90f),
                new CollisionSolver.Pose(700f, 0f, 90f),
                1500f, 0f, CAR, List.of(curve), 0.2f);
        assertTrue(outside.collided(), "the outer annular band is solid");
        assertTrue(outside.pose().x() + 32f <= 500.02f,
                "the car is pushed back out of the inner radius");
    }

    @Test
    void anInitiallyOverlappingSpawnIsRecoveredWithoutNaN() {
        CollisionSolver.Result result = SOLVER.resolve(
                new CollisionSolver.Pose(40f, 0f, 90f),
                new CollisionSolver.Pose(40f, 0f, 90f),
                0f, 0f, CAR, List.of(WALL), H);

        assertTrue(result.collided());
        assertTrue(Float.isFinite(result.pose().x()) && Float.isFinite(result.pose().y()));
        assertTrue(result.pose().x() <= -2f, "pushed out of the wall, not left inside");
    }

    @Test
    void persistentContactRemainsStableAndBounded() {
        CollisionSolver.Pose pose = new CollisionSolver.Pose(-2f, 0f, 90f);
        boolean collided = false;
        for (int step = 0; step < 600; step++) {
            CollisionSolver.Result result = SOLVER.resolve(pose,
                    new CollisionSolver.Pose(pose.x() + 900f * H, pose.y(), pose.headingDegrees()),
                    900f, 0f, CAR, List.of(WALL), H);
            collided |= result.collided();
            pose = result.pose();
            assertTrue(Float.isFinite(pose.x()) && Float.isFinite(pose.y()));
            assertTrue(pose.x() <= -2f, "never penetrates the wall under sustained push");
        }
        assertTrue(collided, "the sustained contact was exercised");
    }

    @Test
    void sameInputsProduceTheSameResolution() {
        CollisionSolver.Pose start = new CollisionSolver.Pose(-100f, 0f, 90f);
        CollisionSolver.Pose candidate = new CollisionSolver.Pose(0f, 0f, 90f);
        CollisionSolver.Result first = SOLVER.resolve(start, candidate, 900f, 0f, CAR,
                List.of(WALL), 0.1f);
        CollisionSolver.Result second = SOLVER.resolve(start, candidate, 900f, 0f, CAR,
                List.of(WALL), 0.1f);
        assertEquals(first.pose(), second.pose());
        assertEquals(first.velocityX(), second.velocityX(), 0f);
        assertEquals(first.path(), second.path());
    }
}
