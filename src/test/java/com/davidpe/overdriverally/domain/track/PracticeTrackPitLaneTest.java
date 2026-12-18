package com.davidpe.overdriverally.domain.track;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.application.Stage1Session;
import com.davidpe.overdriverally.domain.collision.Aabb;
import com.davidpe.overdriverally.domain.collision.Vec2;
import com.davidpe.overdriverally.domain.player.DrivingTuning;
import com.davidpe.overdriverally.domain.player.SurfaceSampler;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * OVE-142: Monza pit-lane placement against the reserved finish straight — buildings and
 * separation blocks clear of the main track, grandstands/spawn untouched, and pit-band wheels
 * sampling as asphalt/full grip.
 */
final class PracticeTrackPitLaneTest {

  private static final TrackDefinition DEFINITION = TrackDefinition.FIRST_CIRCUIT;
  private static final PracticeTrack TRACK = DEFINITION.track();
  private static final PitLaneLayout PIT = DEFINITION.pitLane();

  private static TrackPoint offsetPoint(float canonical, float lateral) {
    TrackPoint centre = TRACK.pointAt(canonical);
    TrackPoint tangent = TRACK.tangentAt(canonical);
    return new TrackPoint(centre.x() - tangent.y() * lateral,
        centre.y() + tangent.x() * lateral);
  }

  @Test
  void definitionExposesTheLaneAndItsStructures() {
    assertFalse(PIT.isEmpty());
    assertEquals(6, PIT.buildings().size());
    assertEquals(6, DEFINITION.pitBuildings().size());
    assertFalse(PIT.separationBlocks().isEmpty());
    assertEquals(PIT.separationBlocks().size(), DEFINITION.pitSeparationBlocks().size());
    // Every structure is a real obstacle with a unique id in the shared list.
    Set<String> ids = new HashSet<>();
    for (var obstacle : DEFINITION.obstacles()) {
      assertTrue(ids.add(obstacle.id()), "duplicate obstacle id " + obstacle.id());
    }
    for (PitBuilding building : PIT.buildings()) {
      assertTrue(ids.contains(building.id()));
    }
    for (PitSeparationBlock block : PIT.separationBlocks()) {
      assertTrue(ids.contains(block.id()));
    }
  }

  @Test
  void anchorsStayInsideTheReservedFinishStraight() {
    ProgressInterval reserved = PracticeTrackRunoffs.metaStraightInterval(TRACK);
    assertTrue(reserved.contains(PIT.forkProgress()));
    assertTrue(reserved.contains(PIT.fullFromProgress()));
    assertTrue(reserved.contains(PIT.fullToProgress()));
    assertTrue(reserved.contains(PIT.mergeProgress()));
    assertEquals(8460f, reserved.span(), 1f, "reservation itself is unchanged");
  }

  @Test
  void buildingsAndBlocksClearTheMainTrackAndEachOther() {
    TrackSurface surface = new TrackSurface(TRACK);
    for (PitBuilding building : PIT.buildings()) {
      for (Vec2 vertex : building.pieces().get(0).vertices()) {
        assertFalse(surface.isAsphaltLike(vertex.x(), vertex.y()),
            building.id() + " vertex on main asphalt/kerb");
        assertTrue(Math.abs(TRACK.lateralDistanceAt(vertex.x(), vertex.y()))
            > TRACK.halfWidth() + TrackSurface.KERB_WIDTH,
            building.id() + " vertex inside the kerb edge");
      }
      assertFalse(PIT.isDrivable(building.centerX(), building.centerY()),
          building.id() + " centre must not be drivable");
      assertEquals(-660f, building.lateralOffset(), 0.01f);
      assertEquals(340f, building.widthAlong(), 0.01f);
      assertEquals(170f, building.depthAcross(), 0.01f);
    }
    for (PitSeparationBlock block : PIT.separationBlocks()) {
      for (Vec2 vertex : block.pieces().get(0).vertices()) {
        assertFalse(surface.isAsphaltLike(vertex.x(), vertex.y()),
            block.id() + " vertex on main asphalt/kerb");
      }
      // Blocks wall the separation strip only: centre at -165, never on the drivable band.
      assertEquals(-165f, block.lateralOffset(), 0.01f);
      assertFalse(PIT.isDrivable(block.centerX(), block.centerY()),
          block.id() + " centre must not be drivable (it walls the strip)");
    }
    // No overlap with the S00 grandstands (opposite side of the track, untouched).
    for (PitBuilding building : PIT.buildings()) {
      for (Grandstand stand : DEFINITION.grandstands()) {
        assertFalse(boundsOverlap(building.bounds(), stand.bounds()),
            building.id() + " overlaps " + stand.id());
      }
    }
    // Grandstand geometry is exactly the pre-OVE-139 placement (south side, y band unchanged).
    for (Grandstand stand : DEFINITION.grandstands()) {
      if (stand.id().startsWith("GS-S00")) {
        assertEquals(-4355f, stand.bounds().minY(), 1f, stand.id() + " south edge unchanged");
        assertEquals(-4255f, stand.bounds().maxY(), 1f, stand.id() + " north edge unchanged");
      }
    }
  }

