package com.davidpe.overdriverally.domain.player;

import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import java.util.Objects;

/**
 * Player rally car: authoritative world state and sprite presentation.
 *
 * <p>Astra's model position is the visible center of the car, not the center of transparent sprite
 * margins. The car faces up-screen (north, +Y) with no art inversion; pose ({@link SteeringPose})
 * does not move the anchor. Drawing uses one shared uniform scale and one shared pivot for all
 * poses (see {@link AstraSpriteLayout}); world units are separate from PNG pixels. {@link
 * #draw(SpriteBatch, AstraSpriteSheet, float)} may rotate around that same pivot.
 *
 * <p><b>OVE-15: authoritative driving state.</b> In addition to the presentational pose, Astra owns
 * the authoritative world state: position, nose {@link #heading()} (clockwise from {@code +Y}, see
 * {@link Heading}), world velocity ({@code velocityX}/{@code velocityY}) and the current/target
 * front wheel angle in degrees (positive steers right). {@link #snapshot()} returns an immutable
 * read view for simulation and presentation; no second mutable entity is introduced. Velocity is
 * kept separate from the chassis heading so a slide can be expressed later.
 *
 * <p><b>OVE-17: longitudinal advance.</b> {@link #advance(DrivingActions, float)} integrates one
 * fixed simulation step: the world velocity is decomposed into chassis-forward and chassis-right
 * axes, only the forward component is driven by the engine/brake/coast rules, the lateral component
 * is preserved for the later grip issue, and position is advanced from the updated world velocity
 * (semi-implicit Euler).
 *
 * <p><b>OVE-18: steering, heading and poses.</b> Within the same step the wheels move progressively
 * toward their target at {@link DrivingTuning#STEERING_RESPONSE_DEGREES_PER_SECOND} (and return to
 * straight when released), and the chassis heading is updated by the bicycle model
 * {@code (vLong / wheelbase) * tan(effectiveWheelAngle)} with a continuous high-speed reduction. At
 * rest only wheels and pose change; the heading does not. The world velocity is never rotated with
 * the heading, so a slide is preserved. The pose derives from the real wheel angle with a ±2° dead
 * zone. {@link #steerLeft()}, {@link #steerRight()} and {@link #straightenWheels()} remain discrete
 * compatibility setters.
 *
 * <p><b>OVE-20: lateral grip, handbrake and drift.</b> The single advance route also damps the
 * lateral component exponentially ({@code exp(-grip*dt)}) using the blended surface grip, so the car
 * recovers grip progressively on asphalt and slower on grass. The handbrake adds longitudinal
 * braking and reduces the grip by a smoothed {@link DrivingTuning#HANDBRAKE_GRIP_MULTIPLIER} factor
 * (no jump on activate/release). Order: wheels &rarr; decompose &rarr; longitudinal &rarr; handbrake
 * factor &rarr; lateral damping &rarr; reconstruct &rarr; yaw &rarr; position (once). Velocity is
 * never rotated with the heading, and the rest epsilon only touches the longitudinal component.
 */
public final class Astra {

  /** Discrete presentation pose selected from the real wheel angle. */
  public enum SteeringPose {
    STRAIGHT, LEFT, RIGHT;

    /**
     * Selects the pose from the current wheel angle with a central dead zone: {@code |angle| <=
     * deadzone} is STRAIGHT, negative is LEFT, positive is RIGHT.
     */
    public static SteeringPose fromWheelAngle(float wheelAngleDegrees, float deadzoneDegrees) {
      if (!Float.isFinite(wheelAngleDegrees)) {
        throw new IllegalArgumentException("Wheel angle must be finite");
      }
      if (!Float.isFinite(deadzoneDegrees) || deadzoneDegrees < 0f) {
        throw new IllegalArgumentException("Pose dead zone must be finite and non-negative");
      }
      if (wheelAngleDegrees < -deadzoneDegrees) {
        return LEFT;
      }
      if (wheelAngleDegrees > deadzoneDegrees) {
        return RIGHT;
      }
      return STRAIGHT;
    }
  }

  /**
   * OVE-111 presentation light state. Precedence is explicit and documented: handbrake red first,
   * then reverse white while R is engaged, then ordinary service-brake red. The reverse accelerator
   * is the same S/Down control that brakes forward, so it must not keep the red sheet lit during
   * normal reversing; only the handbrake overrides the white reverse lamps.
   */
  public enum LightState {
    NORMAL, BRAKING, REVERSE
  }

