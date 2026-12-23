package com.davidpe.overdriverally.application;

import static org.junit.jupiter.api.Assertions.*;

import com.davidpe.overdriverally.domain.track.PracticeTrackPitStalls;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import org.junit.jupiter.api.Test;

class PitServiceSessionTest {
    private static final float DT = 1f / 120f;

    @Test
    void twoCarsGetIndependentThirtySecondServiceAndCannotLeaveBeforeRetirement() {
        var stalls = PracticeTrackPitStalls.create(TrackDefinition.FIRST_CIRCUIT.track(),
                TrackDefinition.FIRST_CIRCUIT.pitLane());
        var rival = new PitServiceSession("training-rival", stalls.get(0));
        var player = new PitServiceSession("player", stalls.get(1));
        var rivalPose = stalls.get(0).position();
        var playerPose = stalls.get(1).position();

        rival.step(DT, rivalPose.x(), rivalPose.y(), 20f, true);
        assertEquals(PitServiceSession.State.WAITING, rival.state(),
                "moving through a marked plaza must not summon a service crew");
        rival.step(DT, rivalPose.x(), rivalPose.y(), 0f, true);
        player.step(DT, playerPose.x(), playerPose.y(), 0f, true);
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
        rival.step(DT, rivalPose.x() + 130f, rivalPose.y(), 0f, true);
        assertEquals(PitServiceSession.State.WAITING, rival.state());
        rival.step(DT, rivalPose.x(), rivalPose.y(), 0f, true);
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

    private static void advance(PitServiceSession service, float x, float y, float speed,
            boolean mayStart, int ticks) {
        for (int i = 0; i < ticks; i++) service.step(DT, x, y, speed, mayStart);
    }
}
