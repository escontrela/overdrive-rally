package com.davidpe.overdriverally.domain.player;

/**
 * Centralized, approved initial driving parameters for Astra.
 *
 * <p><b>OVE-15 contract.</b> These are the Tech Lead's starting tuning values for OVE-14. They are
 * technical points to test with, <b>not</b> physical equivalences or lap-time promises; later
 * changes require evidence and a documented reason. Angles are in degrees, distances in world
 * units, times in seconds. This class only holds numbers that the next issues consume; it performs
 * no physics.
 */
public final class DrivingTuning {

  /**
   * Maximum longitudinal speed produced by the motor on asphalt, world units/second. OVE-74 sets
   * this to the real 200 km/h HUD target at 0.22 km/h per world unit/second.
   */
  public static final float MAX_ENGINE_SPEED = 909.1f;

  /** Initial acceleration, world units/second². */
  public static final float ACCELERATION = 220f;

  /** Service brake deceleration, world units/second². */
  public static final float SERVICE_BRAKE = 450f;

  /**
   * Coast resistance with the accelerator released, on asphalt, world units/second².
   *
   * <p><b>OVE-26.</b> Raised from 55 to 120 u/s² after the human review found that releasing the
   * throttle felt like the car kept its speed (55 u/s² only lost ~8.5% in the first second and took
   * ~11.8 s to rest from 650 u/s). At 120 u/s² the loss is ~18.5% in the first second (650 &rarr;
   * 530) and rest arrives in ~5.4 s, inside the 15&ndash;25% / 4&ndash;6 s arcade reference. It stays
   * well below {@link #SERVICE_BRAKE} (450), so coast is not a brake, and the constant deceleration
   * is exactly frame-rate independent at 30/60/120 FPS.
   */
  public static final float COAST_RESISTANCE = 120f;

  /** Maximum front wheel steering angle, degrees (positive = right). */
  public static final float MAX_STEERING_DEGREES = 32f;

  /** Wheelbase: distance between the front and rear axles, world units. */
  public static final float WHEELBASE = 40f;

  /** Track width ("vía"): distance between the left and right wheels across an axle, world units. */
  public static final float TRACK_WIDTH = 26f;

  /** Wheel angle approach/return rate toward the target, degrees/second (return uses the same). */
  public static final float STEERING_RESPONSE_DEGREES_PER_SECOND = 180f;

  /** Reference speed of the high-speed steering reduction {@code 1/(1+(|vLong|/this)²)}. */
  public static final float STEERING_REDUCTION_REFERENCE_SPEED = 800f;

  /** Central dead zone for selecting the STRAIGHT/LEFT/RIGHT pose, degrees. */
  public static final float POSE_DEADZONE_DEGREES = 2f;

  /** Lateral grip on asphalt, 1/seconds. */
  public static final float ASPHALT_LATERAL_GRIP = 8f;

  /** Lateral grip on grass, 1/seconds. */
  public static final float GRASS_LATERAL_GRIP = 2f;

  /**
   * Coast resistance on grass, world units/second². OVE-28 makes the penalty perceptible while the
   * sampler still transitions to it progressively by wheel fraction.
   */
  public static final float GRASS_COAST_RESISTANCE = 240f;

  /** Maximum motor speed on full grass, world units/second; blended by wheel asphalt fraction. */
  public static final float GRASS_ENGINE_SPEED_LIMIT = 420f;

  /**
   * OVE-132 sand runoff tuning. Sand sits deliberately between asphalt and grass: looser than
   * Tarmac laterally, but the car keeps rolling and pulling better than on grass, so a runoff
   * excursion costs time without becoming a bog. All three values blend smoothly by wheel
   * fraction through {@code SurfaceSampler} and never touch timing, HUD or audio.
   */
  /** Lateral grip on sand, 1/seconds (asphalt 8, grass 2). */
  public static final float SAND_LATERAL_GRIP = 3.5f;