  /** Straight orientation in degrees; no inversion. Rotation, if any, is around the shared pivot. */
  public static final float ORIENTATION_UP_SCREEN_DEGREES = AstraSpriteLayout.ORIENTATION_UP_SCREEN_DEGREES;

  private float x;
  private float y;
  private Heading heading = Heading.NORTH;
  private float velocityX;
  private float velocityY;
  private float wheelAngleDegrees;
  private float targetWheelAngleDegrees;
  private float handbrakeGripFactor = 1f;
  private boolean brakingLights;
  private boolean handbrakeHeld;
  private final ReverseGear reverseGear = new ReverseGear();
  private final EngineTransmission engine = new EngineTransmission();

  public Astra(float x, float y) {
    setPosition(x, y);
  }

  public float x() { return x; }
  public float y() { return y; }

  public void setPosition(float x, float y) {
    if (!Float.isFinite(x) || !Float.isFinite(y)) {
      throw new IllegalArgumentException("Astra position must be finite");
    }
    this.x = x;
    this.y = y;
  }

  /** Nose heading in degrees, clockwise from {@code +Y}, normalized to {@code [0, 360)}. */
  public float headingDegrees() { return heading.degrees(); }

  /** Nose heading as an immutable {@link Heading} value (normalized on set). */
  public Heading heading() { return heading; }

  public void setHeadingDegrees(float headingDegrees) {
    this.heading = new Heading(headingDegrees);
  }

  public float velocityX() { return velocityX; }
  public float velocityY() { return velocityY; }

  public void setVelocity(float velocityX, float velocityY) {
    float nextX = requireFinite(velocityX, "velocityX");
    float nextY = requireFinite(velocityY, "velocityY");
    this.velocityX = nextX;
    this.velocityY = nextY;
  }

  /** Current front wheel angle in degrees; positive steers right. */
  public float wheelAngleDegrees() { return wheelAngleDegrees; }

  /** Target front wheel angle in degrees; positive steers right. */
  public float targetWheelAngleDegrees() { return targetWheelAngleDegrees; }

  /** Sets the current front wheel angle, saturating to {@link DrivingTuning#MAX_STEERING_DEGREES}. */
  public void setWheelAngleDegrees(float wheelAngleDegrees) {
    this.wheelAngleDegrees = clampSteering(requireFinite(wheelAngleDegrees, "wheelAngleDegrees"));
  }

  /** Sets the target front wheel angle, saturating to {@link DrivingTuning#MAX_STEERING_DEGREES}. */
  public void setTargetWheelAngleDegrees(float targetWheelAngleDegrees) {
    this.targetWheelAngleDegrees =
        clampSteering(requireFinite(targetWheelAngleDegrees, "targetWheelAngleDegrees"));
  }

  /** Sets current and target front wheel angles at once (both saturated to the steering range). */
  public void setWheelAngles(float wheelAngleDegrees, float targetWheelAngleDegrees) {
    float nextCurrent = clampSteering(requireFinite(wheelAngleDegrees, "wheelAngleDegrees"));
    float nextTarget = clampSteering(requireFinite(targetWheelAngleDegrees, "targetWheelAngleDegrees"));
    this.wheelAngleDegrees = nextCurrent;
    this.targetWheelAngleDegrees = nextTarget;
  }

  /** Presentation pose derived from the current wheel angle (see {@link SteeringPose}). */
  public SteeringPose steeringPose() {
    return SteeringPose.fromWheelAngle(wheelAngleDegrees, DrivingTuning.POSE_DEADZONE_DEGREES);
  }

  /** Compatibility setter: discrete full-left steering (positive = right, so left is negative). */
  public void steerLeft() {
    setWheelAngles(-DrivingTuning.MAX_STEERING_DEGREES, -DrivingTuning.MAX_STEERING_DEGREES);
  }

  /** Compatibility setter: discrete full-right steering. */
  public void steerRight() {
    setWheelAngles(DrivingTuning.MAX_STEERING_DEGREES, DrivingTuning.MAX_STEERING_DEGREES);
  }

  /** Compatibility setter: discrete straight wheels. */
  public void straightenWheels() {
    setWheelAngles(0f, 0f);
  }

  /** Forward unit vector X component for the current heading: {@code sin(heading)}. */
  public float forwardX() { return heading.forwardX(); }
  public float forwardY() { return heading.forwardY(); }
  public float rightX() { return heading.rightX(); }
  public float rightY() { return heading.rightY(); }

