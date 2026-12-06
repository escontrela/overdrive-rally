package com.davidpe.overdriverally.application;

import com.davidpe.overdriverally.domain.collision.CollisionSolver;
import com.davidpe.overdriverally.domain.collision.TrackObstacle;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.AstraSpriteLayout;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.player.DrivingTuning;
import com.davidpe.overdriverally.domain.player.EngineTransmission;
import com.davidpe.overdriverally.domain.player.Heading;
import com.davidpe.overdriverally.domain.player.SurfaceSampler;
import com.davidpe.overdriverally.domain.race.SectorTiming;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackSurface;
import java.util.List;
import java.util.Objects;

/**
 * Application-layer Stage 1 driving controller. Owns the authoritative {@link Astra} and a {@link
 * SurfaceSampler}; coordinates the fixed-step simulation and the shared interpolated visual
 * snapshot. It never renders and never reads a device: it consumes domain {@link DrivingActions}.
 *
 * <p><b>Fixed step.</b> Accumulator in {@code double}; step {@code h = 1/120}s. A frame delta larger
 * than {@link DrivingTuning#MAX_FRAME_DELTA_SECONDS} (0.10 s) is clamped, discarding the excess
 * completely — it is never recovered in later frames. At most {@link DrivingTuning#MAX_STEPS_PER_FRAME}
 * steps run per frame; the remainder ({@code < h}) is kept as the interpolation fraction. Zero,
 * negative and non-finite deltas do not advance. {@link #reset()} (and {@link #pause()}) empty the
 * accumulator and re-sync the interpolation state.
 *
 * <p><b>Interpolation.</b> Previous/current states are kept; {@link #visualSnapshot()} lerps
 * position, velocity and wheel angles and interpolates the heading along the short arc, so a
 * 359&deg;&rarr;0&deg; wrap never jumps the long way. Interpolation is a read-only view and never
 * mutates the physics state.
 */
public final class Stage1Session {

  /** Exact fixed step in double ({@code 1/120}s); the accumulator runs in double precision. */
  private static final double STEP_SECONDS = 1.0 / 120.0;

  /**
   * Physical footprint of the visible Astra sprite, not the transparent PNG cell: the straight
   * pose is 33.9 × 64 world units (see {@link AstraSpriteLayout}). A half-unit tolerance covers
   * anti-aliased edges without making a circle or a point collider.
   */
  private static final CollisionSolver.BodyShape ASTRA_FOOTPRINT = astraFootprint();

  private final TrackDefinition definition;
  private final com.davidpe.overdriverally.domain.race.CheckpointLapTracker laps;
  private final Astra astra;
  private final SurfaceSampler sampler;
  private final List<TrackObstacle> obstacles;
  private final CollisionSolver collisions = new CollisionSolver();

  private double accumulator;
  private float alpha;
  private Astra.Snapshot previousState;
  private Astra.Snapshot currentState;
  private EngineTransmission.Snapshot previousEngineState;
  private EngineTransmission.Snapshot currentEngineState;

  /** Builds a session at the {@link TrackDefinition} spawn on its authoritative surface. */
  public Stage1Session(TrackDefinition definition) {
    Objects.requireNonNull(definition, "definition");
    this.definition = definition;
    this.laps = new com.davidpe.overdriverally.domain.race.CheckpointLapTracker(definition);
    this.obstacles = List.copyOf(definition.obstacles());
    this.astra = new Astra(definition.spawn().position().x(), definition.spawn().position().y());
    this.astra.setHeadingDegrees(definition.spawn().orientationDegrees());
    this.sampler = new SurfaceSampler(new TrackSurface(definition.track()));
    this.sampler.update(astra.x(), astra.y(), astra.headingDegrees(), 0f);
    this.previousState = astra.snapshot();
    this.currentState = astra.snapshot();
    this.previousEngineState = astra.engineSnapshot();
    this.currentEngineState = astra.engineSnapshot();
  }

  /** Test/integration seam with explicit {@code astra} and {@code sampler}. */
  public Stage1Session(Astra astra, SurfaceSampler sampler) {
    this.definition = TrackDefinition.FIRST_CIRCUIT;
    this.laps = new com.davidpe.overdriverally.domain.race.CheckpointLapTracker(definition);
    this.obstacles = List.copyOf(definition.obstacles());
    this.astra = Objects.requireNonNull(astra, "astra");
    this.sampler = Objects.requireNonNull(sampler, "sampler");
    this.sampler.update(astra.x(), astra.y(), astra.headingDegrees(), 0f);
    this.previousState = astra.snapshot();
    this.currentState = astra.snapshot();
    this.previousEngineState = astra.engineSnapshot();
    this.currentEngineState = astra.engineSnapshot();
  }

