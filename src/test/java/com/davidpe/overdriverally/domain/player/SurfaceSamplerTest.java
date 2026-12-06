package com.davidpe.overdriverally.domain.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import com.davidpe.overdriverally.domain.track.TrackSurface;
import org.junit.jupiter.api.Test;

/** OVE-19: wheel sampling, asphalt fraction, coefficient blending and temporal smoothing. */
class SurfaceSamplerTest {

  private static final TrackSurface SURFACE = new TrackSurface(PracticeTrack.FIRST_CIRCUIT);

  /** Meta center, derived from the authoritative definition, heading west. */
  private static final TrackPoint META = TrackDefinition.FIRST_CIRCUIT.finishLine().center();
  private static final float META_X = META.x();
  private static final float META_Y = META.y();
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
    // keeping the car centre on the outer asphalt edge puts the outer wheels past the kerb
    float centerY = META_Y - (PracticeTrack.FIRST_CIRCUIT.halfWidth() + 2f);
    assertEquals(0.5f, s.asphaltFractionAt(META_X, centerY, WEST), 1e-6f);
    assertEquals(0b0101, s.grassMaskAt(META_X, centerY, WEST));
  }

  @Test
  void diagonalCrossingGivesPartialFractions() {
    SurfaceSampler s = new SurfaceSampler(SURFACE);
    // 45 degrees to the track: wheels spread laterally, so some cross the edge before others
    float centerY = META_Y - (PracticeTrack.FIRST_CIRCUIT.halfWidth() - 10f);
    float fraction = s.asphaltFractionAt(META_X, centerY, WEST + 45f);
    assertTrue(fraction > 0f && fraction < 1f, "partially off the asphalt: " + fraction);
    assertEquals((4 - Integer.bitCount(s.grassMaskAt(META_X, centerY, WEST + 45f))) / 4f,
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
    float half = PracticeTrack.FIRST_CIRCUIT.halfWidth();
    assertEquals(0, s.grassMaskAt(META_X, META_Y, WEST));
    assertEquals(0b0101, s.grassMaskAt(META_X, META_Y - (half + 2f), WEST),
        "outer wheels cross the edge");
    assertEquals(0b1111, s.grassMaskAt(META_X, META_Y + 2000f, WEST));
  }

  @Test
  void fourWheelCasesZeroOneTwoFourOffWithControlledPositions() {
    SurfaceSampler s = new SurfaceSampler(SURFACE);
    float half = PracticeTrack.FIRST_CIRCUIT.halfWidth();
    // margins > 1 world unit from the kerb edge in every wheel (see OVE-66 evidence)
    assertEquals(0, s.grassMaskAt(META_X, META_Y, WEST), "0 wheels off, centerline");
    assertEquals(0b0100, s.grassMaskAt(META_X, META_Y - (half - 7f), 303f), "1 wheel off");
    assertEquals(0b0101, s.grassMaskAt(META_X, META_Y - (half + 2f), WEST), "2 wheels off");
    assertEquals(0b1111, s.grassMaskAt(META_X, META_Y - 200f, WEST), "4 wheels off");
  }

  @Test
  void wheelMaskUsesWorldPositionsWithTheCurrentHeading() {
    SurfaceSampler s = new SurfaceSampler(SURFACE);
    float cx = META_X;
    float cy = META_Y - (PracticeTrack.FIRST_CIRCUIT.halfWidth() - 7f);
    int expected = 0;
    TrackPoint[] wheels = SurfaceSampler.wheelSamples(cx, cy, 303f);
    for (int w = 0; w < 4; w++) {
      if (!SURFACE.isAsphaltLike(wheels[w].x(), wheels[w].y())) expected |= 1 << w;
    }
    assertEquals(expected, s.grassMaskAt(cx, cy, 303f), "mask equals classification of the four world wheels");
    // heading matters: the same center aligned with the track gives a different contact pattern
    assertNotEquals(s.grassMaskAt(cx, cy, 303f), s.grassMaskAt(cx, cy, WEST));
  }

  @Test
  void recoversAsphaltAfterReentry() {
    SurfaceSampler s = new SurfaceSampler(SURFACE);
    for (int i = 0; i < 200; i++) s.update(META_X, META_Y + 2000f, WEST, DT); // full grass
    assertEquals(0f, s.asphaltFraction(), 1e-6f);
    for (int i = 0; i < 600; i++) s.update(META_X, META_Y, WEST, DT); // back on asphalt
    assertEquals(1f, s.asphaltFraction(), 1e-6f);
    assertEquals(DrivingTuning.ASPHALT_LATERAL_GRIP, s.lateralGrip(), 0.05f);
    assertEquals(DrivingTuning.COAST_RESISTANCE, s.coastResistance(), 0.05f);
    assertEquals(DrivingTuning.MAX_ENGINE_SPEED, s.engineSpeedLimit(), 1f);
  }

  @Test
  void noSurfaceStepDrivingTheWholeCenterlineAcrossSectors() {
    SurfaceSampler s = new SurfaceSampler(SURFACE);
    float length = PracticeTrack.FIRST_CIRCUIT.centerlineLength();
    for (float d = 0f; d <= length; d += 2f) {
      TrackPoint p = PracticeTrack.FIRST_CIRCUIT.pointAt(d);
      TrackPoint t = PracticeTrack.FIRST_CIRCUIT.tangentAt(d);
      float heading = (float) ((Math.toDegrees(Math.atan2(t.x(), t.y())) + 360.0) % 360.0);
      assertEquals(0, s.grassMaskAt(p.x(), p.y(), heading), "all wheels on asphalt at " + d);
      assertEquals(1f, s.asphaltFractionAt(p.x(), p.y(), heading), 1e-6f, "full asphalt at " + d);
    }
  }

  @Test
  void carOnCurveCenterlineIsFractionOne() {
    SurfaceSampler s = new SurfaceSampler(SURFACE);
    // rightmost point of the loop (U-turn apex), heading from the authoritative tangent
    PracticeTrack track = PracticeTrack.FIRST_CIRCUIT;
    float length = track.centerlineLength();
    float apexProgress = 0f;
    float maxX = -Float.MAX_VALUE;
    for (int i = 0; i < 400; i++) {
      float d = length * i / 400f;
      float x = track.pointAt(d).x();
      if (x > maxX) {
        maxX = x;
        apexProgress = d;
      }
    }
    TrackPoint apex = track.pointAt(apexProgress);
    TrackPoint tangent = track.tangentAt(apexProgress);
    float heading = (float) ((Math.toDegrees(Math.atan2(tangent.x(), tangent.y())) + 360.0) % 360.0);
    assertEquals(1f, s.asphaltFractionAt(apex.x(), apex.y(), heading), 1e-3f);
  }
}
