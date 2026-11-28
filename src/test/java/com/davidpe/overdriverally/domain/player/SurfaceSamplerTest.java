package com.davidpe.overdriverally.domain.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.track.OvalTrack;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import com.davidpe.overdriverally.domain.track.TrackSurface;
import org.junit.jupiter.api.Test;

/** OVE-19: wheel sampling, asphalt fraction, coefficient blending and temporal smoothing. */
class SurfaceSamplerTest {

  private static final TrackSurface SURFACE = new TrackSurface(OvalTrack.FIRST_CIRCUIT);
  private static final float DT = DrivingTuning.SIMULATION_STEP_SECONDS;

  private static void assertPoint(float x, float y, TrackPoint p) {
    assertEquals(x, p.x(), 1e-3f);
    assertEquals(y, p.y(), 1e-3f);
  }

  @Test
  void fullyInsideIsFractionOne() {
    SurfaceSampler s = new SurfaceSampler(SURFACE);
    assertEquals(1f, s.asphaltFractionAt(450f, 0f, 0f), 1e-6f);
  }

  @Test
  void fullyOutsideIsFractionZero() {
    SurfaceSampler s = new SurfaceSampler(SURFACE);
    assertEquals(0f, s.asphaltFractionAt(800f, 0f, 0f), 1e-6f);
  }

  @Test
  void partialCrossingIsFractionHalf() {
    SurfaceSampler s = new SurfaceSampler(SURFACE);
    assertEquals(0.5f, s.asphaltFractionAt(530f, 0f, 0f), 1e-6f); // straddling outer edge
  }

  @Test
  void diagonalCrossingGivesQuarterFractions() {
    SurfaceSampler s = new SurfaceSampler(SURFACE);
    assertEquals(0.75f, s.asphaltFractionAt(515f, 0f, 45f), 1e-3f); // 3 asphalt, 1 grass
    assertEquals(0.25f, s.asphaltFractionAt(545f, 0f, 45f), 1e-3f); // 1 asphalt, 3 grass
  }

  @Test
  void wheelSamplesRotateWithCardinalHeadings() {
    // heading 0: forward +Y, right +X
    TrackPoint[] north = SurfaceSampler.wheelSamples(0f, 0f, 0f);
    assertPoint(-13f, 20f, north[0]);  // front-left
    assertPoint(13f, 20f, north[1]);   // front-right
    assertPoint(-13f, -20f, north[2]); // rear-left
    assertPoint(13f, -20f, north[3]);  // rear-right

    // heading 90: forward +X, right -Y
    TrackPoint[] east = SurfaceSampler.wheelSamples(0f, 0f, 90f);
    assertPoint(20f, 13f, east[0]);
    assertPoint(20f, -13f, east[1]);
    assertPoint(-20f, 13f, east[2]);
    assertPoint(-20f, -13f, east[3]);

    // heading 180: forward -Y, right -X
    TrackPoint[] south = SurfaceSampler.wheelSamples(0f, 0f, 180f);
    assertPoint(13f, -20f, south[0]);
    assertPoint(-13f, -20f, south[1]);
    assertPoint(13f, 20f, south[2]);
    assertPoint(-13f, 20f, south[3]);

    // heading 270: forward -X, right +Y
    TrackPoint[] west = SurfaceSampler.wheelSamples(0f, 0f, 270f);
    assertPoint(-20f, -13f, west[0]);
    assertPoint(-20f, 13f, west[1]);
    assertPoint(20f, -13f, west[2]);
    assertPoint(20f, 13f, west[3]);
  }

  @Test
  void blendMapsFractionToCoefficients() {
    assertEquals(DrivingTuning.ASPHALT_LATERAL_GRIP, SurfaceSampler.blendGrip(1f), 1e-6f);
    assertEquals(DrivingTuning.GRASS_LATERAL_GRIP, SurfaceSampler.blendGrip(0f), 1e-6f);
    assertEquals(DrivingTuning.COAST_RESISTANCE, SurfaceSampler.blendResistance(1f), 1e-6f);
    assertEquals(DrivingTuning.GRASS_COAST_RESISTANCE, SurfaceSampler.blendResistance(0f), 1e-6f);
    assertEquals((8f + 2f) / 2f, SurfaceSampler.blendGrip(0.5f), 1e-6f);
    assertEquals((DrivingTuning.COAST_RESISTANCE + DrivingTuning.GRASS_COAST_RESISTANCE) / 2f,
        SurfaceSampler.blendResistance(0.5f), 1e-6f);
    assertEquals(8f * 0.25f + 2f * 0.75f, SurfaceSampler.blendGrip(0.25f), 1e-6f);
    assertEquals(DrivingTuning.COAST_RESISTANCE * 0.75f
        + DrivingTuning.GRASS_COAST_RESISTANCE * 0.25f,
        SurfaceSampler.blendResistance(0.75f), 1e-6f);
    assertEquals(DrivingTuning.GRASS_ENGINE_SPEED_LIMIT,
        SurfaceSampler.blendEngineSpeedLimit(0f), 1e-6f);
    assertEquals((DrivingTuning.MAX_ENGINE_SPEED + DrivingTuning.GRASS_ENGINE_SPEED_LIMIT) / 2f,
        SurfaceSampler.blendEngineSpeedLimit(0.5f), 1e-6f);
  }

  @Test
  void smoothingRecoversGradually() {
    SurfaceSampler s = new SurfaceSampler(SURFACE);
    assertEquals(DrivingTuning.ASPHALT_LATERAL_GRIP, s.lateralGrip(), 1e-6f);

    s.update(800f, 0f, 0f, DT); // jump to full grass
    float afterOne = s.lateralGrip();
    assertTrue(afterOne < DrivingTuning.ASPHALT_LATERAL_GRIP, "grip decreases");
    assertTrue(afterOne > DrivingTuning.GRASS_LATERAL_GRIP, "not instantly to grass");

    for (int i = 0; i < 400; i++) {
      s.update(800f, 0f, 0f, DT);
    }
    assertEquals(DrivingTuning.GRASS_LATERAL_GRIP, s.lateralGrip(), 0.01f);
    assertEquals(DrivingTuning.GRASS_COAST_RESISTANCE, s.coastResistance(), 0.01f);
    assertEquals(DrivingTuning.GRASS_ENGINE_SPEED_LIMIT, s.engineSpeedLimit(), 0.01f);
    assertEquals(0f, s.asphaltFraction(), 1e-6f);
  }

  @Test
  void grassMaskIdentifiesPartialAndFullWheelContactsWithoutAllocatingContactArrays() {
    SurfaceSampler s = new SurfaceSampler(SURFACE);
    assertEquals(0, s.grassMaskAt(450f, 0f, 0f));
    assertEquals(0b1010, s.grassMaskAt(520f, 0f, 0f), "right wheels cross the outer edge");
    assertEquals(0b1111, s.grassMaskAt(800f, 0f, 0f));
  }

  @Test
  void carOnCurveCenterlineIsFractionOne() {
    SurfaceSampler s = new SurfaceSampler(SURFACE);
    // top curve centerline (0, 1350), heading 90; all four wheels remain within the asphalt band
    assertEquals(1f, s.asphaltFractionAt(0f, 900f + 450f, 90f), 1e-3f);
  }
}
