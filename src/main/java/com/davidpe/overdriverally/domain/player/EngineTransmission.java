package com.davidpe.overdriverally.domain.player;

/** Fixed-step arcade engine and automatic six-speed transmission owned by Astra. */
public final class EngineTransmission {

  public static final int GEAR_COUNT = 6;
  public static final float IDLE_RPM = 1_000f;
  public static final float UPSHIFT_RPM = 6_500f;
  public static final float DOWNSHIFT_RPM = 2_500f;
  public static final float REDLINE_RPM = 6_500f;
  public static final float LIMITER_RPM = 7_500f;
  public static final float SAFE_DOWNSHIFT_RPM = 7_200f;
  public static final float SHIFT_INTERVAL_SECONDS = 0.25f;
  public static final float SHIFT_DURATION_SECONDS = 0.16f;
  public static final float SHIFT_MIN_FORCE = 0.15f;
  public static final float FINAL_RATIO = 3.70f;
  public static final float RPM_PER_WORLD_SPEED =
      LIMITER_RPM / (DrivingTuning.MAX_ENGINE_SPEED * 0.82f * FINAL_RATIO);

  private static final float[] GEAR_RATIOS = {3.20f, 2.45f, 1.88f, 1.44f, 1.10f, 0.82f};
  private static final float[] TORQUE_RPM = {1_000f, 2_500f, 4_500f, 6_500f, 7_200f, 7_500f};
  private static final float[] TORQUE_FACTOR = {1.00f, 1.10f, 1.25f, 1.15f, 0.90f, 0.45f};

  private int gear = 1;
  private float rpm = IDLE_RPM;
  private float throttle;
  private boolean shifting;
  private int shiftFromGear = 1;
  private int shiftToGear = 1;
  private float shiftElapsedSeconds;
  private float cooldownRemainingSeconds;
  private boolean limiterActive;
  private boolean reverse;

  /** Current read-only state used by the physics, HUD and audio presentation. */
  public Snapshot snapshot() {
    return new Snapshot(gear, rpm, throttle, throttle, shifting,
        shiftFromGear, shiftToGear, shiftProgress(), cooldownRemainingSeconds, limiterActive,
        reverse);
  }

  /** Normalized force multiplier for the next Astra longitudinal integration. */
  public float driveForceMultiplier() {
    float ratioFactor = gearRatio(gear) / GEAR_RATIOS[0];
    return ratioFactor * torqueFactor(rpm) * shiftFactor();
  }

  /** Real session restart: back to first gear at idle, forward mode and no pending shift. */
  public void reset() {
    gear = 1;
    rpm = IDLE_RPM;
    throttle = 0f;
    shifting = false;
    shiftFromGear = 1;
    shiftToGear = 1;
    shiftElapsedSeconds = 0f;
    cooldownRemainingSeconds = 0f;
    limiterActive = false;
    reverse = false;
  }

  /** Advances engine speed and automatic shift state once after Astra's longitudinal step. */
  void advance(float longitudinalSpeed, float effectiveThrottle, float deltaSeconds) {
    advance(longitudinalSpeed, effectiveThrottle, deltaSeconds, false,
        longitudinalSpeed, 0f);
  }

  /**
   * OVE-153: advances with the driven-wheel equivalent speed and its longitudinal slip ratio.
   * RPM follows the wheel (blended by {@link DrivingTuning#SPIN_RPM_WEIGHT}) so a burnout flares
   * the engine and audio, while upshifts are held above
   * {@link DrivingTuning#SPIN_UPSHIFT_HOLD_RATIO} so the gearbox cannot walk through the ratios
   * on wheelspin alone. Cooldown, shift duration and the downshift guard are unchanged.
   */
  void advance(float longitudinalSpeed, float effectiveThrottle, float deltaSeconds,
      float wheelSpeedEquivalent, float slipRatio) {
    advance(longitudinalSpeed, effectiveThrottle, deltaSeconds, false,
        wheelSpeedEquivalent, slipRatio);
  }

