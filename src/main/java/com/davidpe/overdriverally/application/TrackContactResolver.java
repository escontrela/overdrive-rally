package com.davidpe.overdriverally.application;

import com.davidpe.overdriverally.domain.collision.CollisionSolver;
import com.davidpe.overdriverally.domain.collision.DynamicBody;
import com.davidpe.overdriverally.domain.collision.ObstacleMaterial;
import com.davidpe.overdriverally.domain.collision.TrackObstacle;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.AstraSpriteLayout;
import com.davidpe.overdriverally.domain.player.SurfaceSampler;
import com.davidpe.overdriverally.domain.track.ConeBody;
import java.util.ArrayList;
import java.util.List;

/** Shared vehicle contact pipeline. It owns solver state and returns each participant's
 * authoritative fixed-step trajectory to the caller; it does not know pilots or timers. */
final class TrackContactResolver {
  /**
   * Physical footprint of the visible Astra sprite, not the transparent PNG cell: the straight
   * pose is 33.9 × 64 world units (see {@link AstraSpriteLayout}). A half-unit tolerance covers
   * anti-aliased edges without making a circle or a point collider.
   */
  private static final CollisionSolver.BodyShape ASTRA_FOOTPRINT = astraFootprint();

  /**
   * Effective car mass for the finite-mass impulse against a cone. It is intentionally much
   * larger than {@link ConeBody#MASS}, so the cone absorbs almost all of the momentum change while
   * Astra keeps its speed; grandstands remain infinite-mass static obstacles.
   */
  private static final float ASTRA_MASS = 1_150f;
  /** Low restitution, moderate tangential scrub for the car side of a cone contact. */
  private static final ObstacleMaterial ASTRA_CONE_MATERIAL = new ObstacleMaterial(0f, 0.1f);
  /** Equal-mass, low-restitution car contact; both vehicles receive the solver impulse. */
  private static final ObstacleMaterial ASTRA_RIVAL_MATERIAL = new ObstacleMaterial(0.04f, 0.28f);

  record PairContact(boolean contacted, boolean impulse) {
    private static final PairContact NONE = new PairContact(false, false);
  }
  private final CollisionSolver collisions = new CollisionSolver();
  private final DynamicBody bodyB = new DynamicBody("participant", ASTRA_FOOTPRINT,
      ASTRA_RIVAL_MATERIAL, ASTRA_MASS, 750_000f, 0f, 0f, 0f);
  private final List<TrackObstacle> obstacles;
  private final List<ConeBody> cones;

  TrackContactResolver(List<TrackObstacle> obstacles, List<ConeBody> cones) {
    this.obstacles = obstacles;
    this.cones = cones;
  }

  PairContact resolvePair(Motion a, Motion b, float dt) {
    var candidate = b.car.snapshot();
    bodyB.setPose(b.before.x(), b.before.y(), b.before.headingDegrees());
    bodyB.setVelocity(candidate.velocityX(), candidate.velocityY());
    var start = pose(a.before);
    var end = pose(a.car.snapshot());
    if (!collisions.couldPairCollide(start, end, ASTRA_FOOTPRINT, bodyB, dt)) return PairContact.NONE;
    var contact = collisions.resolvePair(start, end, a.car.velocityX(), a.car.velocityY(),
        ASTRA_FOOTPRINT, ASTRA_MASS, ASTRA_RIVAL_MATERIAL, bodyB, dt);
    if (!contact.collided()) return PairContact.NONE;
    float fraction = Math.max(0f, Math.min(1f, contact.timeFraction()));
    float remaining = dt * (1f - fraction);
    float bx = bodyB.x() + candidate.velocityX() * dt * fraction;
    float by = bodyB.y() + candidate.velocityY() * dt * fraction;
    float ax = contact.pose().x(), ay = contact.pose().y();
    applyContact(a, ax + contact.velocityX() * remaining, ay + contact.velocityY() * remaining,
        contact.velocityX(), contact.velocityY());
    applyContact(b, bx + bodyB.velocityX() * remaining, by + bodyB.velocityY() * remaining,
        bodyB.velocityX(), bodyB.velocityY());
    a.path = splicePath(a.path, fraction, ax, ay, a.car.x(), a.car.y());
    b.path = splicePath(b.path, fraction, bx, by, b.car.x(), b.car.y());
    return new PairContact(true, contact.impulseApplied());
  }

