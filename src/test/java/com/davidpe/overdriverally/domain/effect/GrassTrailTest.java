package com.davidpe.overdriverally.domain.effect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** OVE-28: grass contacts, volatile particles, persistent marks, bounds, reset and world anchoring. */
class GrassTrailTest {

  private static final float DT = 1f / 60f;

  @Test
  void emitsAtMovingGrassContactsAndKeepsMotesFixed() {
    GrassTrail trail = new GrassTrail();
    trail.update(DT, 1, 450f, 0f, 0f, 100f); // front-left grass only
    assertEquals(1, trail.moteCount());
    assertEquals(1, trail.particleCount());
    float x = trail.mote(0).x();
    float y = trail.mote(0).y();

    trail.update(DT, 1, 450f, 12f, 0f, 100f);
    assertEquals(2, trail.moteCount(), "distance sampling adds the next wheel mark");
    assertEquals(x, trail.mote(0).x(), 0f);
    assertEquals(y, trail.mote(0).y(), 0f);
  }

  @Test
  void noGrassOrNoMovementEmitsNothing() {
    GrassTrail trail = new GrassTrail();
    trail.update(DT, 0, 450f, 0f, 0f, 100f);
    trail.update(DT, 0b1111, 450f, 0f, 0f, 0f);
    assertEquals(0, trail.moteCount());
    assertEquals(0, trail.particleCount());
  }

  @Test
  void volatileParticlesExpireButPersistentMotesRemain() {
    GrassTrail trail = new GrassTrail();
    trail.update(DT, 0b1111, 450f, 0f, 0f, 100f);
    assertEquals(4, trail.moteCount());
    for (int i = 0; i < 6; i++) {
      trail.update(0.1f, 0, 450f, 0f, 0f, 0f);
    }
    assertEquals(4, trail.moteCount());
    assertEquals(0, trail.particleCount());
  }

  @Test
  void persistentPoolKeepsAddingBeyondTheOld512Limit() {
    GrassTrail trail = new GrassTrail();
    int emissions = 700;
    for (int i = 0; i < emissions; i++) {
      // No elapsed time: this test isolates the old 512 emission ceiling from TTL expiry.
      trail.update(0f, 1, 450f, i * GrassTrail.MOTE_SPACING, 0f, 120f);
    }
    assertEquals(emissions, trail.moteCount(), "the old 512 cap must no longer stop emission");
    assertTrue(trail.moteCount() <= GrassTrail.MAX_PERSISTENT_MOTES);
    assertTrue(trail.mote(emissions - 1).y() > 512f * GrassTrail.MOTE_SPACING,
        "newest mark is far beyond the old limit");
  }

  @Test
  void largeJumpStartsNewContactWithoutBridge() {
    GrassTrail trail = new GrassTrail();
    trail.update(DT, 1, 450f, 0f, 0f, 100f);
    trail.update(DT, 1, 450f, 1000f, 0f, 100f);
    assertEquals(2, trail.moteCount(), "one mark per separated span");
    assertTrue(trail.mote(1).y() > 900f);
  }

  @Test
  void clearRemovesMarksParticlesAndAnchorsNewSession() {
    GrassTrail trail = new GrassTrail();
    trail.update(DT, 0b1111, 450f, 0f, 0f, 100f);
    trail.clear();
    assertEquals(0, trail.moteCount());
    assertEquals(0, trail.particleCount());
    trail.update(DT, 1, 450f, 500f, 0f, 100f);
    assertEquals(1, trail.moteCount());
    assertTrue(trail.mote(0).y() > 500f);
  }

  @Test
  void rejectsNonFiniteInput() {
    GrassTrail trail = new GrassTrail();
    assertThrows(IllegalArgumentException.class,
        () -> trail.update(DT, 1, Float.NaN, 0f, 0f, 100f));
  }
}
