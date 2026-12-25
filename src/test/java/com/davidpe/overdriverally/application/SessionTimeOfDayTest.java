package com.davidpe.overdriverally.application;

import com.davidpe.overdriverally.domain.ambient.BirdConfig;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.race.TimeOfDay;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SessionTimeOfDayTest {
  @Test void dayIsDefaultNightIsConfigurableAndDuelSimulationIsIdentical() {
    var d=TrackDefinition.FIRST_CIRCUIT;
    var day=new TrackSession(d,BirdConfig.defaults(),new SplittableRandom(2));
    var night=new TrackSession(d,BirdConfig.defaults(),new SplittableRandom(2));
    assertEquals(TimeOfDay.DAY,day.timeOfDay());
    day.configureDuel(2);
    night.configureDuel(2,TimeOfDay.NIGHT);
    assertEquals(TimeOfDay.NIGHT,night.timeOfDay());
    for(int i=0;i<1800;i++) {
      var actions=new DrivingActions(.6f,0f,i%600<300?.04f:-.04f,false,true);
      day.step(actions,1.0/120);
      night.step(actions,1.0/120);
      assertEquals(day.astra().snapshot(),night.astra().snapshot());
      assertEquals(day.trainingRivalSnapshot(),night.trainingRivalSnapshot());
      assertEquals(day.playerLapProgress(),night.playerLapProgress());
      assertEquals(day.lapTimer().currentSeconds(),night.lapTimer().currentSeconds(),0);
      assertEquals(day.playerFuel(),night.playerFuel());
      assertEquals(day.duelGapSeconds(),night.duelGapSeconds());
    }
    assertThrows(IllegalStateException.class,()->night.configureTimeOfDay(TimeOfDay.DAY));
    night.reset();
    assertEquals(TimeOfDay.NIGHT,night.timeOfDay());
  }

  @Test void illuminationIsNotCoupledToDuelRules() {
    var session=new TrackSession(TrackDefinition.FIRST_CIRCUIT);
    session.configureTimeOfDay(TimeOfDay.NIGHT);
    assertFalse(session.isDuel());
    assertEquals(TimeOfDay.NIGHT,session.timeOfDay());
    session.step(DrivingActions.neutral(),1.0/120);
    assertThrows(IllegalStateException.class,()->session.configureTimeOfDay(TimeOfDay.DAY));
  }
}