  /**
   * Advances engine speed and automatic shift state once after Astra's longitudinal step.
   *
   * <p>OVE-111: while {@code reverse} is true the transmission is held in first gear, never runs
   * the forward upshift/downshift sequence and derives RPM from the absolute longitudinal speed.
   * Audio therefore hears a manoeuvring engine without walking through forward gears.
   */
  void advance(float longitudinalSpeed, float effectiveThrottle, float deltaSeconds,
      boolean reverse) {
    advance(longitudinalSpeed, effectiveThrottle, deltaSeconds, reverse,
        longitudinalSpeed, 0f);
  }

  void advance(float longitudinalSpeed, float effectiveThrottle, float deltaSeconds,
      boolean reverse, float wheelSpeedEquivalent, float slipRatio) {
    if (!Float.isFinite(longitudinalSpeed) || !Float.isFinite(effectiveThrottle)
        || !Float.isFinite(deltaSeconds) || !Float.isFinite(wheelSpeedEquivalent)
        || !Float.isFinite(slipRatio) || deltaSeconds < 0f) {
      throw new IllegalArgumentException("engine inputs must be finite and delta non-negative");
    }
    if (effectiveThrottle < 0f || effectiveThrottle > 1f) {
      throw new IllegalArgumentException("effective throttle must be in [0, 1]");
    }
    this.reverse = reverse;
    if (deltaSeconds == 0f) return;

    throttle = effectiveThrottle;
    float speed = Math.abs(longitudinalSpeed);
    // OVE-153: RPM follows the driven wheel when it spins faster than the body; identical to
    // body speed whenever there is no longitudinal slip.
    float wheelAbs = Math.abs(wheelSpeedEquivalent);
    float rpmSpeed = speed + Math.max(0f, wheelAbs - speed) * DrivingTuning.SPIN_RPM_WEIGHT;
    boolean slipHold = Math.abs(slipRatio) > DrivingTuning.SPIN_UPSHIFT_HOLD_RATIO;
    if (reverse) {
      gear = 1;
      rpm = rpmForSpeed(speed, 1);
      shifting = false;
      shiftFromGear = 1;
      shiftToGear = 1;
      shiftElapsedSeconds = 0f;
      cooldownRemainingSeconds = 0f;
      limiterActive = rpm >= LIMITER_RPM;
      return;
    }
    if (rpmSpeed <= DrivingTuning.REST_EPSILON) {
      gear = 1;
      rpm = IDLE_RPM;
      shifting = false;
      shiftFromGear = 1;
      shiftToGear = 1;
      shiftElapsedSeconds = 0f;
      cooldownRemainingSeconds = 0f;
      limiterActive = false;
      return;
    }

    if (shifting) {
      shiftElapsedSeconds = Math.min(SHIFT_DURATION_SECONDS,
          shiftElapsedSeconds + deltaSeconds);
      cooldownRemainingSeconds = Math.max(0f, cooldownRemainingSeconds - deltaSeconds);
      float progress = shiftProgress();
      float fromRpm = rpmForSpeed(rpmSpeed, shiftFromGear);
      float toRpm = rpmForSpeed(rpmSpeed, shiftToGear);
      rpm = lerp(fromRpm, toRpm, progress);
      limiterActive = rpm >= LIMITER_RPM;
      if (shiftElapsedSeconds >= SHIFT_DURATION_SECONDS) {
        gear = shiftToGear;
        shifting = false;
        shiftElapsedSeconds = 0f;
        rpm = toRpm;
        limiterActive = rpm >= LIMITER_RPM;
      }
      return;
    }

    cooldownRemainingSeconds = Math.max(0f, cooldownRemainingSeconds - deltaSeconds);
    rpm = rpmForSpeed(rpmSpeed, gear);
    limiterActive = rpm >= LIMITER_RPM;
    if (cooldownRemainingSeconds > 0f) return;

    if (!slipHold && effectiveThrottle > 0f && gear < GEAR_COUNT && rpm >= UPSHIFT_RPM) {
      beginShift(gear + 1);
    } else if (effectiveThrottle <= 0f && gear > 1 && rpm < DOWNSHIFT_RPM) {
      int lowerGear = gear - 1;
      if (canDownshiftSafely(speed, gear)) {
        beginShift(lowerGear);
      }
    }
  }

