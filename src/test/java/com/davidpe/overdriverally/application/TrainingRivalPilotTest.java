package com.davidpe.overdriverally.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.ambient.BirdConfig;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.player.FuelTank;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackSurface;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

class TrainingRivalPilotTest {
  private static final double STEP = 1.0 / 120.0;
  private static final TrackDefinition DEFINITION = TrackDefinition.FIRST_CIRCUIT;
  private static final TrackSurface SURFACE = new TrackSurface(DEFINITION.track(),
      DEFINITION.runoff().sand(), DEFINITION.pitLane());

  @Test
  void seededNormalLapIsValidAndAtMostNinetySecondsWithoutLeavingAsphalt() {
    var session = newIsolatedPlayerSession(new SplittableRandom(2));
    session.setTrainingRivalEnabled(true);
    float firstBrakeProgress = Float.NaN;
    float firstBrakeSpeed = Float.NaN;
    for (int tick = 0; tick < 18_000
        && session.trainingRivalLapTelemetry().completedLaps() == 0; tick++) {
      session.step(DrivingActions.neutral(), STEP);
      var rival = session.trainingRivalSnapshot();
      var observation = session.trainingRivalPilotObservation();
      if (Float.isNaN(firstBrakeProgress) && observation.brake() > 0.05f) {
        firstBrakeProgress = observation.progress();
        firstBrakeSpeed = observation.actualSpeed();
      }
      assertFalse(rival.reverseEngaged());
      assertTrue(SURFACE.isDrivableAsphalt(rival.x(), rival.y()),
          () -> "rival left asphalt: progress="
              + DEFINITION.track().progressAt(rival.x(), rival.y()) + " lateral="
              + DEFINITION.track().lateralDistanceAt(rival.x(), rival.y()) + " speed="
              + Math.hypot(rival.velocityX(), rival.velocityY()));
    }
    var telemetry = session.trainingRivalLapTelemetry();
    assertEquals(1, telemetry.completedLaps(), "the measured lap must pass the normal gate tracker");
    assertEquals(com.davidpe.overdriverally.domain.race.LapProgress.training(0), session.playerLapProgress(),
        "the player's HUD must not count the rival's laps");
    assertFalse(telemetry.lastLapInvalid());
    double used = FuelTank.TRAINING.capacity() - session.trainingRivalFuel().litres();
    System.out.printf("OVE203_RIVAL_LAP_FUEL_USED=%.3f%n", used);
    assertTrue(used > 0 && used < 3.5, "increased autonomy on the real seeded lap: " + used);
    System.out.printf("OVE201_RIVAL_LAP_SECONDS=%.3f%n", telemetry.lastSeconds());
    System.out.printf("OVE201_FIRST_BRAKE_PROGRESS=%.1f_SPEED=%.1f%n",
        firstBrakeProgress, firstBrakeSpeed);
    assertTrue(telemetry.lastSeconds() <= 90.0,
        "the deterministic normal lap should meet the requested 90 second target: "
            + telemetry.lastSeconds());
  }

