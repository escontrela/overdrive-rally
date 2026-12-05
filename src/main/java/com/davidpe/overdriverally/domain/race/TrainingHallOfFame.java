package com.davidpe.overdriverally.domain.race;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Immutable, stable top-ten ranking for one training circuit. */
public final class TrainingHallOfFame {
  public static final int MAX_ENTRIES = 10;
  private static final Comparator<TrainingLapRecord> ORDER =
      Comparator.comparingLong(TrainingLapRecord::durationMillis);

  private final String trackId;
  private final List<TrainingLapRecord> entries;

  private TrainingHallOfFame(String trackId, List<TrainingLapRecord> entries) {
    this.trackId = trackId;
    this.entries = List.copyOf(entries);
  }

  public static TrainingHallOfFame empty(String trackId) {
    requireTrackId(trackId);
    return new TrainingHallOfFame(trackId, List.of());
  }

  /** Canonicalizes loaded entries, retaining persisted order for equal lap times. */
  public static TrainingHallOfFame of(String trackId, Collection<TrainingLapRecord> records) {
    requireTrackId(trackId);
    Objects.requireNonNull(records, "records");
    List<TrainingLapRecord> sorted = new ArrayList<>(records.size());
    Set<String> ids = new HashSet<>();
    for (TrainingLapRecord record : records) {
      Objects.requireNonNull(record, "record");
      if (!trackId.equals(record.trackId())) throw new IllegalArgumentException("Record belongs to another track");
      if (!ids.add(record.id())) throw new IllegalArgumentException("Duplicate training record id: " + record.id());
      sorted.add(record);
    }
    sorted.sort(ORDER);
    if (sorted.size() > MAX_ENTRIES) sorted = new ArrayList<>(sorted.subList(0, MAX_ENTRIES));
    return new TrainingHallOfFame(trackId, sorted);
  }

  public String trackId() { return trackId; }
  public List<TrainingLapRecord> entries() { return entries; }
  public boolean isEmpty() { return entries.isEmpty(); }

  public boolean qualifies(long durationMillis) {
    if (durationMillis <= 0) return false;
    return entries.size() < MAX_ENTRIES || durationMillis < entries.get(entries.size() - 1).durationMillis();
  }

  /** Returns an updated ranking, or this snapshot for a duplicate/non-qualifying record. */
  public TrainingHallOfFame register(TrainingLapRecord record) {
    Objects.requireNonNull(record, "record");
    if (!trackId.equals(record.trackId()) || entries.stream().anyMatch(row -> row.id().equals(record.id()))
        || !qualifies(record.durationMillis())) return this;
    List<TrainingLapRecord> updated = new ArrayList<>(entries);
    updated.add(record);
    updated.sort(ORDER); // TimSort preserves older rows when times tie.
    if (updated.size() > MAX_ENTRIES) updated.remove(updated.size() - 1);
    return new TrainingHallOfFame(trackId, updated);
  }

  private static void requireTrackId(String trackId) {
    if (trackId == null || trackId.isBlank()) throw new IllegalArgumentException("Track id is required");
  }
}