  /** LibGDX {@code SpriteBatch} rotation for the current heading ({@code -heading}). */
  public float spriteRotationDegrees() { return heading.spriteRotationDegrees(); }

  /** Forward (longitudinal) speed: world velocity projected onto the chassis forward axis. */
  public float longitudinalSpeed() {
    return velocityX * forwardX() + velocityY * forwardY();
  }

  /** Lateral speed: world velocity projected onto the chassis right axis (positive = right). */
  public float lateralSpeed() {
    return velocityX * rightX() + velocityY * rightY();
  }

  /** Speed magnitude, in world units per second. */
  public float speed() {
    return (float) Math.hypot(velocityX, velocityY);
  }

  /**
   * Slip angle in degrees: angle of the velocity vector relative to the chassis forward axis,
   * {@code atan2(vLat, vLong)}; positive when the car slides to the right, 0 at rest.
   */
  public float slipAngle() {
    return (float) Math.toDegrees(Math.atan2(lateralSpeed(), longitudinalSpeed()));
  }

  /** Current smoothed handbrake grip factor (1 = released, {@code 0.25} = fully held). */
  public float handbrakeGripFactor() {
    return handbrakeGripFactor;
  }

  /** Shared authoritative engine/transmission state for the Stage 1 snapshot. */
  public EngineTransmission.Snapshot engineSnapshot() {
    return engine.snapshot();
  }

  /**
   * Presentation-only brake-light state: service brake OR handbrake held. It never feeds physics,
   * transmission or collision rules; {@link #advance(DrivingActions, float)} updates it from the
   * real held actions so it stays lit while either control is held.
   */
  public boolean brakingLights() {
    return brakingLights;
  }

  /** OVE-111: R is engaged (reverse selection, not merely a negative speed). */
  public boolean reverseEngaged() {
    return reverseGear.engaged();
  }

  /** OVE-111: presentation light selection with the documented handbrake &gt; R &gt; brake priority. */
  public LightState lightState() {
    if (handbrakeHeld) {
      return LightState.BRAKING;
    }
    if (reverseGear.engaged()) {
      return LightState.REVERSE;
    }
    return brakingLights ? LightState.BRAKING : LightState.NORMAL;
  }

  /** Clears the presentation-only brake-light state without touching physics (pause/reset). */
  public void clearBrakingLights() {
    brakingLights = false;
    handbrakeHeld = false;
  }

  /** Cancels a pending R request/transition while keeping the currently selected gear. */
  public void cancelTransientReverseRequests() {
    reverseGear.cancelTransientRequests();
  }

  /** Real restart: returns to forward gear and clears every temporary reverse timer. */
  public void resetReverseGear() {
    reverseGear.reset();
    engine.reset();
  }

  /** Advances Astra using asphalt-default surface coefficients (convenience). */
  public void advance(DrivingActions actions, float dtSeconds) {
    advance(actions, dtSeconds, DrivingTuning.ASPHALT_LATERAL_GRIP, DrivingTuning.COAST_RESISTANCE);
  }

  /**
   * Advances Astra by one fixed simulation step of {@code dtSeconds} using {@code actions} and the
   * blended surface coefficients {@code lateralGrip}/{@code coastResistance} (from {@link
   * SurfaceSampler}).
   *
   * <p><b>Single documented order.</b> (1) progress the wheels toward the steering target; (2)
   * decompose the world velocity into chassis-forward/right axes; (3) apply the longitudinal
   * engine/brake/coast rules exactly once using {@code coastResistance}; (4) smooth the handbrake
   * grip factor toward its target; (5) damp the lateral component {@code exp(-grip*factor*dt)}; (6)
   * reconstruct the world velocity with the <em>old</em> heading (never rotated with the yaw); (7)
   * apply the bicycle yaw; (8) integrate position once (semi-implicit Euler). No double braking, no
   * double integration.
   */
  public void advance(DrivingActions actions, float dtSeconds, float lateralGrip, float coastResistance) {
    advance(actions, dtSeconds, lateralGrip, coastResistance, DrivingTuning.MAX_ENGINE_SPEED);
  }

