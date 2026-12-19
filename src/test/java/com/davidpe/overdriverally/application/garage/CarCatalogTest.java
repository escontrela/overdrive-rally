package com.davidpe.overdriverally.application.garage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.application.Stage1Session;
import com.davidpe.overdriverally.domain.player.AstraSpriteSheet;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.player.DrivingTuning;
import com.davidpe.overdriverally.domain.player.EngineTransmission;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackDistanceScale;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * OVE-173 catalog contract: stable ids, Astra as the default, documented variant dimensions,
 * art references that exist on the classpath, and the shared in-game performance derived from
 * the simulation rather than duplicated per car.
 */
class CarCatalogTest {

  @Test
  void productionCatalogRegistersAstraThenPorscheThenAudiThenMini() {
    CarCatalog catalog = CarCatalog.production();

    assertEquals(4, catalog.cars().size());
    assertEquals(CarCatalog.ASTRA_ID, catalog.cars().get(0).id());
    assertEquals(CarCatalog.PORSCHE_ID, catalog.cars().get(1).id());
    assertEquals(CarCatalog.AUDI_ID, catalog.cars().get(2).id());
    assertEquals(CarCatalog.MINI_ID, catalog.cars().get(3).id());
    assertEquals("astra", CarCatalog.ASTRA_ID);
    assertEquals("porsche-911-carrera", CarCatalog.PORSCHE_ID);
    assertEquals("audi-q3-sportback", CarCatalog.AUDI_ID);
    assertEquals("mini-john-cooper-works", CarCatalog.MINI_ID);
    assertEquals("Astra", catalog.defaultCar().label());
    assertEquals("Porsche 911 Carrera", catalog.cars().get(1).label());
    assertEquals("Audi Q3 Sportback", catalog.cars().get(2).label());
    assertEquals("MINI John Cooper Works", catalog.cars().get(3).label());
    assertEquals(catalog.defaultCar(), catalog.resolve(null));
    assertEquals(catalog.defaultCar(), catalog.resolve("stale-car-from-an-old-version"));
    assertEquals(catalog.cars().get(1), catalog.resolve(CarCatalog.PORSCHE_ID));
    assertEquals(catalog.cars().get(2), catalog.resolve(CarCatalog.AUDI_ID));
    assertEquals(catalog.cars().get(3), catalog.resolve(CarCatalog.MINI_ID));
    assertTrue(catalog.find("nope").isEmpty());
    assertThrows(IllegalArgumentException.class,
        () -> new CarCatalog(List.of(CarCatalog.astra(), CarCatalog.astra())),
        "duplicate stable ids are rejected");
  }

  @Test
  void documentedVariantDimensionsAreCompleteAndFormattedInMillimetres() {
    CarDescriptor astra = CarCatalog.astra();
    assertEquals("Opel Astra K 5-door (2015-2021)", astra.variantNote());
    assertEquals("4370 x 1809 x 1485 mm", astra.dimensionsText());
    assertEquals(Integer.valueOf(2662), astra.wheelbaseMm());
    assertNull(astra.weightKg(),
        "Astra K kerb weight varies by powertrain, so no single value is shown");
    assertTrue(astra.dimensionsComplete());

    CarDescriptor porsche = CarCatalog.porsche();
    assertEquals("Porsche 911 Carrera coupe (992)", porsche.variantNote());
    assertEquals("4542 x 1852 x 1302 mm", porsche.dimensionsText());
    assertEquals(Integer.valueOf(2450), porsche.wheelbaseMm());
    assertEquals(Integer.valueOf(1520), porsche.weightKg());
    assertTrue(porsche.dimensionsComplete());

    CarDescriptor audi = CarCatalog.audi();
    assertEquals(CarCatalog.AUDI_ID, audi.id());
    assertEquals("Audi Q3 Sportback", audi.label());
    assertFalse(audi.dimensionsComplete(),
        "no verified Audi dimension source is recorded, so nothing is guessed");
    assertEquals("To be confirmed x To be confirmed x To be confirmed mm",
        audi.dimensionsText());
    assertNull(audi.wheelbaseMm());
    assertNull(audi.weightKg());
    assertEquals(AstraSpriteSheet.AUDI, audi.drivingArt());

    CarDescriptor mini = CarCatalog.mini();
    assertEquals("mini-john-cooper-works", mini.id());
    assertEquals("MINI John Cooper Works", mini.label());
    assertEquals("MINI John Cooper Works three-door hatchback (PO artwork)", mini.variantNote());
    assertFalse(mini.dimensionsComplete(),
        "no verified MINI dimension source is recorded, so nothing is guessed");
    assertEquals("To be confirmed x To be confirmed x To be confirmed mm",
        mini.dimensionsText());
    assertNull(mini.lengthMm());
    assertNull(mini.widthMm());
    assertNull(mini.heightMm());
    assertNull(mini.wheelbaseMm());
    assertNull(mini.weightKg());
    assertEquals(AstraSpriteSheet.MINI, mini.drivingArt());
  }

