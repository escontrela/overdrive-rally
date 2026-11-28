package com.davidpe.overdriverally.domain.effect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.player.Astra;
import org.junit.jupiter.api.Test;

/**
 * OVE-28: one equal-duration/action-sequence fixture at 30/60/120 render FPS.
 *
 * <p>The route is a deterministic presentation seam: the same car samples (position, velocity,
 * heading and wheel-contact mask) are supplied at equal wall-clock times. It deliberately crosses
 * asphalt (mask 0), partial grass (mask 10), full grass (mask 15), returns through partial grass and
 * finishes on asphalt. This isolates the effect's distance/time contract from window input and GL.
 */
class GrassTrailFrameRateTest {

  private static final float TOTAL_SECONDS = 2.5f;
  /** Count phase tolerance: at most one render-frame's distance per contact span, summed over phases. */
  private static final int MOTE_COUNT_TOLERANCE = 8;
  /** One distance sample is the maximum phase difference at a contact transition. */
  private static final float MOTE_POSITION_TOLERANCE = GrassTrail.MOTE_SPACING + 0.5f;

  @Test
  void equalActionDurationIsStableAt30_60_120Fps() {
    Run at30 = run(30);
    Run at60 = run(60);
    Run at120 = run(120);

    assertEquals(at30.car.x(), at60.car.x(), 1e-4f, "car X 30/60");
    assertEquals(at30.car.x(), at120.car.x(), 1e-4f, "car X 30/120");
    assertEquals(at30.car.y(), at60.car.y(), 1e-4f, "car Y 30/60");
    assertEquals(at30.car.y(), at120.car.y(), 1e-4f, "car Y 30/120");
    assertEquals(at30.car.speed(), at60.car.speed(), 1e-4f, "car speed 30/60");
    assertEquals(at30.car.speed(), at120.car.speed(), 1e-4f, "car speed 30/120");

    assertTrue(Math.abs(at30.moteCount - at60.moteCount) <= MOTE_COUNT_TOLERANCE,
        "mote count 30/60: " + at30.moteCount + " vs " + at60.moteCount);
    assertTrue(Math.abs(at30.moteCount - at120.moteCount) <= MOTE_COUNT_TOLERANCE,
        "mote count 30/120: " + at30.moteCount + " vs " + at120.moteCount);
    assertMotePositionsClose(at30, at60);
    assertMotePositionsClose(at30, at120);

    assertEquals(at30.particlesAfterExpiry, 0, "30 FPS particles expire by elapsed time");
    assertEquals(at60.particlesAfterExpiry, 0, "60 FPS particles expire by elapsed time");
    assertEquals(at120.particlesAfterExpiry, 0, "120 FPS particles expire by elapsed time");
    assertEquals(at30.moteCount, at30.motesAfterExpiry, "persistent motes survive expiry");
    assertEquals(at60.moteCount, at60.motesAfterExpiry, "persistent motes survive expiry");
    assertEquals(at120.moteCount, at120.motesAfterExpiry, "persistent motes survive expiry");
    printRun(30, at30);
    printRun(60, at60);
    printRun(120, at120);
  }

  private static void printRun(int fps, Run run) {
    System.out.printf("OVE28_FPS fps=%d car=(%.2f,%.2f) speed=%.2f motes=%d particlesAfterExpiry=%d motesAfterExpiry=%d%n",
        fps, run.car.x(), run.car.y(), run.car.speed(), run.moteCount,
        run.particlesAfterExpiry, run.motesAfterExpiry);
  }

  private static void assertMotePositionsClose(Run expected, Run actual) {
    boolean[] used = new boolean[actual.moteCount];
    for (int i = 0; i < expected.moteCount; i++) {
      int closest = -1;
      float closestDistance = Float.POSITIVE_INFINITY;
      for (int j = 0; j < actual.moteCount; j++) {
        if (used[j]) continue;
        float dx = expected.moteXs[i] - actual.moteXs[j];
        float dy = expected.moteYs[i] - actual.moteYs[j];
        float distance = (float) Math.hypot(dx, dy);
        if (distance < closestDistance) {
          closestDistance = distance;
          closest = j;
        }
      }
      assertTrue(closest >= 0 && closestDistance <= MOTE_POSITION_TOLERANCE,
          "mote position index " + i + " distance=" + closestDistance);
      used[closest] = true;
    }
  }

  private static Run run(int fps) {
    GrassTrail trail = new GrassTrail();
    Astra car = new Astra(450f, 0f);
    float dt = 1f / fps;
    int frames = Math.round(TOTAL_SECONDS * fps);
    for (int frame = 0; frame < frames; frame++) {
      float time = Math.min(TOTAL_SECONDS, (frame + 1) * dt);
      Sample sample = sampleAt(time);
      car.setPosition(sample.x, sample.y);
      car.setHeadingDegrees(sample.heading);
      car.setVelocity(sample.vx, sample.vy);
      trail.update(dt, sample.grassMask, sample.x, sample.y, sample.heading, sample.speed);
    }

    int moteCount = trail.moteCount();
    float[] xs = new float[moteCount];
    float[] ys = new float[moteCount];
    for (int i = 0; i < moteCount; i++) {
      xs[i] = trail.mote(i).x();
      ys[i] = trail.mote(i).y();
    }

    int expiryFrames = Math.max(1, (int) Math.ceil((GrassTrail.PARTICLE_LIFETIME_SECONDS + 0.2f) * fps));
    for (int i = 0; i < expiryFrames; i++) {
      trail.update(dt, 0, TOTAL_SECONDS == 0f ? 0f : 450f, 0f, 90f, 0f);
    }
    return new Run(car, moteCount, xs, ys, trail.moteCount(), trail.particleCount());
  }

  private static Sample sampleAt(float time) {
    if (time <= 0.5f) return segment(time, 0f, 0.5f, 450f, 500f, 0, 100f);
    if (time <= 1.0f) return segment(time, 0.5f, 1.0f, 500f, 520f, 10, 40f);
    if (time <= 1.5f) return segment(time, 1.0f, 1.5f, 520f, 800f, 15, 560f);
    if (time <= 2.0f) return segment(time, 1.5f, 2.0f, 800f, 520f, 10, 560f);
    return segment(time, 2.0f, 2.5f, 520f, 450f, 0, 140f);
  }

  private static Sample segment(float time, float start, float end, float x0, float x1,
      int mask, float speed) {
    float fraction = (time - start) / (end - start);
    float x = x0 + (x1 - x0) * fraction;
    float direction = x1 >= x0 ? 90f : 270f;
    float signedSpeed = x1 >= x0 ? speed : -speed;
    return new Sample(x, 0f, direction, signedSpeed, 0f, speed, mask);
  }

  private record Sample(float x, float y, float heading, float vx, float vy, float speed,
      int grassMask) {}

  private record Run(Astra car, int moteCount, float[] moteXs, float[] moteYs,
      int motesAfterExpiry, int particlesAfterExpiry) {}
}