  /**
   * Advances with a surface-adjusted motor ceiling. Full asphalt uses the normal 909.1 u/s ceiling;
   * SurfaceSampler supplies a smoothed lower ceiling when grass contacts are present. Braking and
   * coast rules remain unchanged, and a throttle-held car above the grass ceiling dissipates toward
   * that ceiling instead of gaining speed.
   */
  public void advance(DrivingActions actions, float dtSeconds, float lateralGrip, float coastResistance,
      float engineSpeedLimit) {
    Objects.requireNonNull(actions, "actions");
    if (!Float.isFinite(dtSeconds) || !Float.isFinite(lateralGrip) || !Float.isFinite(coastResistance)
        || !Float.isFinite(engineSpeedLimit)) {
      throw new IllegalArgumentException("advance inputs must be finite");
    }
    if (dtSeconds < 0f || engineSpeedLimit <= 0f || engineSpeedLimit > DrivingTuning.MAX_ENGINE_SPEED) {
      throw new IllegalArgumentException("dtSeconds must be non-negative");
    }
    if (lateralGrip < 0f || coastResistance < 0f) {
      throw new IllegalArgumentException("lateralGrip and coastResistance must be non-negative");
    }

    // Presentation-only: brake lights follow the real held actions, independent of speed, gear,
    // audio or slip. Either service brake or handbrake keeps them on until both are released.
    brakingLights = actions.brake() > 0f || actions.handbrake();
    handbrakeHeld = actions.handbrake();

    if (dtSeconds == 0f) {
      return;
    }

    // 1. Progress the wheels toward the steering target (approach and return share the rate).
    float targetWheel = actions.steering() * DrivingTuning.MAX_STEERING_DEGREES;
    float nextWheel = approach(wheelAngleDegrees, targetWheel,
        DrivingTuning.STEERING_RESPONSE_DEGREES_PER_SECOND * dtSeconds);

    // 2. Decompose velocity in the current chassis frame (before any heading change).
    float fx = forwardX();
    float fy = forwardY();
    float rx = rightX();
    float ry = rightY();
    float vLong = velocityX * fx + velocityY * fy;
    float vLat = velocityX * rx + velocityY * ry;

    // 2b. OVE-111: select forward/reverse with the pure documented state machine. It only reads
    // the pre-step signed longitudinal speed and the real held actions.
    ReverseGear.DriveMode driveMode = reverseGear.update(actions, vLong, dtSeconds);

    // 3. Signed longitudinal dynamics once (OVE-17/34/111), using transmission force and surface
    // drag. Reverse uses its own moderate acceleration and 25 km/h ceiling.
    float effectiveThrottle = engineThrottle(actions, driveMode);
    float nextVLong = stepLongitudinal(vLong, actions, driveMode, dtSeconds, coastResistance,
        engineSpeedLimit, engine.driveForceMultiplier());

    // 4. Smooth the handbrake grip factor toward its target (no jump on activate/release).
    float handbrakeTarget = actions.handbrake() ? DrivingTuning.HANDBRAKE_GRIP_MULTIPLIER : 1f;
    float alpha = 1f - (float) Math.exp(-dtSeconds / DrivingTuning.GRIP_TRANSITION_TAU);
    float nextHandbrakeFactor = handbrakeGripFactor + (handbrakeTarget - handbrakeGripFactor) * alpha;

    // 5. Lateral damping: exponential grip recovery in the chassis frame.
    float effectiveGrip = lateralGrip * nextHandbrakeFactor;
    float nextVLat = vLat * (float) Math.exp(-effectiveGrip * dtSeconds);

    // 6. Reconstruct world velocity with the OLD heading (velocity not rotated with the yaw).
    float nextVx = fx * nextVLong + rx * nextVLat;
    float nextVy = fy * nextVLong + ry * nextVLat;

    // 7. Bicycle yaw: the chassis turns with speed and effective steering.
    float nextHeading = headingDegrees() + yawDeltaDegrees(nextVLong, nextWheel, dtSeconds);

    // 8. Semi-implicit Euler: advance position once with the already-updated velocity.
    float nextX = x + nextVx * dtSeconds;
    float nextY = y + nextVy * dtSeconds;

    // Validate the complete next state before mutating anything, so a failed step is atomic.
    if (!Float.isFinite(nextVx) || !Float.isFinite(nextVy)
        || !Float.isFinite(nextX) || !Float.isFinite(nextY)
        || !Float.isFinite(nextWheel) || !Float.isFinite(nextHeading)) {
      throw new IllegalArgumentException("Astra advance must yield a finite state");
    }

    this.wheelAngleDegrees = nextWheel;
    this.targetWheelAngleDegrees = targetWheel;
    this.handbrakeGripFactor = nextHandbrakeFactor;
    this.velocityX = nextVx;
    this.velocityY = nextVy;
    this.x = nextX;
    this.y = nextY;
    this.heading = new Heading(nextHeading);
    engine.advance(nextVLong, effectiveThrottle, dtSeconds, driveMode == ReverseGear.DriveMode.REVERSE);
  }

