package com.davidpe.overdriverally.domain.race;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** OVE-81: session-only sector timers, per-sector comparisons and invalid-lap discard. */
class SectorTimingTest {

  @Test
  void newSessionStartsEmptyWithoutBestReferences() {
    SectorTiming sectors = new SectorTiming();

    assertFalse(sectors.lapActive());
    assertEquals(0, sectors.activeSector());
    assertEquals(0.0, sectors.currentSeconds());
    for (int sector = 0; sector < SectorTiming.SECTOR_COUNT; sector++) {
      assertTrue(Double.isNaN(sectors.completedSeconds(sector)));
      assertTrue(Double.isNaN(sectors.bestSeconds(sector)));
      assertFalse(sectors.improved(sector));
    }
  }

  @Test
  void tracksVisibleSectorsAndCommitsBestsOnlyAfterAValidLap() {
    SectorTiming sectors = new SectorTiming();
    sectors.startLap();
    sectors.advance(10.0);
    sectors.completeSector();
    assertEquals(10.0, sectors.completedSeconds(0), 0.0);
    assertEquals(1, sectors.activeSector());
    assertEquals(0.0, sectors.currentSeconds());
    assertTrue(Double.isNaN(sectors.bestSeconds(0)), "no reference before the lap closes");

    sectors.advance(20.0);
    sectors.completeSector();
    assertEquals(20.0, sectors.completedSeconds(1), 0.0);
    assertEquals(2, sectors.activeSector());

    sectors.advance(5.0);
    sectors.finishLap(true);

    assertEquals(10.0, sectors.bestSeconds(0), 0.0);
    assertEquals(20.0, sectors.bestSeconds(1), 0.0);
    assertEquals(5.0, sectors.bestSeconds(2), 0.0);
    assertVisibleLapReset(sectors);
    assertTrue(sectors.lapActive(), "the next lap starts immediately");
  }

  @Test
  void marksOnlyStrictImprovementsInTheSameSectorAndClearsThemAfterFinishing() {
    SectorTiming sectors = new SectorTiming();
    sectors.startLap();
    sectors.advance(10.0);
    sectors.completeSector();
    sectors.advance(20.0);
    sectors.completeSector();
    sectors.advance(5.0);
    sectors.finishLap(true); // bests: S1=10, S2=20, S3=5

    sectors.advance(9.0);
    sectors.completeSector();
    assertTrue(sectors.improved(0), "S1 is strictly faster than its own best");
    assertFalse(sectors.improved(1), "S2 has no completed candidate yet");

    sectors.advance(20.0);
    sectors.completeSector();
    assertFalse(sectors.improved(1), "an equal time is not an improvement");

    sectors.advance(4.0);
    sectors.finishLap(true);
    assertEquals(9.0, sectors.bestSeconds(0), 0.0);
    assertEquals(20.0, sectors.bestSeconds(1), 0.0);
    assertEquals(4.0, sectors.bestSeconds(2), 0.0);
    for (int sector = 0; sector < SectorTiming.SECTOR_COUNT; sector++) {
      assertFalse(sectors.improved(sector), "completed green state clears with the lap");
    }
    assertVisibleLapReset(sectors);
  }

  @Test
  void invalidLapDiscardsCandidatesAndKeepsSessionBests() {
    SectorTiming sectors = new SectorTiming();
    sectors.startLap();
    sectors.advance(10.0);
    sectors.completeSector();
    sectors.advance(20.0);
    sectors.completeSector();
    sectors.advance(5.0);
    sectors.finishLap(true);

    sectors.advance(4.0);
    sectors.completeSector();
    assertTrue(sectors.improved(0));
    sectors.advance(3.0);
    sectors.completeSector();
    assertTrue(sectors.improved(1));
    sectors.advance(2.0);
    sectors.finishLap(false);

    assertEquals(10.0, sectors.bestSeconds(0), 0.0, "invalid S1 candidate discarded");
    assertEquals(20.0, sectors.bestSeconds(1), 0.0, "invalid S2 candidate discarded");
    assertEquals(5.0, sectors.bestSeconds(2), 0.0, "invalid S3 candidate discarded");
    assertVisibleLapReset(sectors);
    assertFalse(sectors.improved(0));
    assertFalse(sectors.improved(1));
    assertFalse(sectors.improved(2));
  }

  @Test
  void rejectsInvalidDurationsAndSectorIndices() {
    SectorTiming sectors = new SectorTiming();
    assertThrows(IllegalArgumentException.class, () -> sectors.advance(Double.NaN));
    assertThrows(IllegalArgumentException.class, () -> sectors.advance(-0.1));
    assertThrows(IndexOutOfBoundsException.class, () -> sectors.bestSeconds(-1));
    assertThrows(IndexOutOfBoundsException.class, () -> sectors.completedSeconds(3));
    assertThrows(IndexOutOfBoundsException.class, () -> sectors.improved(4));
  }

  private static void assertVisibleLapReset(SectorTiming sectors) {
    assertEquals(0, sectors.activeSector());
    assertEquals(0.0, sectors.currentSeconds());
    for (int sector = 0; sector < SectorTiming.SECTOR_COUNT; sector++) {
      assertTrue(Double.isNaN(sectors.completedSeconds(sector)));
    }
  }
}
