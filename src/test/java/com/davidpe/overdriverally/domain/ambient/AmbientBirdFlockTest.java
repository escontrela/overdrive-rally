package com.davidpe.overdriverally.domain.ambient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** OVE-110: low-frequency deterministic schedule, one bird at a time and bounded flight. */
class AmbientBirdFlockTest {

    private static final float H = 1f / 120f;

    @Test
    void firstFlightStartsAfterTheConfiguredDelay() {
        AmbientBirdFlock flock = new AmbientBirdFlock(config(1f, 2f));
        int steps = 0;
        while (!flock.active() && steps < 1_000) {
            flock.step(H, 0f, 0f);
            steps++;
        }
        assertTrue(flock.active());
        assertEquals(1, flock.launches());
        assertEquals(1f, steps * H, 2f * H);
    }

    @Test
    void defaultPolicyIsOccasionalAndNeverBursts() {
        BirdConfig defaults = BirdConfig.defaults();
        assertEquals(5f, defaults.firstDelayMinSeconds(), 0f);
        assertEquals(10f, defaults.firstDelayMaxSeconds(), 0f);
        assertEquals(18f, defaults.intervalMinSeconds(), 0f);
        assertEquals(30f, defaults.intervalMaxSeconds(), 0f);

        AmbientBirdFlock flock = new AmbientBirdFlock(defaults);
        float firstLaunch = -1f;
        float previousLanding = -1f;
        float shortestGap = Float.MAX_VALUE;
        float longestGap = -Float.MAX_VALUE;
        int launches = 0;
        int completed = 0;
        boolean wasActive = false;

        for (int step = 1; step <= 180 * 120; step++) {
            flock.step(H, 0f, 0f);
            float now = step * H;
            if (flock.active() && !wasActive) {
                launches++;
                assertEquals(launches, flock.launches(), "exactly one bird launches per transition");
                if (firstLaunch < 0f) {
                    firstLaunch = now;
                } else {
                    float gap = now - previousLanding;
                    shortestGap = Math.min(shortestGap, gap);
                    longestGap = Math.max(longestGap, gap);
                }
            } else if (!flock.active() && wasActive) {
                completed++;
                previousLanding = now;
            }
            wasActive = flock.active();
        }

        assertTrue(firstLaunch >= 5f - 2f * H && firstLaunch <= 10f + 2f * H,
                "the first flight respects the 5-10 s delay");
        assertTrue(launches >= 5, "the reduced cadence still repeats in a long session");
        assertEquals(launches, completed + (flock.active() ? 1 : 0),
                "flights remain sequential, never simultaneous");
        assertTrue(shortestGap >= 18f - 2f * H, "no flight starts before the 18 s gap");
        assertTrue(longestGap <= 30f + 2f * H, "later flights respect the 30 s upper bound");
        assertTrue(longestGap - shortestGap > 1f,
                "intervals vary deterministically within the configured range");
        System.out.printf(java.util.Locale.ROOT,
                "OVE116_CADENCE first=%.3fs launches=%d gaps=%.3f..%.3fs%n",
                firstLaunch, launches, shortestGap, longestGap);
    }

    @Test
    void onlyOneBirdExistsAndALaterFlightWaitsForTheGap() {
        AmbientBirdFlock flock = new AmbientBirdFlock(config(0.2f, 0.5f));
        stepUntilActive(flock);
        for (int step = 0; step < 60; step++) {
            flock.step(H, 0f, 0f);
            assertEquals(1, flock.launches(), "no second bird while the first is in flight");
            assertTrue(flock.active());
        }

        stepUntilInactive(flock);
        assertEquals(1, flock.launches());

        float elapsed = 0f;
        while (!flock.active() && elapsed < 0.45f) {
            flock.step(H, 0f, 0f);
            elapsed += H;
        }
        assertEquals(1, flock.launches(), "the gap is respected");
        assertFalse(flock.active());

        stepUntilActive(flock);
        assertEquals(2, flock.launches());
        assertTrue(elapsed >= 0.45f - 1e-3f);
    }

    @Test
    void flightCrossesSmoothlyAndEndsAfterItsDistance() {
        AmbientBirdFlock flock = new AmbientBirdFlock(config(0f, 100f));
        stepUntilActive(flock);
        BirdSnapshot snapshot = flock.snapshot();
        float startX = snapshot.x();
        float startY = snapshot.y();
        float minHeight = Float.MAX_VALUE;
        float maxHeight = -Float.MAX_VALUE;
        Set<Integer> frames = new HashSet<>();

        float lastX = startX;
        float lastY = startY;
        int steps = 0;
        while (flock.active() && steps < 2_000) {
            if (flock.active()) {
                lastX = snapshot.x();
                lastY = snapshot.y();
                frames.add(snapshot.wingFrame());
                minHeight = Math.min(minHeight, snapshot.height());
                maxHeight = Math.max(maxHeight, snapshot.height());
            }
            flock.step(H, 0f, 0f);
            steps++;
        }
        assertFalse(flock.active(), "the bird disappears when the crossing ends");
        assertTrue(Math.hypot(lastX - startX, lastY - startY) > 500f,
                "the flight covers a visible world distance");
        float duration = steps * H;
        assertTrue(duration >= 900f / 220f - 0.02f && duration <= 900f / 180f + 0.02f,
                "duration matches distance / speed");
        assertTrue(maxHeight - minHeight <= 2f * 6f, "height stays in its tuned band");
        assertEquals(BirdAnimation.WING_POSES, frames.size(), "all wing poses animate");
    }

