package com.davidpe.overdriverally.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.race.CheckpointLapTracker;
import com.davidpe.overdriverally.domain.race.SectorTiming;
import com.davidpe.overdriverally.domain.race.LapProgress;
import com.davidpe.overdriverally.domain.track.FinishLine;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.Spawn;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.ScreenFactory;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.persistence.LocalTrainingHallOfFameRepository;
import com.davidpe.overdriverally.visual.EvidenceAutopilot;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * OVE-70: Stage 1 integration around the single active {@link TrackDefinition}. Verifies the
 * definition flows to the session, surface, gates, spawn/finish and Hall of Fame storage without
 * duplicated ids, and that the exit transition only captures completed laps.
 */
class Stage1PracticeTrackIntegrationTest {

  @TempDir Path directory;

  private static final TrackDefinition DEFINITION = TrackDefinition.FIRST_CIRCUIT;

  private static GameInput input() {
    return new GameInput(new GameInput.KeyState() {
      @Override public boolean pressed(int key) { return false; }
      @Override public boolean justPressed(int key) { return false; }
    });
  }

  private ScreenFactory factory() {
    return new ScreenFactory(input(), request -> {}, new CameraDistanceState(),
        new LocalTrainingHallOfFameRepository(directory));
  }

  @Test
  void activeDefinitionIsTheSingleSourceForSessionSurfaceGatesAndStorage() {
    TrackSession session = new TrackSession(DEFINITION);
    assertSame(DEFINITION, session.definition(), "the session keeps the active definition");

    // spawn: on the centerline, one spawn gap behind the finish and heading west
    Spawn spawn = DEFINITION.spawn();
    TrackPoint spawnOnCenterline = DEFINITION.track().pointAt(
        DEFINITION.track().centerlineLength() - TrackDefinition.SPAWN_BEHIND_FINISH);
    assertEquals(spawnOnCenterline.x(), spawn.position().x(), 0.01f);
    assertEquals(spawnOnCenterline.y(), spawn.position().y(), 0.01f);
    assertEquals(270f, spawn.orientationDegrees(), 0.01f, "Heading.WEST");
    assertEquals(spawn.position().x(), session.astra().x(), 0.01f);
    assertEquals(spawn.position().y(), session.astra().y(), 0.01f);
    assertEquals(spawn.orientationDegrees(), session.astra().headingDegrees(), 0.01f);
    assertTrue(DEFINITION.track().isAsphalt(spawn.position().x(), spawn.position().y()));
    assertEquals(0f, DEFINITION.track().lateralDistanceAt(spawn.position().x(), spawn.position().y()), 0.5f);
    float spawnProgress = DEFINITION.track().progressAt(spawn.position().x(), spawn.position().y());
    assertEquals(DEFINITION.track().centerlineLength() - TrackDefinition.SPAWN_BEHIND_FINISH,
        spawnProgress, 1.5f, "spawn gap behind the finish line");

    // the finish gate is the definition's finish line; a forward crossing arms the tracker
    FinishLine finish = DEFINITION.finishLine();
    CheckpointLapTracker tracker = new CheckpointLapTracker(DEFINITION);
    assertEquals(DEFINITION.track().checkpoints().size(), 9, "ordered checkpoint gates");
    TrackPoint before = new TrackPoint(finish.center().x() - finish.crossingDirection().x() * 20f,
        finish.center().y() - finish.crossingDirection().y() * 20f);
    TrackPoint after = new TrackPoint(finish.center().x() + finish.crossingDirection().x() * 20f,
        finish.center().y() + finish.crossingDirection().y() * 20f);
    tracker.step(before.x(), before.y(), after.x(), after.y(), 0.05);
    assertTrue(tracker.timer().running(), "forward crossing of the definition finish arms");

    // storage is keyed by the active revision, not a duplicated string
    LocalTrainingHallOfFameRepository repository = new LocalTrainingHallOfFameRepository(directory);
    assertEquals(directory.resolve("practice-track-monza-v9.hof.tsv"),
        repository.fileFor(TrackDefinition.FIRST_CIRCUIT_ID));
    assertEquals(directory.resolve("practice-track-v1.tsv"),
        repository.fileFor(TrackDefinition.LEGACY_OVAL_TRACK_ID));
    assertEquals("practice-track-monza-v9", TrackDefinition.FIRST_CIRCUIT_ID);
    assertEquals(directory.resolve("practice-track-monza-v5.hof.tsv"),
        repository.fileFor("practice-track-monza-v5"), "previous grandstand revision is preserved");
    assertEquals(directory.resolve("practice-track-monza-v4.hof.tsv"),
        repository.fileFor("practice-track-monza-v4"), "previous grandstand revision is preserved");
    assertEquals(directory.resolve("practice-track-monza-v3.hof.tsv"),
        repository.fileFor("practice-track-monza-v3"), "previous layout revision is preserved");
    // the previous width revision keeps its own untouched file name
    assertEquals(directory.resolve("practice-track-monza-v2.hof.tsv"),
        repository.fileFor("practice-track-monza-v2"));
  }

