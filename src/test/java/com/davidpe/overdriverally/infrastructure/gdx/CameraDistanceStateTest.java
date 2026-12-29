package com.davidpe.overdriverally.infrastructure.gdx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

/**
 * OVE-12 single mutable in-memory session state: sequence, exact factors, shared between two
 * entries, default Cercana, no disk, deterministic both-pressed policy.
 */
class CameraDistanceStateTest {

  // ---- sequence: cercana -> media -> lejana -> ultra lejana -> extrema lejana ; back ----

  @Test
  void sequenceCercanaMediaLejanaUltraExtremaAndBackCercana() {
    CameraDistanceState state = new CameraDistanceState();

    // forward (Page Up / zoomOut), no wrap at Extrema lejana (OVE-148)
    assertSame(CameraDistance.CERCANA, state.current(), "default Cercana");
    assertSame(CameraDistance.MEDIA, state.zoomOut(), "cercana -> media");
    assertSame(CameraDistance.LEJANA, state.zoomOut(), "media -> lejana");
    assertSame(CameraDistance.ULTRA_LEJANA, state.zoomOut(), "lejana -> ultra lejana");
    assertSame(CameraDistance.EXTREMA_LEJANA, state.zoomOut(), "ultra lejana -> extrema lejana");
    assertSame(CameraDistance.ULTRA_EXTREMA, state.zoomOut());
    assertSame(CameraDistance.ULTRA_EXTREMA, state.zoomOut(), "no wrap");
    assertSame(CameraDistance.EXTREMA_LEJANA, state.zoomIn());

    // back (Page Down / zoomIn), no wrap at Cercana
    assertSame(CameraDistance.ULTRA_LEJANA, state.zoomIn(), "extrema lejana -> ultra lejana");
    assertSame(CameraDistance.LEJANA, state.zoomIn(), "ultra lejana -> lejana");
    assertSame(CameraDistance.MEDIA, state.zoomIn(), "lejana -> media");
    assertSame(CameraDistance.CERCANA, state.zoomIn(), "media -> cercana");
    assertSame(CameraDistance.CERCANA, state.zoomIn(), "cercana -> cercana (no wrap)");
  }

  @Test
  void exactFactorsAlongSequence() {
    CameraDistanceState state = new CameraDistanceState();
    assertEquals(1.0f, state.current().zoomFactor(), 0.0f);
    state.zoomOut();
    assertEquals(1.125f, state.current().zoomFactor(), 0.0f);
    state.zoomOut();
    assertEquals(1.25f, state.current().zoomFactor(), 0.0f);
    state.zoomOut();
    assertEquals(1.375f, state.current().zoomFactor(), 0.0f);
    state.zoomOut();
    assertEquals(1.5f, state.current().zoomFactor(), 0.0f);
  }

  @Test
  void defaultIsCercana() {
    assertSame(CameraDistance.CERCANA, new CameraDistanceState().current());
    assertSame(CameraDistance.CERCANA, new CameraDistanceState(null).current());
  }

  // ---- shared between two entries (recreated TrackScreen shares one instance) ----

  @Test
  void sharedStateBetweenTwoEntries() {
    CameraDistanceState shared = new CameraDistanceState();

    // two "entries" (e.g. two TrackScreen instances recreated this session) hold the same instance
    CameraDistanceState firstEntry = shared;
    CameraDistanceState secondEntry = shared;
    assertSame(firstEntry, secondEntry);

    firstEntry.zoomOut(); // change from first entry
    assertSame(CameraDistance.MEDIA, secondEntry.current(), "second entry sees first entry's change");

    secondEntry.zoomOut(); // change from second entry
    assertSame(CameraDistance.LEJANA, firstEntry.current(), "first entry sees second entry's change");

    // not two independent states
    CameraDistanceState other = new CameraDistanceState();
    assertNotSame(shared, other);
    assertSame(CameraDistance.CERCANA, other.current());
  }

  // ---- deterministic policy when both keys coincide in one frame ----

  @Test
  void bothPressedSameFrameIsDeterministicNoChangeAndNeverTwoChanges() {
    CameraDistanceState state = new CameraDistanceState(CameraDistance.MEDIA);

    CameraDistance result = state.applyInput(true, true); // both edges same frame
    assertSame(CameraDistance.MEDIA, result, "both pressed -> no change");
    assertSame(CameraDistance.MEDIA, state.current());

    // repeatedly deterministic regardless of argument order conceptually
    assertSame(CameraDistance.MEDIA, state.applyInput(true, true));
    assertSame(CameraDistance.MEDIA, state.current());
  }

  @Test
  void applyInputSingleEdgeRules() {
    CameraDistanceState state = new CameraDistanceState();

    // no edge -> unchanged
    assertSame(CameraDistance.CERCANA, state.applyInput(false, false));
    // only zoomOut -> aleja
    assertSame(CameraDistance.MEDIA, state.applyInput(true, false));
    // only zoomIn -> acerca
    assertSame(CameraDistance.CERCANA, state.applyInput(false, true));
    // holding (no new edge) -> unchanged; caller passes rising-edge only
    assertSame(CameraDistance.CERCANA, state.applyInput(false, false));
  }

  @Test
  void bothPressedAtBoundStillNoChange() {
    CameraDistanceState state = new CameraDistanceState(CameraDistance.EXTREMA_LEJANA);
    assertSame(CameraDistance.EXTREMA_LEJANA, state.applyInput(true, true));
    assertSame(CameraDistance.EXTREMA_LEJANA, state.current());
  }
}