  /** Coast resistance on sand, world units/second² (asphalt 120, grass 240). */
  public static final float SAND_COAST_RESISTANCE = 190f;

  /** Maximum motor speed on full sand, world units/second (asphalt 909.1, grass 420). */
  public static final float SAND_ENGINE_SPEED_LIMIT = 620f;

  /**
   * OVE-111: maximum reverse speed, world units/second. The HUD contract is 25 km/h at the same
   * 0.22 km/h per world-unit/second scale used for the 200 km/h forward ceiling, so
   * {@code 25 / 0.22 = 113.636…}. Reverse is deliberately much slower than forward.
   */
  public static final float REVERSE_MAX_SPEED = 25f / 0.22f;

  /**
   * OVE-111: moderate reverse acceleration, world units/second². Lower than forward acceleration
   * (220) but high enough to escape a grandstand contact without wheelspin theatre.
   */
  public static final float REVERSE_ACCELERATION = 90f;

  /**
   * OVE-111: time the brake/reverse control must be held at rest before R engages. This prevents a
   * brief collision rebound or a normal stop from selecting reverse inadvertently.
   */
  public static final float REVERSE_ENGAGE_SECONDS = 0.35f;

  /**
   * OVE-111: deliberate rest pause before W/Up recovers forward thrust after braking out of R. It
   * is never an instantaneous velocity flip: the car is already stopped when the pause starts.
   */
  public static final float REVERSE_TO_FORWARD_SECONDS = 0.20f;

  /** Additional handbrake deceleration, world units/second². */
  public static final float HANDBRAKE_EXTRA_BRAKE = 180f;

  /** Lateral grip multiplier while the handbrake is held. */
  public static final float HANDBRAKE_GRIP_MULTIPLIER = 0.25f;

  /** Grip transition time constant (tau) for progressive grip recovery, seconds. */
  public static final float GRIP_TRANSITION_TAU = 0.20f;

  /** Speed below which the car is considered at rest, world units/second. */
  public static final float REST_EPSILON = 0.05f;

  /** Fixed simulation step, seconds. */
  public static final float SIMULATION_STEP_SECONDS = 1f / 120f;

  /** Maximum frame delta accepted before the accumulator discards excess, seconds. */
  public static final float MAX_FRAME_DELTA_SECONDS = 0.10f;

  /** Maximum simulation steps allowed in a single frame. */
  public static final int MAX_STEPS_PER_FRAME = 12;

  // ---------------------------------------------------------------------------------------------
  // OVE-149 driving dynamics (OVE-150 specification). All values below are arcade tuning points
  // for PO calibration, not physical equivalences. Forces are accelerations (force/mass) in world
  // units/second^2; yaw is integrated in radians/second. See docs/driving-model-ove-149.md.
  // ---------------------------------------------------------------------------------------------

  /** Distance from the centre of gravity to the front axle, world units (wheelbase/2). */
  public static final float FRONT_AXLE_DISTANCE = WHEELBASE / 2f;

  /** Distance from the centre of gravity to the rear axle, world units (wheelbase/2). */
  public static final float REAR_AXLE_DISTANCE = WHEELBASE / 2f;

  /** Static front-axle load fraction at rest (fractions sum to 1; rear = 1 − front). */
  public static final float STATIC_FRONT_LOAD_FRACTION = 0.50f;

  /** Driven axle is the rear axle (power-oversteer personality); set false for front drive. */
  public static final boolean REAR_DRIVE = true;

  /** Per-axle cornering stiffness, acceleration per radian of slip at neutral load on asphalt. */
  public static final float FRONT_CORNERING_STIFFNESS = 1500f;

  /** Rear stiffness below the front axle: the rear saturates at larger slip (power oversteer). */
  public static final float REAR_CORNERING_STIFFNESS = 950f;

