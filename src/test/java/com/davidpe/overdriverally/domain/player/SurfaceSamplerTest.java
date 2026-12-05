package com.davidpe.overdriverally.domain.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import com.davidpe.overdriverally.domain.track.TrackSurface;
import org.junit.jupiter.api.Test;

/** OVE-19: wheel sampling, asphalt fraction, coefficient blending and temporal smoothing. */
class SurfaceSamplerTest {

  private static final TrackSurface SURFACE = new TrackSurface(PracticeTrack.FIRST_CIRCUIT);

  /** Meta center (1080, -1560) heading west. */
  private static final float META_X = 1080f;
  private static final float META_Y = -1560f;
  private static final float WEST = 270f;
  private static final float DT = DrivingTuning.SIMULATION_STEP_SECONDS;

  private static void assertPoint(float x, float y, TrackPoint p) {
    assertEquals(x, p.x(), 1e-3f);
    assertEquals(y, p.y(), 1e-3f);
  }

  @Test
  void fullyInsideIsFractionOne() {
    SurfaceSampler s = new SurfaceSampler(SURFACE);
    assertEquals(1f, s.asphaltFractionAt(META_X, META_Y, WEST), 1e-6f);
  }

  @Test
  void fullyOutsideIsFractionZero() {
    SurfaceSampler s = new SurfaceSampler(SURFACE);
    assertEquals(0f, s.asphaltFractionAt(META_X, META_Y + 2000f, WEST), 1e-6f);
  }

  @Test
  void partialCrossingIsFractionHalf() {
    SurfaceSampler s = new SurfaceSampler(SURFACE);
    // straddling the outer edge: center at lateral +80, wheels at +93 (grass) and +67 (asphalt)
    assertEquals(0.5f, s.asphaltFractionAt(META_X, META_Y - 80f, WEST), 1e-6f);
    assertEquals(0b0101, s.grassMaskAt(META_X, META_Y - 80f, WEST));
  }

  @Test
  void diagonalCrossingGivesPartialFractions() {
    SurfaceSampler s = new SurfaceSampler(SURFACE);
    // 45 degrees to the track: wheels spread laterally, so some cross the edge before others
    float fraction = s.asphaltFractionAt(META_X, META_Y - 70f, WEST + 45f);
    assertTrue(fraction > 0f && fraction < 1f, "partially off the asphalt: " + fraction);
    assertEquals((4 - Integer.bitCount(s.grassMaskAt(META_X, META_Y - 70f, WEST + 45f))) / 4f,
        fraction, 1e-6f);
    assertEquals(0f, s.asphaltFractionAt(META_X, META_Y - 200f, WEST + 45f), 1e-6f);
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

    s.update(META_X, META_Y + 2000f, WEST, DT); // jump to full grass
    float afterOne = s.lateralGrip();
    assertTrue(afterOne < DrivingTuning.ASPHALT_LATERAL_GRIP, "grip decreases");
    assertTrue(afterOne > DrivingTuning.GRASS_LATERAL_GRIP, "not instantly to grass");

    for (int i = 0; i < 400; i++) {
      s.update(META_X, META_Y + 2000f, WEST, DT);
    }
    assertEquals(DrivingTuning.GRASS_LATERAL_GRIP, s.lateralGrip(), 0.01f);
    assertEquals(DrivingTuning.GRASS_COAST_RESISTANCE, s.coastResistance(), 0.01f);
    assertEquals(DrivingTuning.GRASS_ENGINE_SPEED_LIMIT, s.engineSpeedLimit(), 0.01f);
    assertEquals(0f, s.asphaltFraction(), 1e-6f);
  }

  @Test
  void grassMaskIdentifiesPartialAndFullWheelContactsWithoutAllocatingContactArrays() {
    SurfaceSampler s = new SurfaceSampler(SURFACE);
    assertEquals(0, s.grassMaskAt(META_X, META_Y, WEST));
    assertEquals(0b0101, s.grassMaskAt(META_X, META_Y - 80f, WEST), "outer wheels cross the edge");
    assertEquals(0b1111, s.grassMaskAt(META_X, META_Y + 2000f, WEST));
  }

  @Test
  void carOnCurveCenterlineIsFractionOne() {
    SurfaceSampler s = new SurfaceSampler(SURFACE);
    // U-turn apex centerline (3000, -1200), heading south; all four wheels stay on the asphalt
    assertEquals(1f, s.asphaltFractionAt(3000f, -1200f, 180f), 1e-3f);
  }
}
