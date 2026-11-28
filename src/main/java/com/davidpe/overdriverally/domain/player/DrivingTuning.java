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

  /** Maximum longitudinal speed produced by the motor on asphalt, world units/second. */
  public static final float MAX_ENGINE_SPEED = 650f;

  /** Initial acceleration, world units/second². */
  public static final float ACCELERATION = 220f;

  /** Service brake deceleration, world units/second². */
  public static final float SERVICE_BRAKE = 450f;

  /** Coast resistance with the accelerator released, on asphalt, world units/second². */
  public static final float COAST_RESISTANCE = 55f;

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

  /** Coast resistance on grass, world units/second². */
  public static final float GRASS_COAST_RESISTANCE = 130f;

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
