package com.davidpe.overdriverally.domain.effect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.player.DrivingTuning;
import org.junit.jupiter.api.Test;

/**
 * OVE-141: sand dust emission from real moving sand-wheel contacts, world anchoring, lifetime
 * and the bounded pool. The trail knows no throttle: coasting, braking and reversing on sand
 * emit because only motion plus the sand mask gate it.
 */
final class SandDustTrailTest {

  private static final float DT = 1f / 120f;
  private static final int ALL_WHEELS = 0b1111;

  @Test
  void emitsAtEveryMovingSandWheelContact() {
    SandDustTrail trail = new SandDustTrail();
    trail.update(DT, ALL_WHEELS, 0f, 0f, 0f, 200f);
    assertEquals(4, trail.puffCount(), "one first puff per sandy wheel");
    // Heading 0 (north): front-left wheel sits at (-TRACK_WIDTH/2, +WHEELBASE/2).
    assertEquals(-DrivingTuning.TRACK_WIDTH / 2f, trail.puff(0).x(), 1e-3f);
    assertEquals(DrivingTuning.WHEELBASE / 2f, trail.puff(0).y(), 1e-3f);
    assertEquals(SandDustTrail.BASE_PEAK_ALPHA, trail.puff(0).alpha(), 1e-3f);
    assertEquals(SandDustTrail.MIN_RADIUS, trail.puff(0).radius(), 1e-3f);
  }

  @Test
  void stoppedCarAndOffSandWheelsEmitNothing() {
    SandDustTrail trail = new SandDustTrail();
    trail.update(DT, ALL_WHEELS, 0f, 0f, 0f, 0f);
    assertEquals(0, trail.puffCount(), "parked on sand raises no continuous cloud");
    trail.update(DT, ALL_WHEELS, 0f, 0f, 0f, DrivingTuning.REST_EPSILON);
    assertEquals(0, trail.puffCount(), "rest-epsilon speed is still rest");
    trail.update(DT, 0, 0f, 13f, 0f, 300f);
    assertEquals(0, trail.puffCount(), "no sand contact, no dust");
  }

  @Test
  void onlyMaskedWheelsEmit() {
    SandDustTrail trail = new SandDustTrail();
    trail.update(DT, 0b1001, 0f, 0f, 0f, 200f);
    assertEquals(2, trail.puffCount(), "front-left and rear-right only");
  }

  @Test
  void emitsWhileCoastingBrakingAndReversingOnSand() {
    SandDustTrail trail = new SandDustTrail();
    // Low-speed coast (no throttle concept in the trail: any real motion emits).
    trail.update(DT, ALL_WHEELS, 0f, 0f, 0f, 5f);
    assertTrue(trail.puffCount() > 0, "slow coast on sand emits");
    int afterCoast = trail.puffCount();
    // Reversing: heading flipped, still moving — the cloud follows the wheels either way.
    trail.update(DT, ALL_WHEELS, 0f, -5f, 180f, 40f);
    assertTrue(trail.puffCount() > afterCoast, "reverse travel on sand emits too");
  }

  @Test
  void cloudPersistsAfterLeavingSandThenDissipates() {
    SandDustTrail trail = new SandDustTrail();
    trail.update(DT, ALL_WHEELS, 0f, 0f, 0f, 200f);
    assertTrue(trail.hasPuffs());
    // Off the sand for one second: nothing new, but the live cloud billows and fades in place.
    for (int i = 0; i < 120; i++) {
      trail.update(DT, 0, 0f, 200f, 0f, 200f);
    }
    assertTrue(trail.hasPuffs(), "dust lingers after leaving the sand");
    SandDustTrail.Puff oldest = trail.puff(0);
    assertTrue(oldest.ageSeconds() > 0.9f, "puffs keep ageing off-sand");
    assertEquals(SandDustTrail.MIN_RADIUS
        + (SandDustTrail.MAX_RADIUS - SandDustTrail.MIN_RADIUS) * 0.5f,
        oldest.radius(), 0.6f, "half-life radius is mid-growth");
    assertTrue(oldest.alpha() < SandDustTrail.BASE_PEAK_ALPHA * 0.4f,
        "half-life alpha has faded well below peak");
    // Past the two-second lifetime the cloud is gone.
    for (int i = 0; i < 140; i++) {
      trail.update(DT, 0, 0f, 200f, 0f, 200f);
    }
    assertFalse(trail.hasPuffs(), "cloud fully dissipated");
    assertEquals(0, trail.puffCount());
  }

  @Test
  void spacingIsDistanceBasedAlongTheWheelPath() {
    SandDustTrail trail = new SandDustTrail();
    float y = 0f;
    for (int step = 0; step < 260; step++) {
      y += 1f;
      trail.update(0.001f, ALL_WHEELS, 0f, y, 0f, 200f);
    }
    // ≈260/13 = 20 puffs per wheel, four wheels — spacing holds at any speed/step size.
    assertTrue(trail.puffCount() >= 60, "expected dense distance-spaced puffs, got "
        + trail.puffCount());
    assertTrue(trail.puffCount() <= SandDustTrail.MAX_PUFFS);
  }

  @Test
  void poolIsBoundedAndRecyclesTheOldest() {
    SandDustTrail trail = new SandDustTrail();
    float y = 0f;
    for (int step = 0; step < 600; step++) {
      y += SandDustTrail.PUFF_SPACING;
      trail.update(0.001f, ALL_WHEELS, 0f, y, 0f, 500f);
    }
    assertEquals(SandDustTrail.MAX_PUFFS, trail.puffCount(), "pool saturates at its cap");
    assertTrue(trail.puff(0).ageSeconds() < 0.5f,
        "oldest live puff is recent: ancient puffs were recycled, not accumulated");
  }

  @Test
  void teleportRestartsTheSpanWithoutBridging() {
    SandDustTrail trail = new SandDustTrail();
    trail.update(DT, ALL_WHEELS, 0f, 0f, 0f, 200f);
    int before = trail.puffCount();
    trail.update(DT, ALL_WHEELS, 5000f, 5000f, 0f, 200f);
    assertEquals(before + 4, trail.puffCount(), "one fresh puff per wheel at the new place");
    for (int i = before; i < trail.puffCount(); i++) {
      SandDustTrail.Puff puff = trail.puff(i);
      assertTrue(Math.abs(puff.x() - 5000f) < 100f && Math.abs(puff.y() - 5000f) < 100f,
          "no puff stretches across the teleport gap");
    }
  }

  @Test
  void clearDropsEverythingAndStopsEmissionAnchors() {
    SandDustTrail trail = new SandDustTrail();
    trail.update(DT, ALL_WHEELS, 0f, 0f, 0f, 200f);
    assertTrue(trail.hasPuffs());
    trail.clear();
    assertEquals(0, trail.puffCount());
    assertThrows(IndexOutOfBoundsException.class, () -> trail.puff(0));
    // A fresh span starts exactly at the next contact, with no bridge from before the clear.
    trail.update(DT, ALL_WHEELS, 100f, 100f, 0f, 200f);
    assertEquals(4, trail.puffCount());
  }

  @Test
  void nonFinitePoseIsRejected() {
    SandDustTrail trail = new SandDustTrail();
    assertThrows(IllegalArgumentException.class,
        () -> trail.update(DT, ALL_WHEELS, Float.NaN, 0f, 0f, 100f));
  }
}
