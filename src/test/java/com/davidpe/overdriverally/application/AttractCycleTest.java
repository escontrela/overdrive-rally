package com.davidpe.overdriverally.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.application.AttractCycle.Page;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Temporal logic of {@link AttractCycle}; pure JUnit, no LibGDX backend, no timing tolerance
 * problems (compares with a small epsilon).
 */
class AttractCycleTest {

  private static final double EPS = 1.0e-9;
  private static final double INTERVAL = AttractCycle.INTERVAL_SECONDS;

  @Test
  void intervalIsTenSeconds() {
    assertEquals(10.0, INTERVAL, EPS);
  }

  @Test
  void startsOnWelcomeWithAFullIntervalRemaining() {
    AttractCycle cycle = new AttractCycle();
    assertEquals(Page.WELCOME, cycle.page());
    assertEquals(0.0, cycle.elapsedSeconds(), EPS);
    assertTrue(cycle.tick(INTERVAL - 1e-4).isEmpty(), "no rotation just before the threshold");
  }

  // ---- Both directions of alternation -------------------------------------------------------

  @Test
  void welcomeRotatesToHallOfFameAfterTenSeconds() {
    AttractCycle cycle = new AttractCycle();
    Optional<Page> rotated = cycle.tick(INTERVAL);
    assertEquals(Optional.of(Page.HALL_OF_FAME), rotated);
    assertEquals(Page.HALL_OF_FAME, cycle.page());
  }

  @Test
  void hallOfFameRotatesBackToWelcomeAfterTenSeconds() {
    AttractCycle cycle = new AttractCycle();
    cycle.enter(Page.HALL_OF_FAME);
    Optional<Page> rotated = cycle.tick(INTERVAL);
    assertEquals(Optional.of(Page.WELCOME), rotated);
    assertEquals(Page.WELCOME, cycle.page());
  }

  @Test
  void alternationContinuesEveryTenSecondsWithoutInteraction() {
    AttractCycle cycle = new AttractCycle();
    assertEquals(Page.HALL_OF_FAME, cycle.tick(INTERVAL).orElseThrow());
    assertEquals(Page.WELCOME, cycle.tick(INTERVAL).orElseThrow());
    assertEquals(Page.HALL_OF_FAME, cycle.tick(INTERVAL).orElseThrow());
    assertEquals(Page.WELCOME, cycle.tick(INTERVAL).orElseThrow());
  }

  // ---- 10 s threshold ----------------------------------------------------------------------

  @Test
  void justBelowThresholdDoesNotRotate() {
    AttractCycle cycle = new AttractCycle();
    assertTrue(cycle.tick(INTERVAL - 1e-4).isEmpty());
    assertEquals(Page.WELCOME, cycle.page());
    assertEquals(INTERVAL - 1e-4, cycle.elapsedSeconds(), EPS);
  }

  @Test
  void thresholdIsInclusive() {
    AttractCycle cycle = new AttractCycle();
    assertEquals(Optional.of(Page.HALL_OF_FAME), cycle.tick(INTERVAL));
  }

  @Test
  void accumulatesAcrossManyFramesAtCommonRefreshRates() {
    // 600 frames of 1/60 s at 60 fps count as exactly ten seconds.
    for (float frameSeconds : new float[] {1f / 30f, 1f / 60f, 1f / 144f}) {
      AttractCycle cycle = new AttractCycle();
      int frames = Math.round((float) INTERVAL / frameSeconds);
      Optional<Page> rotated = Optional.empty();
      for (int i = 0; i < frames; i++) {
        Optional<Page> tick = cycle.tick(frameSeconds);
        assertTrue(rotated.isEmpty(), "must not rotate twice in one interval");
        rotated = tick;
      }
      assertEquals(Optional.of(Page.HALL_OF_FAME), rotated,
          "sum of frames at " + frameSeconds + " s must reach the threshold");
    }
  }

  // ---- Reset on enter ----------------------------------------------------------------------

  @Test
  void enterResetsElapsedTime() {
    AttractCycle cycle = new AttractCycle();
    cycle.tick(INTERVAL - 1.0); // almost there
    cycle.enter(Page.WELCOME); // re-entering starts a complete interval
    assertEquals(0.0, cycle.elapsedSeconds(), EPS);
    assertTrue(cycle.tick(INTERVAL - 1e-4).isEmpty());
    assertEquals(Optional.of(Page.HALL_OF_FAME), cycle.tick(1e-4));
  }

