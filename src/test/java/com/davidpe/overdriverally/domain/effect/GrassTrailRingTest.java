package com.davidpe.overdriverally.domain.effect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.player.DrivingTuning;
import org.junit.jupiter.api.Test;

/**
 * OVE-103: fixed preallocated grass-mark ring with per-mark TTL/fade, expired-slot reuse, a
 * high-water recycle point, wrap-around and deterministic multi-FPS stability.
 */
class GrassTrailRingTest {

  private static final float EPS = 1e-4f;
  /** Wheels 0/1 sit half a wheelbase ahead of the sampled car centre at heading 0. */
  private static final float FRONT_WHEEL_OFFSET = DrivingTuning.WHEELBASE / 2f;

  @Test
  void markLivesFiveSecondsAndFadesOnlyDuringTheFinalHalfSecond() {
    GrassTrail trail = new GrassTrail();
    emitOne(trail, 0f);

    advanceWithoutGrass(trail, 4.49f);
    assertEquals(1, trail.moteCount());
    assertEquals(4.49f, trail.mote(0).ageSeconds(), 0.01f);
    assertEquals(1f, trail.mote(0).alpha(), 1e-3f, "no fade before the final half second");

    advanceWithoutGrass(trail, 0.26f);
    assertEquals(1, trail.moteCount());
    assertEquals(4.75f, trail.mote(0).ageSeconds(), 0.01f);
    assertEquals(0.5f, trail.mote(0).alpha(), 0.02f, "half-way through the fade window");

    advanceWithoutGrass(trail, 0.30f);
    assertEquals(0, trail.moteCount(), "expired mark releases its slot at five seconds");
  }

  @Test
  void expiredSlotsAreReleasedBeforeLiveMarksAreRecycled() {
    GrassTrail trail = new GrassTrail(8, 6);
    emitAt(trail, 1, 0f);
    emitAt(trail, 1, 1000f);
    emitAt(trail, 1, 2000f);

    advanceWithoutGrass(trail, 4.9f);
    emitAt(trail, 1, 3000f);
    emitAt(trail, 1, 4000f);
    emitAt(trail, 1, 5000f);
    assertEquals(6, trail.moteCount(), "pool reaches its high-water mark");

    advanceWithoutGrass(trail, 0.2f);
    assertEquals(3, trail.moteCount(), "the three oldest marks expire while the newer ones live");
    assertEquals(3000f + FRONT_WHEEL_OFFSET, trail.mote(0).y(), EPS);

    emitAt(trail, 1, 6000f);
    emitAt(trail, 1, 7000f);
    emitAt(trail, 1, 8000f);
    assertEquals(6, trail.moteCount());
    assertEquals(3000f + FRONT_WHEEL_OFFSET, trail.mote(0).y(), EPS,
        "a live mark was not discarded");
    assertEquals(8000f + FRONT_WHEEL_OFFSET, trail.mote(5).y(), EPS);
  }

  @Test
  void highWaterRecyclesOldestBeforeCapacityAndPreservesNewerMarks() {
    int capacity = 10;
    int highWater = 8;
    GrassTrail trail = new GrassTrail(capacity, highWater);
    for (int i = 0; i < highWater; i++) {
      emitAt(trail, 1, i * 1000f);
    }
    assertEquals(highWater, trail.moteCount());

    emitAt(trail, 1, 8000f);
    emitAt(trail, 1, 9000f);
    emitAt(trail, 1, 10000f);

    assertEquals(highWater, trail.moteCount(), "recycling begins at the high-water mark");
    assertTrue(trail.moteCount() < capacity, "hard capacity is never reached");
    assertEquals(3000f + FRONT_WHEEL_OFFSET, trail.mote(0).y(), EPS,
        "oldest three marks were replaced first");
    assertEquals(10000f + FRONT_WHEEL_OFFSET, trail.mote(highWater - 1).y(), EPS,
        "newest mark remains visible");
    assertTrue(trail.mote(1).y() >= 4000f + FRONT_WHEEL_OFFSET,
        "newer surviving marks were not expelled");
  }