  @Test
  void lowFuelCommitsToAPitStopBeforeTheStintTargetAndRefuelsExactlyOnce() {
    var session = newIsolatedPlayerSession(new SplittableRandom(2));
    var compact = new FuelTank.Spec(12, 2, .006, .100);
    session.configureFuel(FuelTank.TRAINING, compact, false);
    session.setTrainingRivalEnabled(true);
    int target = session.trainingRivalStintLapsTarget();
    assertEquals(2, target);
    for (int tick = 0; tick < 40_000 && !"BOXED".equals(session.trainingRivalStintState()); tick++) {
      session.step(DrivingActions.neutral(), STEP);
      assertFalse(session.trainingRivalFuel().empty(), "rival must reach the pumps before fuel runs out");
    }
    assertEquals("BOXED", session.trainingRivalStintState());
    assertTrue(session.trainingRivalStintLapsCompleted() < target,
        "fuel stop must not depend on the selected stint lap target");
    assertTrue(session.trainingRivalParkedInMarkedStall());
    for (int i = 0; i < 130
        && session.trainingRivalPitServiceState() == PitServiceSession.State.APPROACHING; i++)
      session.step(DrivingActions.neutral(), STEP);
    assertEquals(PitServiceSession.State.SERVICE, session.trainingRivalPitServiceState());
    for (int i = 0; i < 1199; i++) session.step(DrivingActions.neutral(), STEP);
    assertEquals(PitServiceSession.State.SERVICE, session.trainingRivalPitServiceState());
    assertTrue(session.trainingRivalFuel().litres() < compact.capacity());
    var parked = session.trainingRivalSnapshot();
    session.step(DrivingActions.neutral(), STEP);
    assertEquals(PitServiceSession.State.RETIRING, session.trainingRivalPitServiceState());
    assertEquals(compact.capacity(), session.trainingRivalFuel().litres(), 1e-9);
    for (int i = 0; i < 120; i++) session.step(DrivingActions.neutral(), STEP);
    assertTrue(session.trainingRivalFuel().litres() < compact.capacity(),
        "refill is a transition, not continuous topping up");
    assertEquals(parked.x(), session.trainingRivalSnapshot().x(), 1f);
    assertEquals(parked.y(), session.trainingRivalSnapshot().y(), 1f);
    for (int i = 0; i < 15_000 && !"ON_TRACK".equals(session.trainingRivalStintState()); i++) {
      session.step(DrivingActions.neutral(), STEP);
      assertFalse(session.trainingRivalFuel().empty());
    }
    assertEquals("ON_TRACK", session.trainingRivalStintState(), () -> "new stint after service release: "
        + session.trainingRivalSnapshot() + " fuel=" + session.trainingRivalFuel());
  }

  @Test
  void trackSessionRequestsSafePassForSlowCarAhead() {
    var session = newIsolatedPlayerSession(new SplittableRandom(2));
    session.setTrainingRivalEnabled(true);
    for (int tick = 0; tick < 40_000; tick++) {
      var current = session.trainingRivalSnapshot();
      float progress = DEFINITION.track().progressAt(current.x(), current.y());
      if ("ON_TRACK".equals(session.trainingRivalStintState())
          && progress >= 1_000f && progress <= 1_500f) break;
      session.step(DrivingActions.neutral(), STEP);
    }
    assertEquals("ON_TRACK", session.trainingRivalStintState());
    var rival = session.trainingRivalSnapshot();
    float ahead = (DEFINITION.track().progressAt(rival.x(), rival.y()) + 650f)
        % DEFINITION.track().centerlineLength();
    var point = DEFINITION.track().pointAt(ahead);
    var tangent = DEFINITION.track().tangentAt(ahead);
    session.astra().setPosition(point.x(), point.y());
    session.astra().setHeadingDegrees((float) Math.toDegrees(Math.atan2(tangent.x(), tangent.y())));
    session.astra().setVelocity(0f, 0f);
    boolean sawPass = false;
    for (int tick = 0; tick < 180; tick++) {
      session.step(DrivingActions.neutral(), STEP);
      sawPass |= "PASS".equals(session.trainingRivalTrafficMode());
      assertEquals(0L, session.trainingRivalContactCount(),
          "a planned pass must not create contact on the clear corridor");
    }
    assertTrue(sawPass, "the stopped player ahead should trigger a safe passing decision");
    assertTrue(DEFINITION.track().isAsphalt(
        session.trainingRivalSnapshot().x(), session.trainingRivalSnapshot().y()));
    assertEquals(0L, session.trainingRivalContactCount(),
        "the clear pass decision should not rely on collision response");
  }

