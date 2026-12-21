package com.davidpe.overdriverally.domain.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class EngineTransmissionTest {

  private static final float DT = DrivingTuning.SIMULATION_STEP_SECONDS;

  @Test
  void startsInFirstAtIdleAndHasNoForceWithoutThrottle() {
    EngineTransmission engine = new EngineTransmission();
    assertEquals(1, engine.snapshot().gear());
    assertEquals(EngineTransmission.IDLE_RPM, engine.snapshot().rpm());
    engine.advance(0f, 0f, DT);
    assertEquals(EngineTransmission.IDLE_RPM, engine.snapshot().rpm());
    assertEquals(0f, engine.snapshot().throttle());
    assertTrue(engine.driveForceMultiplier() > 0f, "force multiplier may be positive at idle");

    Astra car = new Astra(0f, 0f);
    for (int i = 0; i < 120; i++) car.advance(DrivingActions.neutral(), DT);
    assertEquals(0f, car.speed(), 0f, "idle must not create creep");
  }

  @Test
  void rpmUsesLongitudinalSpeedAndGearRatioOnly() {
    assertEquals(6_500f, EngineTransmission.rpmForSpeed(
        EngineTransmission.speedForRpm(6_500f, 1), 1), 0.1f);
    assertEquals(6_500f, EngineTransmission.rpmForSpeed(
        EngineTransmission.speedForRpm(6_500f, 2), 2), 0.1f);
    assertEquals(7_500f,
        EngineTransmission.rpmForSpeed(DrivingTuning.MAX_ENGINE_SPEED, 6), 0.1f);
    assertEquals(EngineTransmission.IDLE_RPM, EngineTransmission.rpmForSpeed(0f, 3));
    assertEquals(6_500f, EngineTransmission.rpmForSpeed(
        -EngineTransmission.speedForRpm(6_500f, 1), 1), 0.1f);

    Astra slidingSideways = new Astra(0f, 0f);
    slidingSideways.setVelocity(500f, 0f);
    slidingSideways.advance(DrivingActions.neutral(), DT);
    assertEquals(EngineTransmission.IDLE_RPM, slidingSideways.engineSnapshot().rpm(),
        "lateral slide speed does not drive engine RPM");
  }

  @Test
  void upshiftInterpolatesRpmAndReducesForceWithoutChangingSpeedAtTheShiftBoundary() {
    Astra car = new Astra(0f, 0f);
    car.setVelocity(0f, EngineTransmission.speedForRpm(
        EngineTransmission.UPSHIFT_RPM, 1) + 0.5f);
    float speedBefore = car.longitudinalSpeed();
    car.advance(new DrivingActions(1f, 0f, 0f, false), DT);
    EngineTransmission.Snapshot shift = car.engineSnapshot();
    assertTrue(shift.shifting());
    assertEquals(1, shift.gear(), "source gear remains discrete during transition");
    assertEquals(2, shift.shiftToGear());
    // The shift trigger adds no speed jump beyond the single traction-limited physics step.
    float rearTractionStep = DrivingTuning.MAX_LATERAL_ACCEL
        * (1f - DrivingTuning.STATIC_FRONT_LOAD_FRACTION)
        * DrivingTuning.DRIVE_TRACTION_BUDGET_RATIO * DT;
    float speedAfterPhysicsStep = speedBefore + rearTractionStep;
    assertEquals(speedAfterPhysicsStep, car.longitudinalSpeed(), 0.05f,
        "the speed change is only the single traction-limited force step");
    assertEquals(EngineTransmission.UPSHIFT_RPM, shift.rpm(), 120f);
    car.advance(new DrivingActions(1f, 0f, 0f, false), 0.04f);
    shift = car.engineSnapshot();
    assertTrue(car.engineSnapshot().shiftProgress() > 0f);
    assertTrue(car.engineSnapshot().shiftProgress() < 1f);
    assertTrue(car.engineSnapshot().shifting());
    assertEquals(1, car.engineSnapshot().gear());
    assertEquals(1f, car.engineSnapshot().throttle());
    float beforeReducedForceStep = car.longitudinalSpeed();
    car.advance(new DrivingActions(1f, 0f, 0f, false), 0.04f);
    float appliedAcceleration = (car.longitudinalSpeed() - beforeReducedForceStep)
        / (DrivingTuning.ACCELERATION * 0.04f);
    assertTrue(appliedAcceleration < 0.8f,
        "transmission transition scales the force consumed by Astra's one integrator");
    car.advance(new DrivingActions(1f, 0f, 0f, false), 0.08f);
    assertEquals(2, car.engineSnapshot().gear());
    assertTrue(car.engineSnapshot().rpm() < EngineTransmission.UPSHIFT_RPM,
        "completed upshift lowers engine RPM into the selected ratio");
  }

  @Test
  void downshiftGuardRejectsAnOverRevAndAllowsARealSafeDownshift() {
    assertFalse(EngineTransmission.canDownshiftSafely(300f, 2),
        "a hypothetical 2→1 reduction at 300 U/S predicts over 7,200 RPM");
    assertTrue(EngineTransmission.canDownshiftSafely(100f, 4));

    EngineTransmission engine = new EngineTransmission();
    engine.advance(850f, 1f, DT);
    for (int i = 0; i < 800; i++) engine.advance(850f, 1f, DT);
    assertEquals(6, engine.snapshot().gear());
    assertFalse(engine.snapshot().shifting());

    engine.advance(200f, 0f, DT);
    assertTrue(engine.snapshot().shifting());
    assertEquals(6, engine.snapshot().shiftFromGear());
    assertEquals(5, engine.snapshot().shiftToGear());
    float before = engine.snapshot().rpm();
    for (int i = 0; i < 20; i++) engine.advance(200f, 0f, DT);
    assertEquals(5, engine.snapshot().gear());
    assertTrue(engine.snapshot().rpm() > before,
        "a safe downshift raises coupled RPM into the lower gear");
    assertTrue(engine.snapshot().cooldownRemainingSeconds() > 0f);

    EngineTransmission cooldown = new EngineTransmission();
    float threshold = EngineTransmission.speedForRpm(EngineTransmission.UPSHIFT_RPM, 1) + 0.5f;
    cooldown.advance(threshold, 1f, DT);
    for (int i = 0; i < 2; i++) cooldown.advance(threshold, 1f, DT);
    assertTrue(cooldown.snapshot().shifting());
    assertEquals(1, cooldown.snapshot().gear());
    assertEquals(2, cooldown.snapshot().shiftToGear());
    assertTrue(cooldown.snapshot().cooldownRemainingSeconds() > 0f);
  }

  @Test
  void reverseHoldsFirstGearAndReportsAbsSpeedRpmWithoutShifting() {
    EngineTransmission engine = new EngineTransmission();
    for (int i = 0; i < 800; i++) {
      engine.advance(-DrivingTuning.REVERSE_MAX_SPEED, 1f, DT, true);
    }
    EngineTransmission.Snapshot snapshot = engine.snapshot();
    assertTrue(snapshot.reverse());
    assertEquals(1, snapshot.gear());
    assertFalse(snapshot.shifting());
    assertEquals(0f, snapshot.cooldownRemainingSeconds(), 0f);
    assertEquals(EngineTransmission.rpmForSpeed(DrivingTuning.REVERSE_MAX_SPEED, 1),
        snapshot.rpm(), 1e-3f);

    engine.reset();
    assertFalse(engine.snapshot().reverse());
    assertEquals(1, engine.snapshot().gear());
    assertEquals(EngineTransmission.IDLE_RPM, engine.snapshot().rpm(), 0f);
  }
}