  /**
   * Audio/transmission load follows the control that is actually driving: the throttle while
   * forward (unless a brake/handbrake overrides it) and the brake/reverse control while R is engaged
   * (unless the handbrake is the active brake). It never creates a second engine integration.
   */
  private static float engineThrottle(DrivingActions actions, ReverseGear.DriveMode mode) {
    if (actions.handbrake()) {
      return 0f;
    }
    if (mode == ReverseGear.DriveMode.REVERSE) {
      return actions.throttle() > 0f && actions.brake() <= 0f ? 0f : actions.brake();
    }
    return actions.brake() > 0f ? 0f : actions.throttle();
  }

  /** Immutable read view of the current state, for simulation and presentation. */
  public Snapshot snapshot() {
    return new Snapshot(x, y, heading, velocityX, velocityY,
        wheelAngleDegrees, targetWheelAngleDegrees, steeringPose(), brakingLights,
        reverseGear.engaged(), handbrakeHeld);
  }

  /** Draws the selected pose anchored so the visible center sits on Astra's world position. */
  public void draw(SpriteBatch batch, AstraSpriteSheet sprites) {
    draw(batch, sprites, ORIENTATION_UP_SCREEN_DEGREES);
  }

  /**
   * Draws the selected pose anchored on Astra's world position, rotated by {@code
   * orientationDegrees} around the same shared pivot. Full cell is drawn unflipped; no texture is
   * loaded here.
   */
  public void draw(SpriteBatch batch, AstraSpriteSheet sprites, float orientationDegrees) {
    drawPose(batch, sprites, steeringPose(), x, y, orientationDegrees, lightState());
  }

  /**
   * Draws a pose anchored so the visible center sits on the given world position, rotated by
   * {@code orientationDegrees} around the shared pivot. Static so a {@link Snapshot} (possibly
   * interpolated) can be drawn without mutating the live Astra or creating a second one.
   */
  public static void drawPose(SpriteBatch batch, AstraSpriteSheet sprites, SteeringPose pose,
      float x, float y, float orientationDegrees) {
    drawPose(batch, sprites, pose, x, y, orientationDegrees, LightState.NORMAL);
  }

  /** Brake-light-aware draw; layout, pivot and rotation are identical to the normal pose. */
  public static void drawPose(SpriteBatch batch, AstraSpriteSheet sprites, SteeringPose pose,
      float x, float y, float orientationDegrees, boolean brakingLights) {
    drawPose(batch, sprites, pose, x, y, orientationDegrees,
        brakingLights ? LightState.BRAKING : LightState.NORMAL);
  }