    @Test
    void sameSeedAndStepsProduceIdenticalFlight() {
        AmbientBirdFlock first = new AmbientBirdFlock(config(1.5f, 3f));
        AmbientBirdFlock second = new AmbientBirdFlock(config(1.5f, 3f));
        for (int step = 0; step < 2_000; step++) {
            first.step(H, 40f, -20f);
            second.step(H, 40f, -20f);
            assertEquals(first.active(), second.active());
            assertEquals(first.launches(), second.launches());
            assertEquals(first.snapshot().x(), second.snapshot().x(), 0f);
            assertEquals(first.snapshot().y(), second.snapshot().y(), 0f);
            assertEquals(first.snapshot().height(), second.snapshot().height(), 0f);
            assertEquals(first.snapshot().wingFrame(), second.snapshot().wingFrame());
            assertEquals(first.snapshot().headingDegrees(),
                    second.snapshot().headingDegrees(), 0f);
        }
    }

    @Test
    void resetDiscardsTheFlightAndRewindsTheSchedule() {
        AmbientBirdFlock flock = new AmbientBirdFlock(config(0.1f, 5f));
        stepUntilActive(flock);
        assertTrue(flock.active());
        flock.reset();
        assertFalse(flock.active());
        assertEquals(0, flock.launches());
        assertEquals(0.1f, flock.secondsUntilNextLaunch(), 1e-4f);

        stepUntilActive(flock);
        assertEquals(1, flock.launches());
    }

    @Test
    void defaultPolicyCrossesTheLiveViewportRepeatedly() {
        AmbientBirdFlock flock = new AmbientBirdFlock(BirdConfig.defaults());
        float focusX = 0f;
        float focusY = 0f;
        int flights = 0;
        int completed = 0;
        int insideSteps = 0;
        int minInsideSteps = Integer.MAX_VALUE;
        boolean wasActive = false;

        for (int step = 0; step < 120 * 120; step++) {
            focusX += 400f * H; // a normal car drives away from the launch point
            focusY += 80f * H;
            flock.step(H, focusX, focusY);
            BirdSnapshot bird = flock.snapshot();
            boolean inViewport = bird.active()
                    && Math.abs(bird.x() - focusX) <= 400f
                    && Math.abs(bird.y() - focusY) <= 300f;
            if (bird.active() && !wasActive) {
                flights++;
                insideSteps = 0;
            }
            if (inViewport) {
                insideSteps++;
            }
            if (wasActive && !bird.active()) {
                completed++;
                minInsideSteps = Math.min(minInsideSteps, insideSteps);
            }
            wasActive = bird.active();
        }

        assertTrue(flights >= 4, "a normal session contains several occasional crossings");
        assertTrue(completed >= 3, "completed flights are observable");
        assertTrue(minInsideSteps >= 20,
                "every completed flight crosses the 800x600 viewport, not a stale world point");
    }

    @Test
    void scheduleIsIndependentOfFocusTravelAndTrackLength() {
        BirdConfig config = BirdConfig.defaults();
        AmbientBirdFlock stationary = new AmbientBirdFlock(config);
        AmbientBirdFlock travelling = new AmbientBirdFlock(config);

        for (int step = 0; step < 150 * 120; step++) {
            stationary.step(H, 0f, 0f);
            // The focus races across an arbitrarily long track; time-based scheduling is unchanged.
            travelling.step(H, step * 5f, step * 2f);
            assertEquals(stationary.launches(), travelling.launches());
            assertEquals(stationary.active(), travelling.active());
        }
        assertTrue(stationary.launches() >= 4, "the default cadence repeats in a short session");
    }

    @Test
    void disabledPolicyNeverLaunches() {
        AmbientBirdFlock flock = new AmbientBirdFlock(BirdConfig.disabled());
        for (int step = 0; step < 5_000; step++) {
            flock.step(H, 0f, 0f);
        }
        assertFalse(flock.active());
        assertEquals(0, flock.launches());
    }

    private static void stepUntilActive(AmbientBirdFlock flock) {
        for (int step = 0; step < 2_000 && !flock.active(); step++) {
            flock.step(H, 0f, 0f);
        }
    }

    private static void stepUntilInactive(AmbientBirdFlock flock) {
        for (int step = 0; step < 2_000 && flock.active(); step++) {
            flock.step(H, 0f, 0f);
        }
    }

    private static BirdConfig config(float firstDelay, float interval) {
        return new BirdConfig(true, 0x1234ABCDL, firstDelay, firstDelay,
                interval, interval, 140f, 160f, 180f, 220f, 900f, 1.5f, 0f, 4f, 0.5f);
    }
}
