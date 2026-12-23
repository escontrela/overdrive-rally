package com.davidpe.overdriverally.application;

import static org.junit.jupiter.api.Assertions.*;

import com.davidpe.overdriverally.domain.track.PracticeTrackPitStalls;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import org.junit.jupiter.api.Test;

class PitServiceSessionTest {
    private static final float DT = 1f / 120f;

    @Test
    void serviceStallsAreCentredInThePaintedApronAwayFromCirculationAndEachOther() {
        var definition = TrackDefinition.FIRST_CIRCUIT;
        var stalls = PracticeTrackPitStalls.create(definition.track(), definition.pitLane());
        assertEquals(2, stalls.size());
        var first = stalls.get(0).position();
        var second = stalls.get(1).position();
        assertTrue(Math.hypot(first.x() - second.x(), first.y() - second.y()) >= 220f,
                "each bay reserves a full crew and trolley clearance from the other bay");
        var buildings = definition.pitLane().buildings();
        assertEquals(buildings.get(buildings.size() - 1).progress(),
                definition.track().progressAt(first.x(), first.y()),
                3f, "the rival bay is painted at the last garage apron");
        assertEquals(buildings.get(0).progress(), definition.track().progressAt(second.x(), second.y()), 3f,
                "the player bay is painted at the first garage apron");
        for (int i = 0; i < stalls.size(); i++) {
            var stall = stalls.get(i);
            var building = i == 0 ? buildings.get(buildings.size() - 1) : buildings.get(0);
            assertEquals(building.widthAlong() / 2f - 6f, stall.halfLength(), 0.001f,
                    "paint and acceptance use the same longitudinal bounds");
            assertEquals((definition.pitLane().config().laneOuterHalfWidth()
                    - definition.pitLane().config().laneInnerHalfWidth()) / 2f,
                    stall.halfWidth(), 0.001f,
                    "paint and acceptance use the same apron bounds");
        }
        for (var stall : stalls) {
            int nearest = 0;
            float best = Float.MAX_VALUE;
            for (int i = 0; i < definition.pitLane().sampleCount(); i++) {
                float error = Math.abs(definition.pitLane().canonicalAtSample(i)
                        - definition.track().progressAt(stall.position().x(), stall.position().y()));
                error = Math.min(error, definition.track().centerlineLength() - error);
                if (error < best) { best = error; nearest = i; }
            }
            float lateral = definition.track().lateralDistanceAt(stall.position().x(), stall.position().y());
            float circulation = definition.pitLane().circulationLateralAtSample(nearest);
            float apronEdge = definition.pitLane().edgeLateralAtSample(nearest, false);
            assertTrue(lateral > Math.min(circulation, apronEdge)
                    && lateral < Math.max(circulation, apronEdge),
                    "service centre must be inside the apron interval, not the circulation lane");
        }
    }

