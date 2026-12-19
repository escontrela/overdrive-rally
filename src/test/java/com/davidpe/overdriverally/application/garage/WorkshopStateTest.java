package com.davidpe.overdriverally.application.garage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * OVE-173/174 navigation contract: explored tab, focus and confirmed active car are distinct;
 * exploring or returning without confirming never changes the active car.
 */
class WorkshopStateTest {

  private static WorkshopState state() {
    return new WorkshopState(CarCatalog.production().cars(), CarCatalog.ASTRA_ID);
  }

  @Test
  void startsOnTheActiveCarTabWithFocusOnIt() {
    WorkshopState state = state();

    assertEquals(CarCatalog.ASTRA_ID, state.activeCarId());
    assertEquals(CarCatalog.ASTRA_ID, state.openCarId());
    assertTrue(state.openIsActive());
    assertTrue(state.isTabFocused(CarCatalog.ASTRA_ID));
    assertEquals(5, state.focusCount(), "four vehicles, then Select");
  }

  @Test
  void exploringAnotherTabKeepsTheActiveCar() {
    WorkshopState state = state();

    state.openCar(CarCatalog.PORSCHE_ID);

    assertEquals(CarCatalog.PORSCHE_ID, state.openCarId());
    assertEquals(CarCatalog.ASTRA_ID, state.activeCarId());
    assertFalse(state.openIsActive());
    assertTrue(state.isActive(CarCatalog.ASTRA_ID));
    assertTrue(state.isOpen(CarCatalog.PORSCHE_ID));
  }

  @Test
  void adjacentTabWrapsAndUnknownIdsAreRejected() {
    WorkshopState state = state();

    state.openAdjacentTab(1);
    assertEquals(CarCatalog.PORSCHE_ID, state.openCarId());
    state.openAdjacentTab(1);
    assertEquals(CarCatalog.AUDI_ID, state.openCarId());
    state.openAdjacentTab(1);
    assertEquals(CarCatalog.MINI_ID, state.openCarId());
    state.openAdjacentTab(1);
    assertEquals(CarCatalog.ASTRA_ID, state.openCarId(), "wraps back to Astra");
    state.openAdjacentTab(-1);
    assertEquals(CarCatalog.MINI_ID, state.openCarId(), "backwards wraps to the last car");
    assertThrows(IllegalArgumentException.class, () -> state.openCar("missing-car"));
  }

  @Test
  void focusIsDistinctFromTheOpenTab() {
    WorkshopState state = state();

    state.focusCarTab(CarCatalog.PORSCHE_ID);
    assertTrue(state.isTabFocused(CarCatalog.PORSCHE_ID));
    assertEquals(CarCatalog.ASTRA_ID, state.openCarId(),
        "moving focus alone does not open the tab");

    state.moveFocus(1);
    assertTrue(state.isTabFocused(CarCatalog.AUDI_ID));
    state.moveFocus(1);
    assertTrue(state.isTabFocused(CarCatalog.MINI_ID));
    state.moveFocus(1);
    assertTrue(state.isSelectFocused());
    assertEquals(CarCatalog.ASTRA_ID, state.openCarId());
    state.moveFocus(1);
    assertTrue(state.isTabFocused(CarCatalog.ASTRA_ID), "focus wraps to the first vehicle");
    assertTrue(state.focusedCarId().isPresent());
  }

  @Test
  void confirmationIsTheOnlyWayToChangeTheActiveCar() {
    WorkshopState state = state();
    state.openCar(CarCatalog.PORSCHE_ID);

    CarDescriptor confirmed = state.confirmActive();

    assertEquals(CarCatalog.PORSCHE_ID, confirmed.id());
    assertEquals(CarCatalog.PORSCHE_ID, state.activeCarId());
    assertTrue(state.openIsActive());
    assertEquals("Porsche 911 Carrera", state.activeCar().label());
  }

  @Test
  void unknownInitialActiveFallsBackToTheFirstCar() {
    WorkshopState state = new WorkshopState(
        List.of(CarCatalog.astra(), CarCatalog.porsche()), "stale-id");

    assertEquals(CarCatalog.ASTRA_ID, state.activeCarId());
    assertEquals(CarCatalog.ASTRA_ID, state.openCarId());
  }

  @Test
  void persistedAudiOpensItsTabOnEntry() {
    WorkshopState state = new WorkshopState(
        CarCatalog.production().cars(), CarCatalog.AUDI_ID);

    assertEquals(CarCatalog.AUDI_ID, state.activeCarId());
    assertEquals(CarCatalog.AUDI_ID, state.openCarId());
    assertTrue(state.isTabFocused(CarCatalog.AUDI_ID));
  }

  @Test
  void persistedMiniOpensItsTabOnEntry() {
    WorkshopState state = new WorkshopState(
        CarCatalog.production().cars(), CarCatalog.MINI_ID);

    assertEquals(CarCatalog.MINI_ID, state.activeCarId());
    assertEquals(CarCatalog.MINI_ID, state.openCarId());
    assertTrue(state.isTabFocused(CarCatalog.MINI_ID));
    assertEquals("MINI John Cooper Works", state.activeCar().label());
  }

  @Test
  void confirmingTheMiniFollowsTheSamePersistFirstFlow() {
    WorkshopState state = state();
    state.openCar(CarCatalog.MINI_ID);

    CarDescriptor confirmed = state.confirmActive();

    assertEquals(CarCatalog.MINI_ID, confirmed.id());
    assertEquals(CarCatalog.MINI_ID, state.activeCarId());
    assertTrue(state.openIsActive());
  }

  @Test
  void persistedPorscheOpensItsTabOnEntry() {
    WorkshopState state = new WorkshopState(
        CarCatalog.production().cars(), CarCatalog.PORSCHE_ID);

    assertEquals(CarCatalog.PORSCHE_ID, state.activeCarId());
    assertEquals(CarCatalog.PORSCHE_ID, state.openCarId());
    assertTrue(state.isTabFocused(CarCatalog.PORSCHE_ID));
  }
}
