package com.davidpe.overdriverally.infrastructure.gdx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.application.Stage1Session;
import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.application.garage.CarSelectionStore;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.persistence.LocalTrainingHallOfFameRepository;
import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * OVE-172/173 selection wiring: Astra by default, a confirmed Porsche survives a restart
 * (fresh factory over the same store), stale ids fall back to Astra, and a failed save never
 * changes the in-memory active car.
 */
class CarSelectionFactoryTest {

  @TempDir Path directory;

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
  void confirmedMiniSurvivesRestart() {
    MemoryCarStore store = new MemoryCarStore(null);
    ScreenFactory first = factory(store);
    first.restoreCarSelection();

    assertEquals(CarCatalog.MINI_ID, first.saveCarSelection(CarCatalog.MINI_ID).id());
    assertEquals(CarCatalog.MINI_ID, store.loadSelectedCarId().orElseThrow());

    ScreenFactory restarted = factory(store);
    assertEquals(CarCatalog.MINI_ID, restarted.restoreCarSelection().id(),
        "the MINI selection is conserved across a restart");
    assertEquals("MINI John Cooper Works", restarted.selectedCar().label());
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

  @Test
  void trainingRecordKeepsRaceEntryCarEvenIfGarageChangesAfterwards() {
    // OVE-177: Porsche is confirmed in the Workshop, the race is entered with it, then the
    // Workshop selection changes to Audi and the session pauses. The captured candidate (and
    // the record saved through the initials dialog) must still be the Porsche.
    GameInput input = new GameInput(new GameInput.KeyState() {
      @Override public boolean pressed(int key) { return false; }
      @Override public boolean justPressed(int key) { return false; }
    });
    ScreenFactory factory = new ScreenFactory(input, request -> {}, new CameraDistanceState(),
        new LocalTrainingHallOfFameRepository(directory), new MemoryCarStore(null));
    factory.restoreCarSelection();
    factory.saveCarSelection(CarCatalog.PORSCHE_ID);

    Stage1Session session = new Stage1Session(TrackDefinition.FIRST_CIRCUIT);
    // The exact freeze createStage1Screen performs at actual race session entry.
    factory.noteRaceEntryCar(session, factory.selectedCar().id());
    session.reset();
    assertEquals(CarCatalog.PORSCHE_ID, factory.selectedCar().id(),
        "a race restart does not touch the entry freeze or the selection");
    session.lapTimer().crossStartFinish();
    session.lapTimer().advance(12.345);
    session.lapTimer().crossStartFinish();
    assertEquals(1, session.lapTimer().completedLaps());

    factory.saveCarSelection(CarCatalog.AUDI_ID);
    assertEquals(CarCatalog.AUDI_ID, factory.selectedCar().id(),
        "the garage selection really did change after entry");
    session.pause();

    assertTrue(factory.captureTrainingResult(session));
    assertEquals(CarCatalog.PORSCHE_ID,
        factory.hallOfFameQuery().pending().orElseThrow().record().carId(),
        "capture attributes the lap to the race-entry car, not the current selection");
    assertTrue(factory.hallOfFameQuery().confirmPending("POR"));
    assertEquals(CarCatalog.PORSCHE_ID,
        factory.hallOfFameQuery().ranking().entries().get(0).carId());

    // Restart: a fresh factory/query over the same files still reads the Porsche record.
    ScreenFactory restarted = new ScreenFactory(input, request -> {}, new CameraDistanceState(),
        new LocalTrainingHallOfFameRepository(directory), new MemoryCarStore(CarCatalog.AUDI_ID));
    assertEquals(CarCatalog.AUDI_ID, restarted.restoreCarSelection().id());
    restarted.hallOfFameQuery().enter();
    assertEquals(CarCatalog.PORSCHE_ID,
        restarted.hallOfFameQuery().ranking().entries().get(0).carId(),
        "the persisted record keeps its car across restart and a different active selection");
  }

  private static final class MemoryCarStore implements CarSelectionStore {
    private String value;

    MemoryCarStore(String value) { this.value = value; }

    @Override public Optional<String> loadSelectedCarId() { return Optional.ofNullable(value); }

    @Override public void saveSelectedCarId(String carId) { value = carId; }
  }
}