  public com.davidpe.overdriverally.domain.race.LapTimer lapTimer() { return laps.timer(); }

  /** Session-only S1/S2/S3 timing; the HUD reads it, the domain tracker owns it. */
  public SectorTiming sectorTiming() { return laps.sectorTiming(); }

  /** The single active track configuration this session was created from. */
  public TrackDefinition definition() { return definition; }

  /** The authoritative physics state (read-only access for tests and integration). */
  public Astra astra() {
    return astra;
  }

  /** Last fixed-step wheel grass mask; bit 0 is front-left, bit 3 rear-right. */
  public int grassMask() {
    return sampler.grassMask();
  }

  /** Last fixed-step asphalt wheel fraction, used by diagnostics and surface effects. */
  public float asphaltFraction() {
    return sampler.asphaltFraction();
  }

  /** The shared interpolated visual snapshot for the car and the camera. */
  public Astra.Snapshot visualSnapshot() {
    float x = lerp(previousState.x(), currentState.x(), alpha);
    float y = lerp(previousState.y(), currentState.y(), alpha);
    float vx = lerp(previousState.velocityX(), currentState.velocityX(), alpha);
    float vy = lerp(previousState.velocityY(), currentState.velocityY(), alpha);
    float wheel = lerp(previousState.wheelAngleDegrees(), currentState.wheelAngleDegrees(), alpha);
    float targetWheel = lerp(previousState.targetWheelAngleDegrees(),
        currentState.targetWheelAngleDegrees(), alpha);
    float heading = interpolateHeadingDegrees(previousState.headingDegrees(),
        currentState.headingDegrees(), alpha);
    Astra.SteeringPose pose = Astra.SteeringPose.fromWheelAngle(wheel,
        DrivingTuning.POSE_DEADZONE_DEGREES);
    return new Astra.Snapshot(x, y, new Heading(heading), vx, vy, wheel, targetWheel, pose,
        currentState.brakingLights());
  }

  /**
   * The single interpolated engine/transmission snapshot shared by the HUD and audio adapters.
   * Continuous quantities follow the same fixed-step alpha as Astra. Gear and shift endpoints are
   * discrete; a render frame crossing a completed shift keeps its source gear until alpha reaches
   * one, while interpolating the RPM and shift progress to the completed target.
   */
  public EngineTransmission.Snapshot engineSnapshot() {
    EngineTransmission.Snapshot before = previousEngineState;
    EngineTransmission.Snapshot after = currentEngineState;
    float rpm = lerp(before.rpm(), after.rpm(), alpha);
    float throttle = lerp(before.throttle(), after.throttle(), alpha);
    float load = lerp(before.load(), after.load(), alpha);
    float cooldown = lerp(before.cooldownRemainingSeconds(), after.cooldownRemainingSeconds(), alpha);

    boolean shifting;
    int gear;
    int from;
    int to;
    float progress;
    if (before.shifting() && !after.shifting()) {
      shifting = alpha < 1f;
      from = before.shiftFromGear();
      to = before.shiftToGear();
      progress = lerp(before.shiftProgress(), 1f, alpha);
      gear = shifting ? from : after.gear();
    } else if (after.shifting()) {
      shifting = true;
      from = after.shiftFromGear();
      to = after.shiftToGear();
      progress = before.shifting()
          ? lerp(before.shiftProgress(), after.shiftProgress(), alpha)
          : lerp(0f, after.shiftProgress(), alpha);
      gear = from;
    } else {
      shifting = false;
      gear = after.gear();
      from = gear;
      to = gear;
      progress = 0f;
    }
    return new EngineTransmission.Snapshot(gear, rpm, throttle, load, shifting,
        from, to, progress, cooldown, after.limiterActive());
  }

