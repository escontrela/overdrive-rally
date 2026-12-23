package com.davidpe.overdriverally.application;

import static org.junit.jupiter.api.Assertions.*;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.race.StartLightSignal;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import org.junit.jupiter.api.Test;

class StartLightsSessionTest {
  @Test void fixedStepAndPauseDoNotDependOnRenderFrequencyOrOtherCars() {
    for (int fps : new int[]{30, 60, 120}) {
      var session = new TrackSession(TrackDefinition.FIRST_CIRCUIT);
      session.setTrainingRivalEnabled(true);
      var input = DrivingActions.neutral();
      assertEquals(StartLightSignal.TRAINING_AMBER, session.startLightSignal());
      for (int i = 0; i < fps / 2; i++) session.step(input, 1d / fps);
      assertEquals(StartLightSignal.DARK, session.startLightSignal(), "fps=" + fps);
      session.pause();
      assertEquals(StartLightSignal.DARK, session.startLightSignal());
      session.step(input, 0);
      assertEquals(StartLightSignal.DARK, session.startLightSignal());
      for (int i = 0; i < fps / 2; i++) session.step(input, 1d / fps);
      assertEquals(StartLightSignal.TRAINING_AMBER, session.startLightSignal());
      assertFalse(session.lapTimer().running(), "lights do not start a timer");
      session.reset();
      assertEquals(StartLightSignal.TRAINING_AMBER, session.startLightSignal());
    }
  }

  @Test void trainingCanDriveThroughGantryAndStartTimerNormallyRegardlessOfLights() {
    var session = new TrackSession(TrackDefinition.FIRST_CIRCUIT);
    var gas = new DrivingActions(1f, 0f, 0f, false, true);
    for (int i = 0; i < 8 * 120 && !session.lapTimer().running(); i++) {
      session.step(gas, 1d / 120d);
    }
    assertTrue(session.lapTimer().running(), "normal finish crossing still starts a Training lap");
    assertTrue(session.visualSnapshot().speed() > 0, "amber/dark is informational, never a barrier");
  }
}
