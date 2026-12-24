package com.davidpe.overdriverally.infrastructure.gdx.screen;

import static org.junit.jupiter.api.Assertions.*;
import com.davidpe.overdriverally.domain.race.CompletedLap;
import com.davidpe.overdriverally.domain.race.DuelReport;
import com.davidpe.overdriverally.domain.race.DuelScore;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class DuelLapChartTest {
  private static CompletedLap lap(int number,double time){
    return new CompletedLap(number,time,Double.NaN,Double.NaN,Double.NaN);
  }
  private static DuelReport report(DuelScore.Outcome outcome,List<CompletedLap> player,List<CompletedLap> rival) {
    return new DuelReport(new DuelScore.Result(outcome,Math.max(1,Math.max(player.size(),rival.size())),
        player.size(), rival.size(),100,Double.NaN,Double.NaN),player,rival);
  }
  @Test void freezePreservesOnlyActualMeasuredTimesAndWinner() {
    var p=new ArrayList<>(List.of(lap(1,58.983)));
    var r=new ArrayList<CompletedLap>();
    var report=report(DuelScore.Outcome.PLAYER,p,r);
    p.clear();r.add(lap(1,60));
    assertTrue(report.hasWinner());
    assertEquals(1,report.playerLaps().size());
    assertTrue(report.rivalLaps().isEmpty());
    var chart=new DuelLapChart(report);
    assertEquals(58.983,chart.time(true,0));
    assertTrue(Double.isNaN(chart.time(false,0)));
    assertTrue(chart.normalize(58.983)>0 && chart.normalize(58.983)<=1);
    assertFalse(report(DuelScore.Outcome.TIE,List.of(),List.of()).hasWinner());
    assertFalse(report(DuelScore.Outcome.ABANDONED,List.of(),List.of()).hasWinner());
  }
  @Test void commonAxisAndPaginationIncludeEveryCompletedLap() {
    var player=new ArrayList<CompletedLap>();
    var rival=new ArrayList<CompletedLap>();
    for(int i=1;i<=99;i++)player.add(lap(i,50+i*0.25));
    for(int i=1;i<=98;i++)rival.add(lap(i,60+i*0.25));
    var chart=new DuelLapChart(report(DuelScore.Outcome.PLAYER,player,rival));
    assertEquals(13,chart.pages());
    assertEquals(96,chart.start(12));
    assertEquals(3,chart.count(12));
    assertEquals(74.75,chart.time(true,98));
    assertTrue(Double.isNaN(chart.time(false,98)));
    assertTrue(chart.normalize(50.25)>=0);
    assertTrue(chart.normalize(84.5)<=1);
    assertEquals(chart.normalize(chart.time(true,40)),chart.normalize(chart.time(false,0)),0.02);
  }
  @Test void groupedBarsShareZeroBaselineAndMissingLapKeepsAnEmptySlot() {
    var chart = new DuelLapChart(report(DuelScore.Outcome.RIVAL,
        List.of(lap(1,58.949)),List.of(lap(1,58.661),lap(2,56.346))));
    assertEquals(0,chart.minimum());
    assertEquals(0,chart.normalize(0));
    var p=chart.bar(0,0,true,600).orElseThrow();
    var r=chart.bar(0,0,false,600).orElseThrow();
    assertTrue(p.center()<r.center());
    assertTrue(p.center()+p.width()/2 < r.center()-r.width()/2);
    assertEquals(p.width(),r.width());
    assertEquals(58.949/chart.maximum(),p.fraction(),1e-10);
    assertEquals(58.661/chart.maximum(),r.fraction(),1e-10);
    assertTrue(chart.bar(0,1,true,600).isEmpty());
    assertTrue(chart.bar(0,1,false,600).isPresent());
  }

  @Test void emptyReportAndInvalidSizeHandledWithoutInventingData() {
    var report=report(DuelScore.Outcome.ABANDONED,List.of(),List.of());
    var chart=new DuelLapChart(report);
    assertEquals(1,chart.pages());assertEquals(0,chart.count(0));
    assertTrue(Double.isNaN(chart.time(true,0)));
    assertThrows(IllegalArgumentException.class,()->new DuelReport(report.result(),List.of(lap(1,50)),List.of()));
  }
}
