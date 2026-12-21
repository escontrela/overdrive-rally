package com.davidpe.overdriverally.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.SurfaceSampler;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackSurface;
import org.junit.jupiter.api.Test;

class TrainingRivalPilotTest {
  @Test
  void emitsBoundedDrivingActionsAndOwnTrackerAcceptsOrderedCenterlineLap() {
    var definition = TrackDefinition.FIRST_CIRCUIT;
    var track = definition.track();
    var point = track.pointAt(1_500f);
    var tangent = track.tangentAt(1_500f);
    float heading = (float) Math.toDegrees(Math.atan2(tangent.x(), tangent.y()));
    var car = new Astra(point.x(), point.y());
    car.setHeadingDegrees(heading);
    var pilot = new TrainingRivalPilot();
    var actions = pilot.actions(car.snapshot(), track);
    assertTrue(actions.throttle() > 0f);
    assertTrue(Math.abs(actions.steering()) <= 1f);
    assertTrue(actions.stabilityControl());

    // Simulate the rival with the same actions/physics contract as SecondaryVehicle and a
    // dedicated tracker. The player's lap tracker and timer are not involved.
    var surface = new SurfaceSampler(new TrackSurface(track, definition.runoff().sand(),
        definition.pitLane()));
    var laps = new com.davidpe.overdriverally.domain.race.CheckpointLapTracker(definition);
    double dt = 1.0 / 120.0;
    for (int tick = 0; tick < 120_000 && laps.timer().completedLaps() == 0; tick++) {
      var before = car.snapshot();
      var input = pilot.actions(before, track);
      surface.update(car.x(), car.y(), car.headingDegrees(), (float) dt);
      car.advance(input, (float) dt, surface.lateralGrip(), surface.coastResistance(),
          surface.engineSpeedLimit());
      laps.step(before.x(), before.y(), car.x(), car.y(), dt);
    }
    assertEquals(1, laps.timer().completedLaps());
    assertTrue(laps.timer().lastSeconds() > 0d);
  }
}
