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
  @Test void abandonedPlayerStillSeesPrizesForFiveGenuineFinishers() {
    var score = new RaceScore(RaceScore.Phase.RACE, List.of("player","b","c","d","e","f"),5);
    score.waitAtStart(3);
    score.observe(List.of(obs("b",5,306.670,56.429,0),obs("c",5,307.887,56.462,0),
        obs("d",5,310.887,56.183,0),obs("e",5,315.637,56.426,0),
        obs("f",5,317.237,56.444,0),obs("player",4,Double.NaN,53.536,400)),1);
    var result = score.abandon();
    var prizes = new RacePrizes();
    assertEquals(List.of(1000L,600L,400L,200L,100L,0L),
        result.standings().stream().map(r -> prizes.classifiedPrize(result,r.id())).toList());
    assertEquals(0,prizes.award(result,"player"), "an abandoned player never receives savings");
    assertEquals(RaceScore.Status.DNF,result.standings().getLast().status());
  }
  @Test void everyCompletedPlaceHasItsConfiguredPrizeAndQualifyingHasNone() {
    var score = new RaceScore(RaceScore.Phase.RACE,List.of("player","b","c","d","e","f"),1);
    score.waitAtStart(3);
    score.observe(List.of(obs("b",1,1,1,0),obs("player",1,2,2,0),obs("c",1,3,3,0),
        obs("d",1,4,4,0),obs("e",1,5,5,0),obs("f",1,6,6,0)),1);
    assertEquals(600,new RacePrizes().award(score.result(),"player"));
    assertEquals(RacePrizes.STANDARD,score.result().standings().stream()
        .map(row -> new RacePrizes().classifiedPrize(score.result(),row.id())).toList());
    var q = new RaceScore(RaceScore.Phase.QUALIFYING,List.of("player","b"),1);
    q.waitAtStart(3);
    q.observe(List.of(obs("player",1,1,1,0),obs("b",1,2,2,0)),1);
    assertEquals(0,new RacePrizes().classifiedPrize(q.result(),"player"));
  }

  @Test void humanRequiredFinisherCanCompleteAfterTimeoutInRaceAndQualifying() {
    for (var phase:RaceScore.Phase.values()) {
      int laps=phase==RaceScore.Phase.QUALIFYING?1:2;
      var score=new RaceScore(phase,List.of("player","b"),laps,3,"player");
      score.waitAtStart(3);
      score.observe(List.of(obs("b",laps,2,1,0),obs("player",0,Double.NaN,Double.NaN,100)),4);
      assertNull(score.result(), "the timeout must not cancel the user's timing");
      score.observe(List.of(obs("b",laps+1,8,1,0),obs("player",laps,10,5,0)),6);
      assertNotNull(score.result());
      assertEquals(2,score.result().standings().size());
      assertEquals(2,score.result().standings().getFirst().lastCompletionAt());
      assertEquals(10,score.result().standings().getLast().lastCompletionAt());
      assertEquals(laps,score.result().standings().getLast().completedLaps());
      assertEquals(phase==RaceScore.Phase.RACE?600:0,new RacePrizes().award(score.result(),"player"));
    }
  }

}
