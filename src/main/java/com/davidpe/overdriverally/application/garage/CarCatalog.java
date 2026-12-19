package com.davidpe.overdriverally.application.garage;

import com.davidpe.overdriverally.domain.player.AstraSpriteSheet;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Ordered catalog of selectable cars for the Workshop (OVE-172/173). Production registers Astra
 * first (the historical default) and then the Porsche 911 Carrera; both are available from the
 * start. The catalog holds product metadata and art paths only: no textures, screens or stores.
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
 * </ul>
 */
public final class CarCatalog {

  public static final String ASTRA_ID = "astra";
  public static final String PORSCHE_ID = "porsche-911-carrera";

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

  /** Production catalog: Astra (default) first, then Porsche 911 Carrera. */
  public static CarCatalog production() {
    return new CarCatalog(List.of(astra(), porsche()));
  }

  public static CarDescriptor astra() {
    return new CarDescriptor(ASTRA_ID, "Astra", "Opel Astra K 5 puertas (2015-2021)",
        "assets/images/ui/garage/astra-front-v1.png",
        "assets/images/ui/garage/astra-side-v1.png",
        AstraSpriteSheet.ASTRA,
        4370, 1809, 1485, 2662, null);
  }

  public static CarDescriptor porsche() {
    return new CarDescriptor(PORSCHE_ID, "Porsche 911 Carrera",
        "Porsche 911 Carrera coupe (992)",
        "assets/images/ui/garage/porsche-911-carrera-front-v1.png",
        "assets/images/ui/garage/porsche-911-carrera-side-v1.png",
        AstraSpriteSheet.PORSCHE,
        4542, 1852, 1302, 2450, 1520);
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
}