  @Test
  void stoppedMonzaPassCompletesAtThirtySixtyAndOneTwentyFps() {
    for (int fps : new int[] {30, 60, 120}) {
      var session = newIsolatedPlayerSession(new SplittableRandom(2));
      session.setTrainingRivalEnabled(true);
      for (int tick = 0; tick < 40_000; tick++) {
        float progress = DEFINITION.track().progressAt(session.trainingRivalSnapshot().x(),
            session.trainingRivalSnapshot().y());
        if ("ON_TRACK".equals(session.trainingRivalStintState())
            && progress >= 1_000f && progress <= 1_500f) break;
        session.step(DrivingActions.neutral(), STEP);
      }
      var track = DEFINITION.track();
      var rival = session.trainingRivalSnapshot();
      float start = track.progressAt(rival.x(), rival.y());
      float playerProgress = (start + 650f) % track.centerlineLength();
      var point = track.pointAt(playerProgress);
      var tangent = track.tangentAt(playerProgress);
      session.astra().setPosition(point.x(), point.y());
      session.astra().setHeadingDegrees((float) Math.toDegrees(Math.atan2(tangent.x(), tangent.y())));
      session.astra().setVelocity(0f, 0f);
      float minSpeed = Float.POSITIVE_INFINITY;
      float minCenterDistance = Float.POSITIVE_INFINITY;
      double passSeconds = Double.NaN;
      int frames = fps * 5;
      for (int frame = 0; frame < frames; frame++) {
        session.step(DrivingActions.neutral(), 1d / fps);
        var current = session.trainingRivalSnapshot();
        float speed = (float) Math.hypot(current.velocityX(), current.velocityY());
        minSpeed = Math.min(minSpeed, speed);
        minCenterDistance = Math.min(minCenterDistance,
            (float) Math.hypot(current.x() - session.astra().x(), current.y() - session.astra().y()));
        float gap = track.progressAt(session.astra().x(), session.astra().y())
            - track.progressAt(current.x(), current.y());
        if (gap > track.centerlineLength() / 2f) gap -= track.centerlineLength();
        if (gap < -86f) {
          passSeconds = (frame + 1d) / fps;
          break;
        }
      }
      System.out.printf("OVE215_STOPPED_PASS_FPS=%d_SECONDS=%.3f_MIN_SPEED=%.1f_MIN_CENTER_DISTANCE=%.1f_CONTACTS=%d%n",
          fps, passSeconds, minSpeed, minCenterDistance, session.trainingRivalContactCount());
      assertTrue(Double.isFinite(passSeconds), "rival must pass and clear the stopped car at " + fps + " FPS");
      assertTrue(passSeconds < 5f, "pass must not wait indefinitely at " + fps + " FPS");
      assertTrue(minSpeed > 0f, "rival must keep moving through the maneuver at " + fps + " FPS");
      assertEquals(0L, session.trainingRivalContactCount(), "clear corridor needs no body contact");
    }
  }

