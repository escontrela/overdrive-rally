package com.davidpe.overdriverally.domain.track;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * OVE-142: sampled pit-lane geometry — monotonic canonical mapping (wrap included), band
 * classification at the fork/lane/apron/merge, and the empty opt-out layout.
 */
final class PitLaneLayoutTest {

  private static final PracticeTrack TRACK = PracticeTrack.FIRST_CIRCUIT;
  private static final PitLaneLayout PIT = PracticeTrackPitLane.create(TRACK);
  private static final float LENGTH = TRACK.centerlineLength();

  private static float wrapRelative(float progress) {
    float relative = (progress - PIT.forkProgress()) % LENGTH;
    return relative < 0f ? relative + LENGTH : relative;
  }

  private static int sampleNearCanonical(float canonical) {
    int best = 0;
    float bestDistance = Float.MAX_VALUE;
    for (int i = 0; i < PIT.sampleCount(); i++) {
      float distance = Math.abs(wrapRelative(PIT.canonicalAtSample(i))
          - wrapRelative(canonical));
      if (distance < bestDistance) {
        bestDistance = distance;
        best = i;
      }
    }
    return best;
  }

  @Test
  void anchorsAndSpanMatchThePlan() {
    assertFalse(PIT.isEmpty());
    assertEquals(PracticeTrackPitLane.FORK_PROGRESS, PIT.forkProgress(), 0.01f);
    assertEquals(PracticeTrackPitLane.FULL_FROM_PROGRESS, PIT.fullFromProgress(), 0.01f);
    assertEquals(PracticeTrackPitLane.FULL_TO_PROGRESS, PIT.fullToProgress(), 0.01f);
    assertEquals(PracticeTrackPitLane.MERGE_PROGRESS, PIT.mergeProgress(), 0.01f);
    // 37600 -> 1500 wrap = 4484.1 canonical units.
    assertEquals(4484f, PIT.canonicalSpanLength(), 1f);
    assertTrue(PIT.pitArcLength() > PIT.canonicalSpanLength(),
        "ramps make the pit path slightly longer than the canonical span");
    assertTrue(PIT.pitArcLength() < PIT.canonicalSpanLength() * 1.1f);
    assertTrue(PIT.sampleCount() > 100, "centreline sampled finely enough for an exact band");
  }

  @Test
  void canonicalMappingIsMonotonicAndWrapAware() {
    float previous = -1f;
    for (int i = 0; i < PIT.sampleCount(); i++) {
      float canonical = PIT.canonicalProgressAt(PIT.centreXAt(i), PIT.centreYAt(i));
      float relative = wrapRelative(canonical);
      assertTrue(relative >= previous - 0.01f,
          "canonical progress never goes backwards along the lane (sample " + i + ")");
      previous = relative;
      // The sample's own canonical anchor stays close to the mapped value.
      assertEquals(wrapRelative(PIT.canonicalAtSample(i)), relative, 60f);
    }
    assertEquals(PIT.canonicalSpanLength(), previous, 1f, "merge anchor closes the interval");
    // Wrap: the sample just past the finish maps slightly above zero, not near the track end.
    int finishSample = sampleNearCanonical(0f);
    float finishCanonical = PIT.canonicalProgressAt(
        PIT.centreXAt(finishSample), PIT.centreYAt(finishSample));
    assertTrue(Math.min(finishCanonical, LENGTH - finishCanonical) < 200f,
        "finish maps to canonical ~0 inside the lane, got " + finishCanonical);
  }

  @Test
  void bandCoversLaneAndApronButNotSeparationStripOrBeyond() {
    int finish = sampleNearCanonical(0f);
    TrackPoint tangent = TRACK.tangentAt(0f);
    float leftX = -tangent.y();
    float leftY = tangent.x();
    TrackPoint centre = TRACK.pointAt(0f);
    // Lateral -215 = lane inner edge, -330 centre, -575 apron outer edge (all drivable).
    for (float lateral : new float[] {-215f, -330f, -575f}) {
      float x = centre.x() + leftX * lateral;
      float y = centre.y() + leftY * lateral;
      assertTrue(PIT.isDrivable(x, y), "lateral " + lateral + " must drive as pit band");
    }
    // Lateral -165 = separation strip (grass), -109..0 = main track side, -700 = buildings.
    for (float lateral : new float[] {-165f, -109f, 0f, 97f, -700f}) {
      float x = centre.x() + leftX * lateral;
      float y = centre.y() + leftY * lateral;
      assertFalse(PIT.isDrivable(x, y),
          "lateral " + lateral + " is not part of the pit band at the finish");
    }
    assertEquals(-330f, PIT.centreLateralAtSample(finish), 1f, "full offset at the finish");
  }

