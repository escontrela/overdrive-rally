package com.davidpe.overdriverally.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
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

    // Exercise a dedicated tracker with a deterministic forward path on the authoritative route.
    // The main session's tracker and timer are not involved in this validation.
    var laps = new com.davidpe.overdriverally.domain.race.CheckpointLapTracker(definition);
    var before = track.pointAt(-2f);
    var after = track.pointAt(2f);
    laps.step(before.x(), before.y(), after.x(), after.y(), 0.01);
    float length = track.centerlineLength();
    float progress = 2f;
    while (progress < length + 2f) {
      float next = Math.min(length + 2f, progress + 12f);
      var from = track.pointAt(progress);
      var to = track.pointAt(next);
      laps.step(from.x(), from.y(), to.x(), to.y(), (next - progress) / 100f);
      progress = next;
    }
    assertEquals(1, laps.timer().completedLaps());
    assertTrue(laps.timer().lastSeconds() > 0d);
  }
}
