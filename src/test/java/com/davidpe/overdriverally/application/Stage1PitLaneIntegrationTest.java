package com.davidpe.overdriverally.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.collision.Aabb;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.player.DrivingTuning;
import com.davidpe.overdriverally.domain.track.PitBuilding;
import com.davidpe.overdriverally.domain.track.PitLaneLayout;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import org.junit.jupiter.api.Test;

/**
 * OVE-146: full Training behaviour inside the pit lane — free driving on asphalt grip, solid
 * buildings, pause/reset/reverse lifecycle, and a finish crossing from the lane closing the
 * attempt through the real session wiring. No pit-stop operation exists in Training.
 */
final class Stage1PitLaneIntegrationTest {

  private static final TrackDefinition DEFINITION = TrackDefinition.FIRST_CIRCUIT;
  private static final PracticeTrack TRACK = DEFINITION.track();
  private static final PitLaneLayout PIT = DEFINITION.pitLane();
  private static final float LENGTH = TRACK.centerlineLength();
  private static final float H = DrivingTuning.SIMULATION_STEP_SECONDS;
  private static final DrivingActions THROTTLE = new DrivingActions(1f, 0f, 0f, false);
  private static final DrivingActions BRAKE = new DrivingActions(0f, 1f, 0f, false);
  private static final float WEST = 270f;

  private static void step(Stage1Session session, DrivingActions actions, int steps) {
    for (int i = 0; i < steps; i++) {
      session.step(actions, H);
    }
  }

  private static void place(Stage1Session session, float x, float y, float headingDegrees) {
    Astra astra = session.astra();
    astra.setPosition(x, y);
    astra.setHeadingDegrees(headingDegrees);
    astra.setVelocity(0f, 0f);
    session.reset();
  }

  private static int sampleNearCanonical(float canonical) {
    int best = 0;
    float bestDistance = Float.MAX_VALUE;
    for (int i = 0; i < PIT.sampleCount(); i++) {
      float distance = Math.abs(PIT.canonicalAtSample(i) - canonical);
      distance = Math.min(distance, LENGTH - distance);
      if (distance < bestDistance) {
        bestDistance = distance;
        best = i;
      }
    }
    return best;
  }

  private static float headingTowards(float fromX, float fromY, float toX, float toY) {
    float degrees = (float) Math.toDegrees(Math.atan2(toX - fromX, toY - fromY));
    return degrees < 0f ? degrees + 360f : degrees;
  }

  private static float distanceToAabb(float x, float y, Aabb bounds) {
    float dx = Math.max(bounds.minX() - x, Math.max(0f, x - bounds.maxX()));
    float dy = Math.max(bounds.minY() - y, Math.max(0f, y - bounds.maxY()));
    return (float) Math.hypot(dx, dy);
  }

  @Test
  void drivesFreelyAlongTheLaneOnFullAsphaltGrip() {
    Stage1Session session = new Stage1Session(DEFINITION);
    int sample = sampleNearCanonical(38800f); // just after the entry ramp
    float startX = PIT.centreXAt(sample);
    place(session, startX, PIT.centreYAt(sample),
        headingTowards(startX, PIT.centreYAt(sample), PIT.centreXAt(sample + 1),
            PIT.centreYAt(sample + 1)));
    for (int chunk = 0; chunk < 8; chunk++) {
      step(session, THROTTLE, 30);
      assertTrue(PIT.isDrivable(session.astra().x(), session.astra().y()),
          "car stays inside the pit band while driving freely");
      assertEquals(0, session.sandMask(), "no sand contact inside the lane");
    }
    assertEquals(1f, session.asphaltFraction(), 0.001f, "lane wheels sample as asphalt");
    assertEquals(0, session.grassMask());
    assertTrue(session.astra().x() < startX - 200f, "car travelled west along the lane");
    assertTrue(session.astra().longitudinalSpeed() > 50f, "no limiter or stop in Training");
  }