  /**
   * Advances the session by one frame with the held input snapshot {@code actions}. The same actions
   * apply to every fixed step of this frame.
   */
  public void step(DrivingActions actions, double deltaSeconds) {
    Objects.requireNonNull(actions, "actions");
    if (!Double.isFinite(deltaSeconds) || deltaSeconds <= 0.0) {
      return; // zero, negative and non-finite deltas do not advance
    }
    if (deltaSeconds > DrivingTuning.MAX_FRAME_DELTA_SECONDS) {
      deltaSeconds = DrivingTuning.MAX_FRAME_DELTA_SECONDS; // discard the excess completely
    }

    accumulator += deltaSeconds;
    float dt = (float) STEP_SECONDS; // float only at the physics boundary

    int steps = 0;
    while (accumulator >= STEP_SECONDS && steps < DrivingTuning.MAX_STEPS_PER_FRAME) {
      Astra.Snapshot before = currentState;
      previousState = before;
      previousEngineState = currentEngineState;
      sampler.update(astra.x(), astra.y(), astra.headingDegrees(), dt);
      astra.advance(actions, dt, sampler.lateralGrip(), sampler.coastResistance(),
          sampler.engineSpeedLimit());
      Astra.Snapshot candidate = astra.snapshot();
      List<CollisionSolver.PathPoint> path;
      if (obstacles.isEmpty()) {
        currentState = candidate;
        path = List.of(
            new CollisionSolver.PathPoint(before.x(), before.y(), 0f),
            new CollisionSolver.PathPoint(candidate.x(), candidate.y(), 1f));
      } else {
        CollisionSolver.Result resolved = collisions.resolve(
            new CollisionSolver.Pose(before.x(), before.y(), before.headingDegrees()),
            new CollisionSolver.Pose(candidate.x(), candidate.y(), candidate.headingDegrees()),
            candidate.velocityX(), candidate.velocityY(), ASTRA_FOOTPRINT, obstacles, dt);
        if (resolved.collided()) {
          astra.setPosition(resolved.pose().x(), resolved.pose().y());
          astra.setVelocity(resolved.velocityX(), resolved.velocityY());
          currentState = astra.snapshot();
          // Do not lerp from the pre-impact pose to the post-bounce pose: that would draw the car
          // through the solid for this tick. The resolved pose is authoritative immediately.
          previousState = currentState;
        } else {
          currentState = candidate;
        }
        path = resolved.path();
      }
      // Feed the actual resolved polyline, split by its own time fractions, so a bounce inside one
      // step cannot manufacture a false chord across the finish line or a checkpoint gate.
      for (int segment = 1; segment < path.size(); segment++) {
        CollisionSolver.PathPoint from = path.get(segment - 1);
        CollisionSolver.PathPoint to = path.get(segment);
        double seconds = STEP_SECONDS * (to.timeFraction() - from.timeFraction());
        if (seconds > 0.0) {
          laps.step(from.x(), from.y(), to.x(), to.y(), seconds);
        }
      }
      currentEngineState = astra.engineSnapshot();
      accumulator -= STEP_SECONDS;
      steps++;
    }
    // Defensive: discard any leftover full step (cannot happen after clamp + cap, but keeps the
    // fraction strictly < h in every path).
    if (accumulator >= STEP_SECONDS) {
      accumulator = 0.0;
    }
    alpha = (float) (accumulator / STEP_SECONDS);
  }

  /** Empties the accumulator and re-syncs interpolation (screen transition / pause). */
  public void reset() {
    accumulator = 0.0;
    alpha = 0f;
    astra.clearBrakingLights(); // pause/reset never leaves the brake-light sheet stuck on
    previousState = astra.snapshot();
    currentState = astra.snapshot();
    previousEngineState = astra.engineSnapshot();
    currentEngineState = astra.engineSnapshot();
  }

  /** Pause alias of {@link #reset()} (OVE-23 focus loss / pause). */
  public void pause() {
    reset();
  }

  /** Interpolation fraction in {@code [0, 1)}; package-private for tests. */
  float alpha() {
    return alpha;
  }

  /** Interpolates a heading along the shortest arc so a wrap never jumps the long way. */
  static float interpolateHeadingDegrees(float from, float to, float alpha) {
    return Heading.normalize(from + shortestArcDegrees(from, to) * alpha);
  }

  /** Signed shortest angular difference {@code to - from} in {@code (-180, 180]}. */
  static float shortestArcDegrees(float from, float to) {
    float delta = (to - from) % 360f;
    if (delta > 180f) {
      delta -= 360f;
    }
    if (delta <= -180f) {
      delta += 360f;
    }
    return delta;
  }

  private static CollisionSolver.BodyShape astraFootprint() {
    AstraSpriteLayout layout = AstraSpriteLayout.measured();
    float length = layout.visibleLengthWorld(Astra.SteeringPose.STRAIGHT);
    float width = layout.visibleWidthWorld(Astra.SteeringPose.STRAIGHT);
    return new CollisionSolver.BodyShape(length / 2f + 0.5f, width / 2f + 0.5f);
  }

  private static float lerp(float a, float b, float alpha) {
    return a + (b - a) * alpha;
  }
}