  /** Resolve one endpoint impulse only if no earlier pair impact, then jointly remove static
   * overlap without applying another impulse or adding an independent timing step. */
  PairContact resolveFinalPair(Motion a, Motion b, float dt, boolean pairAlreadyResolved) {
    var endB = b.car.snapshot();
    bodyB.setPose(endB.x(), endB.y(), endB.headingDegrees());
    bodyB.setVelocity(endB.velocityX(), endB.velocityY());
    var endA = pose(a.car.snapshot());
    PairContact result = PairContact.NONE;
    if (!pairAlreadyResolved && collisions.overlaps(endA, ASTRA_FOOTPRINT, bodyB.pose(), bodyB.shape())) {
      var endpoint = collisions.resolvePair(endA, endA, a.car.velocityX(), a.car.velocityY(),
          ASTRA_FOOTPRINT, ASTRA_MASS, ASTRA_RIVAL_MATERIAL, bodyB, dt);
      if (endpoint.collided()) {
        result = new PairContact(true, endpoint.impulseApplied());
        applyContact(a, endpoint.pose().x(), endpoint.pose().y(), endpoint.velocityX(), endpoint.velocityY());
        applyContact(b, bodyB.x(), bodyB.y(), bodyB.velocityX(), bodyB.velocityY());
      }
    }
    if (pairAlreadyResolved || result.contacted()) {
      var joint = collisions.resolvePairAndStaticOverlaps(pose(a.car.snapshot()), ASTRA_FOOTPRINT,
          ASTRA_MASS, bodyB, obstacles);
      projectPosition(a, joint.poseA().x(), joint.poseA().y());
      projectPosition(b, joint.poseB().x(), joint.poseB().y());
      a.path = replacePathEndpoint(a.path, a.car.x(), a.car.y());
      b.path = replacePathEndpoint(b.path, b.car.x(), b.car.y());
    }
    return result;
  }

  void advanceCones(float dt) {
    for (ConeBody cone : cones) cone.advance(dt, collisions, obstacles);
  }

  /** One fixed-step participant trajectory. Contacts change the car and this same path. */
  static final class Motion {
    final Astra car;
    final SurfaceSampler surface;
    final Astra.Snapshot before;
    List<CollisionSolver.PathPoint> path;
    boolean changed;
    int staticContacts, coneContacts, coneImpulses;
    float coneVelocityChange;
    Motion(Astra car, SurfaceSampler surface, Astra.Snapshot before) {
      this.car = car;
      this.surface = surface;
      this.before = before;
      this.path = List.of(new CollisionSolver.PathPoint(before.x(), before.y(), 0f),
          new CollisionSolver.PathPoint(car.x(), car.y(), 1f));
    }
  }

  private static CollisionSolver.Pose pose(Astra.Snapshot car) {
    return new CollisionSolver.Pose(car.x(), car.y(), car.headingDegrees());
  }

  Motion resolveStatics(Astra car, SurfaceSampler surface, Astra.Snapshot before, float dt) {
    Motion motion = new Motion(car, surface, before);
    if (obstacles.isEmpty()) return motion;
    var candidate = car.snapshot();
    var resolved = collisions.resolve(pose(before), pose(candidate), candidate.velocityX(),
        candidate.velocityY(), ASTRA_FOOTPRINT, obstacles, dt);
    motion.path = resolved.path();
    if (resolved.collided()) {
      motion.staticContacts += resolved.contacts().size();
      applyContact(motion, resolved.pose().x(), resolved.pose().y(),
          resolved.velocityX(), resolved.velocityY());
    }
    return motion;
  }