  @Test
  void freshSessionStartsWithCleanTimerAndEffects() {
    TrackSession session = new TrackSession(DEFINITION);
    assertFalse(session.lapTimer().running());
    assertEquals(0, session.lapTimer().completedLaps());
    assertEquals(LapProgress.training(0), session.playerLapProgress());
    assertEquals(0.0, session.lapTimer().currentSeconds());
    assertTrue(Double.isNaN(session.lapTimer().lastSeconds()));
    assertTrue(Double.isNaN(session.lapTimer().bestSeconds()));
    assertEquals(0, session.grassMask(), "spawn is fully on asphalt");
    assertEquals(1f, session.asphaltFraction(), 1e-6f);
    assertEquals(0f, session.alpha(), 0f);
    SectorTiming sectors = session.sectorTiming();
    assertFalse(sectors.lapActive());
    assertEquals(0, sectors.activeSector());
    for (int sector = 0; sector < SectorTiming.SECTOR_COUNT; sector++) {
      assertTrue(Double.isNaN(sectors.completedSeconds(sector)));
      assertTrue(Double.isNaN(sectors.bestSeconds(sector)));
    }
  }

  @Test
  void acceleratingFromSpawnArmsS1ThroughTheProductionSession() {
    TrackSession session = new TrackSession(DEFINITION);
    DrivingActions throttle = new DrivingActions(1f, 0f, 0f, false);
    for (int frame = 0; frame < 180; frame++) {
      session.step(throttle, 1f / 60f);
    }

    assertTrue(session.lapTimer().running(), "the finish crossing armed the lap");
    assertEquals(LapProgress.training(0), session.playerLapProgress(), "arming is not completing a lap");
    SectorTiming sectors = session.sectorTiming();
    assertTrue(sectors.lapActive());
    assertEquals(0, sectors.activeSector(), "S1 is the active sector after the start line");
    assertTrue(sectors.currentSeconds() > 0.0);
    assertTrue(Double.isNaN(sectors.completedSeconds(1)));
    assertTrue(Double.isNaN(sectors.bestSeconds(0)));
  }

