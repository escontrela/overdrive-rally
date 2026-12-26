package com.davidpe.overdriverally.application;

import static org.junit.jupiter.api.Assertions.*;
import com.davidpe.overdriverally.domain.ambient.BirdConfig;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.player.FuelTank;
import com.davidpe.overdriverally.domain.race.DuelScore;
import com.davidpe.overdriverally.domain.race.LapProgress;
import com.davidpe.overdriverally.domain.race.StartLightSignal;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

class DuelSessionTest {
  private static final double STEP=1.0/120;

  private TrackSession duel(int laps) {
    var session = new TrackSession(TrackDefinition.FIRST_CIRCUIT, BirdConfig.defaults(), new SplittableRandom(2));
    session.configureDuel(laps);
    return session;
  }

  @Test void bothCarsWaitOnGridForTheSameStart() {
    var session = duel(3);
    assertEquals(LapProgress.race(0,3), session.playerLapProgress());
    assertEquals(StartLightSignal.Aspect.RED, session.startLightSignal().aspect());
    var player = session.astra().snapshot(); var rival = session.trainingRivalSnapshot();
    assertTrue(Math.hypot(player.x()-rival.x(),player.y()-rival.y()) > 60);
    for(int tick=0;tick<359;tick++) session.step(new DrivingActions(1,0,0,false), STEP);
    assertEquals(player.x(),session.astra().x(),0);
    assertEquals(player.y(),session.astra().y(),0);
    assertEquals(rival.x(),session.trainingRivalSnapshot().x(),0);
    assertEquals(0,session.duelElapsedSeconds(),0);
    session.pause();
    session.step(new DrivingActions(1,0,0,false), STEP);
    assertFalse(session.duelStarting());
    assertEquals(StartLightSignal.Aspect.GREEN,session.startLightSignal().aspect());
    session.step(new DrivingActions(1,0,0,false), STEP);
    assertEquals(STEP,session.duelElapsedSeconds(),1e-10);
    assertEquals(0,session.lapTimer().completedLaps());
  }

  @Test void rivalFinishesFirstButPlayerKeepsDrivingUntilTheirOwnFinish() {
    var session=duel(1);
    session.configureFuel(FuelTank.TRAINING,FuelTank.TRAINING,true);
    for(int tick=0;tick<24000&&session.trainingRivalLapTelemetry().completedLaps()==0;tick++) {
      session.step(DrivingActions.neutral(),STEP);
      assertNotEquals("RETURNING_TO_BOXES",session.trainingRivalStintState());
    }
    assertEquals(1,session.trainingRivalLapTelemetry().completedLaps());
    assertNull(session.duelResult(),"the rival must not end the player's race");
    assertNull(session.duelReport());
    double before = session.duelElapsedSeconds();
    var pilot = new TrainingRivalPilot();
    for (int tick=0;tick<36000&&session.duelResult()==null;tick++) {
      var traffic=java.util.List.of(TrainingTrafficDecision.VehicleView.from(session.trainingRivalSnapshot()));
      session.step(pilot.actions(session.astra().snapshot(),session.definition().track(),traffic,
          session.definition().obstacles(),session.playerSlipstream()),STEP);
    }
    assertNotNull(session.duelResult());
    var result=session.duelResult();
    assertEquals(DuelScore.Outcome.RIVAL,result.outcome());
    assertEquals(1,result.rivalLaps());
    assertEquals(1,result.playerLaps());
    var report=session.duelReport();
    assertEquals(1,report.rivalLaps().size());
    assertEquals(1,report.playerLaps().size());
    assertTrue(report.hasWinner());
    assertTrue(result.rivalFinishSeconds()>60);
    assertTrue(result.playerFinishSeconds()>before);
    assertTrue(result.playerFinishSeconds()>result.rivalFinishSeconds());
    session.step(new DrivingActions(1,0,0,false),1);
    assertSame(result,session.duelResult());
    assertSame(result,session.finishOrAbandonDuel());
    session.reset();
    assertNull(session.duelResult());
    assertNull(session.duelReport());
    assertEquals(1,report.rivalLaps().size(),"previous report stays frozen on reset");
    assertEquals(LapProgress.race(0,1),session.playerLapProgress());
    assertEquals(0,session.duelElapsedSeconds(),0);
    assertTrue(session.duelStarting());
    assertEquals(0,session.astra().snapshot().speed(),0);
  }

  @Test void playerCanWinOnTheSameSimulationAgainstTheRival() {
    var session = duel(1);
    // A compact rival tank exercises independent fuel and permits a deterministic player win.
    session.configureFuel(FuelTank.TRAINING, new FuelTank.Spec(0.1, 0.02, .006, .100), false);
    var pilot = new TrainingRivalPilot();
    for (int tick=0;tick<24000 && session.duelResult()==null;tick++) {
      session.step(pilot.actions(session.astra().snapshot(), session.definition().track()), STEP);
    }
    assertNotNull(session.duelResult());
    assertEquals(DuelScore.Outcome.PLAYER, session.duelResult().outcome());
    assertEquals(LapProgress.race(1,1), session.playerLapProgress());
    assertEquals(1,session.completedPlayerLaps().size());
    assertEquals(session.completedPlayerLaps(), session.duelReport().playerLaps());
    assertTrue(Double.isNaN(session.duelResult().rivalFinishSeconds()));
  }

  @Test void freeTrainingUnchangedAndEscapeReturnsAbandonedResult() {
    var free=new TrackSession(TrackDefinition.FIRST_CIRCUIT);
    assertFalse(free.isDuel());
    assertEquals(LapProgress.training(0),free.playerLapProgress());
    assertEquals(StartLightSignal.Aspect.AMBER,free.startLightSignal().aspect());
    var session=duel(5);
    assertEquals(DuelScore.Outcome.ABANDONED,session.finishOrAbandonDuel().outcome());
    assertTrue(Double.isNaN(session.duelResult().playerFinishSeconds()));
  }
}