  void resolveCones(Motion motion, float dt) {
    var start = pose(motion.before);
    for (ConeBody cone : cones) {
      var candidate = motion.car.snapshot();
      var contact = resolveCarConeContact(start, pose(candidate), candidate.velocityX(),
          candidate.velocityY(), cone, dt);
      if (contact == null || !contact.collided()) continue;
      motion.coneContacts++;
      if (contact.impulseApplied()) {
        motion.coneImpulses++;
        motion.coneVelocityChange += (float) Math.hypot(
            contact.velocityX() - candidate.velocityX(), contact.velocityY() - candidate.velocityY());
      }
      // Preserve the established player response: after impact the next fixed step
      // continues from the corrected pose with the resolved velocity.
      applyContact(motion, contact.pose().x(), contact.pose().y(),
          contact.velocityX(), contact.velocityY());
      motion.path = splicePath(motion.path, contact.timeFraction(), contact.pose().x(),
          contact.pose().y(), motion.car.x(), motion.car.y());
    }
  }

  private static void applyContact(Motion motion, float x, float y, float vx, float vy) {
    projectPosition(motion, x, y);
    motion.car.applyCollisionVelocity(vx, vy);
  }

  private static void projectPosition(Motion motion, float x, float y) {
    motion.car.setPosition(x, y);
    motion.changed = true;
    motion.surface.update(x, y, motion.car.headingDegrees(), 0f);
  }

  private static List<CollisionSolver.PathPoint> splicePath(List<CollisionSolver.PathPoint> path,
      float fraction, float contactX, float contactY, float endX, float endY) {
    fraction = Math.max(0f, Math.min(1f, fraction));
    var result = new ArrayList<CollisionSolver.PathPoint>();
    for (var point : path) {
      if (point.timeFraction() < fraction || result.isEmpty()) result.add(point);
      else break;
    }
    if (fraction < 1f) result.add(new CollisionSolver.PathPoint(contactX, contactY, fraction));
    result.add(new CollisionSolver.PathPoint(endX, endY, 1f));
    return result;
  }

  private static List<CollisionSolver.PathPoint> replacePathEndpoint(
      List<CollisionSolver.PathPoint> path, float x, float y) {
    if (path.size() < 2) return path;
    List<CollisionSolver.PathPoint> resolved = new ArrayList<>(path);
    CollisionSolver.PathPoint last = resolved.get(resolved.size() - 1);
    resolved.set(resolved.size() - 1, new CollisionSolver.PathPoint(x, y, last.timeFraction()));
    return resolved;
  }

  /** One shared car-to-cone path for Astra and the optional rival. */
  private CollisionSolver.PairResult resolveCarConeContact(CollisionSolver.Pose start,
      CollisionSolver.Pose candidate, float velocityX, float velocityY, ConeBody cone, float dt) {
    if (!cone.collidableWithCar()
        || !collisions.couldPairCollide(start, candidate, ASTRA_FOOTPRINT, cone.body(), dt)) {
      return null;
    }
    CollisionSolver.PairResult result = collisions.resolvePair(start, candidate, velocityX,
        velocityY, ASTRA_FOOTPRINT, ASTRA_MASS, ASTRA_CONE_MATERIAL, cone.body(), dt);
    if (result.collided()) cone.applyCarImpulse(result);
    return result;
  }

  static CollisionSolver.BodyShape vehicleFootprint() { return ASTRA_FOOTPRINT; }

  private static CollisionSolver.BodyShape astraFootprint() {
    AstraSpriteLayout layout = AstraSpriteLayout.measured();
    float length = layout.visibleLengthWorld(Astra.SteeringPose.STRAIGHT);
    float width = layout.visibleWidthWorld(Astra.SteeringPose.STRAIGHT);
    return new CollisionSolver.BodyShape(length / 2f + 0.5f, width / 2f + 0.5f);
  }

}
