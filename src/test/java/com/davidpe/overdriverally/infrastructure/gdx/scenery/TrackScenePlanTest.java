package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.davidpe.overdriverally.application.TrackSession;
import com.davidpe.overdriverally.application.track.PlayableCircuit;
import com.davidpe.overdriverally.domain.track.CircuitScenery;
import com.davidpe.overdriverally.domain.race.TimeOfDay;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TrackScenePlanTest {
    @Test void backgroundPlanMatchesActualCircuitAndPresentationMode(){
        var circuits=PlayableCircuit.production();
        var session=new TrackSession(circuits.stream().filter(c->c.descriptor().id().equals("arteixo")).findFirst().orElseThrow().definition());
        var plan=TrackScenePlan.prepare(session);
        plan.requireMatches(session);
        assertEquals(CircuitScenery.Mode.FREE_TRAINING,plan.mode());
        assertEquals(TimeOfDay.DAY,plan.time());
        assertTrue(plan.lights().isEmpty());
        assertTrue(plan.placements().size()>100);
        assertThrows(IllegalArgumentException.class,()->plan.requireMatches(new TrackSession(circuits.getFirst().definition())));
    }
}