  @Test
  void missingMandatoryDimensionIsShownAsToBeConfirmed() {
    CarDescriptor missing = new CarDescriptor("test-car", "Test", "Test variant",
        "assets/images/ui/garage/astra-front-v1.png",
        "assets/images/ui/garage/astra-side-v1.png",
        AstraSpriteSheet.ASTRA, 4000, 1800, null, null, null);

    assertFalse(missing.dimensionsComplete());
    assertEquals("4000 x 1800 x To be confirmed mm", missing.dimensionsText());
    assertThrows(IllegalArgumentException.class,
        () -> new CarDescriptor("bad", "Bad", "Variant", "f.png", "s.png",
            AstraSpriteSheet.ASTRA, 0, 1800, 1400, null, null),
        "present dimensions must be positive");
  }

  @Test
  void catalogArtReferencesExistForBothCars() {
    for (CarDescriptor car : CarCatalog.production().cars()) {
      assertNotNull(resource(car.frontPath()), car.frontPath());
      assertNotNull(resource(car.sidePath()), car.sidePath());
      assertNotNull(resource(car.drivingArt().normalPath()), car.drivingArt().normalPath());
      assertNotNull(resource(car.drivingArt().brakingPath()), car.drivingArt().brakingPath());
      assertNotNull(resource(car.drivingArt().reversePath()), car.drivingArt().reversePath());
      assertNotNull(resource(car.drivingArt().rollLeftPath()), car.drivingArt().rollLeftPath());
      assertNotNull(resource(car.drivingArt().rollRightPath()), car.drivingArt().rollRightPath());
      assertNotNull(resource(car.drivingArt().noseDivePath()), car.drivingArt().noseDivePath());
    }
    assertNotNull(resource("assets/images/ui/garage/workshop-background-v1.jpg"));
  }

  @Test
  void sharedPerformanceComesFromTuningHudScaleAndGearbox() {
    int expectedTopSpeed = Math.round(DrivingTuning.MAX_ENGINE_SPEED
        * TrackDistanceScale.KMH_PER_WORLD_UNIT_PER_SECOND);
    assertEquals(200, expectedTopSpeed, "909.1 u/s reads as 200 km/h on the HUD scale");
    assertEquals(expectedTopSpeed, GamePerformance.TOP_SPEED_KMH);
    assertEquals("200 km/h", GamePerformance.topSpeedText());
    assertEquals(EngineTransmission.GEAR_COUNT, GamePerformance.FORWARD_GEARS);
    assertEquals(6, GamePerformance.FORWARD_GEARS);
  }

  @Test
  void zeroTo100MatchesDeterministicStage1Trial() {
    // Documented trial: production session at spawn on asphalt, full throttle, straight,
    // fixed 1/120 s steps, automatic transmission; reach 100 km/h on the HUD scale.
    Stage1Session session = new Stage1Session(TrackDefinition.FIRST_CIRCUIT);
    DrivingActions fullThrottle = new DrivingActions(1f, 0f, 0f, false);
    double step = 1.0 / 120.0;
    float targetSpeed = 100f / TrackDistanceScale.KMH_PER_WORLD_UNIT_PER_SECOND;
    int steps = 0;
    while (steps < 120 * 30 && session.astra().longitudinalSpeed() < targetSpeed) {
      assertEquals(1f, session.asphaltFraction(), 0.001f, "trial stays on asphalt");
      session.step(fullThrottle, step);
      steps++;
    }
    double measured = steps * step;
    assertEquals(344, steps, "deterministic step count of the documented trial");
    assertEquals(GamePerformance.ZERO_TO_100_SECONDS, measured, step,
        "shared sheet value must stay within one fixed step of the re-measured trial");
    assertEquals("2.9 s", GamePerformance.zeroTo100Text());
    assertTrue(session.astra().engineSnapshot().gear() > 1,
        "automatic shifts ran during the trial (gear=" + session.astra().engineSnapshot().gear() + ")");
  }

  @Test
  void recordCarLabelsUseCatalogLabelsAndDesconocidoForUnknownIds() {
    // OVE-177: known ids show their model label; null/blank/unknown ids show exactly
    // "Desconocido" and must never fall back to the default (Astra) or active car.
    CarCatalog catalog = CarCatalog.production();
    assertEquals("Astra", catalog.labelForRecordCarId(CarCatalog.ASTRA_ID));
    assertEquals("Porsche 911 Carrera", catalog.labelForRecordCarId(CarCatalog.PORSCHE_ID));
    assertEquals("Audi Q3 Sportback", catalog.labelForRecordCarId(CarCatalog.AUDI_ID));
    assertEquals("MINI John Cooper Works", catalog.labelForRecordCarId(CarCatalog.MINI_ID));
    assertEquals("Desconocido", CarCatalog.UNKNOWN_CAR_LABEL);
    assertEquals("Desconocido", catalog.labelForRecordCarId(null));
    assertEquals("Desconocido", catalog.labelForRecordCarId(""));
    assertEquals("Desconocido", catalog.labelForRecordCarId("  "));
    assertEquals("Desconocido", catalog.labelForRecordCarId("-"));
    assertEquals("Desconocido", catalog.labelForRecordCarId("future-hover-car"),
        "an id from another catalog version displays safely as unknown");
    assertNotEquals(catalog.defaultCar().label(), catalog.labelForRecordCarId(null),
        "unknown never resolves to the default/active Astra");
  }

  private static java.io.InputStream resource(String path) {
    return CarCatalog.class.getClassLoader().getResourceAsStream(path);
  }
}
