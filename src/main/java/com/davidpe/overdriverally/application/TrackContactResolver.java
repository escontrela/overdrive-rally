package com.davidpe.overdriverally.application;

import com.davidpe.overdriverally.domain.collision.CollisionSolver;
import com.davidpe.overdriverally.application.race.RaceDriver;
import com.davidpe.overdriverally.domain.collision.DynamicBody;
import com.davidpe.overdriverally.domain.collision.ObstacleMaterial;
import com.davidpe.overdriverally.domain.collision.RigidImpact;
import com.davidpe.overdriverally.domain.collision.TrackObstacle;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.AstraSpriteLayout;
import com.davidpe.overdriverally.domain.player.DrivingTuning;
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
  private static final float ASTRA_MASS = DrivingTuning.VEHICLE_CONTACT_MASS;
  /** Low restitution, moderate tangential scrub for the car side of a cone contact. */
  private static final ObstacleMaterial ASTRA_CONE_MATERIAL = new ObstacleMaterial(0f, 0.1f);
  /** Tuned arcade rigid contact, not a velocity override. Effective yaw inertia is larger
   * than the bare box to represent tyres/chassis resistance and avoid pinball spins. */
  private static final ObstacleMaterial VEHICLE_BODY_MATERIAL = new ObstacleMaterial(
      DrivingTuning.VEHICLE_CONTACT_RESTITUTION,DrivingTuning.VEHICLE_CONTACT_FRICTION);

  record PairContact(boolean contacted, boolean impulse) {
    private static final PairContact NONE = new PairContact(false, false);
  }
  private final CollisionSolver collisions = new CollisionSolver();
  private final DynamicBody bodyB = new DynamicBody("participant", ASTRA_FOOTPRINT,
      VEHICLE_BODY_MATERIAL, ASTRA_MASS, 750_000f, 0f, 0f, 0f);
  private final List<TrackObstacle> obstacles;
  private final List<ConeBody> cones;
  private static final int MAX_IMPACT_CUES = 32;
  private final List<ImpactCue> impactCues = new ArrayList<>();

  void clearImpactCues() { impactCues.clear(); }
  List<ImpactCue> drainImpactCues() {
    var snapshot=List.copyOf(impactCues);
    clearImpactCues();
    return snapshot;
  }

  private void observeImpact(ImpactCue.Kind kind,float x,float y,float strength,ImpactCue.Source... sources) {
    // Reject persistent tiny contacts; retain the strongest events in a crowded frame.
    if (strength < (kind == ImpactCue.Kind.CONE ? 12f : 8f)) return;
    var cue=new ImpactCue(kind,x,y,strength,List.of(sources));
    if (impactCues.size()==MAX_IMPACT_CUES) {
      int weakest=0;
      for(int i=1;i<impactCues.size();i++)
        if(impactCues.get(i).strength()<impactCues.get(weakest).strength()) weakest=i;
      if(impactCues.get(weakest).strength()>=strength) return;
      impactCues.set(weakest,cue);
    } else impactCues.add(cue);
  }

  private void observeStaticImpactCues(Motion motion,List<CollisionSolver.RigidContactEvent> impacts) {
    for(var impact:impacts)
      observeImpact(ImpactCue.Kind.SOLID,impact.pointX(),impact.pointY(),
          impact.normalImpulse()/ASTRA_MASS,new ImpactCue.Source(motion.driverId,impact.velocityX(),
              impact.velocityY(),impact.deltaVelocityX(),impact.deltaVelocityY()));
  }

  TrackContactResolver(List<TrackObstacle> obstacles, List<ConeBody> cones) {
    this.obstacles = obstacles;
    this.cones = cones;
  }

  private static RigidImpact.Body rigid(Astra car) {
    return RigidImpact.Body.rectangular(
        new RigidImpact.Velocity(car.velocityX(),car.velocityY(),car.yawRateRadPerSecond()),
        ASTRA_MASS,ASTRA_FOOTPRINT,DrivingTuning.contactInertiaMultiplier(car.speed()));
  }

  PairContact resolvePair(Motion a, Motion b, float dt) {
    // Once a vehicle has been redirected by an earlier static, cone or pair contact, its original chord is
    // no longer a valid swept prediction. Resolve further overlapping endpoints instead
    // of rewinding to the original trajectory and applying its motion twice.
    return resolveRigidPair(a,b,dt,a.changed || b.changed);
  }

  private PairContact resolveRigidPair(Motion a, Motion b, float dt, boolean endpointOnly) {
    var endA=pose(a.car.snapshot());
    var endB=pose(b.car.snapshot());
    var contact=collisions.resolveRigidPair(pose(a.before),endA,rigid(a.car),ASTRA_FOOTPRINT,
        pose(b.before),endB,rigid(b.car),ASTRA_FOOTPRINT,VEHICLE_BODY_MATERIAL,endpointOnly);
    if(contact==null) return PairContact.NONE;
    float fraction=contact.timeFraction(), remaining=dt*(1f-fraction);
    var va=contact.response().a();var vb=contact.response().b();
    if(contact.response().impulseApplied()) {
      observeImpact(ImpactCue.Kind.CAR,contact.pointX(),contact.pointY(),
          contact.response().normalImpulse()/ASTRA_MASS,
          new ImpactCue.Source(a.driverId,va.x(),va.y(),va.x()-a.car.velocityX(),va.y()-a.car.velocityY()),
          new ImpactCue.Source(b.driverId,vb.x(),vb.y(),vb.x()-b.car.velocityX(),vb.y()-b.car.velocityY()));
      a.car.applyRigidImpact(va.x(),va.y(),va.yaw());
      b.car.applyRigidImpact(vb.x(),vb.y(),vb.yaw());
    }
    continueAfterPair(a,contact.impactA(),contact.contactA(),fraction,remaining);
    continueAfterPair(b,contact.impactB(),contact.contactB(),fraction,remaining);
    return new PairContact(true,contact.response().impulseApplied());
  }

  /** Travel only for time left after the impact. A newly redirected vehicle can strike a
   * barrier in the same fixed tick. Keep every physical segment in the timing path and
   * mark positional projection separately, with zero elapsed time. */
  private void continueAfterPair(Motion motion,CollisionSolver.Pose impact,CollisionSolver.Pose projected,
      float fraction,float remaining) {
    var car=motion.car;
    List<CollisionSolver.PathPoint> path=new ArrayList<>();
    for(var pt:motion.path) {
      if(pt.timeFraction()<fraction || path.isEmpty())path.add(pt);
      else break;
    }
    if(fraction==1f) {
      // Endpoint contacts cannot invalidate the already elapsed physical path.
      path=new ArrayList<>(motion.path);
      projectPosition(motion,projected.x(),projected.y());
      motion.path=appendProjection(path,car.x(),car.y());
      return;
    }
    path.add(new CollisionSolver.PathPoint(impact.x(),impact.y(),fraction));
    path.add(new CollisionSolver.PathPoint(projected.x(),projected.y(),fraction));
    var end=new CollisionSolver.Pose(projected.x()+car.velocityX()*remaining,
        projected.y()+car.velocityY()*remaining,projected.headingDegrees()
            +(float)Math.toDegrees(car.yawRateRadPerSecond())*remaining);
    if(remaining>1e-6f && !obstacles.isEmpty()) {
      var wall=collisions.resolveRigidStatics(projected,end,ASTRA_FOOTPRINT,rigid(car),VEHICLE_BODY_MATERIAL,obstacles,remaining);
      var resolved=wall.motion();
      if(resolved.collided()) {
        motion.staticContacts+=resolved.contacts().size();
        motion.observeStaticImpacts(wall.impacts());
        observeStaticImpactCues(motion,wall.impacts());
        end=resolved.pose();
        if(wall.impulseApplied()) car.applyRigidImpact(resolved.velocityX(),resolved.velocityY(),wall.yaw());
        for(var point:resolved.path().subList(1,resolved.path().size())) {
          path.add(new CollisionSolver.PathPoint(point.x(),point.y(),
              Math.min(1f,fraction+(1f-fraction)*point.timeFraction())));
        }
      }
    }
    // Integrate orientation along with translation on the resolved remainder.
    motion.car.setHeadingDegrees(end.headingDegrees());
    projectPosition(motion,end.x(),end.y());
    if(path.getLast().timeFraction()<1f) path.add(new CollisionSolver.PathPoint(end.x(),end.y(),1));
    motion.path=path;
  }

  /** Resolve one endpoint impulse only if no earlier pair impact, then jointly remove static
   * overlap without applying another impulse or manufacturing timing credit. */
  PairContact resolveFinalPair(Motion a, Motion b, float dt, boolean pairAlreadyResolved) {
    PairContact result=PairContact.NONE;
    if(!pairAlreadyResolved) result=resolveRigidPair(a,b,dt,true);
    if(pairAlreadyResolved || result.contacted()) projectPair(a,b);
    return result;
  }

  /** Position-only correction can be repeated after other pairs have moved; never changes
   * the velocity from an actual impact. */
  boolean projectPair(Motion a,Motion b) {
    var endA=pose(a.car.snapshot());var endB=pose(b.car.snapshot());
    bodyB.setPose(endB.x(),endB.y(),endB.headingDegrees());
    bodyB.setVelocity(b.car.velocityX(),b.car.velocityY());
    var joint=collisions.resolvePairAndStaticOverlaps(endA,ASTRA_FOOTPRINT,ASTRA_MASS,bodyB,obstacles);
    boolean changed=false;
    if(joint.poseA().x()!=endA.x() || joint.poseA().y()!=endA.y()) {
      projectPosition(a,joint.poseA().x(),joint.poseA().y());
      a.path=appendProjection(a.path,a.car.x(),a.car.y());changed=true;
    }
    if(joint.poseB().x()!=endB.x() || joint.poseB().y()!=endB.y()) {
      projectPosition(b,joint.poseB().x(),joint.poseB().y());
      b.path=appendProjection(b.path,b.car.x(),b.car.y());changed=true;
    }
    return changed;
  }

  boolean pairOverlaps(Motion a,Motion b) {
    return collisions.overlaps(pose(a.car.snapshot()),ASTRA_FOOTPRINT,
        pose(b.car.snapshot()),ASTRA_FOOTPRINT);
  }

  void advanceCones(float dt) {
    for (ConeBody cone : cones) cone.advance(dt, collisions, obstacles);
  }

  /** One fixed-step participant trajectory. Contacts change the car and this same path. */
  static final class Motion {
    final String driverId;
    final Astra car;
    final SurfaceSampler surface;
    final Astra.Snapshot before;
    List<CollisionSolver.PathPoint> path;
    boolean changed;
    int staticContacts, coneContacts, coneImpulses;
    List<CollisionSolver.RigidContactEvent> staticImpacts = List.of();
    float coneVelocityChange;
    void observeStaticImpacts(List<CollisionSolver.RigidContactEvent> impacts) {
      if(impacts.isEmpty())return;
      if(staticImpacts.isEmpty())staticImpacts=impacts;
      else {
        var combined=new ArrayList<>(staticImpacts);combined.addAll(impacts);
        staticImpacts=List.copyOf(combined);
      }
    }
    Motion(String driverId,Astra car, SurfaceSampler surface, Astra.Snapshot before) {
      this.driverId=driverId;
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
    return resolveStatics(RaceDriver.PLAYER_ID,car,surface,before,dt);
  }
  Motion resolveStatics(String driverId,Astra car,SurfaceSampler surface,Astra.Snapshot before,float dt) {
    Motion motion = new Motion(driverId,car, surface, before);
    if (obstacles.isEmpty()) return motion;
    var candidate = car.snapshot();
    var impact = collisions.resolveRigidStatics(pose(before),pose(candidate),ASTRA_FOOTPRINT,
        rigid(car),VEHICLE_BODY_MATERIAL,obstacles,dt);
    var resolved = impact.motion();
    motion.path = resolved.path();
    if (resolved.collided()) {
      motion.staticContacts += resolved.contacts().size();
      motion.observeStaticImpacts(impact.impacts());
      observeStaticImpactCues(motion,impact.impacts());
      car.setHeadingDegrees(resolved.pose().headingDegrees());
      projectPosition(motion,resolved.pose().x(),resolved.pose().y());
      if(impact.impulseApplied()) car.applyRigidImpact(resolved.velocityX(),resolved.velocityY(),impact.yaw());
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
        observeImpact(ImpactCue.Kind.CONE,cone.x(),cone.y(),contact.impulse()/ConeBody.MASS);
        motion.coneImpulses++;
        motion.coneVelocityChange += (float) Math.hypot(
            contact.velocityX() - candidate.velocityX(), contact.velocityY() - candidate.velocityY());
      }
      // Preserve the established player response: after impact the next fixed step
      // continues from the corrected pose with the resolved velocity.
      projectPosition(motion, contact.pose().x(), contact.pose().y());
      // The light prop's grounded/topple adapter has constrained yaw. Its linear
      // impulse must not erase the car's genuine chassis rotation from another hit.
      if (contact.impulseApplied()) motion.car.setVelocity(contact.velocityX(),contact.velocityY());
      motion.path = splicePath(motion.path, contact.timeFraction(), contact.pose().x(),
          contact.pose().y(), motion.car.x(), motion.car.y());
    }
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

  private static List<CollisionSolver.PathPoint> appendProjection(
      List<CollisionSolver.PathPoint> path, float x, float y) {
    if (path.size() < 2) return path;
    List<CollisionSolver.PathPoint> resolved = new ArrayList<>(path);
    CollisionSolver.PathPoint last = resolved.get(resolved.size() - 1);
    if (last.x()!=x || last.y()!=y)
      resolved.add(new CollisionSolver.PathPoint(x,y,last.timeFraction()));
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