  /**
   * Combined lateral capacity of both axles on asphalt at neutral load, u/s^2. The rear-axle
   * share sets the cornering limit. Longitudinal drive uses the smaller
   * {@link #DRIVE_TRACTION_BUDGET_RATIO} ellipse: 200 u/s^2 on the neutral rear axle, just below
   * full first-gear demand (220), so a flat-out launch still spins while part throttle grips;
   * load, surface and lateral demand move that boundary (OVE-153).
   */
  public static final float MAX_LATERAL_ACCEL = 800f;

  /** Longitudinal drive ellipse as a fraction of each driven axle's lateral capacity. */
  public static final float DRIVE_TRACTION_BUDGET_RATIO = 0.50f;

  /** Yaw inertia divisor: yawAccel = (a·FyF − b·FyR) / this, rad/s^2. */
  public static final float YAW_INERTIA_SCALE = 900f;

  /** Vehicle contact parameters in world units. Shared by player and rivals. */
  public static final float VEHICLE_CONTACT_MASS = 1_150f;
  public static final float VEHICLE_CONTACT_INERTIA_MULTIPLIER = 2.0f;
  public static final float VEHICLE_ROLLING_CONTACT_INERTIA_MULTIPLIER = 3.0f;

  /** Effective angular compliance during the very short impact: rolling tyres
   * resist the rotation of a crawling car; at speed the chassis is freer to slide.
   * Continuous and identical for all cars and every contact material. */
  public static float contactInertiaMultiplier(float speed) {
    float blend=Math.max(0f,Math.min(1f,(speed-140f)/180f));
    blend=blend*blend*(3f-2f*blend);
    return VEHICLE_ROLLING_CONTACT_INERTIA_MULTIPLIER +
        (VEHICLE_CONTACT_INERTIA_MULTIPLIER-VEHICLE_ROLLING_CONTACT_INERTIA_MULTIPLIER)*blend;
  }
  public static final float VEHICLE_CONTACT_RESTITUTION = .58f;
  public static final float VEHICLE_CONTACT_FRICTION = .22f;

  /** Contact recovery constants, common to every vehicle. The normal steering baseline
   * remains unchanged; stability assistance yields progressively to contact-induced slip. */
  public static final float IMPACT_RECOVERY_TAU = 0.80f;
  public static final float IMPACT_HARD_RECOVERY_TAU = 1.15f;
  public static final float IMPACT_YAW_DAMPING = 1.65f;
  public static final float IMPACT_HARD_YAW_DAMPING = 0.48f;
  public static final float IMPACT_STABLE_GRIP_LOSS = 0.76f;

  /** Transient grip reduction of the full tyre model and traction loss in assisted mode. */
  public static final float IMPACT_SPORT_GRIP_LOSS = 0.43f;
  public static final float IMPACT_STABLE_DRIVE_LOSS = 0.35f;
  public static final float IMPACT_YAW_RECOVERED_DAMPING = 3.2f;

  /** Passive yaw damping, 1/s. */
  public static final float YAW_DAMPING = 1.8f;

  /** OVE-170: progressive sport-mode high-speed yaw recovery (about 99–176 km/h). */
  public static final float FAST_YAW_START_SPEED = 450f;
  public static final float FAST_YAW_FULL_SPEED = 800f;
  /** Longitudinal speed floor for slip-angle denominators, u/s (low-speed robustness). */
  public static final float LOW_SPEED_EPSILON = 6f;

  /** Extra yaw damping gain while the rear axle is saturated (soft arcade assist), 1/s. */
  public static final float DRIFT_ASSIST_GAIN = 0.6f;

  /**
   * Extra yaw damping while reversing, 1/s. The open-loop bicycle is laterally unstable in
   * reverse, so this arcade assist (ramped in below 0 u/s) keeps sustained reverse steering
   * opposite to forward, as in the product contract, without touching forward handling.
   */
  public static final float REVERSE_YAW_DAMPING_EXTRA = 5f;