    @Test
    void twoCarsGetIndependentThirtySecondServiceAndCannotLeaveBeforeRetirement() {
        var stalls = PracticeTrackPitStalls.create(TrackDefinition.FIRST_CIRCUIT.track(),
                TrackDefinition.FIRST_CIRCUIT.pitLane());
        var rival = new PitServiceSession(stalls.get(0));
        var player = new PitServiceSession(stalls.get(1));
        var rivalPose = stalls.get(0).position();
        var playerPose = stalls.get(1).position();

        float rivalHeading = stalls.get(0).headingDegrees();
        rival.step(DT, rivalPose.x(), rivalPose.y(), rivalHeading, 20f, true);
        assertEquals(PitServiceSession.State.WAITING, rival.state(),
                "moving through a marked plaza must not summon a service crew");
        var outsideMarkedBay = along(stalls.get(0), 150f);
        rival.step(DT, outsideMarkedBay.x(), outsideMarkedBay.y(), rivalHeading, 0f, true);
        assertEquals(PitServiceSession.State.WAITING, rival.state(),
                "a stop outside the painted footprint does not summon the crew");
        var playerLane = stalls.get(1);
        float ph = (float) Math.toRadians(playerLane.headingDegrees());
        float laneX = playerPose.x() - (float) Math.cos(ph) * 100f * playerLane.apronSideSign();
        float laneY = playerPose.y() + (float) Math.sin(ph) * 100f * playerLane.apronSideSign();
        assertTrue(TrackDefinition.FIRST_CIRCUIT.pitLane().isDrivable(laneX, laneY));
        player.step(DT, laneX, laneY, playerLane.headingDegrees(), 0f, true);
        assertEquals(PitServiceSession.State.WAITING, player.state(),
                "a stopped car in the circulation lane must not trigger service");
        var outsideByFootprint = across(stalls.get(0), 35f);
        rival.step(DT, outsideByFootprint.x(), outsideByFootprint.y(), rivalHeading + 90f, 0f, true);
        assertEquals(PitServiceSession.State.WAITING, rival.state(),
                "a crosswise car is not parked in its bay");
        rival.step(DT, rivalPose.x(), rivalPose.y(), rivalHeading, 0f, true);
        player.step(DT, playerPose.x(), playerPose.y(), playerLane.headingDegrees(), 0f, true);
        assertEquals(PitServiceSession.State.APPROACHING, rival.state());
        assertEquals(PitServiceSession.State.APPROACHING, player.state());
        assertTrue(rival.blocksDeparture());
        assertTrue(player.blocksDeparture());
        assertEquals(0f, rival.serviceElapsedSeconds());

        advance(rival, rivalPose.x(), rivalPose.y(), 0f, true, 120);
        advance(player, playerPose.x(), playerPose.y(), 0f, true, 120);
        assertEquals(PitServiceSession.State.SERVICE, rival.state());
        assertEquals(PitServiceSession.State.SERVICE, player.state());
        assertEquals(0f, rival.serviceElapsedSeconds());

        advance(rival, rivalPose.x(), rivalPose.y(), 0f, true, 3_600);
        advance(player, playerPose.x(), playerPose.y(), 0f, true, 1_800);
        assertEquals(30f, rival.serviceElapsedSeconds(), 0f);
        assertEquals(PitServiceSession.State.RETIRING, rival.state());
        assertEquals(15f, player.serviceElapsedSeconds(), 0.02f,
                "separate plazas advance independently");
        assertTrue(rival.blocksDeparture());

        // Pause is represented by no fixed-step calls; elapsed service and poses stay frozen.
        float pausedElapsed = rival.serviceElapsedSeconds();
        assertEquals(PitServiceSession.State.RETIRING, rival.state());
        assertEquals(pausedElapsed, rival.serviceElapsedSeconds());
        advance(rival, rivalPose.x(), rivalPose.y(), 0f, true, 120);
        assertEquals(PitServiceSession.State.RELEASED, rival.state());
        assertFalse(rival.blocksDeparture());
        assertEquals(PitServiceSession.State.SERVICE, player.state());

        // Completion is latched until the real car leaves the plaza; a parked car does not restart.
        advance(rival, rivalPose.x(), rivalPose.y(), 0f, true, 600);
        assertEquals(PitServiceSession.State.RELEASED, rival.state());
        var justOutsideInner = along(stalls.get(0), 75f);
        rival.step(DT, justOutsideInner.x(), justOutsideInner.y(),
                stalls.get(0).headingDegrees(), 0f, true);
        assertEquals(PitServiceSession.State.RELEASED, rival.state(),
                "a car that has not abandoned the stall keeps the completed-service latch");
        var stillInMarkedStall = along(stalls.get(0), 110f);
        rival.step(DT, stillInMarkedStall.x(), stillInMarkedStall.y(),
                stalls.get(0).headingDegrees(), 0f, true);
        assertEquals(PitServiceSession.State.RELEASED, rival.state(),
                "a stopped car 110 units from the centre remains latched while in the marked bay");
        var outsideStall = along(stalls.get(0), 200f);
        rival.step(DT, outsideStall.x(), outsideStall.y(), stalls.get(0).headingDegrees(), 0f, true);
        assertEquals(PitServiceSession.State.WAITING, rival.state());
        rival.step(DT, rivalPose.x(), rivalPose.y(), stalls.get(0).headingDegrees(), 0f, true);
        assertEquals(PitServiceSession.State.APPROACHING, rival.state(),
                "a later visit should run the service again");
    }