  @Test
  void trackSessionRunsMultipleRandomizedStintsAndKeepsPlayerAndTrackIsolated() {
    var baseline = newIsolatedPlayerSession();
    var withRival = newIsolatedPlayerSession(new SplittableRandom(2));
    assertFalse(withRival.trainingRivalEnabled());
    assertNull(withRival.trainingRivalSnapshot());
    assertNull(withRival.trainingRivalLapTelemetry());

    withRival.setTrainingRivalEnabled(true);
    assertNotNull(withRival.trainingRivalSnapshot());
    assertEquals(2, withRival.trainingRivalStintLapsTarget());
    assertEquals(0, withRival.trainingRivalStintLapsCompleted());

    int firstTarget = withRival.trainingRivalStintLapsTarget();
    for (int stint = 0; stint < 2; stint++) {
      int target = withRival.trainingRivalStintLapsTarget();
      assertTrue(target >= 2 && target <= 5);
      int lapsBefore = withRival.trainingRivalLapTelemetry().completedLaps();
      assertTrue(advanceUntilBoxed(baseline, withRival, 180_000),
          () -> {
            var rival = withRival.trainingRivalSnapshot();
            return "the rival must finish its selected stint and return to boxes; state="
                + withRival.trainingRivalStintState() + " lap="
                + withRival.trainingRivalLapTelemetry().completedLaps() + " distance="
                + withRival.trainingRivalPitServiceDistance() + " speed="
                + Math.hypot(rival.velocityX(), rival.velocityY()) + " pose=("
                + rival.x() + "," + rival.y() + ") heading=" + rival.headingDegrees()
                + " bayReady=" + withRival.trainingRivalParkedInMarkedStall();
          });
      assertEquals(target, withRival.trainingRivalStintLapsCompleted());
      assertEquals(lapsBefore + target, withRival.trainingRivalLapTelemetry().completedLaps(),
          "the pit-lane finish crossing must count toward the selected objective");
      assertTrue(withRival.trainingRivalLapTelemetry().lastSeconds() > 0d);
      assertEquals("BOXED", withRival.trainingRivalStintState());
      assertEquals(PitServiceSession.State.APPROACHING, withRival.trainingRivalPitServiceState(),
          "the crew may approach only once the rival is stopped inside the marked bay");
      // Lap progress and box phases remain available to the simulation/tests, while TrackScreen
      // no longer renders rival training progress in the player's HUD.
      assertTrue(withRival.trainingRivalLapTelemetry().completedLaps() >= target);

      var parked = withRival.trainingRivalSnapshot();
      float parkedX = parked.x();
      float parkedY = parked.y();
      float maxParkedDrift = 0f;
      int stoppedTicks = 0;
      int stableWindowTicks = stint == 0 ? 600 : 120;
      for (int tick = 0; tick < stableWindowTicks; tick++) {
        stepAndAssertIsolation(baseline, withRival);
        assertEquals("BOXED", withRival.trainingRivalStintState(),
            "service exceeds the 5 second stability window");
        var snapshot = withRival.trainingRivalSnapshot();
        float speed = (float) Math.hypot(snapshot.velocityX(), snapshot.velocityY());
        maxParkedDrift = Math.max(maxParkedDrift,
            (float) Math.hypot(snapshot.x() - parkedX, snapshot.y() - parkedY));
        assertFalse(snapshot.reverseEngaged(), "parked rival must never select reverse");
        assertTrue(DEFINITION.pitLane().isDrivable(snapshot.x(), snapshot.y()),
            "parked rival must remain inside the pit lane");
        if (speed <= 0.5f) stoppedTicks++;
      }
      assertTrue(stoppedTicks >= stableWindowTicks - 120,
          "after settling, the rival must remain stopped for the box wait");
      // The car enters BOXED below 18 units/s; 20 units allows settling within half a car width.
      assertTrue(maxParkedDrift <= 20f,
          "parking may settle residual speed but must not drift along the pit lane");
      if (withRival.trainingRivalPitServiceState() == PitServiceSession.State.APPROACHING) {
        for (int tick = 0; tick < 120; tick++) stepAndAssertIsolation(baseline, withRival);
      }
      assertEquals(PitServiceSession.State.SERVICE, withRival.trainingRivalPitServiceState(),
          "once stopped in the marked stall the rival must enter generic service");
      assertTrue(withRival.trainingRivalBoxWaitSeconds() >= 5f);
      assertTrue(withRival.trainingRivalBoxWaitSeconds() <= 10f);

      if (stint == 0) {
        float lastParkedX = withRival.trainingRivalSnapshot().x();
        float lastParkedY = withRival.trainingRivalSnapshot().y();
        int waitTicks = 0;
        while ("BOXED".equals(withRival.trainingRivalStintState()) && waitTicks < 4_000) {
          stepAndAssertIsolation(baseline, withRival);
          waitTicks++;
        }
        assertTrue(waitTicks >= 838 && waitTicks <= 843,
            "the 10-second service and crew approach/retirement use simulation time; ticks="
                + waitTicks + " stint=" + withRival.trainingRivalStintState()
                + " service=" + withRival.trainingRivalPitServiceState());
        assertEquals("EXITING_BOXES", withRival.trainingRivalStintState());
        var exited = withRival.trainingRivalSnapshot();
        assertTrue(Math.hypot(exited.x() - lastParkedX, exited.y() - lastParkedY) <= 5f,
            "the rival must begin exiting from its parked pose without teleporting");
        int secondTarget = withRival.trainingRivalStintLapsTarget();
        assertTrue(secondTarget >= 2 && secondTarget <= 5);
        assertTrue(secondTarget != firstTarget,
            "known seed 2 selects 2 then 3 valid laps for consecutive stints");
      }
    }

    assertEquals(5, withRival.trainingRivalLapTelemetry().completedLaps());
    assertNull(baseline.trainingRivalSnapshot());
    assertNull(baseline.trainingRivalLapTelemetry());
    withRival.setTrainingRivalEnabled(false);
    assertNull(withRival.trainingRivalSnapshot());
    assertNull(withRival.trainingRivalLapTelemetry());
    assertFalse(withRival.trainingRivalEnabled());
  }

