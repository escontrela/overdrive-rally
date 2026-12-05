package com.davidpe.overdriverally.domain.race;

/** One completed training lap stored in the Hall of Fame. */
public record TrainingLapRecord(String id, String trackId, String initials, long durationMillis) {

  public TrainingLapRecord {
    if (id == null || id.isBlank()) throw new IllegalArgumentException("Record id is required");
    if (trackId == null || trackId.isBlank()) throw new IllegalArgumentException("Track id is required");
    if (!isValidInitials(initials)) throw new IllegalArgumentException("Initials must be three A-Z letters");
    if (durationMillis <= 0) throw new IllegalArgumentException("Lap duration must be positive");
  }

  public static boolean isValidInitials(String value) {
    return value != null && value.matches("[A-Z]{3}");
  }
}