    @Test
    void playerInPitLaneMustBeStoppedAtItsMarkedStallAndHoldUntilCrewClears() {
        var definition = TrackDefinition.FIRST_CIRCUIT;
        var playerStall = PracticeTrackPitStalls.create(definition.track(), definition.pitLane()).get(1);
        var position = playerStall.position();
        var astra = new com.davidpe.overdriverally.domain.player.Astra(position.x(), position.y());
        astra.setHeadingDegrees(playerStall.headingDegrees());
        var surface = new com.davidpe.overdriverally.domain.player.SurfaceSampler(
                new com.davidpe.overdriverally.domain.track.TrackSurface(definition.track(),
                        definition.runoff().sand(), definition.pitLane()));
        var session = new TrackSession(astra, surface);

        session.step(com.davidpe.overdriverally.domain.player.DrivingActions.neutral(), DT);
        assertEquals(PitServiceSession.State.APPROACHING, session.playerPitServiceState());
        for (int i = 0; i < 32 * 120; i++) {
            session.step(new com.davidpe.overdriverally.domain.player.DrivingActions(1f, 0f, 0f, false, true), DT);
        }
        assertEquals(PitServiceSession.State.RELEASED, session.playerPitServiceState());
        assertEquals(position.x(), session.visualSnapshot().x(), 1f,
                "normal throttle is held during the crew's approach/work/retirement");
        assertEquals(position.y(), session.visualSnapshot().y(), 1f);

        for (int i = 0; i < 120; i++) {
            session.step(new com.davidpe.overdriverally.domain.player.DrivingActions(1f, 0f, 0f, false, true), DT);
        }
        assertTrue(Math.hypot(session.visualSnapshot().x() - position.x(),
                session.visualSnapshot().y() - position.y()) > 5f,
                "after crew retirement the human car leaves under its own physics");
    }

    @Test
    void playerCanReachAndTriggerMarkedPitStallFromCirculationUsingDrivingActions() {
        var definition = TrackDefinition.FIRST_CIRCUIT;
        var stall = PracticeTrackPitStalls.create(definition.track(), definition.pitLane()).get(1);
        int laneSample = 0;
        float nearest = Float.MAX_VALUE;
        for (int i = 0; i < definition.pitLane().sampleCount(); i++) {
            float distance = (float) Math.hypot(stall.position().x()
                    - definition.pitLane().centreXAt(i), stall.position().y()
                    - definition.pitLane().centreYAt(i));
            if (distance < nearest) { nearest = distance; laneSample = i; }
        }
        var player = new com.davidpe.overdriverally.domain.player.Astra(
                definition.pitLane().centreXAt(laneSample), definition.pitLane().centreYAt(laneSample));
        player.setHeadingDegrees((float) Math.toDegrees(Math.atan2(
                definition.pitLane().tangentXAt(laneSample), definition.pitLane().tangentYAt(laneSample))));
        var surface = new com.davidpe.overdriverally.domain.player.SurfaceSampler(
                new com.davidpe.overdriverally.domain.track.TrackSurface(definition.track(),
                        definition.runoff().sand(), definition.pitLane()));
        var session = new TrackSession(player, surface);
        float previousDistance = nearest;
        boolean approached = false;
        for (int tick = 0; tick < 60 * 120; tick++) {
            var car = session.visualSnapshot();
            float dx = stall.position().x() - car.x();
            float dy = stall.position().y() - car.y();
            float distance = (float) Math.hypot(dx, dy);
            if (session.playerPitServiceState() == PitServiceSession.State.APPROACHING) {
                approached = true;
                break;
            }
            float desired = (float) Math.toDegrees(Math.atan2(dx, dy));
            float angle = (desired - car.headingDegrees()) % 360f;
            if (angle < -180f) angle += 360f;
            if (angle > 180f) angle -= 360f;
            float steering = Math.max(-1f, Math.min(1f, angle / 35f));
            float speed = car.speed();
            float throttle = distance > 28f && speed < 42f ? 0.08f : 0f;
            float brake = speed > 42f || (distance <= 28f && speed > 1f) ? 0.45f : 0f;
            session.step(new com.davidpe.overdriverally.domain.player.DrivingActions(
                    throttle, brake, steering, false, true), DT);
            previousDistance = Math.min(previousDistance, distance);
        }
        assertTrue(approached, "normal DrivingActions from the circulation lane must reach the marked bay; "
                + "closest approach=" + previousDistance + " car=" + session.visualSnapshot());
    }