  private void beginShift(int targetGear) {
    shifting = true;
    shiftFromGear = gear;
    shiftToGear = targetGear;
    shiftElapsedSeconds = 0f;
    cooldownRemainingSeconds = SHIFT_INTERVAL_SECONDS;
  }

  private float shiftProgress() {
    return shifting ? clamp01(shiftElapsedSeconds / SHIFT_DURATION_SECONDS) : 0f;
  }

  private float shiftFactor() {
    if (!shifting) return 1f;
    float progress = shiftProgress();
    float dip = 1f - Math.abs(progress * 2f - 1f);
    return 1f - (1f - SHIFT_MIN_FORCE) * dip;
  }

  public static float gearRatio(int gear) {
    if (gear < 1 || gear > GEAR_COUNT) throw new IllegalArgumentException("gear must be 1–6");
    return GEAR_RATIOS[gear - 1];
  }

  public static float rpmForSpeed(float longitudinalSpeed, int gear) {
    if (!Float.isFinite(longitudinalSpeed)) {
      throw new IllegalArgumentException("longitudinalSpeed must be finite");
    }
    float raw = Math.abs(longitudinalSpeed) * RPM_PER_WORLD_SPEED * gearRatio(gear) * FINAL_RATIO;
    return Math.max(IDLE_RPM, Math.min(LIMITER_RPM, raw));
  }

  /** World speed at an uncapped target RPM in the selected gear. */
  public static float speedForRpm(float targetRpm, int gear) {
    if (!Float.isFinite(targetRpm) || targetRpm <= 0f) {
      throw new IllegalArgumentException("targetRpm must be finite and positive");
    }
    return targetRpm / (RPM_PER_WORLD_SPEED * gearRatio(gear) * FINAL_RATIO);
  }

  /** Whether the next lower ratio can be selected without exceeding the downshift guard. */
  public static boolean canDownshiftSafely(float longitudinalSpeed, int currentGear) {
    if (currentGear < 1 || currentGear > GEAR_COUNT) {
      throw new IllegalArgumentException("currentGear must be 1–6");
    }
    return currentGear > 1
        && rpmForSpeed(longitudinalSpeed, currentGear - 1) <= SAFE_DOWNSHIFT_RPM;
  }

  private static float torqueFactor(float rpm) {
    if (rpm <= TORQUE_RPM[0]) return TORQUE_FACTOR[0];
    for (int i = 1; i < TORQUE_RPM.length; i++) {
      if (rpm <= TORQUE_RPM[i]) {
        float progress = (rpm - TORQUE_RPM[i - 1]) / (TORQUE_RPM[i] - TORQUE_RPM[i - 1]);
        return lerp(TORQUE_FACTOR[i - 1], TORQUE_FACTOR[i], progress);
      }
    }
    return TORQUE_FACTOR[TORQUE_FACTOR.length - 1];
  }

  private static float lerp(float from, float to, float progress) {
    return from + (to - from) * progress;
  }

  private static float clamp01(float value) {
    return Math.max(0f, Math.min(1f, value));
  }

  /** Immutable transmission data; gear and shift phase remain discrete across render interpolation. */
  public record Snapshot(int gear, float rpm, float throttle, float load, boolean shifting,
      int shiftFromGear, int shiftToGear, float shiftProgress, float cooldownRemainingSeconds,
      boolean limiterActive, boolean reverse) {

    /** Compatibility constructor for callers/tests that predate OVE-111 reverse selection. */
    public Snapshot(int gear, float rpm, float throttle, float load, boolean shifting,
        int shiftFromGear, int shiftToGear, float shiftProgress, float cooldownRemainingSeconds,
        boolean limiterActive) {
      this(gear, rpm, throttle, load, shifting, shiftFromGear, shiftToGear, shiftProgress,
          cooldownRemainingSeconds, limiterActive, false);
    }
  }
}
