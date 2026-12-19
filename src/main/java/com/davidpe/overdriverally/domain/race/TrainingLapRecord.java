package com.davidpe.overdriverally.domain.race;

/**
 * One completed training lap stored in the Hall of Fame.
 *
 * <p>The stable {@code carId} (OVE-177) identifies the car driven for this lap. It is
 * {@code null} for historical records that predate car persistence: the Hall of Fame shows those
 * (and any id that is not in the current catalog) as unknown, never as the current selection. A
 * non-null id is preserved verbatim so an id from another catalog version round-trips safely.
 */
public record TrainingLapRecord(String id, String trackId, String initials, long durationMillis,
    String carId) {

  /** Compatibility constructor: a record without a known car (historical/legacy entry). */
  public TrainingLapRecord(String id, String trackId, String initials, long durationMillis) {
    this(id, trackId, initials, durationMillis, null);
  }

  public TrainingLapRecord {
    if (id == null || id.isBlank()) throw new IllegalArgumentException("Record id is required");
    if (trackId == null || trackId.isBlank()) throw new IllegalArgumentException("Track id is required");
    if (!isValidInitials(initials)) throw new IllegalArgumentException("Initials must be three A-Z letters");
    if (durationMillis <= 0) throw new IllegalArgumentException("Lap duration must be positive");
    if (carId != null) {
      carId = carId.trim();
      if (carId.isEmpty() || carId.equals("-")) {
        carId = null;
      } else if (carId.indexOf('\t') >= 0 || carId.indexOf('\n') >= 0 || carId.indexOf('\r') >= 0) {
        throw new IllegalArgumentException("Car id must not contain line separators");
      }
    }
  }

  /** True when this record was persisted with a (possibly catalog-unknown) stable car id. */
  public boolean hasCarId() {
    return carId != null;
  }

  /** Same record with confirmed initials; the captured car id is preserved unchanged (OVE-177). */
  public TrainingLapRecord withInitials(String newInitials) {
    return new TrainingLapRecord(id, trackId, newInitials, durationMillis, carId);
  }

  public static boolean isValidInitials(String value) {
    return value != null && value.matches("[A-Z]{3}");
  }
}
