package com.davidpe.overdriverally.infrastructure.gdx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.application.garage.CarSelectionStore;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * OVE-172/173 selection wiring: Astra by default, a confirmed Porsche survives a restart
 * (fresh factory over the same store), stale ids fall back to Astra, and a failed save never
 * changes the in-memory active car.
 */
class CarSelectionFactoryTest {

  private static ScreenFactory factory(CarSelectionStore store) {
    GameInput input = new GameInput(new GameInput.KeyState() {
      @Override public boolean pressed(int key) { return false; }
      @Override public boolean justPressed(int key) { return false; }
    });
    return new ScreenFactory(input, request -> {}, new CameraDistanceState(), store);
  }

  @Test
  void defaultsToAstraWhenNothingWasConfirmed() {
    ScreenFactory factory = factory(new MemoryCarStore(null));

    assertEquals(CarCatalog.ASTRA_ID, factory.selectedCar().id());
    assertEquals(CarCatalog.ASTRA_ID, factory.restoreCarSelection().id());
    assertEquals("astra", CarCatalog.ASTRA_ID);
  }

  @Test
  void confirmedPorscheSurvivesRestartIntoAstraAndBack() {
    MemoryCarStore store = new MemoryCarStore(null);
    ScreenFactory first = factory(store);
    first.restoreCarSelection();

    assertEquals(CarCatalog.PORSCHE_ID, first.saveCarSelection(CarCatalog.PORSCHE_ID).id());
    assertEquals(CarCatalog.PORSCHE_ID, store.loadSelectedCarId().orElseThrow());

    ScreenFactory restarted = factory(store);
    assertEquals(CarCatalog.PORSCHE_ID, restarted.restoreCarSelection().id(),
        "selection is conserved across a restart");

    restarted.saveCarSelection(CarCatalog.ASTRA_ID);
    ScreenFactory again = factory(store);
    assertEquals(CarCatalog.ASTRA_ID, again.restoreCarSelection().id(),
        "returning to Astra also persists");
  }

  @Test
  void stalePersistedIdFallsBackToAstra() {
    ScreenFactory factory = factory(new MemoryCarStore("porsche-356-obsolete"));

    assertEquals(CarCatalog.ASTRA_ID, factory.restoreCarSelection().id());
  }

  @Test
  void failedSaveKeepsThePreviousActiveCar() {
    CarSelectionStore unavailable = new CarSelectionStore() {
      @Override public Optional<String> loadSelectedCarId() { return Optional.empty(); }
      @Override public void saveSelectedCarId(String carId) {
        throw new IllegalStateException("preferences unavailable");
      }
    };
    ScreenFactory factory = factory(unavailable);
    factory.restoreCarSelection();

    assertThrows(IllegalStateException.class,
        () -> factory.saveCarSelection(CarCatalog.PORSCHE_ID));
    assertEquals(CarCatalog.ASTRA_ID, factory.selectedCar().id(),
        "a failed confirmation must not change the active car");
    assertThrows(IllegalArgumentException.class,
        () -> factory.saveCarSelection("unknown-car"));
    assertSame(factory.carCatalog().defaultCar(), factory.selectedCar());
  }

  private static final class MemoryCarStore implements CarSelectionStore {
    private String value;

    MemoryCarStore(String value) { this.value = value; }

    @Override public Optional<String> loadSelectedCarId() { return Optional.ofNullable(value); }

    @Override public void saveSelectedCarId(String carId) { value = carId; }
  }
}
