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
 * straight when released). At rest only wheels and pose change; the heading does not. The world
 * velocity is never rotated with the heading, so a slide is preserved. The pose derives from the
 * real wheel angle with a ±2° dead zone (counter-steer shows the real wheel direction in drift).
 * {@link #steerLeft()}, {@link #steerRight()} and {@link #straightenWheels()} remain compatibility
 * setters.
 *
 * <p><b>OVE-149: dynamic bicycle with weight.</b> The global lateral damping and kinematic yaw are
 * replaced by persistent chassis yaw, per-axle saturating slip forces sharing a combined
 * longitudinal/lateral budget, load transfer from the previous step's filtered acceleration,
 * traction-limited drive with genuine wheelspin recovery, and damped pitch/roll presentation.
 * See {@code docs/driving-model-ove-149.md} for the integration order, parameters and scenarios.
 * The three production atlases are unchanged; pitch/roll are visual transforms only.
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

  /** OVE-156 visual pitch foreshortening at |pitch| = 1 (no atlas row; gameplay pivot fixed). */
  public static final float PITCH_VISUAL_FORESHORTEN = 0.045f;

  /** OVE-156 visual roll width compression at |roll| = 1 (no atlas row; gameplay pivot fixed). */
  public static final float ROLL_VISUAL_COMPRESS = 0.035f;

  /** OVE-156 visual roll lean offset at |roll| = 1, world units (sprite only, never footprint). */
  public static final float ROLL_VISUAL_LEAN_WORLD = 1.2f;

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
  // OVE-149 dynamic state (see docs/driving-model-ove-149.md). Persistent yaw, load transfer from
  // the previous step's filtered acceleration, damped suspension and driven-wheel excess speed.
  private float yawRateRadPerSecond;
  // Transient contact-induced slip: stability assistance must progressively recover,
  // never replace the collision's authoritative linear/angular velocity in one tick.
  private float impactRecovery;
  private float impactFreedom;
  private float pitchNorm;
  private float pitchVelNormPerSecond;
  private float rollNorm;
  private float rollVelNormPerSecond;
  private float filteredAx;
  private float filteredAy;
  private float loadFrontFraction = DrivingTuning.STATIC_FRONT_LOAD_FRACTION;
  private float loadLeftFraction = 0.5f;
  private float frontSlipRad;
  private float rearSlipRad;
  private float wheelSpinExcess;
  private float rearSlipRatio;
  private final ReverseGear reverseGear = new ReverseGear();
  private final EngineTransmission engine = new EngineTransmission();
  private FuelTank fuel = new FuelTank(FuelTank.TRAINING, false);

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

  /** Persistent chassis yaw rate, rad/s (positive = clockwise/right). Zero at rest. */
  public float yawRateRadPerSecond() {
    return yawRateRadPerSecond;
  }

  /** Damped visual pitch, normalised [-1, 1] nominal (negative = nose dive under braking). */
  public float pitchNorm() {
    return pitchNorm;
  }

  /** Damped visual roll, normalised nominal (positive = leaning to the car's left/outside). */
  public float rollNorm() {
    return rollNorm;
  }

  /** Last front-axle slip angle, rad (telemetry for effects/tests). */
  public float frontSlipRad() {
    return frontSlipRad;
  }

  /** Last rear-axle slip angle, rad (telemetry for effects/tests). */
  public float rearSlipRad() {
    return rearSlipRad;
  }

  /** Driven-wheel longitudinal slip ratio, bounded [-1, 1]; 0 in grip. */
  public float rearSlipRatio() {
    return rearSlipRatio;
  }

  /** Driven-wheel equivalent ground speed, u/s (body speed plus spin excess). */
  public float wheelSpeedEquivalent() {
    return longitudinalSpeed() + wheelSpinExcess;
  }

  /** Current front-axle load fraction (conserved with the rear fraction; sum = 1). */
  public float loadFrontFraction() {
    return loadFrontFraction;
  }

  /** Current left-side load fraction (conserved with the right fraction; sum = 1). */
  public float loadLeftFraction() {
    return loadLeftFraction;
  }

  /**
   * OVE-158: applies a collision-corrected velocity without injecting spurious yaw. The solver
   * never rotates heading; the persistent yaw rate is damped so the resolved velocity does not
   * spin the car on the following steps, while genuine slide velocity is preserved.
   */
  public void applyCollisionVelocity(float velocityX, float velocityY) {
    setVelocity(velocityX, velocityY);
    if (impactRecovery == 0f) yawRateRadPerSecond *= 0.25f;
  }

  /** Apply a physically solved rigid impact. The driving models keep integrating the same
   * world velocity and clockwise angular velocity; gear selection is not altered. */
  public void applyRigidImpact(float vx, float vy, float yaw) {
    requireFinite(yaw, "impact yaw");
    float delta = (float) Math.hypot(vx - velocityX, vy - velocityY);
    float angularDelta = Math.abs(yaw - yawRateRadPerSecond);
    setVelocity(vx, vy);
    yawRateRadPerSecond = yaw;
    // Gentle surface contact should not alter the usual grip. Strong contacts progressively
    // saturate the stability assist, which otherwise damps lateral speed in ~0.125 s.
    impactRecovery = Math.max(impactRecovery, clamp(Math.max(delta / 140f, angularDelta / 1.4f), 0f, 1f));
    // A major slip/rotation unloads the tyre forces; minor manoeuvring contacts
    // retain normal control authority. Both quantities decay in simulation time.
    float severity = clamp(Math.max((delta - 150f) / 140f, (angularDelta - 2f) / 2f),0f,1f);
    impactFreedom = Math.max(impactFreedom, severity * severity * (3f - 2f * severity));
  }

  private void recoverImpact(float dt) {
    if (impactRecovery == 0f) return;
    float tau = DrivingTuning.IMPACT_RECOVERY_TAU
        + (DrivingTuning.IMPACT_HARD_RECOVERY_TAU - DrivingTuning.IMPACT_RECOVERY_TAU) * impactFreedom;
    impactRecovery *= (float)Math.exp(-dt / tau);
    impactFreedom *= (float)Math.exp(-dt / DrivingTuning.IMPACT_HARD_RECOVERY_TAU);
    if (impactRecovery < .01f) { impactRecovery = 0f; impactFreedom = 0f; }
  }

  /** OVE-158: real restart clears yaw, suspension, filtered acceleration, loads and wheelspin. */
  public void resetDynamics() {
    yawRateRadPerSecond = 0f;
    impactRecovery = 0f;
    impactFreedom = 0f;
    pitchNorm = 0f;
    pitchVelNormPerSecond = 0f;
    rollNorm = 0f;
    rollVelNormPerSecond = 0f;
    filteredAx = 0f;
    filteredAy = 0f;
    loadFrontFraction = DrivingTuning.STATIC_FRONT_LOAD_FRACTION;
    loadLeftFraction = 0.5f;
    frontSlipRad = 0f;
    rearSlipRad = 0f;
    wheelSpinExcess = 0f;
    rearSlipRatio = 0f;
  }

  /** Shared authoritative engine/transmission state for the Stage 1 snapshot. */
  public EngineTransmission.Snapshot engineSnapshot() {
    return engine.snapshot();
  }

  /** Configures a new session's tank; the same rules govern any vehicle using this powertrain. */
  public void configureFuel(FuelTank.Spec spec, boolean infinite) {
    fuel = new FuelTank(spec, infinite);
  }

  public FuelTank.Snapshot fuelSnapshot() { return fuel.snapshot(); }
  public void refuel() { fuel.refill(); }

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
  /**
   * OVE-149 dynamic advance (replaces the global lateral damping + kinematic yaw). One fixed step:
   * (1) wheels toward target; (2) decompose in the old chassis frame; (3) reverse-gear selection;
   * (4) loads from the <em>previous</em> filtered acceleration (one-step lag, no force↔load circle);
   * (5) per-axle slip angles and saturating tire forces sharing a combined longitudinal/lateral
   * budget (drive on the driven axle, braking demand scaling both caps, handbrake on the rear);
   * (6) integrate longitudinal/lateral velocity and persistent yaw once; (7) reconstruct world
   * velocity with the old heading and integrate position once; (8) update driven-wheel excess,
   * filtered acceleration and damped pitch/roll for the next step and for presentation. Straight
   * brake/coast ceilings keep their exact historic decel paths; only drive force is tire-limited.
   */
  public void advance(DrivingActions actions, float dtSeconds, float lateralGrip, float coastResistance,
      float engineSpeedLimit) {
    advance(actions, dtSeconds, lateralGrip, coastResistance, engineSpeedLimit, 0f);
  }

  /** Same contact/traction integration with an optional bounded forward aerodynamic input. */
  public void advance(DrivingActions actions, float dtSeconds, float lateralGrip, float coastResistance,
      float surfaceEngineLimit, float slipstreamCharge) {
    Objects.requireNonNull(actions, "actions");
    Slipstream.requireCharge(slipstreamCharge);
    if (!Float.isFinite(dtSeconds) || !Float.isFinite(lateralGrip) || !Float.isFinite(coastResistance)
        || !Float.isFinite(surfaceEngineLimit)) {
      throw new IllegalArgumentException("advance inputs must be finite");
    }
    if (dtSeconds < 0f || surfaceEngineLimit <= 0f || surfaceEngineLimit > DrivingTuning.MAX_ENGINE_SPEED) {
      throw new IllegalArgumentException("dtSeconds must be non-negative");
    }
    if (lateralGrip < 0f || coastResistance < 0f) {
      throw new IllegalArgumentException("lateralGrip and coastResistance must be non-negative");
    }
    // Surface penalties and reverse remain authoritative; a wake never overrides them. At
    // charge zero the original ceiling/force bits are unchanged.
    float longitudinal = velocityX * forwardX() + velocityY * forwardY();
    float charge = !reverseGear.engaged() && longitudinal > DrivingTuning.REST_EPSILON
        && surfaceEngineLimit >= DrivingTuning.MAX_ENGINE_SPEED - .25f ? slipstreamCharge : 0f;
    float engineSpeedLimit = Slipstream.effectiveCeiling(surfaceEngineLimit, charge);
    float forwardAssist = Slipstream.forwardForceMultiplier(charge);
    if (actions.stabilityControl()) {
      advanceStable(actions, dtSeconds, lateralGrip, coastResistance, engineSpeedLimit, forwardAssist);
      return;
    }

    brakingLights = actions.brake() > 0f || actions.handbrake();
    handbrakeHeld = actions.handbrake();
    if (dtSeconds == 0f) {
      return;
    }

    // 1. Wheels toward the steering target.
    float targetWheel = actions.steering() * DrivingTuning.MAX_STEERING_DEGREES;
    float nextWheel = approach(wheelAngleDegrees, targetWheel,
        DrivingTuning.STEERING_RESPONSE_DEGREES_PER_SECOND * dtSeconds);

    // 2. Decompose in the current (old) chassis frame.
    float fx = forwardX();
    float fy = forwardY();
    float rx = rightX();
    float ry = rightY();
    float vLong = velocityX * fx + velocityY * fy;
    float vLat = velocityX * rx + velocityY * ry;

    // 3. OVE-111 forward/reverse selection from the pre-step signed speed.
    ReverseGear.DriveMode driveMode = reverseGear.update(actions, vLong, dtSeconds);
    boolean reverseMode = driveMode == ReverseGear.DriveMode.REVERSE;
    boolean hasFuel = fuel.hasFuel();
    float effectiveThrottle = hasFuel ? engineThrottle(actions, driveMode) : 0f;

    // 4. Loads from the previous step's filtered acceleration (conserved, clamped positive).
    float loadF = clamp(DrivingTuning.STATIC_FRONT_LOAD_FRACTION
        - filteredAx * DrivingTuning.LONG_LOAD_TRANSFER_GAIN,
        DrivingTuning.MIN_AXLE_LOAD_FRACTION, 1f - DrivingTuning.MIN_AXLE_LOAD_FRACTION);
    float loadR = 1f - loadF;
    float loadL = clamp(0.5f + filteredAy * DrivingTuning.LAT_LOAD_TRANSFER_GAIN,
        DrivingTuning.MIN_SIDE_LOAD_FRACTION, 1f - DrivingTuning.MIN_SIDE_LOAD_FRACTION);
    float surfaceScale = lateralGrip / DrivingTuning.ASPHALT_LATERAL_GRIP;
    if (impactRecovery > 0f)
      surfaceScale *= 1f - (DrivingTuning.IMPACT_SPORT_GRIP_LOSS * impactRecovery + .37f * impactFreedom);

    // Handbrake grip factor smoothed toward its target (rear axle only, OVE-149).
    float handbrakeTarget = actions.handbrake() ? DrivingTuning.HANDBRAKE_GRIP_MULTIPLIER : 1f;
    float hbAlpha = 1f - (float) Math.exp(-dtSeconds / DrivingTuning.GRIP_TRANSITION_TAU);
    float nextHandbrakeFactor = handbrakeGripFactor + (handbrakeTarget - handbrakeGripFactor) * hbAlpha;

    // Longitudinal demand table mirroring the historic stepLongitudinal branches. Drive force is
    // tire-limited below; brake/coast/handbrake decel stays an exact drag toward zero.
    boolean throttleOn = actions.throttle() > 0f;
    boolean brakeOn = actions.brake() > 0f;
    boolean handbrakeOn = actions.handbrake();
    boolean simultaneous = throttleOn && brakeOn;
    float driveDemand = 0f;
    boolean driveActive = false;
    boolean forwardDriveClamp = false;
    boolean reverseDriveClamp = false;
    boolean hasDragToZero = false;
    float dragToZeroMag = 0f;
    boolean hasCeilingApproach = false;
    float brakeDemandMag = 0f;
    if (!hasFuel) {
      // S can be reverse motor demand when R is selected, but at zero fuel it must never
      // generate thrust. Deliberate brake/handbrake and steering remain available.
      boolean serviceBrake = unpoweredServiceBrake(actions, reverseMode);
      dragToZeroMag = unpoweredDrag(actions, reverseMode, coastResistance);
      hasDragToZero = true;
      brakeDemandMag = serviceBrake || handbrakeOn ? dragToZeroMag : 0f;
    } else if (handbrakeOn || simultaneous) {
      dragToZeroMag = (brakeOn ? DrivingTuning.SERVICE_BRAKE : 0f)
          + (handbrakeOn ? DrivingTuning.HANDBRAKE_EXTRA_BRAKE : 0f);
      hasDragToZero = true;
      brakeDemandMag = dragToZeroMag;
    } else if (reverseMode) {
      if (brakeOn && !throttleOn && vLong > 0f) {
        // S still braking residual forward motion in R: dissipate first, never invert in one step.
        dragToZeroMag = DrivingTuning.SERVICE_BRAKE;
        hasDragToZero = true;
        brakeDemandMag = dragToZeroMag;
      } else if (brakeOn && !throttleOn) {
        float surfaceScaleEngine = Math.min(1f, engineSpeedLimit / DrivingTuning.MAX_ENGINE_SPEED);
        driveDemand = -DrivingTuning.REVERSE_ACCELERATION * surfaceScaleEngine * actions.brake();
        driveActive = true;
        reverseDriveClamp = true;
      } else if (throttleOn && !brakeOn) {
        dragToZeroMag = DrivingTuning.SERVICE_BRAKE;
        hasDragToZero = true;
        brakeDemandMag = dragToZeroMag;
      } else {
        dragToZeroMag = coastResistance;
        hasDragToZero = true;
      }
    } else if (throttleOn && !brakeOn) {
      if (vLong < 0f) {
        dragToZeroMag = DrivingTuning.SERVICE_BRAKE;
        hasDragToZero = true;
        brakeDemandMag = dragToZeroMag;
      } else if (vLong < engineSpeedLimit) {
        driveDemand = DrivingTuning.ACCELERATION * actions.throttle()
            * engine.driveForceMultiplier() * forwardAssist;
        driveActive = true;
        forwardDriveClamp = true;
      } else if (vLong > engineSpeedLimit) {
        hasCeilingApproach = true;
      }
    } else if (brakeOn) {
      dragToZeroMag = DrivingTuning.SERVICE_BRAKE;
      hasDragToZero = true;
      brakeDemandMag = dragToZeroMag;
    } else {
      dragToZeroMag = coastResistance;
      hasDragToZero = true;
    }

    // 5. Per-axle slip angles and saturating tire forces with a shared budget.
    float speed = (float) Math.hypot(vLong, vLat);
    float lowFactor = clamp(speed / (DrivingTuning.LOW_SPEED_EPSILON * 4f), 0f, 1f);
    float vDen = Math.abs(vLong) < DrivingTuning.LOW_SPEED_EPSILON
        ? (vLong < 0f ? -DrivingTuning.LOW_SPEED_EPSILON : DrivingTuning.LOW_SPEED_EPSILON) : vLong;
    float steerRatio = Math.abs(vLong) / DrivingTuning.STEERING_REDUCTION_REFERENCE_SPEED;
    float deltaEffRad = (float) Math.toRadians(nextWheel / (1f + steerRatio * steerRatio));
    float vLatF = vLat + DrivingTuning.FRONT_AXLE_DISTANCE * yawRateRadPerSecond;
    float vLatR = vLat - DrivingTuning.REAR_AXLE_DISTANCE * yawRateRadPerSecond;
    // Slip measured against the direction of travel: atan(vLat/|vLong|) is continuous through
    // zero (unlike atan2, which jumps by pi in reverse), and the wheel-angle term flips sign
    // with the rolling direction, so positive delta in reverse yields a leftward front force
    // and negative yaw acceleration immediately (OVE-151). At standstill sign(0)=0 disarms it.
    float absDen = Math.abs(vDen);
    float travelSign = vLong == 0f ? 0f : Math.signum(vLong);
    float alphaF = (float) Math.atan(vLatF / absDen) - travelSign * deltaEffRad;
    float alphaR = (float) Math.atan(vLatR / absDen);
    float totalCap = DrivingTuning.MAX_LATERAL_ACCEL * surfaceScale;
    float brakeUtil = (brakeDemandMag > 0f && totalCap > 0f)
        ? clamp(brakeDemandMag / totalCap, 0f, 1f) : 0f;
    float brakeFactor = 1f - DrivingTuning.BRAKE_BUDGET_CONSUMPTION * brakeUtil * brakeUtil;
    float capF = totalCap * loadF * brakeFactor;
    float capR = totalCap * loadR * brakeFactor * nextHandbrakeFactor;
    // Explicit-step stability guard: at very low longitudinal speed the slip stiffness would
    // overshoot vLat across zero within one fixed step; soften it smoothly (caps unchanged).
    float stabFactor = Math.abs(vDen)
        / (Math.abs(vDen) + (DrivingTuning.FRONT_CORNERING_STIFFNESS
            + DrivingTuning.REAR_CORNERING_STIFFNESS) * dtSeconds);
    float kF = DrivingTuning.FRONT_CORNERING_STIFFNESS * surfaceScale
        * (loadF / DrivingTuning.STATIC_FRONT_LOAD_FRACTION) * lowFactor * stabFactor;
    float kR = DrivingTuning.REAR_CORNERING_STIFFNESS * surfaceScale
        * (loadR / (1f - DrivingTuning.STATIC_FRONT_LOAD_FRACTION)) * lowFactor * stabFactor
        * nextHandbrakeFactor;
    float fyFLin = -kF * alphaF;
    float fyRLin = -kR * alphaR;
    float fyF = saturate(fyFLin, capF);
    float fyR = saturate(fyRLin, capR);
    float fxDrive = 0f;
    if (driveActive && driveDemand != 0f) {
      float remF = (float) Math.sqrt(Math.max(capF * capF - fyF * fyF, 0f));
      float remR = (float) Math.sqrt(Math.max(capR * capR - fyR * fyR, 0f));
      float driveAxisCap = DrivingTuning.REAR_DRIVE ? capR : capF;
      float driveAxisLateralForce = DrivingTuning.REAR_DRIVE ? fyR : fyF;
      float lateralUtilization = driveAxisCap > 0.001f
          ? clamp(driveAxisLateralForce / driveAxisCap, -1f, 1f) : 0f;
      float driveBudget = driveAxisCap * DrivingTuning.DRIVE_TRACTION_BUDGET_RATIO
          * (float) Math.sqrt(Math.max(1f - lateralUtilization * lateralUtilization, 0f));
      float remaining = DrivingTuning.REAR_DRIVE ? Math.min(remR, driveBudget)
          : Math.min(remF, driveBudget);
      fxDrive = clamp(driveDemand, -remaining, remaining);
    }
    float ay = fyF + fyR;
    float reverseBlend = clamp(-vLong / 30f, 0f, 1f);
    if (reverseBlend > 0f) {
      ay -= DrivingTuning.REVERSE_LATERAL_DAMPING * reverseBlend * vLat;
    }

    // Persistent yaw with passive damping plus a bounded soft assist when the rear saturates.
    float yawAccel = (DrivingTuning.FRONT_AXLE_DISTANCE * fyF
        - DrivingTuning.REAR_AXLE_DISTANCE * fyR) / DrivingTuning.YAW_INERTIA_SCALE
        - DrivingTuning.YAW_DAMPING * yawRateRadPerSecond
        - DrivingTuning.REVERSE_YAW_DAMPING_EXTRA * reverseBlend * yawRateRadPerSecond;
    float utilR = capR > 0.001f ? Math.abs(fyRLin) / capR : 0f;
    float excessR = Math.max(0f, utilR - 1f);
    if (excessR > 0f) {
      yawAccel += clamp(-DrivingTuning.DRIFT_ASSIST_GAIN * excessR * yawRateRadPerSecond,
          -DrivingTuning.DRIFT_ASSIST_MAX_ACCEL, DrivingTuning.DRIFT_ASSIST_MAX_ACCEL);
    }
    // A positive slip means velocity points right of the nose. Rotate toward it on
    // lift-off, with more freedom under power. Keep tyre forces and wheel angles physical.
    float slip = (float) Math.atan2(vLat, Math.max(vLong, 1f));
    float fast = clamp((vLong - DrivingTuning.FAST_YAW_START_SPEED)
        / (DrivingTuning.FAST_YAW_FULL_SPEED - DrivingTuning.FAST_YAW_START_SPEED), 0f, 1f);
    fast = fast * fast * (3f - 2f * fast);
    float forward = clamp(vLong / 100f, 0f, 1f);
    float steering = nextWheel / DrivingTuning.MAX_STEERING_DEGREES;
    float counter = clamp(steering * slip * 8f, 0f, 1f);
    float recovery = Math.max(fast, Math.max(counter, 1f - effectiveThrottle));
    float grip = forward * clamp(surfaceScale, 0f, 1f) * nextHandbrakeFactor;
    float damping = grip * (1f + 3f * recovery);
    float pathRate = ay / Math.max(vLong, 100f);
    yawAccel += damping * (pathRate - yawRateRadPerSecond)
        + grip * (3f + 12f * recovery) * slip;
    // During a violent contact the chassis' angular momentum dominates. Tyre
    // alignment, drift and reverse assists gradually regain authority with grip.
    // The impact branch is passive: it cannot add rotational energy.
    if (impactRecovery > 0f) {
      float passiveYawAccel = -DrivingTuning.IMPACT_HARD_YAW_DAMPING * yawRateRadPerSecond;
      yawAccel += (passiveYawAccel - yawAccel) * impactFreedom;
    }
    float yawLimit = Math.max(3.5f, Math.abs(yawRateRadPerSecond)
        * (float)Math.exp(-dtSeconds * (DrivingTuning.IMPACT_YAW_DAMPING + (DrivingTuning.IMPACT_HARD_YAW_DAMPING - DrivingTuning.IMPACT_YAW_DAMPING) * impactFreedom)));
    if (impactRecovery == 0f) yawLimit = 3.5f;
    float nextYawRate = clamp(yawRateRadPerSecond + yawAccel * dtSeconds, -yawLimit, yawLimit);
    float nextHeading = headingDegrees() + (float) Math.toDegrees(nextYawRate) * dtSeconds;

    // 6. Integrate chassis velocities once; drags/ceilings keep their historic exact paths.
    float nextVLong = vLong + fxDrive * dtSeconds;
    if (forwardDriveClamp) {
      nextVLong = Math.min(engineSpeedLimit, nextVLong);
    } else if (reverseDriveClamp) {
      float floor = -Math.min(DrivingTuning.REVERSE_MAX_SPEED, engineSpeedLimit);
      nextVLong = Math.max(floor, nextVLong);
    }
    if (hasDragToZero) {
      nextVLong = decelerateTowardZero(nextVLong, dragToZeroMag, dtSeconds);
    } else if (hasCeilingApproach) {
      nextVLong = approach(nextVLong, engineSpeedLimit, coastResistance * dtSeconds);
    }
    float nextVLat = vLat + ay * dtSeconds;
    if (!hasFuel) {
      // With no motor, the tyre integration must never sustain numerical sideways creep.
      // Cap the resulting kinetic speed by the passive/brake drag budget without applying
      // longitudinal braking twice or changing the normal powered handling model.
      float passiveScale = passiveVelocityScale(speed, nextVLong, nextVLat,
          dragToZeroMag, dtSeconds);
      nextVLong *= passiveScale;
      nextVLat *= passiveScale;
    }
    // Clear residual slide at rest so atan2 cannot report a sideways drift after stopping.
    if (hasDragToZero && nextVLong == 0f && Math.abs(nextVLat) < DrivingTuning.REST_EPSILON) {
      nextVLat = 0f;
      if (impactRecovery == 0f) {
        nextYawRate = 0f;
        nextHeading = headingDegrees();
      }
    }
    // Driven-wheel excess: unmet demand spins the wheel, grip/lift-off recovers it progressively.
    float unmet = driveDemand - fxDrive;
    float nextSpin = wheelSpinExcess + unmet * DrivingTuning.SPIN_BUILD_RATE * dtSeconds;
    float decayRate = DrivingTuning.SPIN_RECOVERY_RATE * (driveDemand == 0f ? 1f : 0.45f);
    nextSpin -= nextSpin * decayRate * dtSeconds;
    nextSpin = clamp(nextSpin, -DrivingTuning.SPIN_MAX_EXCESS, DrivingTuning.SPIN_MAX_EXCESS);
    float wheelSpeed = nextVLong + nextSpin;
    float spinDenom = Math.max(Math.max(Math.abs(nextVLong), Math.abs(wheelSpeed)),
        DrivingTuning.SPIN_DENOMINATOR);
    float nextSlipRatio = spinDenom > 0f ? nextSpin / spinDenom : 0f;

    // 7. Reconstruct with the OLD heading; integrate position once (semi-implicit Euler).
    float nextVx = fx * nextVLong + rx * nextVLat;
    float nextVy = fy * nextVLong + ry * nextVLat;
    float nextX = x + nextVx * dtSeconds;
    float nextY = y + nextVy * dtSeconds;

    // 8. Filtered acceleration and damped suspension for the next step / presentation.
    float axInst = (nextVLong - vLong) / dtSeconds;
    float ayInst = (nextVLat - vLat) / dtSeconds;
    float filtAlpha = 1f - (float) Math.exp(-dtSeconds / DrivingTuning.ACCEL_FILTER_TAU);
    float nextFiltAx = clamp(filteredAx + (axInst - filteredAx) * filtAlpha,
        -DrivingTuning.MAX_FILTERED_ACCEL, DrivingTuning.MAX_FILTERED_ACCEL);
    float nextFiltAy = clamp(filteredAy + (ayInst - filteredAy) * filtAlpha,
        -DrivingTuning.MAX_FILTERED_ACCEL, DrivingTuning.MAX_FILTERED_ACCEL);
    float pitchTarget = clamp(nextFiltAx * DrivingTuning.PITCH_TARGET_GAIN, -1f, 1f);
    float pitchAccel = -DrivingTuning.PITCH_SPRING_STIFFNESS * (pitchNorm - pitchTarget)
        - DrivingTuning.PITCH_DAMPING * pitchVelNormPerSecond;
    float nextPitchVel = pitchVelNormPerSecond + pitchAccel * dtSeconds;
    float nextPitch = pitchNorm + nextPitchVel * dtSeconds;
    float rollTarget = clamp(nextFiltAy * DrivingTuning.ROLL_TARGET_GAIN, -1f, 1f);
    float rollAccel = -DrivingTuning.ROLL_SPRING_STIFFNESS * (rollNorm - rollTarget)
        - DrivingTuning.ROLL_DAMPING * rollVelNormPerSecond;
    float nextRollVel = rollVelNormPerSecond + rollAccel * dtSeconds;
    float nextRoll = rollNorm + nextRollVel * dtSeconds;

    if (!Float.isFinite(nextVx) || !Float.isFinite(nextVy)
        || !Float.isFinite(nextX) || !Float.isFinite(nextY)
        || !Float.isFinite(nextWheel) || !Float.isFinite(nextHeading)
        || !Float.isFinite(nextYawRate) || !Float.isFinite(nextVLong) || !Float.isFinite(nextVLat)
        || !Float.isFinite(nextPitch) || !Float.isFinite(nextPitchVel)
        || !Float.isFinite(nextRoll) || !Float.isFinite(nextRollVel)
        || !Float.isFinite(nextFiltAx) || !Float.isFinite(nextFiltAy)
        || !Float.isFinite(nextSpin) || !Float.isFinite(nextSlipRatio)
        || !Float.isFinite(alphaF) || !Float.isFinite(alphaR)) {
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
    this.yawRateRadPerSecond = nextYawRate;
    recoverImpact(dtSeconds);
    this.pitchNorm = nextPitch;
    this.pitchVelNormPerSecond = nextPitchVel;
    this.rollNorm = nextRoll;
    this.rollVelNormPerSecond = nextRollVel;
    this.filteredAx = nextFiltAx;
    this.filteredAy = nextFiltAy;
    this.loadFrontFraction = loadF;
    this.loadLeftFraction = loadL;
    this.frontSlipRad = alphaF;
    this.rearSlipRad = alphaR;
    this.wheelSpinExcess = nextSpin;
    this.rearSlipRatio = nextSlipRatio;
    engine.advance(nextVLong, effectiveThrottle, dtSeconds, reverseMode, wheelSpeed, nextSlipRatio);
    fuel.consume(dtSeconds, effectiveThrottle);
  }

  /** Original main driving model, selected explicitly by the stability toggle. */
  private void advanceStable(DrivingActions actions, float dtSeconds, float lateralGrip, float coastResistance,
      float engineSpeedLimit, float forwardAssist) {
    Objects.requireNonNull(actions, "actions");
    if (!Float.isFinite(dtSeconds) || !Float.isFinite(lateralGrip) || !Float.isFinite(coastResistance)
        || !Float.isFinite(engineSpeedLimit)) {
      throw new IllegalArgumentException("advance inputs must be finite");
    }
    if (dtSeconds < 0f || engineSpeedLimit <= 0f || engineSpeedLimit > DrivingTuning.MAX_ENGINE_SPEED + Slipstream.MAX_BONUS_WORLD) {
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
    float targetWheel = actions.steering() * DrivingTuning.STABLE_MAX_STEERING_DEGREES;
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
    boolean hasFuel = fuel.hasFuel();
    float effectiveThrottle = hasFuel ? engineThrottle(actions, driveMode) : 0f;
    float nextVLong = hasFuel
        ? stepLongitudinal(vLong, actions, driveMode, dtSeconds, coastResistance,
            engineSpeedLimit, engine.driveForceMultiplier() * forwardAssist
            * (1f - DrivingTuning.IMPACT_STABLE_DRIVE_LOSS * impactRecovery))
        : unpoweredLongitudinal(vLong, actions, driveMode, dtSeconds, coastResistance);

    // 4. Smooth the handbrake grip factor toward its target (no jump on activate/release).
    float handbrakeTarget = actions.handbrake() ? DrivingTuning.HANDBRAKE_GRIP_MULTIPLIER : 1f;
    float alpha = 1f - (float) Math.exp(-dtSeconds / DrivingTuning.GRIP_TRANSITION_TAU);
    float nextHandbrakeFactor = handbrakeGripFactor + (handbrakeTarget - handbrakeGripFactor) * alpha;

    // 5. Lateral damping: exponential grip recovery in the chassis frame.
    float effectiveGrip = lateralGrip * nextHandbrakeFactor;
    if (impactRecovery > 0f)
      effectiveGrip *= 1f - (DrivingTuning.IMPACT_STABLE_GRIP_LOSS * impactRecovery + .16f * impactFreedom);
    float nextVLat = vLat * (float) Math.exp(-effectiveGrip * dtSeconds);
    if (!hasFuel) {
      float passiveScale = passiveVelocityScale((float) Math.hypot(vLong, vLat),
          nextVLong, nextVLat,
          unpoweredDrag(actions, driveMode == ReverseGear.DriveMode.REVERSE, coastResistance),
          dtSeconds);
      nextVLong *= passiveScale;
      nextVLat *= passiveScale;
    }

    // 6. Reconstruct world velocity with the OLD heading (velocity not rotated with the yaw).
    float nextVx = fx * nextVLong + rx * nextVLat;
    float nextVy = fy * nextVLong + ry * nextVLat;

    // 7. Bicycle yaw: the chassis turns with speed and effective steering.
    float steeringDelta = stableYawDeltaDegrees(nextVLong, nextWheel, dtSeconds);
    float nextYawRate = (float)Math.toRadians(steeringDelta) / dtSeconds;
    float nextHeading = headingDegrees() + steeringDelta;
    if (impactRecovery > 0f) {
      // Exponential relaxation toward the tyre/steering target. The lower surface grip of
      // sand/grass also makes angular recovery slower, instead of snapping to heading.
      float damping = (DrivingTuning.IMPACT_YAW_RECOVERED_DAMPING
          + (DrivingTuning.IMPACT_YAW_DAMPING - DrivingTuning.IMPACT_YAW_RECOVERED_DAMPING)
              * impactRecovery
          + (DrivingTuning.IMPACT_HARD_YAW_DAMPING - DrivingTuning.IMPACT_YAW_DAMPING) * impactFreedom)
          * clamp(lateralGrip / DrivingTuning.ASPHALT_LATERAL_GRIP, .25f, 1f);
      // Reduce the steering target while the chassis is rotating freely. In
      // particular countersteering must not instantly cancel a contact impulse.
      nextYawRate *= 1f - impactFreedom;
      nextYawRate += (yawRateRadPerSecond - nextYawRate) * (float)Math.exp(-damping * dtSeconds);
      nextHeading = headingDegrees() + (float)Math.toDegrees(nextYawRate) * dtSeconds;
    }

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
    // Clear sport-model memory so toggling back cannot revive an earlier drift or wheelspin.
    yawRateRadPerSecond = nextYawRate;
    recoverImpact(dtSeconds);
    wheelSpinExcess = rearSlipRatio = frontSlipRad = rearSlipRad = 0f;
    filteredAx = filteredAy = pitchNorm = pitchVelNormPerSecond = rollNorm = rollVelNormPerSecond = 0f;
    loadFrontFraction = DrivingTuning.STATIC_FRONT_LOAD_FRACTION;
    loadLeftFraction = 0.5f;
    engine.advance(nextVLong, effectiveThrottle, dtSeconds, driveMode == ReverseGear.DriveMode.REVERSE);
    fuel.consume(dtSeconds, effectiveThrottle);
  }

  static float stableYawDeltaDegrees(float vLong, float wheelAngleDegrees, float dtSeconds) {
    float ratio = Math.abs(vLong) / DrivingTuning.STABLE_STEERING_REFERENCE_SPEED;
    float effectiveWheel = wheelAngleDegrees / (1f + ratio * ratio);
    float yawRateRad = (vLong / DrivingTuning.WHEELBASE)
        * (float) Math.tan(Math.toRadians(effectiveWheel));
    return (float) Math.toDegrees(yawRateRad) * dtSeconds;
  }

  private static float unpoweredLongitudinal(float vLong, DrivingActions actions,
      ReverseGear.DriveMode mode, float dtSeconds, float coastResistance) {
    return decelerateTowardZero(vLong,
        unpoweredDrag(actions, mode == ReverseGear.DriveMode.REVERSE, coastResistance), dtSeconds);
  }

  private static boolean unpoweredServiceBrake(DrivingActions actions, boolean reverseMode) {
    return actions.brake() > 0f || (reverseMode && actions.throttle() > 0f);
  }

  private static float unpoweredDrag(DrivingActions actions, boolean reverseMode, float coastResistance) {
    float braking = (unpoweredServiceBrake(actions, reverseMode) ? DrivingTuning.SERVICE_BRAKE : 0f)
        + (actions.handbrake() ? DrivingTuning.HANDBRAKE_EXTRA_BRAKE : 0f);
    return braking > 0f ? braking : coastResistance;
  }

  private static float passiveVelocityScale(float oldSpeed, float longitudinal, float lateral,
      float drag, float dtSeconds) {
    float maxPassiveSpeed = Math.max(0f, oldSpeed - drag * dtSeconds);
    float integratedSpeed = (float) Math.hypot(longitudinal, lateral);
    return integratedSpeed > maxPassiveSpeed && integratedSpeed > 0f
        ? maxPassiveSpeed / integratedSpeed : 1f;
  }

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

  /** Smooth saturating tire curve: linear stiffness near zero, asymptote at {@code cap}. */
  private static float saturate(float linearForce, float cap) {
    if (!(cap > 0f) || !Float.isFinite(linearForce)) {
      return 0f;
    }
    float ratio = linearForce / cap;
    return linearForce / (float) Math.sqrt(1.0 + (double) ratio * (double) ratio);
  }

  private static float clamp(float value, float min, float max) {
    return Math.max(min, Math.min(max, value));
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
        reverseGear.engaged(), handbrakeHeld, yawRateRadPerSecond, pitchNorm, rollNorm,
        frontSlipRad, rearSlipRad, rearSlipRatio, wheelSpeedEquivalent(),
        loadFrontFraction, loadLeftFraction);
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
    drawPose(batch, sprites, steeringPose(), x, y, orientationDegrees, lightState(),
        pitchNorm, rollNorm);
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
    drawPose(batch, sprites, pose, x, y, orientationDegrees, lightState, 0f, 0f);
  }

  /**
   * OVE-156 suspension set selection (pure): dominant axis wins. Dive uses negative pitch
   * (braking dive only; squat has no auxiliary set and keeps the transform fallback), positive
   * roll leans the body left, negative roll leans it right. Hysteresis keeps {@code previous}
   * while its magnitude stays above the exit band. Returns {@code null} for no overlay.
   */
  public static AstraSuspensionSheet.FrameSet suspensionSet(float pitchNorm, float rollNorm,
      AstraSuspensionSheet.FrameSet previous) {
    if (!Float.isFinite(pitchNorm) || !Float.isFinite(rollNorm)) {
      throw new IllegalArgumentException("Suspension norms must be finite");
    }
    AstraSuspensionSheet.FrameSet best = null;
    float bestMag = 0f;
    float diveMag = -pitchNorm;
    if (diveMag > bestMag) {
      bestMag = diveMag;
      best = AstraSuspensionSheet.FrameSet.NOSE_DIVE;
    }
    if (rollNorm > bestMag) {
      bestMag = rollNorm;
      best = AstraSuspensionSheet.FrameSet.ROLL_LEFT;
    }
    if (-rollNorm > bestMag) {
      bestMag = -rollNorm;
      best = AstraSuspensionSheet.FrameSet.ROLL_RIGHT;
    }
    if (best != null && bestMag >= DrivingTuning.BODY_POSE_ENTER) {
      return best;
    }
    if (previous != null && suspensionMagnitude(previous, pitchNorm, rollNorm)
        >= DrivingTuning.BODY_POSE_EXIT) {
      return previous;
    }
    return null;
  }

  private static float suspensionMagnitude(AstraSuspensionSheet.FrameSet set,
      float pitchNorm, float rollNorm) {
    return switch (set) {
      case NOSE_DIVE -> -pitchNorm;
      case ROLL_LEFT -> rollNorm;
      case ROLL_RIGHT -> -rollNorm;
    };
  }

  /**
   * OVE-156 (final PO matrix): selects exactly ONE body pose per frame. When a validated
   * auxiliary set is selected by the physical pitch/roll, that set's frame for the same
   * steering pose is the only full-car draw (no alpha overlay of two cars); lit lamps are then
   * composed from localized cached patches of the base braking/reverse frame over the rear
   * lamp housings. Rotation always comes from {@code orientationDegrees} (the physical
   * heading); auxiliary art faces +Y and is never a pre-rotated heading pose. With no selected
   * set (neutral/squat) or no auxiliary sheet, the base sprite plus subtle transforms applies.
   */
  public static void drawPose(SpriteBatch batch, AstraSpriteSheet sprites,
      AstraSuspensionSheet suspension, SteeringPose pose,
      float x, float y, float orientationDegrees, LightState lightState,
      float pitchNorm, float rollNorm) {
    drawPose(batch, sprites, suspension, pose, x, y, orientationDegrees, lightState,
        pitchNorm, rollNorm, null);
  }

  /** Draws with the latched pose to keep transitions out of the threshold band. */
  public static void drawPose(SpriteBatch batch, AstraSpriteSheet sprites,
      AstraSuspensionSheet suspension, SteeringPose pose,
      float x, float y, float orientationDegrees, LightState lightState,
      float pitchNorm, float rollNorm, AstraSuspensionSheet.FrameSet previousSet) {
    Objects.requireNonNull(batch, "batch");
    Objects.requireNonNull(sprites, "sprites");
    Objects.requireNonNull(pose, "pose");
    Objects.requireNonNull(lightState, "lightState");
    AstraSuspensionSheet.FrameSet set = (suspension != null && suspension.available())
        ? suspensionSet(pitchNorm, rollNorm, previousSet) : null;
    if (set == null) {
      drawPose(batch, sprites, pose, x, y, orientationDegrees, lightState, pitchNorm, rollNorm);
      return;
    }
    if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(orientationDegrees)) {
      throw new IllegalArgumentException("Draw parameters must be finite");
    }
    AstraSpriteLayout layout = sprites.layout();
    float originX = x + layout.originOffsetXWorld();
    float originY = y + layout.originOffsetYWorld();
    batch.draw(suspension.region(set, pose), originX, originY,
        layout.pivotWorldX(), layout.pivotWorldY(),
        layout.drawnCellWidthWorld(), layout.drawnCellHeightWorld(),
        1f, 1f, orientationDegrees);
    if (lightState == LightState.NORMAL) {
      return;
    }
    float scale = layout.scaleWorldPerPixel();
    // Per-body lamp rectangles (Astra's three boxes or the Porsche's two, OVE-175).
    int[][] lampBoxes = sprites.lampBoxes();
    for (int box = 0; box < lampBoxes.length; box++) {
      int[] b = lampBoxes[box];
      float fromLeft = b[0] * scale;
      float fromBottom = (AstraSpriteSheet.CELL_HEIGHT - (b[3] + 1)) * scale;
      batch.draw(sprites.lampPatch(pose, lightState, box),
          originX + fromLeft, originY + fromBottom,
          layout.pivotWorldX() - fromLeft, layout.pivotWorldY() - fromBottom,
          (b[2] - b[0] + 1) * scale, (b[3] - b[1] + 1) * scale,
          1f, 1f, orientationDegrees);
    }
  }

  /**
   * OVE-156: draws the single production sprite for {@code pose}/{@code lightState} with subtle
   * pitch/roll visual transforms around the shared ground pivot. Pitch foreshortens the projected
   * length, roll compresses the width and leans the sprite by at most
   * {@link #ROLL_VISUAL_LEAN_WORLD} world units; heading, footprint, camera and particle ground
   * points are untouched. Used directly when no auxiliary sheet is available.
   */
  public static void drawPose(SpriteBatch batch, AstraSpriteSheet sprites, SteeringPose pose,
      float x, float y, float orientationDegrees, LightState lightState,
      float pitchNorm, float rollNorm) {
    Objects.requireNonNull(batch, "batch");
    Objects.requireNonNull(sprites, "sprites");
    Objects.requireNonNull(pose, "pose");
    Objects.requireNonNull(lightState, "lightState");
    if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(orientationDegrees)
        || !Float.isFinite(pitchNorm) || !Float.isFinite(rollNorm)) {
      throw new IllegalArgumentException("Draw parameters must be finite");
    }
    TextureRegion region = sprites.region(pose, lightState);
    AstraSpriteLayout layout = sprites.layout();
    float width = layout.drawnCellWidthWorld();
    float height = layout.drawnCellHeightWorld();
    float clampedPitch = clamp(pitchNorm, -1.3f, 1.3f);
    float clampedRoll = clamp(rollNorm, -1.3f, 1.3f);
    float scaleY = 1f - PITCH_VISUAL_FORESHORTEN * Math.abs(clampedPitch);
    float scaleX = 1f - ROLL_VISUAL_COMPRESS * Math.abs(clampedRoll);
    // Lean along the car's right axis in world space (heading = -sprite rotation); positive
    // roll leans the sprite to the car's left (outside of a right turn), hence the sign.
    double headingRad = Math.toRadians(-orientationDegrees);
    float rightX = (float) Math.cos(headingRad);
    float rightY = (float) -Math.sin(headingRad);
    float lean = -clampedRoll * ROLL_VISUAL_LEAN_WORLD;
    float originX = x + layout.originOffsetXWorld() + rightX * lean;
    float originY = y + layout.originOffsetYWorld() + rightY * lean;
    batch.draw(region, originX, originY,
        layout.pivotWorldX(), layout.pivotWorldY(),
        width, height, scaleX, scaleY, orientationDegrees);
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
      boolean handbrakeHeld,
      float yawRateRadPerSecond,
      float pitchNorm,
      float rollNorm,
      float frontSlipRad,
      float rearSlipRad,
      float rearSlipRatio,
      float wheelSpeed,
      float loadFrontFraction,
      float loadLeftFraction) {

    public Snapshot {
      if (!Float.isFinite(x) || !Float.isFinite(y)
          || !Float.isFinite(velocityX) || !Float.isFinite(velocityY)
          || !Float.isFinite(wheelAngleDegrees) || !Float.isFinite(targetWheelAngleDegrees)
          || !Float.isFinite(yawRateRadPerSecond) || !Float.isFinite(pitchNorm)
          || !Float.isFinite(rollNorm) || !Float.isFinite(frontSlipRad)
          || !Float.isFinite(rearSlipRad) || !Float.isFinite(rearSlipRatio)
          || !Float.isFinite(wheelSpeed) || !Float.isFinite(loadFrontFraction)
          || !Float.isFinite(loadLeftFraction)) {
        throw new IllegalArgumentException("Snapshot values must be finite");
      }
      Objects.requireNonNull(heading, "heading");
      Objects.requireNonNull(steeringPose, "steeringPose");
    }

    /** Compatibility view with brake lights off and no reverse/handbrake/dynamic state. */
    public Snapshot(float x, float y, Heading heading, float velocityX, float velocityY,
        float wheelAngleDegrees, float targetWheelAngleDegrees, SteeringPose steeringPose) {
      this(x, y, heading, velocityX, velocityY, wheelAngleDegrees, targetWheelAngleDegrees,
          steeringPose, false, false, false, 0f, 0f, 0f, 0f, 0f, 0f, 0f,
          DrivingTuning.STATIC_FRONT_LOAD_FRACTION, 0.5f);
    }

    /** Compatibility view with a brake-light flag and no reverse/handbrake/dynamic state. */
    public Snapshot(float x, float y, Heading heading, float velocityX, float velocityY,
        float wheelAngleDegrees, float targetWheelAngleDegrees, SteeringPose steeringPose,
        boolean brakingLights) {
      this(x, y, heading, velocityX, velocityY, wheelAngleDegrees, targetWheelAngleDegrees,
          steeringPose, brakingLights, false, false, 0f, 0f, 0f, 0f, 0f, 0f, 0f,
          DrivingTuning.STATIC_FRONT_LOAD_FRACTION, 0.5f);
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

    /** Draws this snapshot's pose, lights and pitch/roll transforms at its heading. */
    public void draw(SpriteBatch batch, AstraSpriteSheet sprites) {
      draw(batch, sprites, null);
    }

    /** Base body on turns, nose-dive atlas on braking, and a ground shadow drawn by Stage 1. */
    public void draw(SpriteBatch batch, AstraSpriteSheet sprites, AstraSuspensionSheet suspension) {
      draw(batch, sprites, suspension, null);
    }

    /** Draws and returns the latched nose-dive pose for the next rendered frame. */
    public AstraSuspensionSheet.FrameSet draw(SpriteBatch batch, AstraSpriteSheet sprites,
        AstraSuspensionSheet suspension, AstraSuspensionSheet.FrameSet previousSet) {
      // Roll is shown by the projected ground shadow. Keep the original body sprite for turns;
      // the nose-down atlas remains available for braking.
      AstraSuspensionSheet.FrameSet previousDive = previousSet == AstraSuspensionSheet.FrameSet.NOSE_DIVE
          ? previousSet : null;
      AstraSuspensionSheet.FrameSet selected = suspension != null && suspension.available()
          ? suspensionSet(pitchNorm, 0f, previousDive) : null;
      drawPose(batch, sprites, suspension, steeringPose, x, y, spriteRotationDegrees(),
          lightState(), pitchNorm, 0f, selected);
      return selected;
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
