package com.davidpe.overdriverally.application.garage;

import com.davidpe.overdriverally.domain.player.AstraSpriteSheet;
import com.davidpe.overdriverally.domain.player.FuelTank;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Ordered catalog of selectable cars for the Workshop (OVE-172/173). Production registers Astra
 * first (the historical default), then the Porsche 911 Carrera, then the Audi Q3 Sportback as
 * the third selectable car, then the MINI John Cooper Works as the fourth (OVE-178); all are
 * available from the start and share the same simulation. The catalog holds product metadata
 * and art paths only: no textures, screens or stores.
 *
 * <p>Documented variants behind the technical sheet:
 * <ul>
 *   <li><b>Astra</b> — Opel Astra K 5-door hatchback (2015-2021): 4370 x 1809 x 1485 mm,
 *       wheelbase 2662 mm. Kerb weight varies by powertrain, so no single weight is shown.</li>
 *   <li><b>Porsche</b> — Porsche 911 Carrera coupe (992), official Porsche technical data
 *       (Porsche Espana, 911 Carrera page): 4542 x 1852 x 1302 mm (height PASM -10 DIN),
 *       wheelbase 2450 mm, DIN weight 1520 kg. The delivered PO artwork keeps the graphite body
 *       and large rear wing of the reference photos; the wing is visual only and the sheet values
 *       are the documented Carrera coupe baseline.</li>
 *   <li><b>Audi</b> — Audi Q3 Sportback (PO artwork: white, e-hybrid badge side view). No
 *       dimension from a verified source is recorded in this repository, so length, width,
 *       height, wheelbase and weight stay unconfirmed and are presented as
 *       {@value CarDescriptor#UNCONFIRMED} rather than guessed.</li>
 *   <li><b>MINI</b> — MINI John Cooper Works three-door hatchback (PO artwork: black, black
 *       wheels with red calipers and accents; the three-door body in the photos, not the
 *       five-door of the search title behind them). As with the Audi, no dimension from a
 *       verified source for this exact variant is recorded in this repository, so length,
 *       width, height, wheelbase and weight stay unconfirmed rather than guessed.</li>
 * </ul>
 */
public final class CarCatalog {

  public static final String ASTRA_ID = "astra";
  public static final String PORSCHE_ID = "porsche-911-carrera";
  public static final String AUDI_ID = "audi-q3-sportback";
  public static final String MINI_ID = "mini-john-cooper-works";

  /**
   * Exact Hall of Fame label for a record with no known car (OVE-177): historical records that
   * predate car persistence and ids that are not in this catalog. It is never the current
   * selection and never the catalog default.
   */
  public static final String UNKNOWN_CAR_LABEL = "Desconocido";

  private final List<CarDescriptor> cars;

  public CarCatalog(Collection<CarDescriptor> cars) {
    Objects.requireNonNull(cars, "cars");
    if (cars.isEmpty()) throw new IllegalArgumentException("At least one car is required");
    Set<String> ids = new HashSet<>();
    for (CarDescriptor car : cars) {
      Objects.requireNonNull(car, "car");
      if (!ids.add(car.id())) {
        throw new IllegalArgumentException("Duplicate car id: " + car.id());
      }
    }
    this.cars = List.copyOf(cars);
  }

  /** Production catalog: Astra (default) first, then Porsche 911 Carrera, then Audi Q3
   *  Sportback, then MINI John Cooper Works. */
  public static CarCatalog production() {
    return new CarCatalog(List.of(astra(), porsche(), audi(), mini()));
  }

  public static CarDescriptor astra() {
    return new CarDescriptor(ASTRA_ID, "Astra", "Opel Astra K 5-door (2015-2021)",
        "assets/images/ui/garage/astra-front-v1.png",
        "assets/images/ui/garage/astra-side-v1.png",
        AstraSpriteSheet.ASTRA,
        4370, 1809, 1485, 2662, null, TeamLivery.ASTRA, FuelTank.TRAINING);
  }

  public static CarDescriptor porsche() {
    return new CarDescriptor(PORSCHE_ID, "Porsche 911 Carrera",
        "Porsche 911 Carrera coupe (992)",
        "assets/images/ui/garage/porsche-911-carrera-front-v1.png",
        "assets/images/ui/garage/porsche-911-carrera-side-v1.png",
        AstraSpriteSheet.PORSCHE,
        4542, 1852, 1302, 2450, 1520, TeamLivery.PORSCHE, FuelTank.TRAINING);
  }

  public static CarDescriptor audi() {
    return new CarDescriptor(AUDI_ID, "Audi Q3 Sportback",
        "Audi Q3 Sportback (PO artwork)",
        "assets/images/ui/garage/audi-q3-sportback-front-v1.png",
        "assets/images/ui/garage/audi-q3-sportback-side-v1.png",
        AstraSpriteSheet.AUDI,
        null, null, null, null, null, TeamLivery.AUDI, FuelTank.TRAINING);
  }

  public static CarDescriptor mini() {
    return new CarDescriptor(MINI_ID, "MINI John Cooper Works",
        "MINI John Cooper Works three-door hatchback (PO artwork)",
        "assets/images/ui/garage/mini-john-cooper-works-front-v1.png",
        "assets/images/ui/garage/mini-john-cooper-works-side-v1.png",
        AstraSpriteSheet.MINI,
        null, null, null, null, null, TeamLivery.MINI, FuelTank.TRAINING);
  }

  /** Current optional NPC vehicle, not a selectable Workshop entry. */
  public static CarDescriptor trainingRival() {
    var art = AstraSpriteSheet.SUBARU_IMPREZA_GC8_TRAINING_RIVAL;
    return new CarDescriptor("subaru-impreza-gc8-training-rival", "Subaru Impreza GC8",
        "Training rival", art.normalPath(), art.normalPath(), art,
        null, null, null, null, null, TeamLivery.SUBARU, FuelTank.TRAINING);
  }

  public List<CarDescriptor> cars() { return cars; }

  /** Astra in production; the first injected descriptor for test catalogs. */
  public CarDescriptor defaultCar() { return cars.get(0); }

  /** Resolves a stable catalog id, falling back to the default car for unknown/null ids. */
  public CarDescriptor resolve(String carId) {
    return find(carId).orElse(defaultCar());
  }

  public Optional<CarDescriptor> find(String carId) {
    if (carId == null) return Optional.empty();
    for (CarDescriptor car : cars) {
      if (car.id().equals(carId)) return Optional.of(car);
    }
    return Optional.empty();
  }

  /**
   * Hall of Fame label for a persisted record car id (OVE-177). Known ids show their catalog
   * label; {@code null}, blank and unknown ids show {@value #UNKNOWN_CAR_LABEL}. Unlike {@link
   * #resolve}, this never falls back to the default (active) car, so historical records are not
   * attributed to whatever car is currently selected.
   */
  public String labelForRecordCarId(String carId) {
    return find(carId).map(CarDescriptor::label).orElse(UNKNOWN_CAR_LABEL);
  }
}
