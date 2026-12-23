package com.davidpe.overdriverally.application;

import static org.junit.jupiter.api.Assertions.*;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.player.FuelTank;
import com.davidpe.overdriverally.domain.player.SurfaceSampler;
import com.davidpe.overdriverally.domain.race.LapProgress;
import com.davidpe.overdriverally.domain.track.PracticeTrackPitStalls;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackSurface;
import org.junit.jupiter.api.Test;

class TrainingFuelServiceTest {
  private static final double STEP = 1d / 120d;

  @Test void playerRefuelsOnlyAfterFullServiceAndPauseDoesNotConsumeFuel() {
    var definition = TrackDefinition.FIRST_CIRCUIT;
    var stall = PracticeTrackPitStalls.create(definition.track(), definition.pitLane()).get(1);
    var player = new Astra(stall.position().x(), stall.position().y());
    player.setHeadingDegrees(stall.headingDegrees());
    player.configureFuel(new FuelTank.Spec(10, 2, 0.1, 0.2), false);
    player.advance(DrivingActions.neutral(), 5f); // stationary fixture with a partly used tank
    var session = new TrackSession(player, new SurfaceSampler(new TrackSurface(definition.track(),
        definition.runoff().sand(), definition.pitLane())));
    // Clock seam: the car already has a valid lap when it enters its box.
    session.lapTimer().crossStartFinish();
    session.lapTimer().advance(70);
    session.lapTimer().crossStartFinish();
    assertEquals(LapProgress.training(1), session.playerLapProgress());
    session.step(DrivingActions.neutral(), STEP);
    assertEquals(PitServiceSession.State.APPROACHING, session.playerPitServiceState());
    for (int i = 0; i < 120; i++) session.step(DrivingActions.neutral(), STEP);
    assertEquals(PitServiceSession.State.SERVICE, session.playerPitServiceState());
    double beforePause = session.playerFuel().litres();
    session.pause();
    assertEquals(beforePause, session.playerFuel().litres());
    for (int i = 0; i < 1199; i++) session.step(DrivingActions.neutral(), STEP);
    assertEquals(PitServiceSession.State.SERVICE, session.playerPitServiceState());
    assertTrue(session.playerFuel().litres() < 10);
    session.step(DrivingActions.neutral(), STEP);
    assertEquals(PitServiceSession.State.RETIRING, session.playerPitServiceState());
    assertEquals(10, session.playerFuel().litres(), 1e-9);
    for (int i = 0; i < 120; i++) session.step(DrivingActions.neutral(), STEP);
    assertEquals(PitServiceSession.State.RELEASED, session.playerPitServiceState());
    assertTrue(session.playerFuel().litres() < 10);
    session.step(DrivingActions.neutral(), STEP);
    assertTrue(session.playerFuel().litres() < 10, "no continuous refill while latched");
    assertEquals(LapProgress.training(1), session.playerLapProgress(), "pit service/pause preserves lap count");
  }

  @Test void infinitePreferenceAppliesToPlayerAndRivalIndependently() {
    var session = new TrackSession(TrackDefinition.FIRST_CIRCUIT);
    session.configureFuel(FuelTank.TRAINING, FuelTank.TRAINING, true);
    session.setTrainingRivalEnabled(true);
    for (int i = 0; i < 500; i++) session.step(DrivingActions.neutral(), STEP);
    assertTrue(session.playerFuel().infinite());
    assertTrue(session.trainingRivalFuel().infinite());
    assertEquals(FuelTank.TRAINING.capacity(), session.playerFuel().litres());
    assertEquals(FuelTank.TRAINING.capacity(), session.trainingRivalFuel().litres());
  }
}
