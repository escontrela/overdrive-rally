package com.davidpe.overdriverally.domain.track;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PitLaneSpeedMarkingTest {
    private static final PitLaneLayout MONZA = TrackDefinition.FIRST_CIRCUIT.pitLane();

    @Test void monzaHas80KmhSignBeforeLimitLineAndOutsideMainTrack() {
        var sign = MONZA.speedMarking().orElseThrow();
        assertEquals(80, sign.limitKmh());
        assertTrue(sign.signArc() > 0);
        assertTrue(sign.lineArc() > sign.signArc() + sign.radius());
        assertTrue(sign.lineArc() < MONZA.pitArcLength() * .45f);
        assertTrue(sign.radius() >= 15);
        assertPaved(MONZA, sign);
        // Line transverse to the track, not a blocking obstacle.
        float dx = sign.lineEnd().x() - sign.lineStart().x();
        float dy = sign.lineEnd().y() - sign.lineStart().y();
        assertEquals(0f, dx * sign.tangent().x() + dy * sign.tangent().y(), .02f);
        assertTrue(Math.hypot(dx,dy) > 100);
    }

    @Test void otherCircuitCanConfigureLimitAndOppositeSideWithoutRendererChanges() {
        var c = MONZA.config();
        var config = new PitLaneConfig(c.sampleStep(), -c.laneCentreLateral(),
                c.laneInnerHalfWidth(), c.laneOuterHalfWidth(), c.buildingWidthAlong(),
                c.buildingDepthAcross(), c.buildingPitch(), c.buildingCount(),
                -c.separationLateral(), c.separationBlockLengthAlong(),
                c.separationBlockThicknessAcross(), c.separationBlockPitch(), 60);
        var alternate = PitLaneLayout.of(MONZA.track(), config, MONZA.forkProgress(),
                MONZA.fullFromProgress(), MONZA.fullToProgress(), MONZA.mergeProgress(),
                List.of(), List.of());
        var sign = alternate.speedMarking().orElseThrow();
        assertEquals(60, sign.limitKmh());
        assertTrue(alternate.track().lateralDistanceAt(sign.signCenter().x(),sign.signCenter().y()) > 0);
        assertPaved(alternate, sign);
        assertTrue(PitLaneLayout.empty(MONZA.track()).speedMarking().isEmpty());
    }

    private static void assertPaved(PitLaneLayout lane, PitLaneSpeedMarking sign) {
        for (int i=0; i<32; i++) {
            double a=2*Math.PI*i/32;
            assertOnlyPit(lane, sign.signCenter().x()+sign.radius()*(float)Math.cos(a),
                    sign.signCenter().y()+sign.radius()*(float)Math.sin(a));
        }
        for (int i=0; i<=16; i++) {
            float x=sign.lineStart().x()+(sign.lineEnd().x()-sign.lineStart().x())*i/16;
            float y=sign.lineStart().y()+(sign.lineEnd().y()-sign.lineStart().y())*i/16;
            assertOnlyPit(lane,x,y);
        }
    }

    private static void assertOnlyPit(PitLaneLayout lane,float x,float y) {
        assertTrue(lane.isDrivable(x,y));
        assertTrue(Math.abs(lane.track().lateralDistanceAt(x,y))
                > lane.track().halfWidth()+TrackSurface.KERB_WIDTH);
    }
}
