package com.davidpe.overdriverally.domain.player;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class FuelTankTest {
  @Test void consumptionIsIndependentAndUsesSimulatedTimeAndMotorLoad() {
    var spec = new FuelTank.Spec(10, 2, 0.1, 0.5);
    var a = new FuelTank(spec, false);
    var b = new FuelTank(spec, false);
    a.consume(10, .5);
    assertEquals(7, a.snapshot().litres(), 1e-9);
    assertEquals(10, b.snapshot().litres());
    a.consume(10.1, 1);
    assertTrue(a.snapshot().inReserve());
    a.consume(100, 1);
    assertEquals(0, a.snapshot().litres());
    assertTrue(a.snapshot().empty());
    a.refill();
    assertEquals(10, a.snapshot().litres());
    assertFalse(a.snapshot().inReserve());
  }

  @Test void infiniteNeverDepletesAndInvalidInputsAreRejected() {
    var infinite = new FuelTank(FuelTank.TRAINING, true);
    infinite.consume(100_000, 1);
    assertEquals(1, infinite.snapshot().fraction());
    assertFalse(infinite.snapshot().inReserve());
    assertTrue(infinite.hasFuel());
    assertThrows(IllegalArgumentException.class, () -> infinite.consume(Double.NaN, 0));
    assertThrows(IllegalArgumentException.class, () -> infinite.consume(1, 2));
    assertThrows(IllegalArgumentException.class, () -> new FuelTank.Spec(10, 11, 0, 0.1));
  }

  @Test void bothDrivingModelsLosePropulsionInForwardAndReverseButRetainBrakesAndSteering() {
    for (boolean stable : new boolean[]{true, false}) {
      var car = new Astra(0, 0);
      var spec = new FuelTank.Spec(0.1, 0.02, 0.1, 0.1);
      car.configureFuel(spec, false);
      var gas = new DrivingActions(1f, 0f, 0f, false, stable);
      var brake = new DrivingActions(0f, 1f, 0.7f, false, stable);
      for (int i = 0; i < 121; i++) car.advance(gas, 1f / 120f);
      assertTrue(car.fuelSnapshot().empty());
      assertTrue(car.snapshot().speed() > 0);
      float before = car.snapshot().speed();
      for (int i = 0; i < 420; i++) car.advance(brake, 1f / 120f);
      assertTrue(car.snapshot().speed() < 0.001f, "S must not power reverse at zero fuel");
      assertTrue(before > car.snapshot().speed());
      assertTrue(Math.abs(car.snapshot().wheelAngleDegrees()) > 0, "steering still works");
      assertTrue(car.reverseEngaged(), "S from rest can select R but has no engine thrust");
      float x = car.x(), y = car.y();
      for (int i = 0; i < 240; i++) car.advance(brake, 1f / 120f);
      assertEquals(x, car.x(), 0.001f);
      assertEquals(y, car.y(), 0.001f);
      for (int i = 0; i < 240; i++) car.advance(gas, 1f / 120f);
      assertEquals(0, car.snapshot().speed(), 0.001f);
      car.refuel();
      for (int i = 0; i < 120; i++) car.advance(gas, 1f / 120f);
      assertTrue(car.snapshot().speed() > 0, "refueling restores propulsion");
    }
  }

  @Test void fuelCanRunOutWhileReverseIsAlreadyEngagedWithoutContinuedThrust() {
    for (boolean stable : new boolean[]{true, false}) {
      var car = new Astra(0, 0);
      car.configureFuel(new FuelTank.Spec(0.2, 0.05, 0.1, 0.1), false);
      var reverse = new DrivingActions(0f, 1f, 0f, false, stable);
      for (int i = 0; i < 180; i++) car.advance(reverse, 1f/120f);
      assertTrue(car.reverseEngaged());
      assertFalse(car.fuelSnapshot().empty());
      assertTrue(car.snapshot().speed() > 0f);
      for (int i = 0; i < 600; i++) car.advance(reverse, 1f/120f);
      assertTrue(car.fuelSnapshot().empty());
      assertEquals(0, car.snapshot().speed(), 0.001f);
    }
  }
}
