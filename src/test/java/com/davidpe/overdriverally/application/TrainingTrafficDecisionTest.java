package com.davidpe.overdriverally.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.collision.ObstacleMaterial;
import com.davidpe.overdriverally.domain.collision.StaticObstacle;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.Slipstream;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import java.util.List;
import org.junit.jupiter.api.Test;

class TrainingTrafficDecisionTest {
  private static final PracticeTrack TRACK = TrackDefinition.FIRST_CIRCUIT.track();
  private final TrainingTrafficDecision decision = new TrainingTrafficDecision();

  @Test
  void freeTrackAndVehicleBehindDoNotChangeTheLineOrPace() {
    Astra.Snapshot ego = carAt(0f, 650f).snapshot();
    TrackPoint target = TRACK.pointAt(500f);
    var noTraffic = decision.decide(ego, TRACK, target, 900f, List.of(), List.of());
    float behind = TRACK.centerlineLength() - 250f;
    var carBehind = decision.decide(ego, TRACK, target, 900f,
        List.of(viewAt(behind, 0f)), List.of());
    assertEquals(TrainingTrafficDecision.Mode.CLEAR, noTraffic.mode());
    assertEquals(TrainingTrafficDecision.Mode.CLEAR, carBehind.mode());
    assertEquals(900f, carBehind.targetSpeed());
    assertEquals(target, carBehind.target());
    var fasterLead = decision.decide(ego, TRACK, target, 900f,
        List.of(viewAt(350f, 800f)), List.of());
    assertEquals(TrainingTrafficDecision.Mode.CLEAR, fasterLead.mode(),
        "a lead pulling away must not provoke a pass or braking");
  }

  @Test
  void slowerCarAheadUsesAFreeAsphaltPassingCorridor() {
    Astra.Snapshot ego = carAt(0f, 650f).snapshot();
    var result = decision.decide(ego, TRACK, TRACK.pointAt(500f), 900f,
        List.of(viewAt(650f, 0f)), List.of());
    assertEquals(TrainingTrafficDecision.Mode.PASS, result.mode());
    assertTrue(Math.abs(TRACK.lateralDistanceAt(result.target().x(), result.target().y())) > 40f,
        "passing target should use a visibly separate corridor on asphalt");
    assertEquals(900f, result.targetSpeed());
    assertTrue(TRACK.lateralDistanceAt(result.target().x(), result.target().y()) > 0f,
        "positive lateral is the left side in PracticeTrack's projection frame");
  }

  @Test
  void stationaryTrafficFromBehindDoesNotBecomeAFalseFutureBlocker() {
    float progress = 0f;
    Astra.Snapshot ego = carAt(progress, 900f).snapshot();
    var result = decision.decide(ego, TRACK, TRACK.pointAt(progress + 500f), 900f,
        List.of(viewAt(progress - 250f, 900f, -68f), viewAt(progress - 250f, 900f, 68f),
            viewAt(progress + 320f, 0f)), List.of());
    assertEquals(TrainingTrafficDecision.Mode.PASS, result.mode());
    assertTrue(Math.abs(TRACK.lateralDistanceAt(result.target().x(), result.target().y())) > 45f);
  }

  @Test
  void committedPassKeepsItsSideUntilTheLeaderIsBehindTheWholeBody() {
    float progress = 0f;
    Astra.Snapshot ego = carAt(progress, 900f).snapshot();
    var lead = List.of(viewAt(progress + 260f, 0f));
    var first = decision.decide(ego, TRACK, TRACK.pointAt(progress + 500f), 900f,
        lead, List.of());
    float side = Math.signum(TRACK.lateralDistanceAt(first.target().x(), first.target().y()));
    // At 55 units longitudinal separation the cars still overlap as 64-unit bodies.
    var alongside = decision.decide(carAt(progress + 205f, 900f, side * 56f).snapshot(), TRACK,
        TRACK.pointAt(progress + 700f), 900f, lead, List.of());
    assertEquals(TrainingTrafficDecision.Mode.PASS, alongside.mode());
    assertEquals(side, Math.signum(TRACK.lateralDistanceAt(
        alongside.target().x(), alongside.target().y())));
  }

  @Test
  void findsAndUsesAnAsphaltPassCorridorInsideARealMonzaBend() {
    boolean found = false;
    float length = TRACK.centerlineLength();
    for (float progress = 0f; progress < length && !found; progress += 200f) {
      var before = TRACK.tangentAt(progress - 110f);
      var after = TRACK.tangentAt(progress + 110f);
      float curvature = (float) Math.acos(Math.max(-1f, Math.min(1f,
          before.x() * after.x() + before.y() * after.y()))) / 220f;
      if (curvature < 0.0015f) continue;
      var ego = carAt(progress, 750f).snapshot();
      var result = new TrainingTrafficDecision().decide(ego, TRACK,
          TRACK.pointAt(progress + 600f), 750f,
          List.of(viewAt(progress + 220f, 100f)), List.of());
      if (result.mode() == TrainingTrafficDecision.Mode.PASS) {
        assertTrue(TRACK.isAsphalt(result.target().x(), result.target().y()));
        assertTrue(Math.abs(TRACK.lateralDistanceAt(result.target().x(), result.target().y())) > 35f);
        found = true;
      }
    }
    assertTrue(found, "a bend with an open asphalt lane should be contested instead of followed");
  }

