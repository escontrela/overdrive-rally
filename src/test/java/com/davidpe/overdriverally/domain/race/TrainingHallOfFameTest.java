package com.davidpe.overdriverally.domain.race;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class TrainingHallOfFameTest {
  @Test
  void ordersFastestFirstKeepsStableTiesAndOnlyTopTen() {
    List<TrainingLapRecord> records = new ArrayList<>();
    for (int i = 0; i < 10; i++) records.add(row("id" + i, String.format("%03d", 20_000L + i)));
    TrainingHallOfFame ranking = TrainingHallOfFame.of("practice", records);
    assertTrue(ranking.qualifies(10_000));
    assertFalse(ranking.qualifies(20_009));
    TrainingLapRecord tied = row("tie", "020000");
    TrainingHallOfFame updated = ranking.register(tied);
    assertEquals("id0", updated.entries().get(0).id());
    assertEquals("tie", updated.entries().get(1).id());
    assertEquals(10, updated.entries().size());
    assertFalse(updated.qualifies(updated.entries().get(9).durationMillis()));
  }

  @Test
  void rejectsInvalidInitialsAndDifferentTrack() {
    assertFalse(TrainingLapRecord.isValidInitials("ab1"));
    assertThrows(IllegalArgumentException.class,
        () -> TrainingHallOfFame.of("other", List.of(row("bad", "001000"))));
  }

  @Test
  void carIdIsPreservedThroughRankingOrderingAndTies() {
    // OVE-177: ordering stays purely by duration (stable for ties); the car rides along.
    TrainingHallOfFame ranking = TrainingHallOfFame.of("practice", List.of(
        new TrainingLapRecord("audi", "practice", "AUD", 21_000, "audi-q3-sportback"),
        new TrainingLapRecord("legacy", "practice", "OLD", 20_000),
        new TrainingLapRecord("porsche", "practice", "POR", 20_000, "porsche-911-carrera")));
    assertEquals(List.of("legacy", "porsche", "audi"),
        ranking.entries().stream().map(TrainingLapRecord::id).toList(),
        "fastest first, tied legacy row keeps its earlier position");
    assertNull(ranking.entries().get(0).carId());
    assertFalse(ranking.entries().get(0).hasCarId());
    assertEquals("porsche-911-carrera", ranking.entries().get(1).carId());
    assertEquals("audi-q3-sportback", ranking.entries().get(2).carId());

    TrainingHallOfFame updated = ranking.register(
        new TrainingLapRecord("astra", "practice", "AST", 19_000, "astra"));
    assertEquals("astra", updated.entries().get(0).carId());
    assertEquals("astra", updated.entries().get(0).withInitials("NEW").carId(),
        "confirming initials preserves the captured car");
    assertEquals("NEW", updated.entries().get(0).withInitials("NEW").initials());
  }

  @Test
  void oldConstructorAndBlankOrMarkerCarIdsMeanUnknownCar() {
    assertNull(row("id0", "020000").carId(), "the historical 4-arg constructor stays compatible");
    assertNull(new TrainingLapRecord("b", "practice", "AAA", 1_000, "  ").carId());
    assertNull(new TrainingLapRecord("m", "practice", "AAA", 1_000, "-").carId(),
        "the TSV unknown-car marker normalizes to no car");
    assertEquals("future-hover-car",
        new TrainingLapRecord("u", "practice", "AAA", 1_000, " future-hover-car ").carId(),
        "an unknown id is preserved verbatim (trimmed) instead of being rejected");
    assertThrows(IllegalArgumentException.class,
        () -> new TrainingLapRecord("bad", "practice", "AAA", 1_000, "a\tb"));
  }

  private static TrainingLapRecord row(String id, String millis) {
    return new TrainingLapRecord(id, "practice", "AAA", Long.parseLong(millis));
  }
}
