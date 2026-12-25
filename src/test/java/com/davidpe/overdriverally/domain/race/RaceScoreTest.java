package com.davidpe.overdriverally.domain.race;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RaceScoreTest {
  private static RaceScore.Observation obs(String id,int laps,double finish,double best,double p) {
    return new RaceScore.Observation(id,laps,finish,p,best,laps==0?List.of():List.of(new CompletedLap(1,best,Double.NaN,Double.NaN,Double.NaN)));
  }
  @Test void poleSortsMeasuredLapsNotGridOrAbsoluteCrossingTimes() {
    var score=new RaceScore(RaceScore.Phase.QUALIFYING,List.of("player","b","c"),5);
    score.waitAtStart(3);
    score.observe(List.of(obs("player",1,100,78,0),obs("b",1,110,70,0),obs("c",1,95,78,0)),1);
    assertEquals(List.of("b","player","c"), score.result().standings().stream().map(RaceScore.Standing::id).toList());
    assertEquals(0,new RacePrizes().award(score.result(),"b"));
  }
  @Test void laterPlayerFinishStillEarnsMeasuredPositionAndSameTickOrderUsesExactCrossing() {
    var score=new RaceScore(RaceScore.Phase.RACE,List.of("player","b","c"),2);
    score.waitAtStart(3);
    score.observe(List.of(obs("b",2,151.002,75,0),obs("c",2,151.001,74,0),obs("player",1,75,75,900)),1);
    assertNull(score.result());
    assertEquals("c",score.standings().getFirst().id());
    score.observe(List.of(obs("player",2,160,79,0),obs("b",3,230,75,0),obs("c",2,151.001,74,0)),1);
    assertEquals(List.of("c","b","player"),score.result().standings().stream().map(RaceScore.Standing::id).toList());
    assertEquals(151.002,score.result().standings().get(1).lastCompletionAt());
    assertEquals(400,new RacePrizes().award(score.result(),"player"));
  }
  @Test void timeoutAndAbandonDoNotFabricateLapTimesOrPrize() {
    var score=new RaceScore(RaceScore.Phase.RACE,List.of("player","b"),2,3);
    score.waitAtStart(3);
    score.observe(List.of(obs("player",0,Double.NaN,Double.NaN,10),obs("b",2,2,1,1)),3);
    assertEquals(RaceScore.Status.DNF,score.result().standings().getLast().status());
    assertEquals(0,new RacePrizes().award(score.result(),"player"));
    var q=new RaceScore(RaceScore.Phase.RACE,List.of("player","b"),1);
    q.waitAtStart(3);
    q.observe(List.of(obs("player",1,1,1,0),obs("b",0,Double.NaN,Double.NaN,0)),1);
    assertEquals(0,new RacePrizes().award(q.abandon(),"player"));
  }
}
