package com.davidpe.overdriverally.domain.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * OVE-26: coasting after releasing the accelerator must be perceptible in the first second and reach
 * rest inside an arcade window, without acting like a brake, inverting direction, changing grass
 * behavior, or depending on the frame rate. All numbers are observable domain speeds in world
 * units/second; the 650 u/s start below preserves the OVE-26 coast test scenario independently of
 * the updated asphalt motor ceiling.
 */
class AstraCoastTest {

  private static final float DT = DrivingTuning.SIMULATION_STEP_SECONDS;
  private static final float START = 650f;

  private static Astra coastingFrom(float speed) {
    Astra astra = new Astra(0f, 0f);
    astra.setVelocity(0f, speed); // heading 0: forward = +Y
    return astra;
  }

  private static float speedAfter(float v0, float dt, double seconds) {
    Astra astra = coastingFrom(v0);
    int steps = (int) Math.round(seconds / dt);
    for (int i = 0; i < steps; i++) {
      astra.advance(DrivingActions.neutral(), dt);
    }
    return astra.longitudinalSpeed();
  }

  private static double restTime(float v0, float dt) {
    Astra astra = coastingFrom(v0);
    int max = (int) (30.0 / dt);
    for (int i = 1; i <= max; i++) {
      astra.advance(DrivingActions.neutral(), dt);
      if (astra.longitudinalSpeed() == 0f) {
        return i * (double) dt;
      }
    }
    return Double.POSITIVE_INFINITY;
  }

  @Test
  void curveFrom650ShowsObservableSpeeds() {
    // At 120 Hz the loss is COAST_RESISTANCE (120 u/s) per second until rest at ~5.4 s.
    assertEquals(650f, speedAfter(START, DT, 0), 1e-3f);
    assertEquals(530f, speedAfter(START, DT, 1), 0.5f);
    assertEquals(290f, speedAfter(START, DT, 3), 0.5f);
    assertEquals(50f, speedAfter(START, DT, 5), 0.5f);
  }

  @Test
  void firstSecondLossIsPerceptibleAndWithinSpec() {
    float after = speedAfter(START, DT, 1);
    float lossFraction = (START - after) / START;
    assertTrue(lossFraction >= 0.15f, "loss must be >= 15% in 1 s: " + lossFraction);
    assertTrue(lossFraction <= 0.25f, "loss must be <= 25% in 1 s: " + lossFraction);
  }

  @Test
  void restArrivesInsideArcadeWindow() {
    double rest = restTime(START, DT);
    assertTrue(rest >= 4.0, "rest must not be before 4 s: " + rest);
    assertTrue(rest <= 6.0, "rest must not exceed 6 s: " + rest);
  }

  @Test
  void coastIsMonotonicAndNeverReverses() {
    Astra astra = coastingFrom(START);
    float previous = astra.longitudinalSpeed();
    for (int i = 0; i < 120 * 8; i++) {
      astra.advance(DrivingActions.neutral(), DT);
      float current = astra.longitudinalSpeed();
      assertTrue(current <= previous, "speed must never increase while coasting");
      assertTrue(current >= 0f, "coast must never invert into reverse");
      previous = current;
    }
    assertEquals(0f, astra.longitudinalSpeed(), 1e-6f, "settles at rest");
  }

  @Test
  void brakeRemainsStrongerThanCoast() {
    float coasted = speedAfter(START, DT, 1);
    Astra braking = coastingFrom(START);
    int steps = (int) Math.round(1.0 / DT);
    for (int i = 0; i < steps; i++) {
      braking.advance(new DrivingActions(0f, 1f, 0f, false), DT);
    }
    assertTrue(braking.longitudinalSpeed() < coasted,
        "service brake must decelerate more than coast");
  }

  @Test
  void grassCoastStaysStrongerThanAsphalt() {
    Astra asphalt = coastingFrom(START);
    Astra grass = coastingFrom(START);
    for (int i = 0; i < 120; i++) {
      asphalt.advance(DrivingActions.neutral(), DT,
          DrivingTuning.ASPHALT_LATERAL_GRIP, DrivingTuning.COAST_RESISTANCE);
      grass.advance(DrivingActions.neutral(), DT,
          DrivingTuning.GRASS_LATERAL_GRIP, DrivingTuning.GRASS_COAST_RESISTANCE);
    }
    assertTrue(grass.longitudinalSpeed() < asphalt.longitudinalSpeed(),
        "grass must slow the car more than asphalt");
  }

  @Test
  void coastCurveIsFrameRateIndependent() {
    for (int fps : new int[] {30, 60, 120}) {
      float dt = 1f / fps;
      assertEquals(530f, speedAfter(START, dt, 1), 0.5f, "1 s at " + fps + " FPS");
      assertEquals(290f, speedAfter(START, dt, 3), 0.5f, "3 s at " + fps + " FPS");
      assertEquals(50f, speedAfter(START, dt, 5), 0.5f, "5 s at " + fps + " FPS");
      assertEquals(5.42, restTime(START, dt), 0.05, "rest at " + fps + " FPS");
    }
  }
}
