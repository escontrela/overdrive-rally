package com.davidpe.overdriverally.application.garage;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Pure Workshop navigation state (OVE-173/174): the confirmed active car, the explored (open)
 * tab and the keyboard/mouse focus are three distinct concepts. Opening a tab or moving focus
 * never changes the active car; only an explicit confirmation (through the injected saver, then
 * {@link #confirmActive()}) does. Leaving the Workshop without confirming therefore preserves
 * the previously active car and its persisted selection.
 *
 * <p>Focus order is every car tab in catalog order, then the Select action, then Back.
 */
public final class WorkshopState {

  private final List<CarDescriptor> cars;
  private String activeCarId;
  private String openCarId;
  private int focusIndex;

  public WorkshopState(List<CarDescriptor> cars, String activeCarId) {
    Objects.requireNonNull(cars, "cars");
    if (cars.isEmpty()) throw new IllegalArgumentException("At least one car is required");
    this.cars = List.copyOf(cars);
    this.activeCarId = resolve(cars, activeCarId).id();
    this.openCarId = this.activeCarId;
    this.focusIndex = indexOf(this.openCarId);
  }

  public List<CarDescriptor> cars() { return cars; }

  public CarDescriptor activeCar() { return resolve(cars, activeCarId); }

  public CarDescriptor openCar() { return resolve(cars, openCarId); }

  public String activeCarId() { return activeCarId; }

  public String openCarId() { return openCarId; }

  public boolean isActive(String carId) { return activeCarId.equals(carId); }

  public boolean isOpen(String carId) { return openCarId.equals(carId); }

  /** True when the explored tab is already the confirmed active car. */
  public boolean openIsActive() { return openCarId.equals(activeCarId); }

  /** Focus slots: one per car tab, then Select, then Back. */
  public int focusCount() { return cars.size() + 2; }

  public int focusIndex() { return focusIndex; }

  public boolean isTabFocused(String carId) {
    return focusIndex == indexOf(carId);
  }

  public boolean isSelectFocused() { return focusIndex == cars.size(); }

  public boolean isBackFocused() { return focusIndex == cars.size() + 1; }

  /** Car id of the focused tab, or empty when Select/Back is focused. */
  public Optional<String> focusedCarId() {
    return focusIndex < cars.size() ? Optional.of(cars.get(focusIndex).id()) : Optional.empty();
  }

  /** Opens a tab (exploring it) and moves focus to it. Unknown ids are rejected. */
  public void openCar(String carId) {
    CarDescriptor car = resolve(cars, carId);
    if (!car.id().equals(carId)) {
      throw new IllegalArgumentException("Unknown car id: " + carId);
    }
    openCarId = car.id();
    focusIndex = indexOf(car.id());
  }

  /** Opens the adjacent tab with wrap-around (Left/Right) and focuses it. */
  public void openAdjacentTab(int delta) {
    int openIndex = indexOf(openCarId);
    int next = Math.floorMod(openIndex + delta, cars.size());
    openCar(cars.get(next).id());
  }

  /** Moves focus without opening anything (Up/Down), wrapping at both ends. */
  public void moveFocus(int delta) {
    focusIndex = Math.floorMod(focusIndex + delta, focusCount());
  }

  /** Sets focus directly (mouse hover/click); clamped into range. */
  public void setFocusIndex(int index) {
    focusIndex = Math.max(0, Math.min(index, focusCount() - 1));
  }

  /** Sets focus to a car's tab without opening it. Unknown ids are rejected. */
  public void focusCarTab(String carId) {
    if (indexOf(carId) < 0) throw new IllegalArgumentException("Unknown car id: " + carId);
    focusIndex = indexOf(carId);
  }

  /**
   * Marks the open tab as the confirmed active car. Callers must persist first through the
   * selection saver; this state never touches storage itself.
   */
  public CarDescriptor confirmActive() {
    activeCarId = openCarId;
    return activeCar();
  }

  private int indexOf(String carId) {
    if (carId == null) return -1;
    for (int i = 0; i < cars.size(); i++) {
      if (cars.get(i).id().equals(carId)) return i;
    }
    return -1;
  }

  private static CarDescriptor resolve(List<CarDescriptor> cars, String carId) {
    if (carId != null) {
      for (CarDescriptor car : cars) {
        if (car.id().equals(carId)) return car;
      }
    }
    return cars.get(0);
  }
}
