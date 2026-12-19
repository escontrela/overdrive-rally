package com.davidpe.overdriverally.application.garage;

import java.util.Optional;

/**
 * Persistence boundary for the single confirmed Workshop selection (OVE-173), mirroring the
 * camera-distance store: only a confirmation through the Workshop writes here, and a missing or
 * stale value resolves back to Astra at restore time.
 */
public interface CarSelectionStore {
  String NAMESPACE = "overdrive-rally.garage";

  /** The persisted car id, or empty when nothing valid was ever confirmed. */
  Optional<String> loadSelectedCarId();

  /** Persists a confirmed car id. Implementations may throw when storage is unavailable. */
  void saveSelectedCarId(String carId);
}