  /** OVE-111: explicit normal/braking/reverse light selection with the same shared layout. */
  public static void drawPose(SpriteBatch batch, AstraSpriteSheet sprites, SteeringPose pose,
      float x, float y, float orientationDegrees, LightState lightState) {
    Objects.requireNonNull(batch, "batch");
    Objects.requireNonNull(sprites, "sprites");
    Objects.requireNonNull(pose, "pose");
    Objects.requireNonNull(lightState, "lightState");
    if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(orientationDegrees)) {
      throw new IllegalArgumentException("Draw parameters must be finite");
    }
    TextureRegion region = sprites.region(pose, lightState);
    AstraSpriteLayout layout = sprites.layout();
    float width = layout.drawnCellWidthWorld();
    float height = layout.drawnCellHeightWorld();
    float originX = x + layout.originOffsetXWorld();
    float originY = y + layout.originOffsetYWorld();
    batch.draw(region, originX, originY,
        layout.pivotWorldX(), layout.pivotWorldY(),
        width, height, 1f, 1f, orientationDegrees);
  }

  /** Immutable snapshot of Astra's world state, for simulation and presentation. */
  public record Snapshot(
      float x,
      float y,
      Heading heading,
      float velocityX,
      float velocityY,
      float wheelAngleDegrees,
      float targetWheelAngleDegrees,
      SteeringPose steeringPose,
      boolean brakingLights,
      boolean reverseEngaged,
      boolean handbrakeHeld) {

    public Snapshot {
      if (!Float.isFinite(x) || !Float.isFinite(y)
          || !Float.isFinite(velocityX) || !Float.isFinite(velocityY)
          || !Float.isFinite(wheelAngleDegrees) || !Float.isFinite(targetWheelAngleDegrees)) {
        throw new IllegalArgumentException("Snapshot values must be finite");
      }
      Objects.requireNonNull(heading, "heading");
      Objects.requireNonNull(steeringPose, "steeringPose");
    }

    /** Compatibility view with brake lights off and no reverse/handbrake state. */
    public Snapshot(float x, float y, Heading heading, float velocityX, float velocityY,
        float wheelAngleDegrees, float targetWheelAngleDegrees, SteeringPose steeringPose) {
      this(x, y, heading, velocityX, velocityY, wheelAngleDegrees, targetWheelAngleDegrees,
          steeringPose, false, false, false);
    }

    /** Compatibility view with a brake-light flag and no reverse/handbrake state. */
    public Snapshot(float x, float y, Heading heading, float velocityX, float velocityY,
        float wheelAngleDegrees, float targetWheelAngleDegrees, SteeringPose steeringPose,
        boolean brakingLights) {
      this(x, y, heading, velocityX, velocityY, wheelAngleDegrees, targetWheelAngleDegrees,
          steeringPose, brakingLights, false, false);
    }

    public float headingDegrees() { return heading.degrees(); }

    /** OVE-111: presentation light selection with handbrake &gt; reverse &gt; service brake. */
    public LightState lightState() {
      if (handbrakeHeld) {
        return LightState.BRAKING;
      }
      if (reverseEngaged) {
        return LightState.REVERSE;
      }
      return brakingLights ? LightState.BRAKING : LightState.NORMAL;
    }

    /** Speed magnitude, in world units per second. */
    public float speed() { return (float) Math.hypot(velocityX, velocityY); }

    /** Forward (longitudinal) speed component. */
    public float longitudinalSpeed() { return velocityX * forwardX() + velocityY * forwardY(); }

    /** Lateral speed component (positive = right). */
    public float lateralSpeed() { return velocityX * rightX() + velocityY * rightY(); }

    /** Slip angle in degrees (0 at rest; positive = sliding right). */
    public float slipAngle() {
      return (float) Math.toDegrees(Math.atan2(lateralSpeed(), longitudinalSpeed()));
    }

    public float forwardX() { return heading.forwardX(); }
    public float forwardY() { return heading.forwardY(); }
    public float rightX() { return heading.rightX(); }
    public float rightY() { return heading.rightY(); }

    /** LibGDX {@code SpriteBatch} rotation for the snapshotted heading. */
    public float spriteRotationDegrees() { return heading.spriteRotationDegrees(); }

    /** Draws this snapshot's pose and light state at its heading (LibGDX rotation). */
    public void draw(SpriteBatch batch, AstraSpriteSheet sprites) {
      drawPose(batch, sprites, steeringPose, x, y, spriteRotationDegrees(), lightState());
    }
  }

  /** Moves {@code current} toward {@code target} by at most {@code maxStep} (approach/return). */
  static float approach(float current, float target, float maxStep) {
    float delta = target - current;
    if (delta > maxStep) {
      return current + maxStep;
    }
    if (delta < -maxStep) {
      return current - maxStep;
    }
    return target;
  }

  /**
   * Heading change (degrees) for one step from the bicycle model. Positive steering (right)
   * increases the heading (clockwise convention); the effective wheel angle is reduced continuously
   * at high speed by {@code 1/(1+(|vLong|/reference)²)}, and zero longitudinal speed yields zero
   * yaw so the chassis does not turn at rest.
   */
  static float yawDeltaDegrees(float vLong, float wheelAngleDegrees, float dtSeconds) {
    float ratio = Math.abs(vLong) / DrivingTuning.STEERING_REDUCTION_REFERENCE_SPEED;
    float effectiveWheel = wheelAngleDegrees / (1f + ratio * ratio);
    float yawRateRad = (vLong / DrivingTuning.WHEELBASE)
        * (float) Math.tan(Math.toRadians(effectiveWheel));
    return (float) Math.toDegrees(yawRateRad) * dtSeconds;
  }

  /**
   * Advances the signed chassis-forward speed {@code vLong} by {@code dtSeconds} for one step.
   *
   * <p><b>OVE-111 signed contract.</b> Forward drive only adds positive thrust when the car is not
   * already moving backward; a residual negative component is braked to zero first. Reverse drive
   * only adds negative thrust when the car is not already moving forward. Neither direction can
   * invert the velocity sign inside a step, so there is never an instantaneous flip. Brake and
   * handbrake dissipate either sign toward zero; coast resistance does the same. Reverse is capped
   * at {@link DrivingTuning#REVERSE_MAX_SPEED}. The lateral component is never touched here.
   */
  private static float stepLongitudinal(float vLong, DrivingActions actions,
      ReverseGear.DriveMode mode, float dtSeconds, float coastResistance, float engineSpeedLimit,
      float driveForceMultiplier) {
    boolean throttle = actions.throttle() > 0f;
    boolean brake = actions.brake() > 0f;
    boolean handbrake = actions.handbrake();
    boolean simultaneous = throttle && brake;

    if (handbrake || simultaneous) {
      float deceleration = (brake ? DrivingTuning.SERVICE_BRAKE : 0f)
          + (handbrake ? DrivingTuning.HANDBRAKE_EXTRA_BRAKE : 0f);
      return decelerateTowardZero(vLong, Math.max(deceleration, DrivingTuning.REST_EPSILON),
          dtSeconds);
    }

    if (mode == ReverseGear.DriveMode.REVERSE) {
      if (brake && !throttle) {
        if (vLong > 0f) {
          return decelerateTowardZero(vLong, DrivingTuning.SERVICE_BRAKE, dtSeconds);
        }
        float reverseCeiling = Math.min(DrivingTuning.REVERSE_MAX_SPEED, engineSpeedLimit);
        // Surface materials also moderate reverse acceleration. The blended motor ceiling is the
        // existing surface signal; it never reaches zero, so reverse can always creep off grass.
        float surfaceScale = Math.min(1f,
            engineSpeedLimit / DrivingTuning.MAX_ENGINE_SPEED);
        float next = vLong - DrivingTuning.REVERSE_ACCELERATION * surfaceScale
            * actions.brake() * dtSeconds;
        return Math.max(-reverseCeiling, next);
      }
      if (throttle && !brake) {
        return decelerateTowardZero(vLong, DrivingTuning.SERVICE_BRAKE, dtSeconds);
      }
      return decelerateTowardZero(vLong, coastResistance, dtSeconds);
    }

    if (throttle && !brake) {
      if (vLong < 0f) {
        // W/Up at nonzero reverse (for example a rebound) brakes that motion before forward thrust.
        return decelerateTowardZero(vLong, DrivingTuning.SERVICE_BRAKE, dtSeconds);
      }
      if (vLong < engineSpeedLimit) {
        float driveAcceleration = DrivingTuning.ACCELERATION * actions.throttle()
            * driveForceMultiplier;
        return Math.min(engineSpeedLimit, vLong + driveAcceleration * dtSeconds);
      }
      if (vLong > engineSpeedLimit) {
        return approach(vLong, engineSpeedLimit, coastResistance * dtSeconds);
      }
      return vLong; // at the surface ceiling
    }

    if (brake) {
      return decelerateTowardZero(vLong, DrivingTuning.SERVICE_BRAKE, dtSeconds);
    }
    return decelerateTowardZero(vLong, coastResistance, dtSeconds);
  }

  /** Reduces either sign of {@code speed} toward zero without crossing it; snaps small values. */
  private static float decelerateTowardZero(float speed, float deceleration, float dtSeconds) {
    float next;
    if (speed > 0f) {
      next = Math.max(0f, speed - deceleration * dtSeconds);
    } else if (speed < 0f) {
      next = Math.min(0f, speed + deceleration * dtSeconds);
    } else {
      next = 0f;
    }
    if (Math.abs(next) < DrivingTuning.REST_EPSILON) {
      return 0f;
    }
    return next;
  }

  private static float requireFinite(float value, String name) {
    if (!Float.isFinite(value)) {
      throw new IllegalArgumentException(name + " must be finite");
    }
    return value;
  }

  private static float clampSteering(float value) {
    return Math.max(-DrivingTuning.MAX_STEERING_DEGREES,
        Math.min(DrivingTuning.MAX_STEERING_DEGREES, value));
  }
}