  @Test
  void logicalOrderIsOldestToNewestAcrossRingWrapAround() {
    int capacity = 8;
    int highWater = 6;
    GrassTrail trail = new GrassTrail(capacity, highWater);
    for (int i = 0; i < 20; i++) {
      emitAt(trail, 1, i * 1000f);
    }

    assertEquals(highWater, trail.moteCount());
    for (int logical = 0; logical < highWater; logical++) {
      int emission = 20 - highWater + logical;
      assertEquals(emission * 1000f + FRONT_WHEEL_OFFSET, trail.mote(logical).y(), EPS,
          "logical index " + logical + " must be emission " + emission);
    }
    assertTrue(trail.mote(0).y() < trail.mote(highWater - 1).y());
  }

  @Test
  void overwritingASlotResetsPositionAgeAlphaAndWheelRadius() {
    GrassTrail trail = new GrassTrail(4, 3);
    emitAt(trail, 1, 0f);
    emitAt(trail, 1, 1000f);
    emitAt(trail, 1, 2000f);
    advanceWithoutGrass(trail, 4f);
    assertEquals(4f, trail.mote(0).ageSeconds(), 0.01f);

    emitAt(trail, 2, 3000f); // wheel 1 has a 2.7 radius; overwrites the oldest slot

    assertEquals(3, trail.moteCount());
    GrassTrail.Mote recycled = trail.mote(2);
    assertEquals(3000f + FRONT_WHEEL_OFFSET, recycled.y(), EPS);
    assertEquals(0f, recycled.ageSeconds(), EPS);
    assertEquals(1f, recycled.alpha(), 1e-3f);
    assertEquals(2.7f, recycled.radius(), EPS);
  }

  @Test
  void emissionContinuesPastThreeTimesCapacityAndStaysBounded() {
    GrassTrail trail = new GrassTrail();
    int emissions = GrassTrail.MAX_PERSISTENT_MOTES * 3;
    for (int i = 0; i < emissions; i++) {
      emitAt(trail, 1, i * 1000f);
    }

    assertEquals(GrassTrail.MOTE_HIGH_WATER_MARK, trail.moteCount());
    assertTrue(trail.moteCount() <= GrassTrail.MAX_PERSISTENT_MOTES);
    assertEquals((emissions - 1) * 1000f + FRONT_WHEEL_OFFSET,
        trail.mote(trail.moteCount() - 1).y(), EPS, "the newest emission is present");
    assertEquals((emissions - trail.moteCount()) * 1000f + FRONT_WHEEL_OFFSET,
        trail.mote(0).y(), EPS, "the oldest active mark is the expected recycled survivor");
    assertTrue(emissions > 512 * 3, "test exercises the former 512-mark ceiling");
  }

  @Test
  void clearReleasesSlotsResetsTheRingAndAllowsReentry() {
    GrassTrail trail = new GrassTrail(8, 6);
    emitAt(trail, 1, 0f);
    emitAt(trail, 1, 1000f);
    GrassTrail.Mote old = trail.mote(0);
    advanceWithoutGrass(trail, 4.9f);

    trail.clear();
    assertEquals(0, trail.moteCount());
    assertEquals(0, trail.particleCount());
    assertFalse(old.active());

    emitAt(trail, 1, 5000f);
    assertEquals(1, trail.moteCount());
    assertEquals(0f, trail.mote(0).ageSeconds(), EPS);
    assertEquals(1f, trail.mote(0).alpha(), 1e-3f);
    advanceWithoutGrass(trail, 5.1f);
    assertEquals(0, trail.moteCount());
  }

