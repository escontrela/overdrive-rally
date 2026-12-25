package com.davidpe.overdriverally.application;

import com.davidpe.overdriverally.domain.collision.CollisionSolver;
import com.davidpe.overdriverally.domain.collision.TrackObstacle;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.track.ConeBody;
import com.davidpe.overdriverally.domain.track.ConePlacement;
import java.util.List;

/** A blocked driver requests ordinary brake/reverse/throttle actions. The contact pipeline reports
 * previous resolved contacts; the pilot never moves the car or changes its gear directly. */
final class TrainingRivalRecovery {
  enum Phase { NORMAL, BRAKING, WAIT_REAR, REVERSING, REJOINING }

  static final float BLOCKED_SECONDS = .85f;
  static final float MAX_REVERSE_DISTANCE = 85f;
  static final float REVERSE_SPEED = 32f;
  private static final float CONTACT_MEMORY = 1.5f;
  private static final float LOW_SPEED = 14f;
  private static final float COOLDOWN = 1.6f;
  private static final float MAX_REVERSE_SECONDS = 5f;
  private static final float STOP_SPEED = 1f;
  private static final float REAR_MARGIN = 12f;
  private static final CollisionSolver.BodyShape BODY = TrackContactResolver.vehicleFootprint();
  private static final CollisionSolver.BodyShape NEAR_BODY =
      new CollisionSolver.BodyShape(BODY.halfLength() + 22f, BODY.halfWidth() + 13f);
  private static final CollisionSolver.BodyShape CONE_CLEARANCE =
      new CollisionSolver.BodyShape(ConePlacement.HALF_EXTENT + 2.5f, ConePlacement.HALF_EXTENT + 2.5f);
  private static final DrivingActions STOP = new DrivingActions(.08f, 1f, 0f, true, true);
  private static final DrivingActions REJOIN = new DrivingActions(.24f, 0f, 0f, false, true);
  private final CollisionSolver geometry = new CollisionSolver();
  private Phase phase = Phase.NORMAL;
  private float recentContact, blockedSeconds, cooldown, reverseSeconds, waitSeconds;
  private float retreatX, retreatY, retreatForwardX, retreatForwardY;
  private boolean contactedLastStep;

  Phase phase() { return phase; }
  boolean active() { return phase != Phase.NORMAL; }

  void observeContact(boolean contacted) { contactedLastStep = contacted; }

  void reset() {
    phase = Phase.NORMAL;
    recentContact = blockedSeconds = cooldown = reverseSeconds = waitSeconds = 0f;
    contactedLastStep = false;
  }

