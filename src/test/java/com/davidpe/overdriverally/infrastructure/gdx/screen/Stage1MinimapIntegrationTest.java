package com.davidpe.overdriverally.infrastructure.gdx.screen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.application.Stage1Session;
import com.davidpe.overdriverally.domain.minimap.ClosedTrackPath;
import com.davidpe.overdriverally.domain.minimap.MinimapWorldBounds;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.TrackBounds;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.infrastructure.gdx.HeadlessGdx;
import com.davidpe.overdriverally.infrastructure.gdx.ui.TrackMinimap;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class Stage1MinimapIntegrationTest {
  private static final float EPS = 1e-4f;

  @BeforeAll
  static void installHeadlessGlobals() {
    HeadlessGdx.install();
  }

  @AfterAll
  static void restoreHeadlessGlobals() {
    HeadlessGdx.restore();
  }

  @Test
  void adapterReadsAuthoritativePracticeTrackSamplesWithoutACopy() {
    PracticeTrack track = TrackDefinition.FIRST_CIRCUIT.track();
    ClosedTrackPath path = new PracticeTrackMinimapPath(track);
    TrackBounds trackBounds = track.bounds();

    assertEquals(track.sampleCount(), path.pointCount());
    assertEquals(new MinimapWorldBounds(trackBounds.minX(), trackBounds.minY(),
        trackBounds.maxX(), trackBounds.maxY()), path.bounds());
    for (int i = 0; i < path.pointCount(); i++) {
      assertEquals(track.centerlineXAt(i), path.pointX(i), 0f);
      assertEquals(track.centerlineYAt(i), path.pointY(i), 0f);
    }
  }

  @Test
  void markerFollowsTheSameInterpolatedSnapshotWithoutAlteringTheSession() {
    Stage1Session session = new Stage1Session(TrackDefinition.FIRST_CIRCUIT);
    PracticeTrack track = session.definition().track();
    TrackMinimap minimap = new TrackMinimap(new PracticeTrackMinimapPath(track), 800f, 600f);
    try {
      Astra.Snapshot first = session.visualSnapshot();
      minimap.updateVehicle(first.x(), first.y(), first.headingDegrees());
      assertEquals(first.x(), minimap.vehicleX(), 0f);
      assertEquals(first.y(), minimap.vehicleY(), 0f);
      assertEquals(first.headingDegrees(), minimap.headingDegrees(), 0f);

      float startX = minimap.vehicleX();
      float startY = minimap.vehicleY();
      DrivingActions accelerateAndTurn = new DrivingActions(1f, 0f, 0.45f, false);
      for (int frame = 0; frame < 180; frame++) {
        session.step(accelerateAndTurn, 1f / 60f);
        Astra.Snapshot snapshot = session.visualSnapshot();
        minimap.updateVehicle(snapshot.x(), snapshot.y(), snapshot.headingDegrees());
        assertEquals(snapshot.x(), minimap.vehicleX(), 0f);
        assertEquals(snapshot.y(), minimap.vehicleY(), 0f);
        assertEquals(snapshot.headingDegrees(), minimap.headingDegrees(), 0f);
      }

      Astra.Snapshot afterMinimapRead = session.visualSnapshot();
      assertEquals(minimap.vehicleX(), afterMinimapRead.x(), 0f,
          "drawing/updating the minimap must not advance or mutate physics");
      assertEquals(minimap.vehicleY(), afterMinimapRead.y(), 0f);
      assertEquals(minimap.headingDegrees(), afterMinimapRead.headingDegrees(), 0f);
      assertNotEquals(startX, minimap.vehicleX(), EPS);
      assertTrue(Float.isFinite(minimap.projectedVehicleX()));
      assertTrue(Float.isFinite(minimap.projectedVehicleY()));
    } finally {
      minimap.dispose();
    }
  }
}
