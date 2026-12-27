package com.davidpe.overdriverally.application;

import static org.junit.jupiter.api.Assertions.*;

import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.application.race.RaceDriver;
import com.davidpe.overdriverally.application.race.RaceRivalCatalog;
import com.davidpe.overdriverally.domain.ambient.BirdConfig;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.player.DrivingCommand;
import com.davidpe.overdriverally.domain.player.DrivingCommandSource;
import com.davidpe.overdriverally.domain.race.RaceScore;
import com.davidpe.overdriverally.domain.race.TimeOfDay;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

class DrivingCommandsSessionTest {
  private static final double STEP = 1.0 / 120.0;
  private static final DrivingActions GAS = new DrivingActions(1, 0, 0, false, true);

  private TrackSession training() {
    var s = new TrackSession(TrackDefinition.FIRST_CIRCUIT, BirdConfig.defaults(),
        new SplittableRandom(2));
    s.setTrainingRivalEnabled(true);
    return s;
  }

  private TrackSession race() {
    var s = new TrackSession(TrackDefinition.FIRST_CIRCUIT, BirdConfig.defaults(),
        new SplittableRandom(2));
    var drivers = new ArrayList<RaceDriver>();
    drivers.add(new RaceDriver(RaceDriver.PLAYER_ID, "Player", CarCatalog.astra()));
    drivers.addAll(RaceRivalCatalog.production());
    s.configureRace(RaceScore.Phase.RACE, drivers,
        drivers.stream().map(RaceDriver::id).toList(), 3, TimeOfDay.DAY, false);
    return s;
  }

  @Test void commandValidationAndNeutralAreIndependentOfDevices() {
    assertThrows(IllegalArgumentException.class, () -> new DrivingCommand(" ", 0, GAS));
    assertThrows(IllegalArgumentException.class, () -> new DrivingCommand("player", -1, GAS));
    assertThrows(IllegalArgumentException.class,
        () -> new DrivingActions(Float.NaN, 0, 0, false));
    assertThrows(NullPointerException.class, () -> new DrivingCommand("player", 0, null));
    var command = new DrivingCommand("player", 5,
        new DrivingActions(2, -1, 5, true, true));
    assertEquals(new DrivingActions(1, 0, 1, true, true), command.actionsFor("player", 5));
    assertEquals(DrivingActions.neutral(), command.actionsFor("rival", 5));
    assertEquals(DrivingActions.neutral(), command.actionsFor("player", 4));
    assertEquals(DrivingActions.neutral(), command.actionsFor("player", 6));
    assertEquals(DrivingActions.neutral(), DrivingCommand.neutral("player", 5).actions());
  }

  @Test void legacyKeyboardJoyConHeldInputAndAiFollowExactlyTheSameRoute() {
    var legacy = training();
    var seam = training();
    for (int i = 0; i < 600; i++) {
      var actions = i < 240 ? GAS : DrivingActions.neutral();
      legacy.step(actions, STEP);
      seam.stepCommands(Map.of(RaceDriver.PLAYER_ID, DrivingCommandSource.held(actions)), STEP);
    }
    assertEquals(legacy.astra().snapshot(), seam.astra().snapshot());
    assertEquals(legacy.trainingRivalSnapshot(), seam.trainingRivalSnapshot());
    assertEquals(legacy.playerFuel(), seam.playerFuel());
    assertEquals(legacy.trainingRivalFuel(), seam.trainingRivalFuel());
    assertEquals(legacy.trainingRivalStintState(), seam.trainingRivalStintState());
    assertEquals(legacy.lapTimer().completedLaps(), seam.lapTimer().completedLaps());
    assertEquals(legacy.carPairImpulseCount(), seam.carPairImpulseCount());
    assertEquals(600, seam.nextCommandTick());
  }

