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
  public static final float MAX_STEERING_DEGREES = 25f;

  /** Wheelbase: distance between the front and rear axles, world units. */
  public static final float WHEELBASE = 40f;

  /** Track width ("vía"): distance between the left and right wheels across an axle, world units. */
  public static final float TRACK_WIDTH = 26f;

  /** Wheel angle approach/return rate toward the target, degrees/second (return uses the same). */
  public static final float STEERING_RESPONSE_DEGREES_PER_SECOND = 180f;

  /** Reference speed of the high-speed steering reduction {@code 1/(1+(|vLong|/this)²)}. */
  public static final float STEERING_REDUCTION_REFERENCE_SPEED = 300f;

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

  private DrivingTuning() {}
}