  @Test
  void twoValidProductionLapsUpdateSectorBestsAndResetVisibleSectorTimes() {
    TrackSession session = new TrackSession(DEFINITION);
    // OVE-149: the slower, barrier-safe autopilot pace needs a larger frame budget; the
    // two-valid-laps and sector assertions below are unchanged.
    EvidenceAutopilot.driveLaps(session, 1, 24_000);
    assertEquals(LapProgress.training(1), session.playerLapProgress());
    EvidenceAutopilot.driveLaps(session, 2, 24_000);

    assertEquals(2, session.lapTimer().completedLaps());
    assertEquals(LapProgress.training(2), session.playerLapProgress());
    assertEquals(2, session.completedPlayerLaps().size(), "ESC history agrees with the HUD");
    assertFalse(session.lapTimer().lastLapInvalid());
    assertTrue(session.lapTimer().lastSeconds() > 0.0);
    assertTrue(session.lapTimer().bestSeconds() > 0.0);

    SectorTiming sectors = session.sectorTiming();
    assertEquals(0, sectors.activeSector(), "the finish resets the visible rows to S1");
    assertTrue(sectors.lapActive());
    for (int sector = 0; sector < SectorTiming.SECTOR_COUNT; sector++) {
      assertTrue(Double.isNaN(sectors.completedSeconds(sector)),
          "visible sector times belong to the new lap");
      assertTrue(Double.isFinite(sectors.bestSeconds(sector)),
          "session sector bests survive the finish");
    }

    EvidenceAutopilot.drive(session, 120);
    assertEquals(0, sectors.activeSector(), "S1 continues on the next lap");
    assertTrue(sectors.currentSeconds() > 0.0);
    assertEquals(LapProgress.training(2), session.playerLapProgress(), "partial lap does not increment");
    session.pause();
    assertEquals(LapProgress.training(2), session.playerLapProgress());
    session.lapTimer().invalidateLap();
    assertEquals(LapProgress.training(2), session.playerLapProgress(), "invalid attempt keeps valid count");
    assertEquals(LapProgress.training(0), new TrackSession(DEFINITION).playerLapProgress());
  }

  @Test
  void exitDoesNotAskForInitialsWithoutACompletedLap() {
    ScreenFactory factory = factory();
    TrackSession session = new TrackSession(DEFINITION);
    assertFalse(factory.captureTrainingResult(session), "no lap completed yet");
    assertFalse(factory.isEnteringTrainingInitials());

    // armed but not completed: still no candidate
    session.lapTimer().crossStartFinish();
    session.lapTimer().advance(5.0);
    assertFalse(factory.captureTrainingResult(session));
    assertFalse(factory.isEnteringTrainingInitials());
  }

  @Test
  void exitCapturesOnlyCompletedLaps() {
    ScreenFactory factory = factory();
    TrackSession session = new TrackSession(DEFINITION);
    // transition seam: the lap timer is the session's public clock owned by the gate tracker
    session.lapTimer().crossStartFinish();
    session.lapTimer().advance(12.345);
    session.lapTimer().crossStartFinish();
    assertEquals(1, session.lapTimer().completedLaps());

    assertTrue(factory.captureTrainingResult(session), "a completed lap is eligible");
    assertTrue(factory.isEnteringTrainingInitials(), "initials entry opens for the best lap");
  }

  @Test
  void invalidLapIsNeverCapturedByTheHallOfFame() {
    ScreenFactory factory = factory();
    TrackSession session = new TrackSession(DEFINITION);
    session.lapTimer().crossStartFinish();
    session.lapTimer().advance(12.345);
    session.lapTimer().invalidateLap();

    assertTrue(session.lapTimer().lastLapInvalid());
    assertEquals(0, session.lapTimer().completedLaps());
    assertEquals(LapProgress.training(0), session.playerLapProgress());
    assertTrue(Double.isNaN(session.lapTimer().bestSeconds()));
    assertFalse(factory.captureTrainingResult(session), "ERROR is not a record candidate");
    assertFalse(factory.isEnteringTrainingInitials());
  }

  @Test
  void twoSessionsDoNotShareTimerState() {
    TrackSession first = new TrackSession(DEFINITION);
    first.lapTimer().crossStartFinish();
    first.lapTimer().advance(3.0);
    TrackSession second = new TrackSession(DEFINITION);
    assertFalse(second.lapTimer().running(), "new entry starts a clean timer");
    assertEquals(0.0, second.lapTimer().currentSeconds());
    assertEquals(0f, second.alpha(), 0f);
  }
}