  private static boolean boundsOverlap(Aabb a, Aabb b) {
    return a.minX() < b.maxX() && a.maxX() > b.minX() && a.minY() < b.maxY() && a.maxY() > b.minY();
  }

  @Test
  void separationBlocksWallOnlyTheFullOffsetStretch() {
    float fork = PIT.forkProgress();
    float length = TRACK.centerlineLength();
    for (PitSeparationBlock block : PIT.separationBlocks()) {
      float relative = (block.progress() - fork) % length;
      if (relative < 0f) {
        relative += length;
      }
      float fullFrom = (PIT.fullFromProgress() - fork + length) % length;
      float fullTo = (PIT.fullToProgress() - fork + length) % length;
      assertTrue(relative >= fullFrom && relative <= fullTo,
          block.id() + " sits outside the full-offset stretch: ramps must stay open");
    }
    // Gaps between consecutive blocks stay impassable for the car footprint (width ≈34).
    float previous = Float.NEGATIVE_INFINITY;
    for (PitSeparationBlock block : PIT.separationBlocks()) {
      float relative = (block.progress() - fork) % length;
      if (relative < 0f) {
        relative += length;
      }
      if (previous != Float.NEGATIVE_INFINITY) {
        float gap = relative - previous - block.lengthAlong();
        assertTrue(gap < 34f, "separation gap " + gap + " would admit the car");
      }
      previous = relative;
    }
  }

  @Test
  void pitBandWheelsSampleAsFullAsphaltGrip() {
    TrackSurface surface = new TrackSurface(TRACK, DEFINITION.runoff().sand(), PIT);
    SurfaceSampler sampler = new SurfaceSampler(surface);
    // Car centred in the pit lane at the finish longitude, heading west (270°).
    TrackPoint laneCentre = offsetPoint(0f, -330f);
    sampler.update(laneCentre.x(), laneCentre.y(), 270f, 1f);
    assertEquals(1f, sampler.asphaltFraction(), 0.001f, "all four wheels on the pit band");
    assertEquals(0, sampler.grassMask(), "no grass contact inside the lane");
    assertEquals(0, sampler.sandMask());
    assertEquals(DrivingTuning.ASPHALT_LATERAL_GRIP, sampler.lateralGrip(), 0.001f);
    // Apron in front of the buildings also drives as asphalt.
    TrackPoint apron = offsetPoint(0f, -520f);
    sampler.update(apron.x(), apron.y(), 270f, 1f);
    assertEquals(1f, sampler.asphaltFraction(), 0.001f);
    // Mixed contact straddling the lane inner edge (-215): centre -210 -> half wheels off.
    TrackPoint edge = offsetPoint(0f, -210f);
    sampler.update(edge.x(), edge.y(), 270f, 1f);
    assertEquals(0.5f, sampler.asphaltFraction(), 0.001f,
        "two wheels on the band, two on the separation grass");
    // Separation strip centre: every wheel off the drivable surface.
    TrackPoint strip = offsetPoint(0f, -165f);
    sampler.update(strip.x(), strip.y(), 270f, 1f);
    assertEquals(0f, sampler.asphaltFraction(), 0.001f);
  }

  @Test
  void sessionSamplerSeesThePitBandWithoutChangingSpawn() {
    Stage1Session session = new Stage1Session(DEFINITION);
    assertEquals(1f, session.asphaltFraction(), 0.001f, "spawn still starts on main asphalt");
    assertEquals(0, session.sandMask());
    assertEquals(0, session.grassMask());
    assertFalse(PIT.isDrivable(DEFINITION.spawn().position().x(),
        DEFINITION.spawn().position().y()), "spawn point itself is main track, not pit band");
  }

  @Test
  void treesAndConesKeepTheirCountsAndClearances() {
    // OVE-142 must not disturb the existing furniture contracts.
    assertEquals(18, DEFINITION.trees().size());
    // 9 shoulder cones (OVE-104) plus the 13 centerline cones of OVE-165 on S08.
    assertEquals(22, DEFINITION.cones().size());
    assertEquals(6, DEFINITION.grandstands().size());
    for (TreePlacement tree : DEFINITION.trees()) {
      assertFalse(PIT.isDrivable(tree.centerX(), tree.centerY()),
          tree.id() + " centre inside the pit band");
    }
  }
}
