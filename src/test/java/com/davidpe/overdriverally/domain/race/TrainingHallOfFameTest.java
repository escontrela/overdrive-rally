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

  private static TrainingLapRecord row(String id, String millis) {
    return new TrainingLapRecord(id, "practice", "AAA", Long.parseLong(millis));
  }
}