  @Test
  void buildingFrontStopsTheCarWithoutTunnelling() {
    PitBuilding building = PIT.buildings().get(2); // centred on the finish longitude
    Stage1Session session = new Stage1Session(DEFINITION);
    float frontY = building.bounds().minY(); // south (main-track) face of the module
    place(session, building.centerX(), frontY - 220f, 0f); // heading north (+Y) at the facade
    step(session, THROTTLE, 360);
    Astra astra = session.astra();
    assertTrue(Float.isFinite(astra.x()) && Float.isFinite(astra.y()));
    float distance = distanceToAabb(astra.x(), astra.y(), building.bounds());
    assertTrue(distance >= 24f,
        "car centre stops outside the building footprint: " + distance);
    assertTrue(distance < 220f, "the car actually reached the building: " + distance);
  }

  @Test
  void pauseSyncsTheLaneSessionAndResetClearsReverse() {
    Stage1Session session = new Stage1Session(DEFINITION);
    int sample = sampleNearCanonical(200f); // just past the finish, inside the lane
    place(session, PIT.centreXAt(sample), PIT.centreYAt(sample), WEST);
    step(session, BRAKE, 90); // engage R from rest (>= 0.35 s at rest)
    assertTrue(session.astra().reverseEngaged());
    assertTrue(session.astra().longitudinalSpeed() < 0f, "reversing inside the lane");
    float reverseX = session.astra().x();
    float reverseY = session.astra().y();
    // Session pause contract: accumulator emptied and interpolation re-synced in place; the
    // screen simply stops calling step() while suspended, so the car does not advance.
    session.pause();
    assertEquals(0f, session.alpha(), 0f, "pause empties the fixed-step accumulator");
    assertEquals(reverseX, session.astra().x(), 0.01f, "pause itself never moves the car");
    assertEquals(reverseY, session.astra().y(), 0.01f);
    session.reset();
    assertFalse(session.astra().reverseEngaged(), "reset returns the transmission to D");
    assertEquals(0f, session.alpha(), 0f, "reset re-syncs interpolation like pause");
  }

  @Test
  void pitFinishCrossingThroughTheSessionClosesTheAttempt() {
    Stage1Session session = new Stage1Session(DEFINITION);
    // Arm CURRENT on the main track just before the finish.
    TrackPoint beforeFinish = TRACK.pointAt(LENGTH - 300f);
    place(session, beforeFinish.x(), beforeFinish.y(), WEST);
    step(session, THROTTLE, 260);
    assertTrue(session.lapTimer().running(), "main finish crossing armed the timer");
    // Re-enter the lane before the finish and cross the extended segment from inside the boxes.
    int sample = sampleNearCanonical(LENGTH - 150f);
    place(session, PIT.centreXAt(sample), PIT.centreYAt(sample),
        headingTowards(PIT.centreXAt(sample), PIT.centreYAt(sample), PIT.centreXAt(sample + 1),
            PIT.centreYAt(sample + 1)));
    step(session, THROTTLE, 220);
    assertEquals(0, session.lapTimer().completedLaps(),
        "gate-less attempt cannot complete from the lane either");
    assertTrue(session.lapTimer().lastLapInvalid(),
        "the forward pit finish crossing closed the attempt (ERROR), time kept running");
    assertTrue(session.lapTimer().running(), "timer continues into the next attempt");
  }

  @Test
  void sessionStillReportsMainTrackGripOutsideTheLane() {
    Stage1Session session = new Stage1Session(DEFINITION);
    assertEquals(1f, session.asphaltFraction(), 0.001f, "spawn grip unchanged by the lane");
    TrackPoint centre = TRACK.pointAt(1000f);
    place(session, centre.x(), centre.y(), WEST);
    step(session, DrivingActions.neutral(), 1);
    assertEquals(1f, session.asphaltFraction(), 0.001f);
    assertEquals(0, session.grassMask());
  }
}
