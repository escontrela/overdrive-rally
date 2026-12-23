package com.davidpe.overdriverally.domain.race;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class TrainingStartLightsTest {
  @Test void flashesAllFiveAmberLampsEveryHalfSimulatedSecond() {
    var lights = new TrainingStartLights();
    assertEquals(StartLightSignal.TRAINING_AMBER, lights.signal());
    for (int i = 0; i < 59; i++) lights.step(1d / 120d);
    assertEquals(StartLightSignal.TRAINING_AMBER, lights.signal());
    lights.step(1d / 120d);
    assertEquals(StartLightSignal.DARK, lights.signal());
    for (int i = 0; i < 59; i++) lights.step(1d / 120d);
    assertEquals(StartLightSignal.DARK, lights.signal());
    lights.step(1d / 120d);
    assertEquals(StartLightSignal.TRAINING_AMBER, lights.signal());
    lights.step(0.75);
    assertEquals(StartLightSignal.DARK, lights.signal());
    lights.reset();
    assertEquals(StartLightSignal.TRAINING_AMBER, lights.signal());
  }

  @Test void displayContractAcceptsFutureRaceRedAndGreenWithoutChoosingTheirSequence() {
    assertEquals(3, new StartLightSignal(StartLightSignal.Aspect.RED, 3).litCount());
    assertEquals(5, new StartLightSignal(StartLightSignal.Aspect.GREEN, 5).litCount());
    assertThrows(IllegalArgumentException.class,
        () -> new StartLightSignal(StartLightSignal.Aspect.DARK, 1));
    assertThrows(IllegalArgumentException.class,
        () -> new StartLightSignal(StartLightSignal.Aspect.AMBER, 6));
    var lights = new TrainingStartLights();
    assertThrows(IllegalArgumentException.class, () -> lights.step(Double.NaN));
    assertThrows(IllegalArgumentException.class, () -> lights.step(-1));
  }
}