  @Test
  void enterSynchronisesThePageAndRestartsTheInterval() {
    AttractCycle cycle = new AttractCycle();
    cycle.tick(INTERVAL); // rotate to Hall of Fame
    cycle.enter(Page.HALL_OF_FAME);
    assertEquals(Page.HALL_OF_FAME, cycle.page());
    assertEquals(0.0, cycle.elapsedSeconds(), EPS);
    assertEquals(Optional.of(Page.WELCOME), cycle.tick(INTERVAL));
  }

  @Test
  void enterAfterRotationDoesNotReuseLeftoverTime() {
    AttractCycle cycle = new AttractCycle();
    // A long stall would overshoot; excess must not leak into the next interval.
    assertEquals(Optional.of(Page.HALL_OF_FAME), cycle.tick(INTERVAL * 3.5));
    cycle.enter(Page.HALL_OF_FAME); // materialising the new page re-arms a full interval
    assertTrue(cycle.tick(INTERVAL - 1e-4).isEmpty());
    assertEquals(Optional.of(Page.WELCOME), cycle.tick(1e-4));
  }

  // ---- Invalid / non-positive advances -----------------------------------------------------

  @Test
  void zeroNegativeAndNonFiniteDeltasAreIgnored() {
    AttractCycle cycle = new AttractCycle();
    cycle.tick(5.0);
    double before = cycle.elapsedSeconds();

    assertTrue(cycle.tick(0.0).isEmpty());
    assertTrue(cycle.tick(-1.0).isEmpty());
    assertTrue(cycle.tick(Double.NaN).isEmpty());
    assertTrue(cycle.tick(Double.POSITIVE_INFINITY).isEmpty());
    assertTrue(cycle.tick(Double.NEGATIVE_INFINITY).isEmpty());

    assertEquals(before, cycle.elapsedSeconds(), EPS, "invalid ticks must not change elapsed time");
    assertEquals(Page.WELCOME, cycle.page());
  }

  @Test
  void invalidDeltaAtTheThresholdDoesNotRotate() {
    AttractCycle cycle = new AttractCycle();
    cycle.tick(INTERVAL - 1.0);
    assertTrue(cycle.tick(Double.NaN).isEmpty());
    assertTrue(cycle.tick(-100.0).isEmpty());
    assertTrue(cycle.tick(0.0).isEmpty());
    assertEquals(Page.WELCOME, cycle.page());
    assertEquals(Optional.of(Page.HALL_OF_FAME), cycle.tick(1.0), "one valid second completes the interval");
  }

  // ---- At most one rotation per tick -------------------------------------------------------

  @Test
  void aLongTickRotatesAtMostOnceAndRestartsTheInterval() {
    AttractCycle cycle = new AttractCycle();
    // A stall of 35 s must move exactly one page, not cascade three pages, and not keep excess.
    Optional<Page> rotated = cycle.tick(INTERVAL * 3.5);
    assertEquals(Optional.of(Page.HALL_OF_FAME), rotated);
    assertEquals(Page.HALL_OF_FAME, cycle.page(), "exactly one rotation per call");
    assertEquals(0.0, cycle.elapsedSeconds(), EPS, "interval restarts after a long tick");

    // The new interval needs a complete ten seconds; discarded excess is not reused.
    assertTrue(cycle.tick(INTERVAL - 1e-4).isEmpty());
    assertEquals(Page.HALL_OF_FAME, cycle.page());
    assertEquals(Optional.of(Page.WELCOME), cycle.tick(1e-4));
  }

  @Test
  void oneRotationPerTickInBothDirections() {
    AttractCycle cycle = new AttractCycle();
    cycle.enter(Page.HALL_OF_FAME);
    assertEquals(Optional.of(Page.WELCOME), cycle.tick(1_000.0));
    assertEquals(Page.WELCOME, cycle.page());
    assertTrue(cycle.tick(INTERVAL - 1e-4).isEmpty(), "fresh full interval after rotation");
  }

  // ---- Fresh interval after rotation -------------------------------------------------------

  @Test
  void afterRotationANewFullIntervalIsRequired() {
    AttractCycle cycle = new AttractCycle();
    assertEquals(Optional.of(Page.HALL_OF_FAME), cycle.tick(INTERVAL));
    assertEquals(0.0, cycle.elapsedSeconds(), EPS);
    assertTrue(cycle.tick(INTERVAL - 1e-4).isEmpty());
    assertEquals(Page.HALL_OF_FAME, cycle.page());
    assertEquals(Optional.of(Page.WELCOME), cycle.tick(1e-4));
  }

  @Test
  void elapsedSecondsTracksAccumulation() {
    AttractCycle cycle = new AttractCycle();
    cycle.tick(2.5);
    cycle.tick(3.25);
    assertEquals(5.75, cycle.elapsedSeconds(), EPS);
  }
}
