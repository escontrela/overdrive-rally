package com.davidpe.overdriverally.application.garage;

/**
 * Confirmation callback injected into the Workshop screen (OVE-174). The coordinator persists
 * through this boundary first; the screen only marks the car active after it returns normally,
 * so a storage failure keeps the previous active car.
 */
@FunctionalInterface
public interface CarSelectionSaver {
  void save(String carId);
}
