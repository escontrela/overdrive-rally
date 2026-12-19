package com.davidpe.overdriverally.infrastructure.gdx.screen;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.domain.race.TrainingLapRecord;
import org.junit.jupiter.api.Test;

/**
 * OVE-177 presentation contract (headless): the label the Hall of Fame draws for one record is
 * its persisted car's model, or exactly "Desconocido" for historical/unknown records — the
 * Workshop's active/default car is never substituted.
 */
class HallOfFameCarLabelTest {

  private static final String TRACK = "practice-track-monza-v9";

  @Test
  void knownCarsShowTheirModelLabels() {
    CarCatalog catalog = CarCatalog.production();
    assertEquals("Astra", HallOfFameScreen.carLabelFor(
        new TrainingLapRecord("1", TRACK, "AST", 80_000, CarCatalog.ASTRA_ID), catalog));
    assertEquals("Porsche 911 Carrera", HallOfFameScreen.carLabelFor(
        new TrainingLapRecord("2", TRACK, "POR", 81_000, CarCatalog.PORSCHE_ID), catalog));
    assertEquals("Audi Q3 Sportback", HallOfFameScreen.carLabelFor(
        new TrainingLapRecord("3", TRACK, "AUD", 82_000, CarCatalog.AUDI_ID), catalog));
    assertEquals("MINI John Cooper Works", HallOfFameScreen.carLabelFor(
        new TrainingLapRecord("4", TRACK, "MIN", 83_000, CarCatalog.MINI_ID), catalog));
  }

  @Test
  void historicalAndUnknownRecordsShowExactlyDesconocido() {
    CarCatalog catalog = CarCatalog.production();
    assertEquals("Desconocido", HallOfFameScreen.carLabelFor(
        new TrainingLapRecord("legacy", TRACK, "OLD", 90_000), catalog),
        "the historical 4-arg record has no car");
    assertEquals("Desconocido", HallOfFameScreen.carLabelFor(
        new TrainingLapRecord("future", TRACK, "FUT", 91_000, "future-hover-car"), catalog),
        "an id this catalog does not know displays safely as unknown");
    assertEquals("Desconocido", HallOfFameScreen.carLabelFor(null, catalog));
    assertEquals("Desconocido", HallOfFameScreen.carLabelFor(
        new TrainingLapRecord("legacy", TRACK, "OLD", 90_000), null),
        "a null catalog falls back to production labels, still unknown for car-less records");
  }
}
