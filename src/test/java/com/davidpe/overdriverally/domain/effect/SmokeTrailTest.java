package com.davidpe.overdriverally.domain.effect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * OVE-27: bounded, world-anchored smoke trail. Pure JUnit, no GL: emission, cessation, fading,
 * memory bound, world anchoring, reset and frame-rate independence.
 */
class SmokeTrailTest {

  private static final float DT = 1f / 120f;
  private static final float EPS = 1e-3f;

  @Test
  void emitsWorldAnchoredSamplesAlongThePath() {
    SmokeTrail trail = new SmokeTrail();
    trail.update(DT, true, 0f, 0f);
    assertEquals(1, trail.sampleCount());
    assertTrue(trail.isEmitting());
    assertEquals(0f, trail.sample(0).x(), 1e-6f);
    assertEquals(0f, trail.sample(0).y(), 1e-6f);

    // 25 world units of motion -> samples every SAMPLE_SPACING (10), no fractional tail sample.
    trail.update(DT, true, 0f, 25f);
    assertEquals(3, trail.sampleCount());
    assertEquals(10f, trail.sample(1).y(), EPS);
    assertEquals(20f, trail.sample(2).y(), EPS);
  }

  @Test
  void noEmissionWhileNotEmitting() {
    SmokeTrail trail = new SmokeTrail();
    trail.update(DT, true, 0f, 0f);
    trail.update(DT, true, 0f, 30f);
    int count = trail.sampleCount();
    assertTrue(count > 1);

    trail.update(DT, false, 0f, 1000f);
    assertEquals(count, trail.sampleCount(), "releasing the throttle adds no puff");
    assertFalse(trail.isEmitting());
  }

  @Test
  void stationaryEmissionAddsOnlyTheFirstPuff() {
    SmokeTrail trail = new SmokeTrail();
    for (int i = 0; i < 10; i++) {
      trail.update(DT, true, 5f, 5f);
    }
    assertEquals(1, trail.sampleCount(), "no displacement -> no new puffs");
  }

  @Test
  void samplesFadeAndExpire() {
    SmokeTrail trail = new SmokeTrail();
    trail.update(DT, true, 0f, 0f);
    float alphaAtBirth = trail.sample(0).alpha();
    assertTrue(alphaAtBirth > 0f);

    trail.update(0.2f, false, 0f, 0f);
    assertTrue(trail.sample(0).alpha() < alphaAtBirth, "alpha fades with age");

    for (int i = 0; i < 20; i++) {
      trail.update(0.05f, false, 0f, 0f);
    }
    assertEquals(0, trail.sampleCount(), "expired puffs are discarded");
    assertFalse(trail.hasSamples());
  }

  @Test
  void worldPositionsStayFixedAsTheTailMoves() {
    SmokeTrail trail = new SmokeTrail();
    trail.update(DT, true, 5f, 5f);
    float x = trail.sample(0).x();
    float y = trail.sample(0).y();

    // The car teleports far away while not emitting: the old puff must not follow it.
    trail.update(DT, false, 900f, 900f);
    assertEquals(x, trail.sample(0).x(), 0f);
    assertEquals(y, trail.sample(0).y(), 0f);
  }

  @Test
  void poolIsBounded() {
    SmokeTrail trail = new SmokeTrail();
    for (int i = 0; i < 1000; i++) {
      trail.update(0.01f, true, 0f, i * SmokeTrail.SAMPLE_SPACING);
    }
    assertTrue(trail.sampleCount() <= SmokeTrail.MAX_SAMPLES);
    assertEquals(SmokeTrail.MAX_SAMPLES, trail.sampleCount(), "long run saturates the fixed pool");
  }

  @Test
  void clearRemovesAllAndStartsAFreshSpan() {
    SmokeTrail trail = new SmokeTrail();
    trail.update(DT, true, 0f, 0f);
    trail.update(DT, true, 0f, 30f);
    assertTrue(trail.sampleCount() > 1);

    trail.clear();
    assertEquals(0, trail.sampleCount());
    assertFalse(trail.isEmitting());

    // A new span starts exactly at the new point; nothing bridges the old run.
    trail.update(DT, true, 1000f, 1000f);
    assertEquals(1, trail.sampleCount());
    assertEquals(1000f, trail.sample(0).x(), 0f);
    assertEquals(1000f, trail.sample(0).y(), 0f);
  }

  @Test
  void largeJumpDoesNotBridgeTheGap() {
    SmokeTrail trail = new SmokeTrail();
    trail.update(DT, true, 0f, 0f);
    trail.update(DT, true, 0f, 10f);
    trail.update(DT, true, 1000f, 0f); // teleport while emitting

    assertEquals(3, trail.sampleCount());
    assertEquals(1000f, trail.sample(2).x(), 0f);
    for (int i = 0; i < trail.sampleCount(); i++) {
      float x = trail.sample(i).x();
      assertTrue(x <= 10f + EPS || x >= 1000f - EPS, "no bridging puff at x=" + x);
    }
  }

  @Test
  void distanceSamplingIsFrameRateIndependent() {
    float[] at30 = runStraight(30);
    float[] at60 = runStraight(60);
    float[] at120 = runStraight(120);

    // Density is one puff per SAMPLE_SPACING world unit at every frame rate. The first puff lands
    // on the first frame's tail, so only the phase (not the spacing) can differ sub-frame.
    assertSpacing(at30);
    assertSpacing(at60);
    assertSpacing(at120);
    assertTrue(Math.abs(at30.length - at60.length) <= 1, "puff count 30 vs 60 FPS");
    assertTrue(Math.abs(at30.length - at120.length) <= 1, "puff count 30 vs 120 FPS");
  }

  private static void assertSpacing(float[] ys) {
    for (int i = 1; i < ys.length; i++) {
      assertEquals(SmokeTrail.SAMPLE_SPACING, ys[i] - ys[i - 1], 1e-3f,
          "spacing at index " + i);
    }
  }

  /** Straight northbound run at 200 u/s for 0.5 s; returns each puff's Y (X is 0). */
  private static float[] runStraight(int fps) {
    SmokeTrail trail = new SmokeTrail();
    float speed = 200f;
    float seconds = 0.5f;
    int frames = Math.round(seconds * fps);
    float dt = 1f / fps;
    for (int i = 1; i <= frames; i++) {
      trail.update(dt, true, 0f, speed * dt * i);
    }
    float[] ys = new float[trail.sampleCount()];
    for (int i = 0; i < ys.length; i++) {
      ys[i] = trail.sample(i).y();
    }
    return ys;
  }

  @Test
  void rejectsNonFiniteEmissionPoint() {
    SmokeTrail trail = new SmokeTrail();
    assertThrows(IllegalArgumentException.class,
        () -> trail.update(DT, true, Float.NaN, 0f));
    assertThrows(IllegalArgumentException.class,
        () -> trail.update(DT, true, 0f, Float.POSITIVE_INFINITY));
  }
}
