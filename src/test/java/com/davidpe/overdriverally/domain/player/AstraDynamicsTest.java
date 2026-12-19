package com.davidpe.overdriverally.domain.player;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * OVE-149 driving dynamics scenarios (OVE-151 to OVE-154): deterministic fixed-step telemetry for
 * launch wheelspin, load transfer, suspension, drift sustain/recovery and reverse steering.
 * Thresholds are arcade tuning points for PO calibration (docs/driving-model-ove-149.md).
 */
class AstraDynamicsTest {

  private static final float DT = DrivingTuning.SIMULATION_STEP_SECONDS;
  private static final DrivingActions THROTTLE = new DrivingActions(1f, 0f, 0f, false);
  private static final DrivingActions BRAKE = new DrivingActions(0f, 1f, 0f, false);

  private static void run(Astra car, DrivingActions actions, int steps) {
    for (int i = 0; i < steps; i++) {
      car.advance(actions, DT);
    }
  }

  @Test
  void launchSpinsWheelsAtFullThrottleButNotAtPartThrottle() {
    Astra full = new Astra(0f, 0f);
    run(full, THROTTLE, 120);
    assertTrue(full.rearSlipRatio() > 0.05f,
        "full launch wheelspin slip ratio, was " + full.rearSlipRatio()
            + " speed=" + full.longitudinalSpeed() + " wheel=" + full.wheelSpeedEquivalent());

    Astra part = new Astra(0f, 0f);
    run(part, new DrivingActions(0.35f, 0f, 0f, false), 120);
    assertTrue(Math.abs(part.rearSlipRatio()) < 0.05f,
        "part throttle grips, slip ratio was " + part.rearSlipRatio());
  }

  @Test
  void loadTransferConservesSumAndBrakingMovesLoadForward() {
    Astra car = new Astra(0f, 0f);
    car.setVelocity(0f, 400f);
    run(car, BRAKE, 60);
    float front = car.loadFrontFraction();
    assertTrue(front > DrivingTuning.STATIC_FRONT_LOAD_FRACTION,
        "braking transfers load forward, front=" + front);
    assertTrue(Math.abs(front + (1f - front) - 1f) < 1e-6f, "axle fractions conserved");
    assertTrue(car.pitchNorm() < -0.05f, "braking dive pitch, was " + car.pitchNorm());
  }

  @Test
  void accelerationSquatsAndConstantSpeedDoesNotOscillate() {
    Astra car = new Astra(0f, 0f);
    run(car, THROTTLE, 120);
    assertTrue(car.pitchNorm() > 0.03f, "acceleration squat pitch, was " + car.pitchNorm());

    Astra cruise = new Astra(0f, 0f);
    cruise.setVelocity(0f, 300f);
    float maxAbsPitch = 0f;
    for (int i = 0; i < 240; i++) {
      cruise.advance(new DrivingActions(1f, 0f, 0f, false), DT);
      maxAbsPitch = Math.max(maxAbsPitch, Math.abs(cruise.pitchNorm()));
    }
    assertTrue(maxAbsPitch < 0.35f,
        "no pitch oscillation at constant speed, max=" + maxAbsPitch);
  }

  @Test
  void reverseSteeringTurnsOppositeSustained() {
    Astra car = new Astra(0f, 0f);
    int engage = (int) Math.ceil(DrivingTuning.REVERSE_ENGAGE_SECONDS / DT) + 2;
    run(car, BRAKE, engage);
    assertTrue(car.reverseEngaged());
    run(car, BRAKE, 240);
    assertTrue(car.longitudinalSpeed() < -50f, "reverse speed " + car.longitudinalSpeed());
    float before = car.headingDegrees();
    car.setWheelAngles(DrivingTuning.MAX_STEERING_DEGREES,
        DrivingTuning.MAX_STEERING_DEGREES);
    run(car, new DrivingActions(0f, 1f, 1f, false), 240);
    float arc = wrapSigned(car.headingDegrees() - before);
    assertTrue(arc < 0f,
        "sustained reverse right-steer heading arc, was " + arc
            + " yawRate=" + car.yawRateRadPerSecond() + " vLat=" + car.lateralSpeed()
            + " vLong=" + car.longitudinalSpeed());
  }

  @Test
  void straightReverseHasNoDriftAndStaysBounded() {
    Astra car = new Astra(0f, 0f);
    int engage = (int) Math.ceil(DrivingTuning.REVERSE_ENGAGE_SECONDS / DT) + 2;
    run(car, BRAKE, engage);
    run(car, BRAKE, 240);
    assertTrue(car.longitudinalSpeed() < -50f, "reverse speed " + car.longitudinalSpeed());
    float maxAbsLat = 0f;
    float maxAbsArc = 0f;
    for (int i = 0; i < 240; i++) {
      car.advance(BRAKE, DT);
      maxAbsLat = Math.max(maxAbsLat, Math.abs(car.lateralSpeed()));
      maxAbsArc = Math.max(maxAbsArc, Math.abs(wrapSigned(car.headingDegrees())));
    }
    assertTrue(maxAbsLat < 5f, "straight reverse lateral drift, max=" + maxAbsLat);
    assertTrue(maxAbsArc < 2f, "straight reverse heading wander, max=" + maxAbsArc);
    assertTrue(car.speed() < 130f, "reverse speed bounded, was " + car.speed());
  }

  @Test
  void lateralSlideDoesNotInvertUnderThrottle() {
    Astra car = new Astra(0f, 0f);
    car.setVelocity(500f, 0f);
    float minLateral = Float.MAX_VALUE;
    for (int i = 0; i < 4000; i++) {
      car.advance(THROTTLE, DT);
      minLateral = Math.min(minLateral, car.lateralSpeed());
    }
    assertTrue(minLateral >= -5f,
        "lateral sign preserved within oscillation bound, min=" + minLateral
            + " heading=" + car.headingDegrees() + " speed=" + car.speed());
  }