  @Test
  void syntheticGrassRouteIsStableAt30_60_120Fps() {
    Run at30 = runSyntheticRoute(30);
    Run at60 = runSyntheticRoute(60);
    Run at120 = runSyntheticRoute(120);

    System.out.printf("OVE103_FPS fps=30 motes=%d newestY=%.2f newestAge=%.3f oldestAge=%.3f%n",
        at30.moteCount, at30.newestY, at30.newestAge, at30.oldestAge);
    System.out.printf("OVE103_FPS fps=60 motes=%d newestY=%.2f newestAge=%.3f oldestAge=%.3f%n",
        at60.moteCount, at60.newestY, at60.newestAge, at60.oldestAge);
    System.out.printf("OVE103_FPS fps=120 motes=%d newestY=%.2f newestAge=%.3f oldestAge=%.3f%n",
        at120.moteCount, at120.newestY, at120.newestAge, at120.oldestAge);

    assertTrue(at30.moteCount > 512 && at60.moteCount > 512 && at120.moteCount > 512,
        "all frame rates keep emitting beyond the former 512 limit");
    assertTrue(Math.abs(at30.moteCount - at60.moteCount) <= 16,
        "mote count 30/60: " + at30.moteCount + " vs " + at60.moteCount);
    assertTrue(Math.abs(at30.moteCount - at120.moteCount) <= 16,
        "mote count 30/120: " + at30.moteCount + " vs " + at120.moteCount);
    assertTrue(Math.abs(at30.newestY - at60.newestY) <= GrassTrail.MOTE_SPACING * 2f,
        "newest mark position 30/60");
    assertTrue(Math.abs(at30.newestY - at120.newestY) <= GrassTrail.MOTE_SPACING * 2f,
        "newest mark position 30/120");
    assertTrue(at30.newestAge < 0.1f && at60.newestAge < 0.1f && at120.newestAge < 0.1f,
        "the newest mark is recent at every frame rate");
    assertTrue(at30.oldestAge <= GrassTrail.MOTE_LIFETIME_SECONDS + 1e-3f
            && at60.oldestAge <= GrassTrail.MOTE_LIFETIME_SECONDS + 1e-3f
            && at120.oldestAge <= GrassTrail.MOTE_LIFETIME_SECONDS + 1e-3f,
        "every active mark is within its five-second TTL");
    assertTrue(at30.moteCount <= GrassTrail.MOTE_HIGH_WATER_MARK
            && at60.moteCount <= GrassTrail.MOTE_HIGH_WATER_MARK
            && at120.moteCount <= GrassTrail.MOTE_HIGH_WATER_MARK,
        "the pool remains bounded at every frame rate");
  }

  @Test
  void rejectsInvalidRingConfiguration() {
    assertThrows(IllegalArgumentException.class, () -> new GrassTrail(0, 0));
    assertThrows(IllegalArgumentException.class, () -> new GrassTrail(4, 0));
    assertThrows(IllegalArgumentException.class, () -> new GrassTrail(4, 5));
  }

  private static Run runSyntheticRoute(int fps) {
    float durationSeconds = 12f;
    float speed = 650f;
    float dt = 1f / fps;
    int frames = Math.round(durationSeconds * fps);
    GrassTrail trail = new GrassTrail();
    float finalY = 0f;
    for (int frame = 0; frame < frames; frame++) {
      finalY = frame * dt * speed;
      trail.update(dt, 0b1111, 450f, finalY, 0f, speed);
    }
    int count = trail.moteCount();
    return new Run(count, trail.mote(count - 1).y(), trail.mote(count - 1).ageSeconds(),
        trail.mote(0).ageSeconds());
  }

  private static void emitOne(GrassTrail trail, float y) {
    trail.update(0f, 1, 450f, y, 0f, 100f);
  }

  /** Alternating spans longer than the bridge cap produce exactly one mark per call. */
  private static void emitAt(GrassTrail trail, int mask, float y) {
    trail.update(0f, mask, 450f, y, 0f, 100f);
  }

  private static void advanceWithoutGrass(GrassTrail trail, float seconds) {
    trail.update(seconds, 0, 450f, 0f, 0f, 0f);
  }

  private record Run(int moteCount, float newestY, float newestAge, float oldestAge) {}
}