    @Test
    void activeCrewSnapshotFollowsResolvedVehiclePoseAndHeadingNotTheStallAnchor() {
        var definition = TrackDefinition.FIRST_CIRCUIT;
        var stall = PracticeTrackPitStalls.create(definition.track(), definition.pitLane()).get(1);
        var centre = stall.position();
        float heading = (float) Math.toRadians(stall.headingDegrees());
        float fx = (float) Math.sin(heading), fy = (float) Math.cos(heading);
        float rx = fy, ry = -fx;
        var astra = new com.davidpe.overdriverally.domain.player.Astra(
                centre.x() + fx * 24f + rx * 10f, centre.y() + fy * 24f + ry * 10f);
        astra.setHeadingDegrees(stall.headingDegrees());
        astra.setVelocity(0f, 0f);
        var surface = new com.davidpe.overdriverally.domain.player.SurfaceSampler(
                new com.davidpe.overdriverally.domain.track.TrackSurface(definition.track(),
                        definition.runoff().sand(), definition.pitLane()));
        var session = new TrackSession(astra, surface);
        session.step(com.davidpe.overdriverally.domain.player.DrivingActions.neutral(), DT);
        assertEquals(PitServiceSession.State.APPROACHING, session.playerPitServiceState());
        var car = session.visualSnapshot();
        var renderStates = session.pitServiceRenderStates();
        assertEquals(1, renderStates.length);
        assertEquals(car.x(), renderStates[0].x(), 0.001f);
        assertEquals(car.y(), renderStates[0].y(), 0.001f);
        assertEquals(car.headingDegrees(), renderStates[0].headingDegrees(), 0.001f);
        assertTrue(Math.hypot(renderStates[0].x() - centre.x(), renderStates[0].y() - centre.y()) > 10f,
                "the active crew is anchored to the resolved car, not the plaza's nominal centre");
    }

    private static void advance(PitServiceSession service, float x, float y, float speed,
            boolean mayStart, int ticks) {
        for (int i = 0; i < ticks; i++) service.step(DT, x, y,
                service.stall().headingDegrees(), speed, mayStart);
    }

    private static com.davidpe.overdriverally.domain.track.TrackPoint along(
            com.davidpe.overdriverally.domain.track.PitStall stall, float amount) {
        float heading = (float) Math.toRadians(stall.headingDegrees());
        return new com.davidpe.overdriverally.domain.track.TrackPoint(
                stall.position().x() + (float) Math.sin(heading) * amount,
                stall.position().y() + (float) Math.cos(heading) * amount);
    }

    private static com.davidpe.overdriverally.domain.track.TrackPoint across(
            com.davidpe.overdriverally.domain.track.PitStall stall, float amount) {
        float heading = (float) Math.toRadians(stall.headingDegrees());
        return new com.davidpe.overdriverally.domain.track.TrackPoint(
                stall.position().x() + (float) Math.cos(heading) * amount,
                stall.position().y() - (float) Math.sin(heading) * amount);
    }
}