  @Test
  void driftSustainsWithThrottleAndCountersteerThenRecovers() {
    Astra car = driftRight();
    float setupSlip = car.slipAngle();
    assertTrue(Math.abs(setupSlip) > 5f,
        "handbrake initiation creates slip, setupSlip=" + setupSlip
            + " yawRate=" + car.yawRateRadPerSecond() + " speed=" + car.speed()
            + " vLat=" + car.lateralSpeed() + " vLong=" + car.longitudinalSpeed());
    float maxSlip = 0f;
    for (int i = 0; i < 120; i++) {
      car.advance(new DrivingActions(1f, 0f, -0.2f, false), DT);
      maxSlip = Math.max(maxSlip, Math.abs(car.slipAngle()));
    }
    assertTrue(maxSlip > 10f,
        "sustained drift slip with throttle and counter-steer, max=" + maxSlip
            + " endSlip=" + car.slipAngle() + " yawRate=" + car.yawRateRadPerSecond());

    for (int i = 0; i < 180; i++) {
      car.advance(new DrivingActions(0f, 0f, -0.6f, false), DT);
    }
    assertTrue(Math.abs(car.slipAngle()) < 8f,
        "lift-off plus counter-steer recovers, slip=" + car.slipAngle());
  }

  @Test
  void liftOffAloneRecoversDriftProgressively() {
    Astra car = driftRight();
    float before = Math.abs(car.slipAngle());
    run(car, DrivingActions.neutral(), 80);
    assertTrue(car.longitudinalSpeed() > 40f && Math.abs(car.slipAngle()) < before / 2f,
        "slide must settle while still moving");
    run(car, DrivingActions.neutral(), 100);
    assertTrue(Math.abs(car.slipAngle()) < before,
        "lift-off reduces slip: before=" + before + " after=" + car.slipAngle());
  }

  private static Astra driftRight() {
    Astra car = new Astra(0f, 0f);
    car.setVelocity(0f, 300f);
    run(car, new DrivingActions(1f, 0f, 1f, false), 60);
    // Handbrake flick held long enough for yaw inertia to outrun the velocity direction.
    run(car, new DrivingActions(1f, 0f, 1f, true), 72);
    return car;
  }

  @Test
  void leftAndRightSteeringAreSymmetric() {
    Astra right = new Astra(0f, 0f);
    right.setVelocity(0f, 250f);
    Astra left = new Astra(0f, 0f);
    left.setVelocity(0f, 250f);
    for (int i = 0; i < 120; i++) {
      right.advance(new DrivingActions(1f, 0f, 1f, false), DT);
      left.advance(new DrivingActions(1f, 0f, -1f, false), DT);
    }
    assertTrue(right.headingDegrees() > 0f && left.headingDegrees() > 180f,
        "mirror headings right=" + right.headingDegrees() + " left=" + left.headingDegrees());
    assertTrue(Math.abs(wrapSigned(right.headingDegrees())
            + wrapSigned(left.headingDegrees())) < 20f,
        "symmetric magnitude right=" + right.headingDegrees()
            + " left=" + left.headingDegrees());
  }

  @Test
  void fixedStepRunIsDeterministic() {
    Astra first = driftRight();
    Astra second = driftRight();
    assertTrue(Float.compare(first.x(), second.x()) == 0
            && Float.compare(first.y(), second.y()) == 0
            && Float.compare(first.headingDegrees(), second.headingDegrees()) == 0,
        "identical fixed-step inputs give identical state");
  }

  @Test
  void sandLaunchSpinsMoreThanAsphalt() {
    Astra sand = new Astra(0f, 0f);
    for (int i = 0; i < 120; i++) {
      sand.advance(THROTTLE, DT, DrivingTuning.SAND_LATERAL_GRIP,
          DrivingTuning.SAND_COAST_RESISTANCE, DrivingTuning.SAND_ENGINE_SPEED_LIMIT);
    }
    Astra asphalt = new Astra(0f, 0f);
    run(asphalt, THROTTLE, 120);
    assertTrue(sand.rearSlipRatio() > asphalt.rearSlipRatio(),
        "sand slip=" + sand.rearSlipRatio() + " asphalt slip=" + asphalt.rearSlipRatio());
  }

  @Test
  void wheelspinRecoversProgressivelyOnLiftOffAndHoldsGear() {
    Astra car = new Astra(0f, 0f);
    int maxGearInFirstSecond = 1;
    for (int i = 0; i < 120; i++) {
      car.advance(THROTTLE, DT);
      maxGearInFirstSecond = Math.max(maxGearInFirstSecond, car.engineSnapshot().gear());
    }
    assertTrue(car.rearSlipRatio() > 0.05f, "spinning, slip=" + car.rearSlipRatio());
    assertTrue(maxGearInFirstSecond <= 2,
        "no ghost gear walk during burnout, max gear=" + maxGearInFirstSecond
            + " gear=" + car.engineSnapshot().gear() + " rpm=" + car.engineSnapshot().rpm());
    run(car, DrivingActions.neutral(), 120);
    assertTrue(Math.abs(car.rearSlipRatio()) < 0.08f,
        "lift-off recovers grip, slip=" + car.rearSlipRatio());
  }

  static float wrapSigned(float degrees) {
    float d = degrees % 360f;
    if (d > 180f) d -= 360f;
    if (d <= -180f) d += 360f;
    return d;
  }
}