  @Test void twoParticipantsHaveIndependentCommandsAndMissingTicksNeverReuseOldThrottle() {
    var controlled = training();
    var reference = training();
    var player = RaceDriver.PLAYER_ID;
    var remote = TrackSession.TRAINING_RIVAL_ID;
    assertEquals(List.of(player, remote), controlled.participantIds());
    DrivingCommandSource commands = (id, tick) -> {
      if (tick == 0) return Optional.of(new DrivingCommand(id, tick, GAS));
      if (tick == 1) return Optional.of(new DrivingCommand(id, 0, GAS)); // stale
      if (tick == 2) return Optional.of(new DrivingCommand(player, tick, GAS)); // wrong recipient
      if (tick == 3) return Optional.of(new DrivingCommand(id, tick + 1, GAS)); // future
      if (tick < 120) return Optional.empty();
      return Optional.of(new DrivingCommand(id, tick, GAS));
    };
    DrivingCommandSource clean = (id, tick) -> Optional.of(
        new DrivingCommand(id, tick, tick == 0 || tick >= 120 ? GAS : DrivingActions.neutral()));
    for (int i = 0; i < 240; i++) {
      controlled.stepCommands(Map.of(remote, commands), STEP);
      reference.stepCommands(Map.of(remote, clean), STEP);
    }
    assertEquals(reference.astra().snapshot(), controlled.astra().snapshot());
    assertEquals(reference.trainingRivalSnapshot(), controlled.trainingRivalSnapshot());
    assertEquals(reference.trainingRivalFuel(), controlled.trainingRivalFuel());
    assertTrue(controlled.trainingRivalSnapshot().speed() > 0);
    assertEquals(0f, controlled.astra().snapshot().speed());
    long tick = controlled.nextCommandTick();
    assertThrows(IllegalArgumentException.class,
        () -> controlled.stepCommands(Map.of("not-in-session", clean), STEP));
    assertEquals(tick, controlled.nextCommandTick());
    controlled.pause();
    assertEquals(tick, controlled.nextCommandTick());
    controlled.reset();
    assertEquals(0, controlled.nextCommandTick());
  }

  @Test void sourceBindingsAreFrameScopedAndResetDoesNotKeepExternalCommands() {
    var session = training();
    var requested = new ArrayList<Long>();
    DrivingCommandSource external = (id, tick) -> {
      requested.add(tick);
      return Optional.of(new DrivingCommand(id, tick, GAS));
    };
    session.stepCommands(Map.of(RaceDriver.PLAYER_ID, external), STEP);
    session.step(DrivingActions.neutral(), STEP);
    session.reset();
    session.stepCommands(Map.of(), STEP);
    assertEquals(List.of(0L), requested, "there is no retained external source after its frame");
    assertEquals(1, session.nextCommandTick());
  }

  @Test void sixCarMixedLocalRemoteAndAiUseTheSameFixedTicksAt30_60_120Fps() {
    var expected = simulateRace(120);
    for (int fps : new int[]{30, 60}) {
      var actual = simulateRace(fps);
      assertEquals(expected.nextCommandTick(), actual.nextCommandTick());
      assertEquals(expected.astra().snapshot(), actual.astra().snapshot());
      assertEquals(expected.raceRivalViews(), actual.raceRivalViews());
      assertEquals(expected.playerFuel(), actual.playerFuel());
      assertEquals(expected.raceStandings(), actual.raceStandings());
      assertEquals(expected.carPairImpulseCount(), actual.carPairImpulseCount());
    }
  }

  private TrackSession simulateRace(int fps) {
    var session = race();
    var ids = session.participantIds();
    assertEquals(6, ids.size());
    var remote = ids.get(1);
    var calls = new ArrayList<Long>();
    DrivingCommandSource source = (id, tick) -> {
      assertEquals(remote, id);
      calls.add(tick);
      var actions = tick % 240 < 120 ? GAS : DrivingActions.neutral();
      return Optional.of(new DrivingCommand(id, tick, actions));
    };
    var sources = Map.of(RaceDriver.PLAYER_ID, DrivingCommandSource.held(GAS), remote, source);
    while (session.raceStarting()) session.stepCommands(sources, STEP);
    assertTrue(calls.isEmpty(), "countdown never asks a driver to move");
    long firstDrivingTick = session.nextCommandTick();
    int seconds = 8;
    for (int frame = 0; frame < fps * seconds; frame++) {
      session.stepCommands(sources, 1.0 / fps);
    }
    assertEquals(seconds * 120, calls.size());
    for (int i = 0; i < calls.size(); i++) assertEquals(firstDrivingTick + i, calls.get(i));
    assertTrue(session.raceRivalViews().stream().filter(r -> !remote.equals(r.id()))
        .anyMatch(r -> r.pose().speed() > 0f), "unassigned AI still drives in this same race");
    return session;
  }
}
