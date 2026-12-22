package com.davidpe.overdriverally.infrastructure.gdx.screen;

import static org.junit.jupiter.api.Assertions.assertFalse;

import com.davidpe.overdriverally.application.TrackSession;
import org.junit.jupiter.api.Test;

class TrainingRivalHudTest {
  @Test
  void sessionDoesNotExposeRivalLapProgressAsHudText() {
    assertFalse(java.util.Arrays.stream(TrackSession.class.getMethods())
        .anyMatch(method -> method.getName().equals("trainingRivalStatusText")),
        "the HUD must not receive a rival lap-count status string");
  }
}