  private static TrackSession newIsolatedPlayerSession() {
    return newIsolatedPlayerSession(new SplittableRandom());
  }

  private static TrackSession newIsolatedPlayerSession(SplittableRandom rivalRandom) {
    // Keep the player outside the rival's route: this verifies no-contact parity, while dedicated
    // integration tests below cover the expected physical consequence when the cars do meet.
    var player = new com.davidpe.overdriverally.domain.player.Astra(100_000f, 100_000f);
    return new TrackSession(player, new com.davidpe.overdriverally.domain.player.SurfaceSampler(SURFACE),
        BirdConfig.defaults(), rivalRandom);
  }

  private static boolean advanceUntilBoxed(TrackSession baseline, TrackSession withRival,
      int maxTicks) {
    for (int tick = 0; tick < maxTicks; tick++) {
      stepAndAssertIsolation(baseline, withRival);
      var snapshot = withRival.trainingRivalSnapshot();
      assertNotNull(snapshot);
      int stintLaps = withRival.trainingRivalStintLapsCompleted();
      String stintState = withRival.trainingRivalStintState();
      float progress = DEFINITION.track().progressAt(snapshot.x(), snapshot.y());
      if (stintState.equals("ON_TRACK") && stintLaps >= 1
          && progress > DEFINITION.pitLane().mergeProgress() + 400f
          && progress < DEFINITION.pitLane().forkProgress() - 400f) {
        assertFalse(DEFINITION.pitLane().isDrivable(snapshot.x(), snapshot.y()),
            "after the first valid lap, the rival must use the main circuit between pit anchors");
      }
      if (stintState.equals("RETURNING_TO_BOXES")) {
        assertTrue(stintLaps >= withRival.trainingRivalStintLapsTarget() - 1
                && stintLaps <= withRival.trainingRivalStintLapsTarget(),
            "the pit lane starts on the final objective lap and its finish counts that lap");
      }
      assertFalse(snapshot.reverseEngaged(), "rival must never select reverse");
      assertTrue(SURFACE.isDrivableAsphalt(snapshot.x(), snapshot.y()),
          () -> "rival center must remain on the track or pit lane: state="
              + withRival.trainingRivalStintState() + " laps="
              + withRival.trainingRivalLapTelemetry().completedLaps() + " x=" + snapshot.x()
              + " y=" + snapshot.y() + " lane="
              + DEFINITION.pitLane().isDrivable(snapshot.x(), snapshot.y()) + " progress="
              + DEFINITION.track().progressAt(snapshot.x(), snapshot.y()));
      for (var building : DEFINITION.pitLane().buildings()) {
        for (var piece : building.pieces()) {
          assertFalse(piece.contains(snapshot.x(), snapshot.y()),
              "rival must not cross pit building geometry");
        }
      }
      if ("BOXED".equals(withRival.trainingRivalStintState())) return true;
    }
    return false;
  }

  private static void stepAndAssertIsolation(TrackSession baseline, TrackSession withRival) {
    baseline.step(DrivingActions.neutral(), STEP);
    withRival.step(DrivingActions.neutral(), STEP);
    assertEquals(baseline.astra().snapshot(), withRival.astra().snapshot(),
        "rival must not drive or move the player's car");
    assertEquals(baseline.lapTimer().currentSeconds(), withRival.lapTimer().currentSeconds(),
        "rival timing must not advance the player's clock");
    assertEquals(baseline.lapTimer().completedLaps(), withRival.lapTimer().completedLaps());
  }
}
