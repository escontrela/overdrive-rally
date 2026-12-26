package com.davidpe.overdriverally.infrastructure.gdx.screen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.graphics.Color;
import com.davidpe.overdriverally.domain.race.SectorTiming;
import com.davidpe.overdriverally.domain.race.LapProgress;
import com.davidpe.overdriverally.infrastructure.gdx.VirtualScreenSize;
import com.davidpe.overdriverally.infrastructure.gdx.ui.TrackMinimap;
import org.junit.jupiter.api.Test;

/** OVE-82: sector rows, formatting, improvement color and non-overlapping HUD layout. */
class LapTimerHudTest {

  @Test
  void formatsTrainingAndRaceWithoutRetainingAnyPreviousValue() {
    StringBuilder value = new StringBuilder();
    for (int laps = 0; laps <= 3; laps++) {
      LapTimerHud.appendLapProgress(value, LapProgress.training(laps));
      assertEquals(laps + "/" + laps, value.toString());
    }
    LapTimerHud.appendLapProgress(value, LapProgress.training(123));
    assertEquals("123/123", value.toString());
    LapTimerHud.appendLapProgress(value, LapProgress.race(0, 5));
    assertEquals("0/5", value.toString());
    LapTimerHud.appendLapProgress(value, LapProgress.race(3, 5));
    assertEquals("3/5", value.toString());
    LapTimerHud.appendLapProgress(value, LapProgress.race(5, 5));
    assertEquals("5/5", value.toString());
  }

  @Test
  void unavailableCurrentAndCompletedSectorRowsUseTheExpectedText() {
    SectorTiming sectors = new SectorTiming();
    StringBuilder value = new StringBuilder();

    LapTimerHud.appendSectorValue(value, sectors, 0);
    assertEquals("--", value.toString());
    LapTimerHud.appendSectorValue(value, sectors, 1);
    assertEquals("--", value.toString());
    LapTimerHud.appendSectorValue(value, sectors, 2);
    assertEquals("--", value.toString());

    sectors.startLap();
    sectors.advance(3.25);
    LapTimerHud.appendSectorValue(value, sectors, 0);
    assertEquals("0:03.250", value.toString(), "the active S1 shows elapsed time");
    LapTimerHud.appendSectorValue(value, sectors, 1);
    assertEquals("--", value.toString(), "S2 is not available yet");

    sectors.completeSector();
    sectors.advance(4.5);
    LapTimerHud.appendSectorValue(value, sectors, 0);
    assertEquals("0:03.250", value.toString(), "completed S1 stays frozen");
    LapTimerHud.appendSectorValue(value, sectors, 1);
    assertEquals("0:04.500", value.toString(), "the active S2 counts up");
    LapTimerHud.appendSectorValue(value, sectors, 2);
    assertEquals("--", value.toString());
  }

  @Test
  void greenOnlyAppearsForAStrictImprovementAndClearsOnTheNextLap() {
    SectorTiming sectors = new SectorTiming();
    sectors.startLap();
    sectors.advance(10.0);
    sectors.completeSector();
    sectors.advance(20.0);
    sectors.completeSector();
    sectors.advance(5.0);
    sectors.finishLap(true);

    sectors.advance(9.0);
    sectors.completeSector();
    assertSame(LapTimerHud.SECTOR_IMPROVEMENT, LapTimerHud.sectorColor(sectors, 0));
    assertSame(Color.WHITE, LapTimerHud.sectorColor(sectors, 1), "current sector is normal white");

    sectors.advance(20.0);
    sectors.completeSector();
    assertSame(Color.WHITE, LapTimerHud.sectorColor(sectors, 1), "a tie is normal white");

    sectors.advance(4.0);
    sectors.finishLap(true);
    for (int sector = 0; sector < SectorTiming.SECTOR_COUNT; sector++) {
      assertSame(Color.WHITE, LapTimerHud.sectorColor(sectors, sector),
          "green clears when the new lap starts at S1");
    }
  }

  @Test
  void invalidLapResetsVisibleRowsWithoutColoringThem() {
    SectorTiming sectors = new SectorTiming();
    sectors.startLap();
    sectors.advance(4.0);
    sectors.completeSector();
    sectors.advance(3.0);
    sectors.completeSector();
    sectors.finishLap(false);

    StringBuilder value = new StringBuilder();
    LapTimerHud.appendSectorValue(value, sectors, 0);
    assertEquals("0:00.000", value.toString(), "S1 is active again");
    LapTimerHud.appendSectorValue(value, sectors, 1);
    assertEquals("--", value.toString());
    LapTimerHud.appendSectorValue(value, sectors, 2);
    assertEquals("--", value.toString());
    for (int sector = 0; sector < SectorTiming.SECTOR_COUNT; sector++) {
      assertSame(Color.WHITE, LapTimerHud.sectorColor(sectors, sector));
    }
  }