  @Test
  void passSideStaysCommittedWhileTheRivalMovesLaterally() {
    Astra.Snapshot ego = carAt(0f, 650f).snapshot();
    var lead = List.of(viewAt(650f, 0f));
    var first = decision.decide(ego, TRACK, TRACK.pointAt(500f), 900f, lead, List.of());
    float firstLateral = TRACK.lateralDistanceAt(first.target().x(), first.target().y());
    TrackPoint centre = TRACK.pointAt(0f);
    TrackPoint tangent = TRACK.tangentAt(0f);
    Astra shifted = carAt(0f, 650f);
    shifted.setPosition(centre.x() + tangent.y() * 12f, centre.y() - tangent.x() * 12f);
    var next = decision.decide(shifted.snapshot(), TRACK, TRACK.pointAt(500f), 900f,
        lead, List.of());
    float nextLateral = TRACK.lateralDistanceAt(next.target().x(), next.target().y());
    assertEquals(TrainingTrafficDecision.Mode.PASS, next.mode());
    assertEquals(Math.signum(firstLateral), Math.signum(nextLateral),
        "small relative pose changes must not flip the selected passing side");
  }

  @Test
  void blockedPassPathMakesTheRivalFollowAndKeepAStoppingGap() {
    Astra.Snapshot ego = carAt(0f, 650f).snapshot();
    TrackPoint block = TRACK.pointAt(300f);
    var wall = StaticObstacle.rectangle("test-pass-block", new ObstacleMaterial(0f, 0f),
        block.x(), block.y(), 0f, 2_000f, 2_000f);
    var result = decision.decide(ego, TRACK, TRACK.pointAt(500f), 900f,
        List.of(viewAt(350f, 0f)), List.of(wall));
    assertEquals(TrainingTrafficDecision.Mode.FOLLOW, result.mode());
    assertTrue(result.targetSpeed() < 650f,
        "a stationary lead with no safe corridor requires a speed that preserves the gap");
    assertEquals(0f, TRACK.lateralDistanceAt(result.target().x(), result.target().y()), 2f);
    var reevaluated = decision.decide(ego, TRACK, TRACK.pointAt(500f), 900f,
        List.of(viewAt(350f, 0f)), List.of());
    assertEquals(TrainingTrafficDecision.Mode.PASS, reevaluated.mode(),
        "a blocked route must be reevaluated when a corridor becomes available");
  }

  @Test
  void buildsDraftThenChoosesClearPassingLaneWhilePreservingBlockedCorridor() {
    float progress = 38500f;
    var ego = carAt(progress, 900f).snapshot();
    var target = TRACK.pointAt(progress + 700f);
    var traffic = List.of(viewAt(progress + 270f, 900f));
    var draft = decision.decide(ego, TRACK, target, 1050f, traffic, List.of(),
        new Slipstream.Snapshot(.5f, true));
    assertEquals(TrainingTrafficDecision.Mode.DRAFT, draft.mode());
    assertTrue(draft.targetSpeed() >= 900f && draft.targetSpeed() < 910f);
    var pass = decision.decide(ego, TRACK, target, 1050f, traffic, List.of(),
        new Slipstream.Snapshot(1f, true));
    assertEquals(TrainingTrafficDecision.Mode.PASS, pass.mode());
    TrackPoint block = TRACK.pointAt(progress + 300f);
    var wall = StaticObstacle.rectangle("blocked-draft", new ObstacleMaterial(0f, 0f),
        block.x(), block.y(), 0f, 2000f, 2000f);
    var blocked = decision.decide(ego, TRACK, target, 1050f, traffic, List.of(wall),
        new Slipstream.Snapshot(1f, true));
    assertEquals(TrainingTrafficDecision.Mode.FOLLOW, blocked.mode());
  }

  private static Astra carAt(float progress, float speed) {
    return carAt(progress, speed, 0f);
  }

  private static Astra carAt(float progress, float speed, float lateral) {
    TrackPoint point = TRACK.pointAt(progress);
    TrackPoint tangent = TRACK.tangentAt(progress);
    Astra car = new Astra(point.x() - tangent.y() * lateral,
        point.y() + tangent.x() * lateral);
    car.setHeadingDegrees((float) Math.toDegrees(Math.atan2(tangent.x(), tangent.y())));
    car.setVelocity(tangent.x() * speed, tangent.y() * speed);
    return car;
  }

  private static TrainingTrafficDecision.VehicleView viewAt(float progress, float speed) {
    Astra car = carAt(progress, speed);
    return TrainingTrafficDecision.VehicleView.from(car.snapshot());
  }

  private static TrainingTrafficDecision.VehicleView viewAt(float progress, float speed,
      float lateral) {
    Astra car = carAt(progress, speed, lateral);
    return TrainingTrafficDecision.VehicleView.from(car.snapshot());
  }
}
