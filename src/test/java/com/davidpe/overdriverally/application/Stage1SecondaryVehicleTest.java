package com.davidpe.overdriverally.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import org.junit.jupiter.api.Test;

class Stage1SecondaryVehicleTest {
  private static final TrackDefinition TRACK = TrackDefinition.FIRST_CIRCUIT;
  private static final double STEP = 1.0 / 120.0;
  private static final DrivingActions THROTTLE = new DrivingActions(1f, 0f, 0f, false);
  private static final DrivingActions BRAKE = new DrivingActions(0f, 1f, 0f, false);

  @Test
  void scriptedAndPlayerInputsAdvanceOnTheSameFixedTicks() {
    Stage1Session session = new Stage1Session(TRACK);
    var spawn = TRACK.spawn();
    var scripted = session.addSecondaryVehicle(spawn.position().x(), spawn.position().y(),
        spawn.orientationDegrees());
    var initial = scripted.snapshot();
    scripted.setActions(THROTTLE);
    session.step(THROTTLE, STEP / 2);
    assertEquals(initial, scripted.snapshot(), "a half-step must not advance just one vehicle");
    session.step(THROTTLE, STEP / 2);
    for (int tick = 3; tick <= 360; tick += 2) {
      DrivingActions player = tick < 240 ? THROTTLE : BRAKE;
      // A separate input producer uses the same normalized contract.
      scripted.setActions(tick < 240
          ? new DrivingActions(1f, 0f, 0f, false) : new DrivingActions(0f, 1f, 0f, false));
      session.step(player, 2 * STEP);
      assertEquals(session.astra().snapshot(), scripted.snapshot(), "pose at tick " + tick);
      assertEquals(session.astra().engineSnapshot(), scripted.engineSnapshot());
      assertEquals(session.playerSurfaceState(), scripted.surfaceState());
    }
  }

  @Test
  void sandSamplingAndResetCannotAffectThePlayer() {
    assertIsolatedOnSurface(140f, true);
  }

  @Test
  void grassSamplingAndResetCannotAffectThePlayer() {
    assertIsolatedOnSurface(300f, false);
  }

  private static void assertIsolatedOnSurface(float lateral, boolean sand) {
    Stage1Session alone = new Stage1Session(TRACK);
    Stage1Session pair = new Stage1Session(TRACK);
    TrackPoint center = TRACK.track().pointAt(29_000f);
    TrackPoint tangent = TRACK.track().tangentAt(29_000f);
    float x = center.x() - tangent.y() * lateral;
    float y = center.y() + tangent.x() * lateral;
    float heading = (float) Math.toDegrees(Math.atan2(tangent.x(), tangent.y()));
    var other = pair.addSecondaryVehicle(x, y, heading);
    var start = other.snapshot();
    var startEngine = other.engineSnapshot();
    var startSurface = other.surfaceState();
    assertEquals(15, startSurface.grassMask(), "fixture is fully off asphalt");
    assertEquals(sand ? 15 : 0, startSurface.sandMask(), "fixture selects the intended surface");

    boolean sawIsolatedGrip = false;
    for (int tick = 1; tick <= 400; tick++) {
      DrivingActions player = tick <= 340 ? THROTTLE : BRAKE;
      other.setActions(tick <= 80 || tick > 160 ? BRAKE : THROTTLE);
      boolean resetOther = tick == 160 || tick == 350;
      if (resetOther) {
        assertNotEquals(start, other.snapshot());
        if (tick == 350) {
          assertTrue(pair.lapTimer().running(), "exercise reset after the player's finish crossing");
          alone.step(player, STEP / 2);
          pair.step(player, STEP / 2);
          assertEquals(0.5f, pair.alpha(), 1e-6f, "exercise reset between fixed ticks");
        }
        var before = pair.astra().snapshot();
        var engineBefore = pair.astra().engineSnapshot();
        var surfaceBefore = pair.playerSurfaceState();
        double timeBefore = pair.lapTimer().currentSeconds();
        float alphaBefore = pair.alpha();
        other.reset();
        assertEquals(start, other.snapshot());
        assertEquals(startEngine, other.engineSnapshot());
        assertEquals(startSurface, other.surfaceState());
        assertEquals(before, pair.astra().snapshot());
        assertEquals(engineBefore, pair.astra().engineSnapshot());
        assertEquals(surfaceBefore, pair.playerSurfaceState());
        assertEquals(timeBefore, pair.lapTimer().currentSeconds());
        assertEquals(alphaBefore, pair.alpha());
      }
      alone.step(player, STEP);
      pair.step(player, STEP);
      assertEquals(alone.astra().snapshot(), pair.astra().snapshot(), "player at tick " + tick);
      assertEquals(alone.astra().engineSnapshot(), pair.astra().engineSnapshot());
      assertEquals(alone.playerSurfaceState(), pair.playerSurfaceState());
      assertEquals(0, pair.playerSurfaceState().grassMask(), "player remains on asphalt");
      assertEquals(alone.lapTimer().running(), pair.lapTimer().running());
      assertEquals(alone.lapTimer().currentSeconds(), pair.lapTimer().currentSeconds());
      assertEquals(alone.lapTimer().completedLaps(), pair.lapTimer().completedLaps());
      if (resetOther) assertFalse(other.snapshot().brakingLights(), "reset clears held input");
      sawIsolatedGrip |= pair.playerSurfaceState().lateralGrip() != other.surfaceState().lateralGrip();
    }
    assertTrue(sawIsolatedGrip, "the comparison exercises different smoothed surface states");
    assertTrue(pair.lapTimer().running(), "the comparison exercises the player's finish crossing");
    assertNotEquals(pair.astra().engineSnapshot(), other.engineSnapshot());
  }
}
