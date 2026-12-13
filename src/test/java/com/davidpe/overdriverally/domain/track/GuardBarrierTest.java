package com.davidpe.overdriverally.domain.track;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.collision.ConvexPolygon;
import com.davidpe.overdriverally.domain.collision.TrackObstacle;
import com.davidpe.overdriverally.domain.collision.Vec2;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** OVE-132/136: guard barrier placement, clearance, continuity and shared collision geometry. */
class GuardBarrierTest {

    private static final TrackDefinition DEF = TrackDefinition.FIRST_CIRCUIT;
    private static final PracticeTrack TRACK = DEF.track();
    private static final GuardBarrier BARRIER = DEF.runoff().barrier();

    @Test
    void barrierRunsOnBothSidesAtTheConfiguredDistance() {
        float expectedLateral = TRACK.halfWidth() + TrackSurface.KERB_WIDTH
                + TrackDistanceScale.metresToWorldUnits(
                        DEF.runoff().config().barrierDistanceMetres());
        boolean sawLeft = false;
        boolean sawRight = false;
        for (GuardBarrier.Run run : BARRIER.runs()) {
            sawLeft |= run.side() == TrackSide.LEFT_OF_TRAVEL;
            sawRight |= run.side() == TrackSide.RIGHT_OF_TRAVEL;
            for (GuardBarrier.Point point : run.points()) {
                float lateral = TRACK.lateralDistanceAt(point.x(), point.y());
                assertEquals(run.side().sign() * expectedLateral, lateral, 2.5f,
                        "rail centre lateral at progress " + point.progress());
            }
        }
        assertTrue(sawLeft && sawRight, "barrier follows both sides where there is space");
        assertTrue(BARRIER.segmentCount() > 1000, "nearly the whole lap is protected");
    }

    @Test
    void barrierNeverEntersTheReservedPitStraightOrTheAsphalt() {
        ProgressInterval pit = DEF.runoff().pitStraightExclusion();
        TrackSurface surface = new TrackSurface(TRACK);
        for (GuardBarrier.Run run : BARRIER.runs()) {
            for (GuardBarrier.Point point : run.points()) {
                assertFalse(pit.contains(point.progress()),
                        "no barrier point inside the pit reservation at " + point.progress());
                assertFalse(surface.isAsphaltLike(point.x(), point.y()));
            }
        }
        for (TrackObstacle obstacle : BARRIER.obstacles()) {
            for (ConvexPolygon piece : obstacle.pieces()) {
                for (Vec2 vertex : piece.vertices()) {
                    assertFalse(surface.isAsphaltLike(vertex.x(), vertex.y()),
                            "barrier piece off asphalt: " + obstacle.id());
                }
                assertFalse(surface.isAsphaltLike(piece.centroid().x(), piece.centroid().y()));
            }
        }
    }

    @Test
    void barrierStopsWellBeforeGrandstandFrontages() {
        float clearance = DEF.runoff().config().grandstandBarrierClearance();
        for (GuardBarrier.Run run : BARRIER.runs()) {
            for (GuardBarrier.Point point : run.points()) {
                float distance = RunoffPlanner.distanceToGrandstands(point.x(), point.y(),
                        DEF.grandstands());
                assertTrue(distance >= clearance - 0.1f,
                        "barrier point clear of grandstands at " + point.progress()
                                + ": " + distance);
            }
        }
        // The S08 straight grandstand inner edge is only ~8 units beyond the rail line, so the
        // left run must break across its frontage instead of closing it.
        for (GuardBarrier.Run run : BARRIER.runs()) {
            if (run.side() != TrackSide.LEFT_OF_TRAVEL) {
                continue;
            }
            for (GuardBarrier.Point point : run.points()) {
                assertFalse(point.progress() > 30_250f && point.progress() < 30_750f,
                        "left barrier gap across the S08 grandstand frontage");
            }
        }
    }

    @Test
    void runsAreContinuousWithPostSpacing() {
        for (GuardBarrier.Run run : BARRIER.runs()) {
            for (int i = 1; i < run.points().size(); i++) {
                GuardBarrier.Point a = run.points().get(i - 1);
                GuardBarrier.Point b = run.points().get(i);
                float distance = (float) Math.hypot(b.x() - a.x(), b.y() - a.y());
                // Inside tight curves the offset arc compresses (radius minus lateral), so the
                // bound is a sanity floor against teleports/duplicates, not the sample step.
                assertTrue(distance > 12f && distance < 80f,
                        "consecutive rail points one sample apart: " + distance);
            }
        }
        assertTrue(BARRIER.postPoints().size() > BARRIER.pointCount() / 3,
                "posts at roughly half the sample spacing");
        assertEquals(GuardBarrier.MATERIAL, BARRIER.obstacles().get(0).material());
    }

    @Test
    void obstacleChunksAreBoundedUniqueAndDeterministic() {
        Set<String> ids = new HashSet<>();
        for (TrackObstacle obstacle : BARRIER.obstacles()) {
            assertTrue(ids.add(obstacle.id()), "unique barrier obstacle id " + obstacle.id());
            assertTrue(obstacle.id().startsWith("BARRIER-"));
            assertTrue(obstacle.pieces().size() >= 1
                    && obstacle.pieces().size() <= RunoffPlanner.BARRIER_CHUNK_SEGMENTS);
        }
        assertEquals(BARRIER.segmentCount(),
                BARRIER.obstacles().stream().mapToInt(o -> o.pieces().size()).sum(),
                "every drawn segment has exactly one solid piece");

        RunoffLayout replanned = RunoffPlanner.plan(TRACK, DEF.grandstands(), DEF.cones(),
                DEF.planBrakingPanels().panels(), DEF.runoff().pitStraightExclusion(),
                DEF.runoff().config());
        assertEquals(BARRIER.pointCount(), replanned.barrier().pointCount());
        GuardBarrier.Point first = BARRIER.runs().get(0).points().get(0);
        GuardBarrier.Point replannedFirst = replanned.barrier().runs().get(0).points().get(0);
        assertEquals(first.x(), replannedFirst.x(), 0f);
        assertEquals(first.y(), replannedFirst.y(), 0f);
    }

    @Test
    void farBarrierDistanceLeavesOnlySafeSegments() {
        RunoffConfig far = RunoffConfig.DEFAULT.withBarrierDistanceMetres(30f);
        RunoffLayout layout = RunoffPlanner.plan(TRACK, DEF.grandstands(), DEF.cones(),
                DEF.planBrakingPanels().panels(), DEF.runoff().pitStraightExclusion(), far);
        TrackSurface surface = new TrackSurface(TRACK);
        for (TrackObstacle obstacle : layout.barrier().obstacles()) {
            for (ConvexPolygon piece : obstacle.pieces()) {
                for (Vec2 vertex : piece.vertices()) {
                    assertFalse(surface.isAsphaltLike(vertex.x(), vertex.y()),
                            "far barrier still off asphalt");
                }
            }
        }
        assertTrue(layout.barrier().segmentCount() < BARRIER.segmentCount(),
                "segments without neighbour clearance are omitted at 30 m");
    }
}