  DrivingActions actions(Astra.Snapshot car, DrivingActions normal, float dt,
      List<TrainingTrafficDecision.VehicleView> traffic, List<TrackObstacle> obstacles,
      List<ConeBody> cones) {
    recentContact = contactedLastStep ? CONTACT_MEMORY : Math.max(0, recentContact - dt);
    contactedLastStep = false;
    if (phase == Phase.NORMAL) {
      cooldown = Math.max(0, cooldown - dt);
      // A slow car alone or normal traffic following is not a blocked car. Require recent real
      // contact, sustained low movement, a nearby obstruction and an attempt to continue.
      if (cooldown == 0 && recentContact > 0 && car.speed() < LOW_SPEED
          && (normal.throttle() > .06f || normal.brake() > .05f)
          && blockedNear(car, traffic, obstacles, cones)) {
        blockedSeconds += dt;
      } else {
        blockedSeconds = Math.max(0, blockedSeconds - dt * 2f);
      }
      if (blockedSeconds < BLOCKED_SECONDS) return normal;
      phase = Phase.BRAKING;
      reverseSeconds = waitSeconds = 0f;
      retreatX = car.x(); retreatY = car.y();
      retreatForwardX = car.forwardX(); retreatForwardY = car.forwardY();
    }

    if (phase == Phase.BRAKING) {
      if (car.speed() > STOP_SPEED) return STOP;
      // Remember the actual stopped pose, not the pre-braking position.
      retreatX = car.x(); retreatY = car.y();
      retreatForwardX = car.forwardX(); retreatForwardY = car.forwardY();
      phase = Phase.WAIT_REAR;
    }
    float retreated = Math.max(0f, (retreatX-car.x())*retreatForwardX
        + (retreatY-car.y())*retreatForwardY);
    float remaining = Math.max(0, MAX_REVERSE_DISTANCE-retreated);

    if (phase == Phase.WAIT_REAR) {
      waitSeconds += dt;
      if (car.speed() > STOP_SPEED) return STOP;
      // If the original obstruction moved, do not request reverse unnecessarily. If already
      // in R, still complete the normal R -> D transition before handing back to the pilot.
      if (waitSeconds > .35f && !blockedNear(car, traffic, obstacles, cones)) {
        phase = Phase.REJOINING;
      } else if (remaining <= 1f) {
        phase = Phase.REJOINING;
      } else if (rearClear(car, remaining + REAR_MARGIN, traffic, obstacles, cones)) {
        phase = Phase.REVERSING;
      } else if (waitSeconds > 2f
          && frontClear(car, traffic, obstacles, cones)) {
        // A blocked escape route must not trap a car that can simply drive forward again.
        phase = Phase.REJOINING;
      } else {
        return STOP;
      }
    }
    if (phase == Phase.REVERSING) {
      reverseSeconds += dt;
      if (remaining <= 1f || reverseSeconds > MAX_REVERSE_SECONDS) {
        phase = Phase.REJOINING;
      } else if (!rearClear(car, Math.max(remaining, 18f) + REAR_MARGIN, traffic, obstacles, cones)) {
        phase = Phase.WAIT_REAR;
        waitSeconds = 0f;
        return STOP;
      } else {
        // Holding the usual reverse pedal at rest is how ReverseGear engages R. Once in R,
        // pulse the pedal/coast at low speed; the shared physical braking remains authoritative.
        return new DrivingActions(0f, car.longitudinalSpeed() > -REVERSE_SPEED ? .34f : 0f,
            0f, false, true);
      }
    }
    if (phase == Phase.REJOINING) {
      if (car.reverseEngaged() || car.longitudinalSpeed() < -STOP_SPEED) return REJOIN;
      phase = Phase.NORMAL;
      blockedSeconds = recentContact = 0f;
      cooldown = COOLDOWN;
      return normal;
    }
    return normal;
  }

  private boolean blockedNear(Astra.Snapshot car, List<TrainingTrafficDecision.VehicleView> traffic,
      List<TrackObstacle> obstacles, List<ConeBody> cones) {
    return blocked(new CollisionSolver.Pose(car.x(), car.y(), car.headingDegrees()),
        NEAR_BODY, traffic, obstacles, cones);
  }

  /** Swept rear and lateral corridor, excluding the front half that is moving away from contact. */
  private boolean rearClear(Astra.Snapshot car, float distance,
      List<TrainingTrafficDecision.VehicleView> traffic, List<TrackObstacle> obstacles,
      List<ConeBody> cones) {
    float rear = distance + BODY.halfLength();
    float front = 5f;
    float offset = (rear-front)*.5f;
    var pose = new CollisionSolver.Pose(car.x()-car.forwardX()*offset,
        car.y()-car.forwardY()*offset, car.headingDegrees());
    var shape = new CollisionSolver.BodyShape((rear+front)*.5f, BODY.halfWidth()+2f);
    return !blocked(pose, shape, traffic, obstacles, cones);
  }

  private boolean frontClear(Astra.Snapshot car, List<TrainingTrafficDecision.VehicleView> traffic,
      List<TrackObstacle> obstacles, List<ConeBody> cones) {
    var pose = new CollisionSolver.Pose(car.x()+car.forwardX()*22f,
        car.y()+car.forwardY()*22f, car.headingDegrees());
    return !blocked(pose, BODY, traffic, obstacles, cones);
  }

  private boolean blocked(CollisionSolver.Pose pose, CollisionSolver.BodyShape shape,
      List<TrainingTrafficDecision.VehicleView> traffic, List<TrackObstacle> obstacles,
      List<ConeBody> cones) {
    for (var vehicle : traffic) {
      // Check current footprint and the near-future position of moving traffic.
      for (float time : new float[]{0f, .35f}) {
        var other = new CollisionSolver.Pose(vehicle.x()+vehicle.velocityX()*time,
            vehicle.y()+vehicle.velocityY()*time, vehicle.headingDegrees());
        if (geometry.overlaps(pose, shape, other, BODY)) return true;
      }
    }
    for (var obstacle : obstacles) if (geometry.overlaps(pose, shape, obstacle)) return true;
    for (var cone : cones) if (cone.collidableWithCar() && geometry.overlaps(pose,shape,
        new CollisionSolver.Pose(cone.x(),cone.y(),cone.headingDegrees()),CONE_CLEARANCE)) return true;
    return false;
  }
}
