package com.davidpe.overdriverally.domain.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Pure JUnit tests for the centralized {@link DrivingTuning} constants (no GL). */
class DrivingTuningTest {

  private static final float EPS = 1e-6f;

  @Test
  void longitudinalParametersMatchApprovedValues() {
    assertEquals(909.1f, DrivingTuning.MAX_ENGINE_SPEED, EPS);
    assertEquals(220f, DrivingTuning.ACCELERATION, EPS);
    assertEquals(450f, DrivingTuning.SERVICE_BRAKE, EPS);
    // OVE-26: raised from 55 to 120 u/s² for a perceptible coast (~18.5% in 1 s, rest ~5.4 s).
    assertEquals(120f, DrivingTuning.COAST_RESISTANCE, EPS);
  }

  @Test
  void steeringParametersMatchApprovedValues() {
    assertEquals(25f, DrivingTuning.MAX_STEERING_DEGREES, EPS);
    assertEquals(40f, DrivingTuning.WHEELBASE, EPS);
    assertEquals(26f, DrivingTuning.TRACK_WIDTH, EPS);
    assertEquals(180f, DrivingTuning.STEERING_RESPONSE_DEGREES_PER_SECOND, EPS);
    assertEquals(300f, DrivingTuning.STEERING_REDUCTION_REFERENCE_SPEED, EPS);
    assertEquals(2f, DrivingTuning.POSE_DEADZONE_DEGREES, EPS);
  }

  @Test
  void surfaceAndGripParametersMatchApprovedValues() {
    assertEquals(8f, DrivingTuning.ASPHALT_LATERAL_GRIP, EPS);
    assertEquals(2f, DrivingTuning.GRASS_LATERAL_GRIP, EPS);
    assertEquals(240f, DrivingTuning.GRASS_COAST_RESISTANCE, EPS);
    assertEquals(420f, DrivingTuning.GRASS_ENGINE_SPEED_LIMIT, EPS);
    assertEquals(180f, DrivingTuning.HANDBRAKE_EXTRA_BRAKE, EPS);
    assertEquals(0.25f, DrivingTuning.HANDBRAKE_GRIP_MULTIPLIER, EPS);
    assertEquals(0.20f, DrivingTuning.GRIP_TRANSITION_TAU, EPS);
    assertEquals(0.05f, DrivingTuning.REST_EPSILON, EPS);
  }

  @Test
  void simulationParametersMatchApprovedValues() {
    assertEquals(1f / 120f, DrivingTuning.SIMULATION_STEP_SECONDS, EPS);
    assertEquals(0.10f, DrivingTuning.MAX_FRAME_DELTA_SECONDS, EPS);
    assertEquals(12, DrivingTuning.MAX_STEPS_PER_FRAME);
  }

  @Test
  void allValuesAreFiniteAndSane() {
    float[] values = {
      DrivingTuning.MAX_ENGINE_SPEED, DrivingTuning.ACCELERATION, DrivingTuning.SERVICE_BRAKE,
      DrivingTuning.COAST_RESISTANCE, DrivingTuning.MAX_STEERING_DEGREES, DrivingTuning.WHEELBASE,
      DrivingTuning.TRACK_WIDTH, DrivingTuning.STEERING_RESPONSE_DEGREES_PER_SECOND,
      DrivingTuning.STEERING_REDUCTION_REFERENCE_SPEED, DrivingTuning.POSE_DEADZONE_DEGREES,
      DrivingTuning.ASPHALT_LATERAL_GRIP, DrivingTuning.GRASS_LATERAL_GRIP,
      DrivingTuning.GRASS_COAST_RESISTANCE, DrivingTuning.GRASS_ENGINE_SPEED_LIMIT,
      DrivingTuning.HANDBRAKE_EXTRA_BRAKE,
      DrivingTuning.HANDBRAKE_GRIP_MULTIPLIER, DrivingTuning.GRIP_TRANSITION_TAU,
      DrivingTuning.REST_EPSILON, DrivingTuning.SIMULATION_STEP_SECONDS,
      DrivingTuning.MAX_FRAME_DELTA_SECONDS,
    };
    for (float value : values) {
      assertTrue(Float.isFinite(value), "value must be finite: " + value);
      assertTrue(value > 0f, "value must be positive: " + value);
    }
    assertTrue(DrivingTuning.HANDBRAKE_GRIP_MULTIPLIER < 1f);
    assertTrue(DrivingTuning.MAX_STEPS_PER_FRAME > 0);
  }
}