  @Test
  void forkAndMergeAreContinuousWithTheMainTrack() {
    // At the fork anchor the band centre sits on the main centreline: continuous, no seam.
    assertEquals(0f, PIT.centreLateralAtSample(0), 0.01f);
    assertTrue(PIT.isDrivable(PIT.centreXAt(0), PIT.centreYAt(0)));
    int last = PIT.sampleCount() - 1;
    assertEquals(0f, PIT.centreLateralAtSample(last), 0.01f);
    assertTrue(PIT.isDrivable(PIT.centreXAt(last), PIT.centreYAt(last)));
    // Ramp mid-way: centre lateral is between 0 and full offset (smoothstep, ~half at middle).
    int midRamp = sampleNearCanonical(
        wrapRelative(PIT.forkProgress() + 450f + PIT.forkProgress()) % LENGTH);
    float mid = PIT.centreLateralAtSample(midRamp);
    assertTrue(mid < -100f && mid > -320f,
        "entry ramp lateral halfway through should be mid-transition, got " + mid);
    // Edges taper at the anchors: main-track width at fork/merge, full band at full offset.
    assertEquals(115f, PIT.edgeLateralAtSample(0, true), 0.01f, "fork toward edge = +115");
    assertEquals(-115f, PIT.edgeLateralAtSample(0, false), 0.01f,
        "fork away edge tapers to the inner half-width (no rectangular slab at the mouth)");
    assertEquals(-115f, PIT.edgeLateralAtSample(last, false), 0.01f,
        "merge away edge tapers likewise");
  }

  @Test
  void beyondTheAnchorsTheBandDoesNotExtend() {
    // 600 units upstream of the fork on the main centreline: main track, not pit band.
    TrackPoint beforeFork = TRACK.pointAt(PIT.forkProgress() - 600f);
    assertFalse(PIT.isDrivable(beforeFork.x(), beforeFork.y()));
    // 600 units downstream of the merge on the lane extension line: not pit band either.
    TrackPoint afterMerge = TRACK.pointAt(PIT.mergeProgress() + 600f);
    assertFalse(PIT.isDrivable(afterMerge.x(), afterMerge.y()));
  }

  @Test
  void emptyLayoutOptsOutCleanly() {
    PitLaneLayout empty = PitLaneLayout.empty(TRACK);
    assertTrue(empty.isEmpty());
    assertEquals(0, empty.sampleCount());
    assertFalse(empty.isDrivable(2808f, -3726f));
    assertThrows(IllegalStateException.class, () -> empty.canonicalProgressAt(2808f, -3726f));
  }

  @Test
  void invalidAnchorOrderIsRejected() {
    PitLaneConfig config = PitLaneConfig.defaults();
    assertThrows(IllegalArgumentException.class, () -> PitLaneLayout.of(TRACK, config,
        1000f, 500f, 2000f, 3000f, java.util.List.of(), java.util.List.of()));
    assertThrows(IllegalArgumentException.class, () -> PitLaneLayout.of(TRACK, config,
        37600f, 38500f, 600f, 590f, java.util.List.of(), java.util.List.of()),
        "merge before full-to (wrap misuse) must fail");
  }

  @Test
  void edgeLateralsFollowTheAsymmetricBand() {
    int finish = sampleNearCanonical(0f);
    assertEquals(-215f, PIT.edgeLateralAtSample(finish, true), 0.01f,
        "toward-main edge = centre -330 + inner half 115");
    assertEquals(-575f, PIT.edgeLateralAtSample(finish, false), 0.01f,
        "apron edge = centre -330 - outer half 245");
  }
}