  @Test
  void sectorRowsFitBelowTheLapRowsAndClearTheDashboardAndMinimap() {
    float top = VirtualScreenSize.HEIGHT - 20f;
    float panelLeft = 20f;
    float panelRight = panelLeft + LapTimerHud.panelWidth();
    float panelBottom = top - LapTimerHud.panelHeight();
    float minimapLeft = VirtualScreenSize.WIDTH - TrackMinimap.EDGE_MARGIN
        - TrackMinimap.PANEL_WIDTH;

    assertTrue(panelBottom > Stage1HudLayout.BOTTOM + Stage1HudLayout.HEIGHT,
        "timing panel clears the lower dashboard");
    assertTrue(panelRight < minimapLeft, "timing panel does not overlap the minimap");
    assertEquals(3, LapTimerHud.sectorRowCount());
    assertTrue(LapTimerHud.sectorBaseline(top, 0) < top - 72f,
        "S1 starts below the BEST row");
    for (int sector = 0; sector < LapTimerHud.sectorRowCount(); sector++) {
      float baseline = LapTimerHud.sectorBaseline(top, sector);
      assertTrue(baseline > panelBottom, "sector row inside the panel");
      if (sector > 0) {
        assertTrue(baseline < LapTimerHud.sectorBaseline(top, sector - 1),
            "rows are ordered S1/S2/S3");
      }
    }
  }
  @Test
  void competitionPositionFitsInAnExtraRowBelowSectors() {
    var text = new StringBuilder();
    LapTimerHud.appendRacePosition(text, 6, 6);
    assertEquals("P6/6", text.toString());
    LapTimerHud.appendRacePosition(text, 1, 6);
    assertEquals("P1/6", text.toString());
    float top = VirtualScreenSize.HEIGHT - 20f;
    float baseline = LapTimerHud.competitionBaseline(top);
    assertTrue(baseline < LapTimerHud.sectorBaseline(top, 2));
    assertTrue(baseline - 8f > top - LapTimerHud.panelHeight(true));
    assertTrue(top - LapTimerHud.panelHeight(true) > Stage1HudLayout.BOTTOM + Stage1HudLayout.HEIGHT);
  }

  @Test void allSixLiveStandingsFitInThreeRowsInsteadOfSectorRows() {
    float top = VirtualScreenSize.HEIGHT - 20f;
    float left = 20f;
    float bottom = top - LapTimerHud.racePanelHeight(6);
    assertTrue(bottom > Stage1HudLayout.BOTTOM + Stage1HudLayout.HEIGHT);
    assertTrue(LapTimerHud.showsSectors(null), "free Training and One to One retain sector timings");
    for (var phase : com.davidpe.overdriverally.domain.race.RaceScore.Phase.values())
      assertFalse(LapTimerHud.showsSectors(phase), "both simple race phases hide sector rows");
    assertEquals(LapTimerHud.sectorBaseline(top,0),LapTimerHud.racePhaseBaseline(top));
    assertTrue(LapTimerHud.racePanelHeight(6) < 204f, "reclaim the previous 3 sector rows");
    assertTrue(LapTimerHud.leaderboardBaseline(top, 0) < LapTimerHud.racePhaseBaseline(top));
    assertTrue(LapTimerHud.leaderboardBaseline(top, 5) - 8f > bottom);
    assertEquals(LapTimerHud.leaderboardBaseline(top, 0), LapTimerHud.leaderboardBaseline(top, 1));
    assertTrue(LapTimerHud.leaderboardBaseline(top, 2) < LapTimerHud.leaderboardBaseline(top, 1));
    assertTrue(LapTimerHud.leaderboardBaseline(top, 4) < LapTimerHud.leaderboardBaseline(top, 3));
    assertTrue(LapTimerHud.leaderboardX(left, 1) + 35 < left + LapTimerHud.panelWidth());
    var text = new StringBuilder();
    LapTimerHud.appendLeaderboardEntry(text, new com.davidpe.overdriverally.application.race.RaceLeaderboard.Entry(6,"YOU",true));
    assertEquals("6 YOU",text.toString());
  }

}