  /** Extra lateral velocity damping while reversing, 1/s (see {@link #REVERSE_YAW_DAMPING_EXTRA}). */
  public static final float REVERSE_LATERAL_DAMPING = 3f;

  /** Cap on assist yaw acceleration, rad/s^2 (assist never steers the car by itself). */
  public static final float DRIFT_ASSIST_MAX_ACCEL = 1.4f;

  /** Fraction of braking demand that consumes the combined lateral budget (0 = no consumption). */
  public static final float BRAKE_BUDGET_CONSUMPTION = 0.45f;

  /** Original main steering parameters for the stable driving mode. */
  public static final float STABLE_MAX_STEERING_DEGREES = 25f;
  public static final float STABLE_STEERING_REFERENCE_SPEED = 300f;

  /** First-order time constant for filtered longitudinal/lateral acceleration, seconds. */
  public static final float ACCEL_FILTER_TAU = 0.14f;

  /** Clamp for filtered accelerations used by load transfer and suspension, u/s^2. */
  public static final float MAX_FILTERED_ACCEL = 900f;

  /** Longitudinal load transfer per u/s^2 of filtered longitudinal acceleration. */
  public static final float LONG_LOAD_TRANSFER_GAIN = 0.00040f;

  /** Lateral (left/right) load transfer per u/s^2 of filtered lateral acceleration. */
  public static final float LAT_LOAD_TRANSFER_GAIN = 0.00050f;

  /** Minimum load fraction carried by either axle (positive grip at all times). */
  public static final float MIN_AXLE_LOAD_FRACTION = 0.22f;

  /** Minimum load fraction carried by either side (positive grip at all times). */
  public static final float MIN_SIDE_LOAD_FRACTION = 0.25f;

  /** Suspension pitch spring stiffness (rad-equivalent normalised units/s^2). */
  public static final float PITCH_SPRING_STIFFNESS = 128f;

  /** Suspension pitch damping (normalised units/s). */
  public static final float PITCH_DAMPING = 20f;

  /** Suspension roll spring stiffness (normalised units/s^2). */
  public static final float ROLL_SPRING_STIFFNESS = 128f;

  /** Suspension roll damping (normalised units/s). */
  public static final float ROLL_DAMPING = 20f;

  /** Pitch target per u/s^2 of filtered longitudinal acceleration (normalised, clamped ±1). */
  public static final float PITCH_TARGET_GAIN = 0.0016f;

  /** Roll target per u/s^2 of filtered lateral acceleration (normalised, clamped ±1). */
  public static final float ROLL_TARGET_GAIN = 0.0018f;

  /** Longitudinal slip-ratio denominator floor, u/s. */
  public static final float SPIN_DENOMINATOR = 12f;

  /** Excess driven-wheel speed built per u/s^2 of unmet drive demand (1/s). */
  public static final float SPIN_BUILD_RATE = 2.2f;

  /** Driven-wheel excess decay rate toward grip, 1/s (progressive recovery on lift-off). */
  public static final float SPIN_RECOVERY_RATE = 3.0f;

  /** Cap on driven-wheel excess speed, u/s. */
  public static final float SPIN_MAX_EXCESS = 260f;

  /** Fraction of wheelspin excess shown in RPM (RPM flares without ghost ratios). */
  public static final float SPIN_RPM_WEIGHT = 0.75f;

  /** Slip ratio above which automatic upshifts are held (no gearbox walk in a burnout). */
  public static final float SPIN_UPSHIFT_HOLD_RATIO = 0.16f;

  /** Body-pose enter threshold on normalised pitch/roll (hysteresis entry). */
  public static final float BODY_POSE_ENTER = 0.38f;

  /** Body-pose exit threshold on normalised pitch/roll (hysteresis exit). */
  public static final float BODY_POSE_EXIT = 0.24f;

  private DrivingTuning() {}
}
