package com.davidpe.overdriverally.domain.collision;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Pure continuous collision solver for a moving oriented box against static convex obstacles.
 *
 * <p><b>Scope.</b> The solver knows only {@link TrackObstacle} and {@link BodyShape}; it has no
 * grandstand, Practice Track, screen or LibGDX knowledge. It resolves the first impact of a fixed
 * simulation step, advances the remaining time with the corrected velocity, and repeats with a
 * bounded iteration count. Obstacles are processed in id order so contacts are deterministic.
 *
 * <p><b>Continuous detection.</b> The motion is subdivided adaptively from the body's smallest
 * thickness, the obstacle's smallest thickness, the translation length and the angular sweep. A
 * binary search between the last free sample and the first overlapping sample finds the impact
 * time. This prevents translation and rotation tunnelling at maximum speed without a magic step
 * count. The conservative lower bound on a substep is half the smallest thickness.
 *
 * <p><b>Response.</b> For each contact, {@code vn = v · n} uses the normal pointing from the
 * obstacle toward the car. A velocity impulse is applied only when {@code vn < 0}, as
 * {@code v' = v - (1 + e) vn n}, with restitution {@code e in [0,1]}. Tangential speed is reduced
 * by at most {@code friction · (1 + e) · |vn|} without reversing the tangent, so grazing contact
 * keeps most of its motion and no collision adds energy. Very small normal speeds use a rest
 * threshold and no bounce. Positions are corrected by the minimum translation vector plus a small
 * skin. The legacy light-body response does not rotate heading; the rigid-vehicle
 * path returns angular velocity for the shared driving model to integrate.
 *
 * <p><b>Interpolation.</b> The returned path contains the resolved segments and their time
 * fractions. The caller can feed those segments to lap tracking instead of a false start→end chord
 * when a bounce has folded the trajectory inside one step.
 */
public final class CollisionSolver {

    /** Separation left after a positional correction, world units. */
    public static final float SKIN = 0.01f;

    /** Normal speed below which a contact is treated as resting and does not bounce. */
    public static final float REST_NORMAL_SPEED = 4f;

    private static final int MAX_ITERATIONS = 64;
    private static final int MAX_PENETRATION_PASSES = 12;
    private static final int MAX_SUBSTEPS = 64;

    /** Exact OBB overlap query for a pair's resolved fixed-step endpoints. */
    public boolean overlaps(Pose poseA, BodyShape shapeA, Pose poseB, BodyShape shapeB) {
        Objects.requireNonNull(poseA, "poseA");
        Objects.requireNonNull(shapeA, "shapeA");
        Objects.requireNonNull(poseB, "poseB");
        Objects.requireNonNull(shapeB, "shapeB");
        return obbOverlap(poseA, shapeA, poseB, shapeB) != null;
    }
    /** Read-only SAT query against static geometry; no impulse, projection or integration. */
    public boolean overlaps(Pose pose, BodyShape shape, TrackObstacle obstacle) {
        float reach = shape.circumradius();
        Aabb bounds = obstacle.bounds();
        if (pose.x() + reach < bounds.minX() || pose.x() - reach > bounds.maxX()
                || pose.y() + reach < bounds.minY() || pose.y() - reach > bounds.maxY()) return false;
        for (ConvexPolygon piece : obstacle.pieces()) {
            Aabb b = piece.bounds();
            if (pose.x() + reach < b.minX() || pose.x() - reach > b.maxX()
                    || pose.y() + reach < b.minY() || pose.y() - reach > b.maxY()) continue;
            if (satOverlap(pose, shape, piece) != null) return true;
        }
        return false;
    }

    private static final int BINARY_SEARCH_STEPS = 14;
    private static final float TIME_EPSILON = 1e-6f;
    private static final float MIN_SUBSTEP = 0.25f;

    /** Oriented box footprint; half extents in world units. */
    public record BodyShape(float halfLength, float halfWidth) {

        public BodyShape {
            if (!Float.isFinite(halfLength) || !Float.isFinite(halfWidth)
                    || halfLength <= 0f || halfWidth <= 0f) {
                throw new IllegalArgumentException("BodyShape needs finite positive half extents");
            }
        }

        /** Smallest full thickness of the box. */
        public float minimumThickness() {
            return 2f * Math.min(halfLength, halfWidth);
        }

        /** Radius of the circle that contains the box. */
        public float circumradius() {
            return (float) Math.hypot(halfLength, halfWidth);
        }
    }

    /** World pose of the moving body. The heading follows the car convention (clockwise from +Y). */
    public record Pose(float x, float y, float headingDegrees) {

        public Pose {
            if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(headingDegrees)) {
                throw new IllegalArgumentException("Pose values must be finite");
            }
        }
    }

    /** One resolved contact, with the normal pointing from the obstacle toward the car. */
    public record Contact(String obstacleId, float normalX, float normalY, float penetration,
            float timeFraction) {

        public Contact {
            if (obstacleId == null || obstacleId.isBlank()) {
                throw new IllegalArgumentException("Contact requires an obstacle id");
            }
            if (!Float.isFinite(normalX) || !Float.isFinite(normalY)
                    || !Float.isFinite(penetration) || !Float.isFinite(timeFraction)) {
                throw new IllegalArgumentException("Contact values must be finite");
            }
        }
    }

    /** A resolved path point at a fraction of the fixed step (monotonic, ending at 1). */
    public record PathPoint(float x, float y, float timeFraction) {

        public PathPoint {
            if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(timeFraction)
                    || timeFraction < 0f || timeFraction > 1f) {
                throw new IllegalArgumentException("PathPoint needs finite values in [0, 1]");
            }
        }
    }

    /** Corrected pose/velocity plus the resolved path and contacts of one fixed step. */
    public record Result(Pose pose, float velocityX, float velocityY, List<Contact> contacts,
            List<PathPoint> path, int iterations) {

        public Result {
            Objects.requireNonNull(pose, "pose");
            if (!Float.isFinite(velocityX) || !Float.isFinite(velocityY)) {
                throw new IllegalArgumentException("Result velocity must be finite");
            }
            contacts = List.copyOf(contacts);
            path = List.copyOf(path);
            if (path.size() < 2) {
                throw new IllegalArgumentException("Result path needs at least two points");
            }
        }

        public boolean collided() {
            return !contacts.isEmpty();
        }
    }

    /**
     * Result of advancing one finite-mass {@link DynamicBody} against static obstacles. The body is
     * mutated in place; this immutable view is only for callers that need to inspect the outcome.
     */
    public record DynamicStep(Pose pose, float velocityX, float velocityY,
            float angularVelocityDegrees, List<Contact> contacts) {

        public DynamicStep {
            Objects.requireNonNull(pose, "pose");
            contacts = List.copyOf(contacts);
        }

        public boolean collided() {
            return !contacts.isEmpty();
        }
    }

    /**
     * Result of a finite-mass moving OBB against one {@link DynamicBody}. The normal points from the
     * dynamic body toward the moving body. {@code impulseApplied} is false when the pair was already
     * separating; positional recovery may still have happened.
     */
    public record PairResult(Pose pose, float velocityX, float velocityY, boolean collided,
            float normalX, float normalY, float penetration, float timeFraction, float impulse,
            boolean impulseApplied) {

        public PairResult {
            Objects.requireNonNull(pose, "pose");
            if (!Float.isFinite(velocityX) || !Float.isFinite(velocityY)) {
                throw new IllegalArgumentException("PairResult velocity must be finite");
            }
        }
    }

    /** Endpoint poses after jointly removing pair and static-obstacle penetrations. */
    public record JointPositionResult(Pose poseA, Pose poseB, boolean resolved, int passes) {
        public JointPositionResult {
            Objects.requireNonNull(poseA, "poseA");
            Objects.requireNonNull(poseB, "poseB");
            if (passes < 0) throw new IllegalArgumentException("passes must be non-negative");
        }
    }

    private record Overlap(TrackObstacle obstacle, float normalX, float normalY,
            float penetration, ConvexPolygon piece) {
    }

    private record Impact(float fraction, Pose pose) {
    }

    /** Resolves one fixed step from {@code start} toward {@code candidate}. */
    public Result resolve(Pose start, Pose candidate, float velocityX, float velocityY,
            BodyShape body, List<? extends TrackObstacle> obstacles, float dtSeconds) {
        return resolveStaticMotion(start,candidate,velocityX,velocityY,body,obstacles,dtSeconds,null);
    }

    /** Physical rigid contact evidence; local coordinates use the actual oriented footprint. */
    public record RigidContactEvent(String obstacleId, float timeFraction, Pose impactPose,
            float pointX, float pointY, float localForward, float localRight,
            float normalImpulse, float yawBefore, float yawAfter,
            float velocityX, float velocityY, float deltaVelocityX, float deltaVelocityY) {}

    public record RigidStaticResult(Result motion, float yaw, boolean impulseApplied,
            List<RigidContactEvent> impacts) {
        public RigidStaticResult { impacts=List.copyOf(impacts); }
    }
    private static final class RigidStaticResponse {
        private final RigidImpact.Body body;
        private final ObstacleMaterial bodyMaterial;
        private float yaw;
        private boolean impulse;
        private final List<RigidContactEvent> impacts=new ArrayList<>();
        private RigidStaticResponse(RigidImpact.Body body, ObstacleMaterial bodyMaterial) {
            this.body=body; this.bodyMaterial=Objects.requireNonNull(bodyMaterial);
            yaw=body.velocity().yaw();
        }
        private float[] respond(float vx,float vy,Pose pose,BodyShape shape,Overlap overlap,float fraction,List<TrackObstacle> candidates) {
            float nx=overlap.normalX(),ny=overlap.normalY();
            // The common normal support feature of the particular convex obstacle piece.
            Feature carFace=support(pose,shape,nx,ny,false);
            Feature obstacleFace=support(overlap.piece().vertices().toArray(Vec2[]::new),nx,ny,true);
            // A flat rail split into convex pieces is one physical surface, not a row
            // of independent corner colliders. Join touching coplanar support intervals.
            if (carFace.maxT()-carFace.minT()>.1f)
                obstacleFace=continuousSupport(obstacleFace,carFace,overlap,candidates,nx,ny);
            Vec2 point=contactPoint(carFace,obstacleFace,nx,ny);
            float rx=point.x()-pose.x(),ry=point.y()-pose.y();
            // Soft low-speed bumper/parking contact keeps the obstacle's original response.
            // As closing speed rises the chassis contributes to elasticity and friction.
            // No new energy: the mixed restitution still lies in [0,1].
            float closing=-((vx+yaw*ry)*nx+(vy-yaw*rx)*ny);
            float blend=clamp01((closing-140f)/180f);
            blend=blend*blend*(3f-2f*blend);
            var fixedMaterial=overlap.obstacle().material();
            var effective=fixedMaterial.blendToward(bodyMaterial.mixedWith(fixedMaterial),blend);
            RigidImpact.Result r=RigidImpact.resolve(new RigidImpact.Body(new RigidImpact.Velocity(vx,vy,yaw),
                    body.inverseMass(),body.inverseInertia()),RigidImpact.Body.fixed(),nx,ny,
                    rx,ry,0,0,effective);
            if(r.impulseApplied()) {
                double h=Math.toRadians(pose.headingDegrees());
                double fx=Math.sin(h),fy=Math.cos(h),rightX=Math.cos(h),rightY=-Math.sin(h);
                impacts.add(new RigidContactEvent(overlap.obstacle().id(),fraction,pose,point.x(),point.y(),
                        (float)((rx*fx+ry*fy)/shape.halfLength()),
                        (float)((rx*rightX+ry*rightY)/shape.halfWidth()),r.normalImpulse(),yaw,r.a().yaw(),
                        r.a().x(),r.a().y(),r.a().x()-vx,r.a().y()-vy));
            }
            yaw=r.a().yaw();impulse|=r.impulseApplied();
            return new float[]{r.a().x(),r.a().y()};
        }
    }

    public RigidStaticResult resolveRigidStatics(Pose start,Pose candidate,BodyShape shape,
            RigidImpact.Body body,ObstacleMaterial bodyMaterial,List<? extends TrackObstacle> obstacles,float dt) {
        RigidStaticResponse response=new RigidStaticResponse(body,bodyMaterial);
        Result resolved=resolveStaticMotion(start,candidate,body.velocity().x(),body.velocity().y(),
                shape,obstacles,dt,response);
        return new RigidStaticResult(resolved,response.yaw,response.impulse,response.impacts);
    }

    private Result resolveStaticMotion(Pose start,Pose candidate,float velocityX,float velocityY,
            BodyShape body,List<? extends TrackObstacle> obstacles,float dtSeconds,RigidStaticResponse rigid) {
        Objects.requireNonNull(start, "start");
        Objects.requireNonNull(candidate, "candidate");
        Objects.requireNonNull(body, "body");
        Objects.requireNonNull(obstacles, "obstacles");
        if (!Float.isFinite(velocityX) || !Float.isFinite(velocityY)) {
            throw new IllegalArgumentException("Velocity must be finite");
        }
        if (!Float.isFinite(dtSeconds) || dtSeconds <= 0f) {
            throw new IllegalArgumentException("dtSeconds must be positive finite");
        }

        float reach = (float) Math.hypot(velocityX, velocityY) * dtSeconds;
        List<TrackObstacle> candidates = broadPhase(start, candidate, body, obstacles, reach);
        if (candidates.isEmpty()) {
            return unchanged(start, candidate, velocityX, velocityY);
        }

        List<Contact> contacts = new ArrayList<>();
        List<PathPoint> path = new ArrayList<>();
        path.add(new PathPoint(start.x(), start.y(), 0f));

        float x = start.x();
        float y = start.y();
        float heading = start.headingDegrees();
        float vx = velocityX;
        float vy = velocityY;
        float elapsed = 0f;
        float timeLeft = dtSeconds;
        int iterations = 0;
        boolean collided = false;

        // Recover a spawn or external reset that already overlaps a solid, without teleporting.
        for (int pass = 0; pass < MAX_PENETRATION_PASSES; pass++) {
            Overlap overlap = deepestOverlap(x, y, heading, body, candidates);
            if (overlap == null) {
                break;
            }
            collided = true;
            float push = overlap.penetration() + SKIN;
            x += overlap.normalX() * push;
            y += overlap.normalY() * push;
            float[] nextVelocity = rigid == null ? respond(vx, vy, overlap)
                    : rigid.respond(vx,vy,new Pose(x-overlap.normalX()*push,y-overlap.normalY()*push,heading),body,overlap,0f,candidates);
            vx = nextVelocity[0];
            vy = nextVelocity[1];
            contacts.add(new Contact(overlap.obstacle().id(), overlap.normalX(),
                    overlap.normalY(), overlap.penetration(), 0f));
            path.add(new PathPoint(x, y, 0f));
            iterations++;
        }

        // The pre-contact candidate already integrated its steering over the tick.
        // Once an actual impulse has occurred, only remaining time may use the new yaw.
        // Positional-only projection must not replace the angular state.
        float targetHeading = rigid!=null && rigid.impulse
                ? heading+(float)Math.toDegrees(rigid.yaw)*timeLeft : candidate.headingDegrees();
        while (timeLeft > TIME_EPSILON && iterations < MAX_ITERATIONS) {
            float speed = (float) Math.hypot(vx, vy);
            if (speed < 1e-5f && (rigid == null
                    || Math.abs(shortestArcDegrees(heading, targetHeading)) < 1e-3f)) {
                break;
            }
            Pose from = new Pose(x, y, heading);
            Pose target = new Pose(x + vx * timeLeft, y + vy * timeLeft, targetHeading);
            Impact impact = firstImpact(from, target, body, candidates);
            if (impact == null) {
                x = target.x();
                y = target.y();
                heading = target.headingDegrees();
                elapsed += timeLeft;
                timeLeft = 0f;
                break;
            }

            float travel = timeLeft * impact.fraction();
            Pose contact = impact.pose();
            x = contact.x();
            y = contact.y();
            heading = contact.headingDegrees();
            elapsed += travel;
            timeLeft -= travel;
            collided = true;
            float contactFraction = clamp01(elapsed / dtSeconds);
            path.add(new PathPoint(x, y, contactFraction));

            // Resolve every overlap at the contact pose, including a second face of a corner.
            for (int pass = 0; pass < MAX_PENETRATION_PASSES; pass++) {
                float contactHeading = rigid == null ? targetHeading : heading;
                Overlap overlap = deepestOverlap(x, y, contactHeading, body, candidates);
                if (overlap == null) {
                    break;
                }
                float push = overlap.penetration() + SKIN;
                x += overlap.normalX() * push;
                y += overlap.normalY() * push;
                float[] nextVelocity = rigid == null ? respond(vx, vy, overlap)
                        : rigid.respond(vx,vy,new Pose(x-overlap.normalX()*push,y-overlap.normalY()*push,contactHeading),body,overlap,contactFraction,candidates);
                vx = nextVelocity[0];
                vy = nextVelocity[1];
                contacts.add(new Contact(overlap.obstacle().id(), overlap.normalX(),
                        overlap.normalY(), overlap.penetration(), contactFraction));
                path.add(new PathPoint(x, y, contactFraction));
                iterations++;
            }
            if (rigid == null) {
                heading = targetHeading;
            } else {
                // Sweep the actual rotated rectangle through only the remaining time. If
                // the rear now swings into the rail it creates a second distinct contact.
                // This directly integrates angular velocity at the same clock as translation.
                targetHeading = heading+(float)Math.toDegrees(rigid.yaw)*timeLeft;
            }
        }

        if (!collided) {
            return unchanged(start, candidate, velocityX, velocityY);
        }
        float lastFraction = path.get(path.size() - 1).timeFraction();
        if (lastFraction < 1f) {
            path.add(new PathPoint(x, y, 1f));
        }
        return new Result(new Pose(x, y, rigid == null ? targetHeading : heading), vx, vy, contacts, path, iterations);
    }

    /**
     * Conservative, allocation-free broad phase for a finite-mass body against static obstacles.
     * It answers whether a detailed {@link #resolveAgainstStatics} call can possibly matter.
     */
    public boolean couldHitStatics(DynamicBody body, List<? extends TrackObstacle> obstacles,
            float dtSeconds) {
        Objects.requireNonNull(body, "body");
        Objects.requireNonNull(obstacles, "obstacles");
        requirePositiveDt(dtSeconds);
        float travel = (float) Math.hypot(body.velocityX(), body.velocityY()) * dtSeconds;
        Pose candidate = candidatePose(body, dtSeconds);
        Aabb swept = bodyBounds(body.pose(), body.shape())
                .union(bodyBounds(candidate, body.shape())).expanded(2f + travel);
        for (TrackObstacle obstacle : obstacles) {
            if (swept.intersects(Objects.requireNonNull(obstacle, "obstacle").bounds())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Advances one finite-mass {@link DynamicBody} for a fixed step against static obstacles. The
     * body is mutated in place; static obstacles keep infinite mass. Detection and response reuse
     * the same continuous SAT machinery as the car-versus-solid path, so a small body cannot tunnel
     * through a thin wall and no impulse is applied when it is already separating.
     */
    public DynamicStep resolveAgainstStatics(DynamicBody body,
            List<? extends TrackObstacle> obstacles, float dtSeconds) {
        Objects.requireNonNull(body, "body");
        Objects.requireNonNull(obstacles, "obstacles");
        requirePositiveDt(dtSeconds);

        Pose start = body.pose();
        Pose candidate = candidatePose(body, dtSeconds);
        float vx = body.velocityX();
        float vy = body.velocityY();

        List<TrackObstacle> candidates = staticCandidates(start, candidate, body.shape(),
                obstacles, dtSeconds);
        if (candidates.isEmpty()) {
            body.setPose(candidate.x(), candidate.y(), candidate.headingDegrees());
            return new DynamicStep(candidate, vx, vy, body.angularVelocityDegrees(), List.of());
        }

        float x = start.x();
        float y = start.y();
        float heading = start.headingDegrees();
        float targetHeading = candidate.headingDegrees();
        float timeLeft = dtSeconds;
        List<Contact> contacts = new ArrayList<>();
        int iterations = 0;

        for (int pass = 0; pass < MAX_PENETRATION_PASSES; pass++) {
            Overlap overlap = deepestOverlap(x, y, heading, body.shape(), candidates);
            if (overlap == null) {
                break;
            }
            float push = overlap.penetration() + SKIN;
            x += overlap.normalX() * push;
            y += overlap.normalY() * push;
            float[] nextVelocity = respond(vx, vy, overlap);
            vx = nextVelocity[0];
            vy = nextVelocity[1];
            contacts.add(new Contact(overlap.obstacle().id(), overlap.normalX(),
                    overlap.normalY(), overlap.penetration(), 0f));
            iterations++;
        }

        while (timeLeft > TIME_EPSILON && iterations < MAX_ITERATIONS) {
            float speed = (float) Math.hypot(vx, vy);
            if (speed < 1e-5f) {
                break;
            }
            Pose from = new Pose(x, y, heading);
            Pose target = new Pose(x + vx * timeLeft, y + vy * timeLeft, targetHeading);
            Impact impact = firstImpact(from, target, body.shape(), candidates);
            if (impact == null) {
                x = target.x();
                y = target.y();
                heading = target.headingDegrees();
                break;
            }
            Pose contact = impact.pose();
            x = contact.x();
            y = contact.y();
            heading = contact.headingDegrees();
            timeLeft *= 1f - impact.fraction();
            float contactFraction = clamp01(1f - timeLeft / dtSeconds);
            for (int pass = 0; pass < MAX_PENETRATION_PASSES; pass++) {
                Overlap overlap = deepestOverlap(x, y, targetHeading, body.shape(), candidates);
                if (overlap == null) {
                    break;
                }
                float push = overlap.penetration() + SKIN;
                x += overlap.normalX() * push;
                y += overlap.normalY() * push;
                float[] nextVelocity = respond(vx, vy, overlap);
                vx = nextVelocity[0];
                vy = nextVelocity[1];
                contacts.add(new Contact(overlap.obstacle().id(), overlap.normalX(),
                        overlap.normalY(), overlap.penetration(), contactFraction));
                iterations++;
            }
            heading = targetHeading;
        }

        Pose resolved = new Pose(x, y, targetHeading);
        body.setPose(resolved.x(), resolved.y(), resolved.headingDegrees());
        body.setVelocity(vx, vy);
        return new DynamicStep(resolved, vx, vy, body.angularVelocityDegrees(), contacts);
    }

    /** Allocation-free broad phase for a moving OBB against one finite-mass body. */
    public boolean couldPairCollide(Pose startA, Pose candidateA, BodyShape shapeA,
            DynamicBody bodyB, float dtSeconds) {
        Objects.requireNonNull(startA, "startA");
        Objects.requireNonNull(candidateA, "candidateA");
        Objects.requireNonNull(shapeA, "shapeA");
        Objects.requireNonNull(bodyB, "bodyB");
        requirePositiveDt(dtSeconds);
        float travelA = (float) Math.hypot(candidateA.x() - startA.x(),
                candidateA.y() - startA.y());
        float travelB = (float) Math.hypot(bodyB.velocityX(), bodyB.velocityY()) * dtSeconds;
        Aabb sweptA = bodyBounds(startA, shapeA).union(bodyBounds(candidateA, shapeA))
                .expanded(2f + travelA);
        Aabb sweptB = bodyB.bounds().expanded(2f + travelB);
        return sweptA.intersects(sweptB);
    }

    /**
     * Resolves one fixed step between a finite-mass moving OBB and one {@link DynamicBody}. The
     * impulse uses the relative masses, so a light cone is launched while the car only receives a
     * small, stable change. No impulse is applied when the pair is already separating. The dynamic
     * body is mutated; the moving body's resolved pose and velocity are returned.
     */
    public PairResult resolvePair(Pose startA, Pose candidateA, float velocityX, float velocityY,
            BodyShape shapeA, float massA, ObstacleMaterial materialA, DynamicBody bodyB,
            float dtSeconds) {
        Objects.requireNonNull(startA, "startA");
        Objects.requireNonNull(candidateA, "candidateA");
        Objects.requireNonNull(shapeA, "shapeA");
        Objects.requireNonNull(materialA, "materialA");
        Objects.requireNonNull(bodyB, "bodyB");
        requirePositiveDt(dtSeconds);
        if (!Float.isFinite(velocityX) || !Float.isFinite(velocityY)) {
            throw new IllegalArgumentException("Velocity must be finite");
        }
        if (!Float.isFinite(massA) || massA <= 0f) {
            throw new IllegalArgumentException("massA must be positive finite");
        }
        if (!couldPairCollide(startA, candidateA, shapeA, bodyB, dtSeconds)) {
            return new PairResult(candidateA, velocityX, velocityY, false,
                    0f, 0f, 0f, 1f, 0f, false);
        }

        Pose startB = bodyB.pose();
        Pose candidateB = candidatePose(bodyB, dtSeconds);
        PairImpact impact = firstPairImpact(startA, candidateA, shapeA, startB, candidateB, bodyB.shape());
        if (impact == null) {
            return new PairResult(candidateA, velocityX, velocityY, false,
                    0f, 0f, 0f, 1f, 0f, false);
        }
        ObbOverlap contact = impact.overlap();
        float impactFraction = impact.fraction();

        float nx = contact.normalX();
        float ny = contact.normalY();
        // A constrained light/centred contact is the same rigid impulse with yaw locked.
        // The general rigid-car path supplies the actual angular degrees of freedom.
        RigidImpact.Result response=RigidImpact.resolve(
                RigidImpact.Body.translational(velocityX,velocityY,1f/massA),
                RigidImpact.Body.translational(bodyB.velocityX(),bodyB.velocityY(),bodyB.inverseMass()),
                nx,ny,0,0,0,0,materialA.mixedWith(bodyB.material()));
        float vx=response.a().x(),vy=response.a().y();
        float impulse=response.normalImpulse();
        boolean impulseApplied=response.impulseApplied();
        if (impulseApplied) bodyB.setVelocity(response.b().x(),response.b().y());

        float inverseMassA = 1f / massA;
        float inverseMassB = bodyB.inverseMass();
        float inverseMassSum = inverseMassA + inverseMassB;
        float pushA = contact.penetration() * inverseMassA / inverseMassSum;
        float pushB = contact.penetration() * inverseMassB / inverseMassSum + SKIN;
        Pose contactPoseA = interpolate(startA, candidateA, impactFraction);
        Pose poseA = new Pose(contactPoseA.x() + nx * pushA,
                contactPoseA.y() + ny * pushA, candidateA.headingDegrees());
        bodyB.setPose(bodyB.x() - nx * pushB, bodyB.y() - ny * pushB,
                bodyB.headingDegrees());
        return new PairResult(poseA, vx, vy, true, nx, ny, contact.penetration(),
                impactFraction, impulse, impulseApplied);
    }

    private record PairImpact(float fraction, ObbOverlap overlap) {}

    private static PairImpact firstPairImpact(Pose startA, Pose candidateA, BodyShape shapeA,
            Pose startB, Pose candidateB, BodyShape shapeB) {
        float relativeTravel = (float) Math.hypot(
                (candidateA.x() - startA.x()) - (candidateB.x() - startB.x()),
                (candidateA.y() - startA.y()) - (candidateB.y() - startB.y()));
        float angularTravel = (float) Math.toRadians(Math.abs(shortestArcDegrees(startA.headingDegrees(), candidateA.headingDegrees()))) * shapeA.circumradius()
                + (float) Math.toRadians(Math.abs(shortestArcDegrees(startB.headingDegrees(), candidateB.headingDegrees()))) * shapeB.circumradius();
        relativeTravel = Math.max(relativeTravel, angularTravel);
        float minimumThickness = Math.min(shapeA.minimumThickness(),
                shapeB.minimumThickness());
        float substep = Math.max(MIN_SUBSTEP, minimumThickness * 0.5f);
        int steps = Math.min(MAX_SUBSTEPS,
                Math.max(1, (int) Math.ceil(relativeTravel / substep)));

        float previousFraction = 0f;
        // Resolve an overlap already present at the start before sampling later positions. A fast
        // separating body can clear a shallow overlap within one substep; skipping this initial
        // contact would leave both finite-mass bodies embedded even though broad phase found them.
        ObbOverlap contact = obbOverlap(startA, shapeA, startB, shapeB);
        float impactFraction = contact == null ? 1f : 0f;
        for (int i = 1; contact == null && i <= steps; i++) {
            float fraction = i / (float) steps;
            ObbOverlap sample = obbOverlap(interpolate(startA, candidateA, fraction), shapeA,
                    interpolate(startB, candidateB, fraction), shapeB);
            if (sample == null) {
                previousFraction = fraction;
                continue;
            }
            float low = previousFraction;
            float high = fraction;
            for (int search = 0; search < BINARY_SEARCH_STEPS; search++) {
                float middle = (low + high) * 0.5f;
                ObbOverlap middleOverlap = obbOverlap(
                        interpolate(startA, candidateA, middle), shapeA,
                        interpolate(startB, candidateB, middle), shapeB);
                if (middleOverlap != null) {
                    high = middle;
                    contact = middleOverlap;
                } else {
                    low = middle;
                }
            }
            if (contact == null) {
                contact = sample;
            }
            impactFraction = high;
            break;
        }
        return contact == null ? null : new PairImpact(impactFraction, contact);
    }

    /** Pair of rigid vehicles. Actual candidates (including previous static response) are
     * used for both sweeps. The result separates projected impact positions from impulses. */
    public record RigidPairResult(Pose impactA, Pose impactB, Pose contactA, Pose contactB, RigidImpact.Result response,
            float timeFraction, float pointX, float pointY) {}

    public RigidPairResult resolveRigidPair(Pose startA, Pose endA, RigidImpact.Body a, BodyShape shapeA,
            Pose startB, Pose endB, RigidImpact.Body b, BodyShape shapeB, ObstacleMaterial material,
            boolean endpointOnly) {
        Aabb broadA = bodyBounds(startA, shapeA).union(bodyBounds(endA, shapeA)).expanded(shapeA.circumradius());
        Aabb broadB = bodyBounds(startB, shapeB).union(bodyBounds(endB, shapeB)).expanded(shapeB.circumradius());
        if (!broadA.intersects(broadB)) return null;
        PairImpact hit;
        if (endpointOnly) {
            ObbOverlap overlap = obbOverlap(endA, shapeA, endB, shapeB);
            hit = overlap == null ? null : new PairImpact(1f, overlap);
        } else hit = firstPairImpact(startA, endA, shapeA, startB, endB, shapeB);
        if (hit == null) return null;
        float f = hit.fraction(), nx = hit.overlap().normalX(), ny = hit.overlap().normalY();
        Pose atA = interpolate(startA, endA, f), atB = interpolate(startB, endB, f);
        // SAT support features, clipped along the common tangent. Centred face-on contacts
        // get a centred lever arm; corner contact has a genuine moment around each centre.
        Vec2 point = contactPoint(atA, shapeA, atB, shapeB, nx, ny);
        RigidImpact.Result result = RigidImpact.resolve(a,b,nx,ny,
                point.x()-atA.x(),point.y()-atA.y(),point.x()-atB.x(),point.y()-atB.y(),material);
        float push = hit.overlap().penetration()+SKIN;
        float inv = a.inverseMass()+b.inverseMass();
        float pushA = push*a.inverseMass()/inv, pushB = push*b.inverseMass()/inv;
        return new RigidPairResult(atA,atB,new Pose(atA.x()+nx*pushA,atA.y()+ny*pushA,atA.headingDegrees()),
                new Pose(atB.x()-nx*pushB,atB.y()-ny*pushB,atB.headingDegrees()), result,f,point.x(),point.y());
    }

    private record Feature(float normal, float minT, float maxT) {}
    private static Feature support(Pose p, BodyShape shape, float nx, float ny, boolean maximum) {
        float a=(float)Math.toRadians(p.headingDegrees());
        float fx=(float)Math.sin(a)*shape.halfLength(), fy=(float)Math.cos(a)*shape.halfLength();
        float rx=(float)Math.cos(a)*shape.halfWidth(), ry=-(float)Math.sin(a)*shape.halfWidth();
        Vec2[] points={new Vec2(p.x()+fx+rx,p.y()+fy+ry),new Vec2(p.x()+fx-rx,p.y()+fy-ry),
                new Vec2(p.x()-fx+rx,p.y()-fy+ry),new Vec2(p.x()-fx-rx,p.y()-fy-ry)};
        return support(points,nx,ny,maximum);
    }
    private static Feature support(Vec2[] vertices,float nx,float ny,boolean maximum) {
        float edge=maximum?Float.NEGATIVE_INFINITY:Float.POSITIVE_INFINITY;
        for(Vec2 v:vertices) {
            float n=v.x()*nx+v.y()*ny;
            edge=maximum?Math.max(edge,n):Math.min(edge,n);
        }
        float low=Float.POSITIVE_INFINITY, high=Float.NEGATIVE_INFINITY;
        for(Vec2 v:vertices) {
            float n=v.x()*nx+v.y()*ny;
            if(Math.abs(n-edge)<=0.08f) {
                float t=-v.x()*ny+v.y()*nx;
                low=Math.min(low,t);high=Math.max(high,t);
            }
        }
        return new Feature(edge,low,high);
    }
    private static Feature continuousSupport(Feature face,Feature car,Overlap hit,
            List<TrackObstacle> candidates,float nx,float ny) {
        float low=face.minT(),high=face.maxT();
        boolean growing=true;
        while (growing && (low>car.minT() || high<car.maxT())) {
            growing=false;
            for (TrackObstacle obstacle:candidates) {
                if (!obstacle.material().equals(hit.obstacle().material())) continue;
                for (ConvexPolygon piece:obstacle.pieces()) {
                    Feature f=support(piece.vertices().toArray(Vec2[]::new),nx,ny,true);
                    if (Math.abs(f.normal()-face.normal())>.08f || f.maxT()<low-.08f || f.minT()>high+.08f)
                        continue;
                    float nextLow=Math.min(low,f.minT()),nextHigh=Math.max(high,f.maxT());
                    growing|=nextLow<low || nextHigh>high;
                    low=nextLow;high=nextHigh;
                }
            }
        }
        return new Feature(face.normal(),low,high);
    }

    private static Vec2 contactPoint(Pose a,BodyShape sa,Pose b,BodyShape sb,float nx,float ny) {
        return contactPoint(support(a,sa,nx,ny,false),support(b,sb,nx,ny,true),nx,ny);
    }
    private static Vec2 contactPoint(Feature a,Feature b,float nx,float ny) {
        float n=(a.normal()+b.normal())*.5f;
        float t=(Math.max(a.minT(),b.minT())+Math.min(a.maxT(),b.maxT()))*.5f;
        return new Vec2(nx*n-ny*t,ny*n+nx*t);
    }

    /**
     * Removes endpoint overlaps for two finite-mass bodies against each other and static
     * obstacles as one contact set. This is positional recovery only: impact impulses belong to
     * {@link #resolvePair} and are never repeated here. Each projected contact is rechecked after
     * all other contacts, so resolving a wall cannot silently leave the pair interpenetrating (or
     * vice versa).
     */
    public JointPositionResult resolvePairAndStaticOverlaps(Pose poseA, BodyShape shapeA,
            float massA, DynamicBody bodyB, List<? extends TrackObstacle> obstacles) {
        Objects.requireNonNull(poseA, "poseA");
        Objects.requireNonNull(shapeA, "shapeA");
        Objects.requireNonNull(bodyB, "bodyB");
        Objects.requireNonNull(obstacles, "obstacles");
        if (!Float.isFinite(massA) || massA <= 0f) {
            throw new IllegalArgumentException("massA must be positive finite");
        }
        List<TrackObstacle> ordered = new ArrayList<>(obstacles.size());
        for (TrackObstacle obstacle : obstacles) {
            ordered.add(Objects.requireNonNull(obstacle, "obstacle"));
        }
        ordered.sort(Comparator.comparing(TrackObstacle::id));

        Pose resolvedA = poseA;
        Pose resolvedB = bodyB.pose();
        float inverseMassA = 1f / massA;
        float inverseMassB = bodyB.inverseMass();
        float inverseMassSum = inverseMassA + inverseMassB;
        final int maximumPasses = MAX_PENETRATION_PASSES * 8;
        int passes = 0;
        for (; passes < maximumPasses; passes++) {
            boolean corrected = false;
            for (TrackObstacle obstacle : ordered) {
                Overlap overlapA = deepestOverlap(resolvedA.x(), resolvedA.y(),
                        resolvedA.headingDegrees(), shapeA, List.of(obstacle));
                if (overlapA != null) {
                    float push = overlapA.penetration() + SKIN;
                    resolvedA = new Pose(resolvedA.x() + overlapA.normalX() * push,
                            resolvedA.y() + overlapA.normalY() * push,
                            resolvedA.headingDegrees());
                    corrected = true;
                }
                Overlap overlapB = deepestOverlap(resolvedB.x(), resolvedB.y(),
                        resolvedB.headingDegrees(), bodyB.shape(), List.of(obstacle));
                if (overlapB != null) {
                    float push = overlapB.penetration() + SKIN;
                    resolvedB = new Pose(resolvedB.x() + overlapB.normalX() * push,
                            resolvedB.y() + overlapB.normalY() * push,
                            resolvedB.headingDegrees());
                    corrected = true;
                }
            }
            ObbOverlap pair = obbOverlap(resolvedA, shapeA, resolvedB, bodyB.shape());
            if (pair != null) {
                float push = pair.penetration() + SKIN;
                float pushA = push * inverseMassA / inverseMassSum;
                float pushB = push * inverseMassB / inverseMassSum;
                resolvedA = new Pose(resolvedA.x() + pair.normalX() * pushA,
                        resolvedA.y() + pair.normalY() * pushA, resolvedA.headingDegrees());
                resolvedB = new Pose(resolvedB.x() - pair.normalX() * pushB,
                        resolvedB.y() - pair.normalY() * pushB, resolvedB.headingDegrees());
                corrected = true;
            }
            if (!corrected) {
                bodyB.setPose(resolvedB.x(), resolvedB.y(), resolvedB.headingDegrees());
                return new JointPositionResult(resolvedA, resolvedB, true, passes);
            }
        }

        boolean resolved = !hasStaticOverlap(resolvedA, shapeA, ordered)
                && !hasStaticOverlap(resolvedB, bodyB.shape(), ordered)
                && !overlaps(resolvedA, shapeA, resolvedB, bodyB.shape());
        bodyB.setPose(resolvedB.x(), resolvedB.y(), resolvedB.headingDegrees());
        return new JointPositionResult(resolvedA, resolvedB, resolved, passes);
    }

    private static boolean hasStaticOverlap(Pose pose, BodyShape shape,
            List<TrackObstacle> obstacles) {
        List<TrackObstacle> candidates = staticCandidates(pose, pose, shape, obstacles, 0f);
        return !candidates.isEmpty() && overlapsAny(pose, shape, candidates);
    }

    private static List<TrackObstacle> staticCandidates(Pose start, Pose candidate,
            BodyShape body, List<? extends TrackObstacle> obstacles, float dtSeconds) {
        float travel = (float) Math.hypot(candidate.x() - start.x(),
                candidate.y() - start.y());
        Aabb swept = bodyBounds(start, body).union(bodyBounds(candidate, body))
                .expanded(2f + travel);
        List<TrackObstacle> candidates = new ArrayList<>();
        for (TrackObstacle obstacle : obstacles) {
            TrackObstacle validated = Objects.requireNonNull(obstacle, "obstacle");
            if (swept.intersects(validated.bounds())) {
                candidates.add(validated);
            }
        }
        candidates.sort(Comparator.comparing(TrackObstacle::id));
        return candidates;
    }

    private static Pose candidatePose(DynamicBody body, float dtSeconds) {
        return new Pose(body.x() + body.velocityX() * dtSeconds,
                body.y() + body.velocityY() * dtSeconds,
                body.headingDegrees() + body.angularVelocityDegrees() * dtSeconds);
    }

    private static void requirePositiveDt(float dtSeconds) {
        if (!Float.isFinite(dtSeconds) || dtSeconds <= 0f) {
            throw new IllegalArgumentException("dtSeconds must be positive finite");
        }
    }

    private record ObbOverlap(float normalX, float normalY, float penetration) {
    }

    /** SAT between two oriented boxes; normal points from box B toward box A. */
    private static ObbOverlap obbOverlap(Pose poseA, BodyShape shapeA, Pose poseB,
            BodyShape shapeB) {
        float aRadians = (float) Math.toRadians(poseA.headingDegrees());
        float bRadians = (float) Math.toRadians(poseB.headingDegrees());
        float[] axes = {
            (float) Math.sin(aRadians), (float) Math.cos(aRadians),
            (float) Math.cos(aRadians), (float) -Math.sin(aRadians),
            (float) Math.sin(bRadians), (float) Math.cos(bRadians),
            (float) Math.cos(bRadians), (float) -Math.sin(bRadians),
        };
        float minimum = Float.MAX_VALUE;
        float normalX = 0f;
        float normalY = 0f;
        for (int axis = 0; axis < axes.length; axis += 2) {
            float axisX = axes[axis];
            float axisY = axes[axis + 1];
            float radiusA = projectedRadius(shapeA, aRadians, axisX, axisY);
            float radiusB = projectedRadius(shapeB, bRadians, axisX, axisY);
            float centreDelta = (poseA.x() - poseB.x()) * axisX
                    + (poseA.y() - poseB.y()) * axisY;
            float overlap = radiusA + radiusB - Math.abs(centreDelta);
            if (overlap < 0f) {
                return null;
            }
            if (overlap < minimum) {
                minimum = overlap;
                float sign = centreDelta >= 0f ? 1f : -1f;
                normalX = axisX * sign;
                normalY = axisY * sign;
            }
        }
        return new ObbOverlap(normalX, normalY, minimum);
    }

    private static float projectedRadius(BodyShape shape, float radians, float axisX,
            float axisY) {
        float forwardX = (float) Math.sin(radians);
        float forwardY = (float) Math.cos(radians);
        float rightX = (float) Math.cos(radians);
        float rightY = (float) -Math.sin(radians);
        return shape.halfLength() * Math.abs(forwardX * axisX + forwardY * axisY)
                + shape.halfWidth() * Math.abs(rightX * axisX + rightY * axisY);
    }

    private static Result unchanged(Pose start, Pose candidate, float vx, float vy) {
        return new Result(candidate, vx, vy, List.of(),
                List.of(new PathPoint(start.x(), start.y(), 0f),
                        new PathPoint(candidate.x(), candidate.y(), 1f)), 0);
    }

    private static List<TrackObstacle> broadPhase(Pose start, Pose candidate, BodyShape body,
            List<? extends TrackObstacle> obstacles, float travel) {
        // A bounce may redirect the remaining motion sideways. Because the response never adds
        // energy, every post-impact point stays within the step travel distance of the start; the
        // expanded box covers that circle so a second obstacle is not missed.
        Aabb swept = bodyBounds(start, body).union(bodyBounds(candidate, body))
                .expanded(2f + travel);
        List<TrackObstacle> candidates = new ArrayList<>();
        for (TrackObstacle obstacle : obstacles) {
            TrackObstacle validated = Objects.requireNonNull(obstacle, "obstacle");
            if (swept.intersects(validated.bounds())) {
                candidates.add(validated);
            }
        }
        candidates.sort(Comparator.comparing(TrackObstacle::id));
        return candidates;
    }

    private static Aabb bodyBounds(Pose pose, BodyShape body) {
        float radians = (float) Math.toRadians(pose.headingDegrees());
        float forwardX = (float) Math.sin(radians);
        float forwardY = (float) Math.cos(radians);
        float rightX = (float) Math.cos(radians);
        float rightY = (float) -Math.sin(radians);
        float extentX = body.halfLength() * Math.abs(forwardX)
                + body.halfWidth() * Math.abs(rightX);
        float extentY = body.halfLength() * Math.abs(forwardY)
                + body.halfWidth() * Math.abs(rightY);
        return new Aabb(pose.x() - extentX, pose.y() - extentY,
                pose.x() + extentX, pose.y() + extentY);
    }

    private static Impact firstImpact(Pose start, Pose target, BodyShape body,
            List<TrackObstacle> obstacles) {
        float translation = (float) Math.hypot(target.x() - start.x(), target.y() - start.y());
        float angularDegrees = Math.abs(shortestArcDegrees(start.headingDegrees(),
                target.headingDegrees()));
        float angularTravel = (float) Math.toRadians(angularDegrees) * body.circumradius();
        float minimumThickness = body.minimumThickness();
        for (TrackObstacle obstacle : obstacles) {
            minimumThickness = Math.min(minimumThickness, obstacle.minimumThickness());
        }
        float substepLimit = Math.max(MIN_SUBSTEP, minimumThickness * 0.5f);
        int steps = Math.max(1, (int) Math.ceil(Math.max(translation, angularTravel) / substepLimit));
        steps = Math.min(steps, MAX_SUBSTEPS);

        float previousFraction = 0f;
        for (int i = 1; i <= steps; i++) {
            float fraction = i / (float) steps;
            Pose sample = interpolate(start, target, fraction);
            if (!overlapsAny(sample, body, obstacles)) {
                previousFraction = fraction;
                continue;
            }
            float low = previousFraction;
            float high = fraction;
            for (int search = 0; search < BINARY_SEARCH_STEPS; search++) {
                float middle = (low + high) * 0.5f;
                if (overlapsAny(interpolate(start, target, middle), body, obstacles)) {
                    high = middle;
                } else {
                    low = middle;
                }
            }
            return new Impact(high, interpolate(start, target, high));
        }
        return null;
    }

    private static boolean overlapsAny(Pose pose, BodyShape body, List<TrackObstacle> obstacles) {
        for (TrackObstacle obstacle : obstacles) {
            for (ConvexPolygon piece : obstacle.pieces()) {
                if (satOverlap(pose, body, piece) != null) {
                    return true;
                }
            }
        }
        return false;
    }

    private static Overlap deepestOverlap(float x, float y, float heading, BodyShape body,
            List<TrackObstacle> obstacles) {
        Pose pose = new Pose(x, y, heading);
        Overlap deepest = null;
        for (TrackObstacle obstacle : obstacles) {
            for (ConvexPolygon piece : obstacle.pieces()) {
                Overlap overlap = satOverlap(pose, body, piece);
                if (overlap == null) {
                    continue;
                }
                Overlap withObstacle = new Overlap(obstacle, overlap.normalX(), overlap.normalY(),
                        overlap.penetration(),piece);
                if (deepest == null || withObstacle.penetration() > deepest.penetration()) {
                    deepest = withObstacle;
                }
            }
        }
        return deepest;
    }

    /**
     * Separating-axis test for an oriented box (car) against one convex piece. Returns the minimum
     * translation that pushes the car out, with the normal pointing from the obstacle to the car.
     */
    private static Overlap satOverlap(Pose pose, BodyShape body, ConvexPolygon piece) {
        float radians = (float) Math.toRadians(pose.headingDegrees());
        float forwardX = (float) Math.sin(radians);
        float forwardY = (float) Math.cos(radians);
        float rightX = (float) Math.cos(radians);
        float rightY = (float) -Math.sin(radians);
        float centreProjection;
        float radius;
        float minimum = Float.MAX_VALUE;
        float minimumNormalX = 0f;
        float minimumNormalY = 0f;

        // Test the two box axes first.
        for (int axisIndex = 0; axisIndex < 2; axisIndex++) {
            float axisX = axisIndex == 0 ? forwardX : rightX;
            float axisY = axisIndex == 0 ? forwardY : rightY;
            centreProjection = pose.x() * axisX + pose.y() * axisY;
            radius = body.halfLength() * Math.abs(forwardX * axisX + forwardY * axisY)
                    + body.halfWidth() * Math.abs(rightX * axisX + rightY * axisY);
            float overlap = axisOverlap(centreProjection, radius, piece, axisX, axisY);
            if (overlap < 0f) {
                return null;
            }
            if (overlap < minimum) {
                minimum = overlap;
                float[] normal = pushNormal(centreProjection, radius, piece, axisX, axisY);
                minimumNormalX = normal[0];
                minimumNormalY = normal[1];
            }
        }

        // Then every polygon edge axis.
        for (int edge = 0; edge < piece.vertexCount(); edge++) {
            Vec2 axis = piece.axis(edge);
            float axisX = axis.x();
            float axisY = axis.y();
            centreProjection = pose.x() * axisX + pose.y() * axisY;
            radius = body.halfLength() * Math.abs(forwardX * axisX + forwardY * axisY)
                    + body.halfWidth() * Math.abs(rightX * axisX + rightY * axisY);
            float overlap = axisOverlap(centreProjection, radius, piece, axisX, axisY);
            if (overlap < 0f) {
                return null;
            }
            if (overlap < minimum) {
                minimum = overlap;
                float[] normal = pushNormal(centreProjection, radius, piece, axisX, axisY);
                minimumNormalX = normal[0];
                minimumNormalY = normal[1];
            }
        }
        return new Overlap(null, minimumNormalX, minimumNormalY, minimum,piece);
    }

    /** Minimum push distance along {@code axis} to separate the box interval from the polygon. */
    private static float axisOverlap(float centreProjection, float radius, ConvexPolygon piece,
            float axisX, float axisY) {
        float bodyMin = centreProjection - radius;
        float bodyMax = centreProjection + radius;
        float pieceMin = Float.MAX_VALUE;
        float pieceMax = -Float.MAX_VALUE;
        for (int vertex = 0; vertex < piece.vertexCount(); vertex++) {
            float projection = piece.x(vertex) * axisX + piece.y(vertex) * axisY;
            pieceMin = Math.min(pieceMin, projection);
            pieceMax = Math.max(pieceMax, projection);
        }
        float pushPositive = pieceMax - bodyMin;
        float pushNegative = bodyMax - pieceMin;
        if (pushPositive < 0f || pushNegative < 0f) {
            return -1f;
        }
        return Math.min(pushPositive, pushNegative);
    }

    /** Unit normal that pushes the car out along {@code axis}. */
    private static float[] pushNormal(float centreProjection, float radius, ConvexPolygon piece,
            float axisX, float axisY) {
        float bodyMin = centreProjection - radius;
        float bodyMax = centreProjection + radius;
        float pieceMin = Float.MAX_VALUE;
        float pieceMax = -Float.MAX_VALUE;
        for (int vertex = 0; vertex < piece.vertexCount(); vertex++) {
            float projection = piece.x(vertex) * axisX + piece.y(vertex) * axisY;
            pieceMin = Math.min(pieceMin, projection);
            pieceMax = Math.max(pieceMax, projection);
        }
        float pushPositive = pieceMax - bodyMin;
        float pushNegative = bodyMax - pieceMin;
        // Moving the body toward +axis resolves the pair when pushPositive is smaller.
        float sign = pushPositive < pushNegative ? 1f : -1f;
        return new float[] {axisX * sign, axisY * sign};
    }

    private static float[] respond(float vx, float vy, Overlap overlap) {
        // Legacy linear-only/ground-prop route is a constrained rigid contact, not a
        // different physical impulse equation. Infinite mass obstacle and locked yaw
        // give precisely the linear special case of the common solver.
        var response=RigidImpact.resolve(RigidImpact.Body.translational(vx,vy,1),
                RigidImpact.Body.fixed(),overlap.normalX(),overlap.normalY(),
                0,0,0,0,overlap.obstacle().material());
        return new float[]{response.a().x(),response.a().y()};
    }

    private static Pose interpolate(Pose start, Pose target, float fraction) {
        float x = start.x() + (target.x() - start.x()) * fraction;
        float y = start.y() + (target.y() - start.y()) * fraction;
        float heading = normalizeDegrees(start.headingDegrees()
                + shortestArcDegrees(start.headingDegrees(), target.headingDegrees()) * fraction);
        return new Pose(x, y, heading);
    }

    private static float clamp01(float value) {
        return Math.max(0f, Math.min(1f, value));
    }

    private static float shortestArcDegrees(float from, float to) {
        float delta = (to - from) % 360f;
        if (delta > 180f) {
            delta -= 360f;
        }
        if (delta <= -180f) {
            delta += 360f;
        }
        return delta;
    }

    private static float normalizeDegrees(float degrees) {
        float value = degrees % 360f;
        return value < 0f ? value + 360f : value;
    }
}
