package com.davidpe.overdriverally.domain.ambient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** OVE-110: deterministic wing phase and frame selection for the four original poses. */
class BirdAnimationTest {

    @Test
    void phaseCyclesAndEveryPoseIsReached() {
        Set<Integer> frames = new HashSet<>();
        for (int step = 0; step < 120; step++) {
            float seconds = step / 120f;
            float phase = BirdAnimation.wingPhase(seconds, 1.5f);
            assertTrue(phase >= 0f && phase < 1f);
            int frame = BirdAnimation.wingFrame(seconds, 1.5f);
            assertTrue(frame >= 0 && frame < BirdAnimation.WING_POSES);
            frames.add(frame);
        }
        assertEquals(BirdAnimation.WING_POSES, frames.size(),
                "a full cycle reaches extended, down-stroke, folded and up-stroke");
    }

    @Test
    void zeroOrInvalidInputsStayOnTheFirstPose() {
        assertEquals(0f, BirdAnimation.wingPhase(0f, 2f));
        assertEquals(0f, BirdAnimation.wingPhase(-1f, 2f));
        assertEquals(0f, BirdAnimation.wingPhase(1f, 0f));
        assertEquals(0, BirdAnimation.wingFrame(0f, 2f));
        assertEquals(0, BirdAnimation.wingFrame(Float.NaN, 2f));
    }
}
