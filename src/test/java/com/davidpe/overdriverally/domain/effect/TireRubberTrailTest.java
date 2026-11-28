package com.davidpe.overdriverally.domain.effect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.player.SurfaceSampler;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import org.junit.jupiter.api.Test;

class TireRubberTrailTest {

  @Test
  void emitsOnlyFromRearWheelsOnAsphaltDuringMovingBrakeFeedback() {
    TireRubberTrail trail = new TireRubberTrail();
    trail.update(1f / 60f, true, 0b0011, 100f, 200f, 0f, 100f);
    assertEquals(2, trail.particleCount(), "both rear wheels are on asphalt");
    assertEquals(SurfaceSampler.wheelX(100f, 200f, 0f, 2), trail.particle(0).x(), 1e-4f);
    assertEquals(SurfaceSampler.wheelY(100f, 200f, 0f, 2), trail.particle(0).y(), 1e-4f);
    assertTrue(trail.particle(0).alpha() > 0f);

    TireRubberTrail grass = new TireRubberTrail();
    grass.update(0.1f, true, 0b1111, 100f, 200f, 0f, 100f);
    assertEquals(0, grass.particleCount());

    TireRubberTrail noBrake = new TireRubberTrail();
    noBrake.update(0.1f, false, 0, 100f, 200f, 0f, 100f);
    assertEquals(0, noBrake.particleCount());

    TireRubberTrail stopped = new TireRubberTrail();
    stopped.update(0.1f, true, 0, 100f, 200f, 0f, 0f);
    assertEquals(0, stopped.particleCount());
  }

  @Test
  void driftThresholdRecognizesSlipAndRejectsOrdinaryCornering() {
    assertTrue(TireRubberTrail.isDrifting(100f, 30f, 100f));
    assertFalse(TireRubberTrail.isDrifting(100f, 12f, 100f));
    assertFalse(TireRubberTrail.isDrifting(10f, 30f, 100f));
  }

  @Test
  void particlesFadeAndExpireAfterFiveSeconds() {
    TireRubberTrail trail = new TireRubberTrail();
    trail.update(1f / 60f, true, 0, 0f, 0f, 0f, 80f);
    assertEquals(2, trail.particleCount());
    TireRubberTrail.Particle first = trail.particle(0);
    float initialAlpha = first.alpha();
    for (int frame = 0; frame < 20; frame++) {
      trail.update(0.1f, false, 0, 0f, 0f, 0f, 80f);
    }
    assertEquals(2, trail.particleCount());
    assertTrue(first.alpha() < initialAlpha);
    for (int frame = 0; frame < 31; frame++) {
      trail.update(0.1f, false, 0, 0f, 0f, 0f, 80f);
    }
    assertEquals(0, trail.particleCount());
  }

  @Test
  void longEmissionNeverGrowsBeyondPoolAndReusesParticleSlots() {
    TireRubberTrail trail = new TireRubberTrail(8, TireRubberTrail.PARTICLE_LIFETIME_SECONDS,
        TireRubberTrail.EMISSION_INTERVAL_SECONDS);
    for (int frame = 0; frame < 2_000; frame++) {
      trail.update(1f / 60f, true, 0, frame, 0f, 90f, 200f);
      assertTrue(trail.particleCount() <= trail.capacity());
    }
    assertEquals(8, trail.particleCount());
    Set<TireRubberTrail.Particle> allocatedSlots =
        Collections.newSetFromMap(new IdentityHashMap<>());
    for (int index = 0; index < trail.particleCount(); index++) {
      allocatedSlots.add(trail.particle(index));
    }
    for (int frame = 0; frame < 100; frame++) {
      trail.update(1f / 60f, true, 0, 2_000f + frame, 0f, 90f, 200f);
    }
    assertEquals(8, trail.particleCount());
    for (int index = 0; index < trail.particleCount(); index++) {
      assertTrue(allocatedSlots.contains(trail.particle(index)), "the fixed pool reuses its slots");
    }
    assertEquals(TireRubberTrail.MAX_PARTICLES, new TireRubberTrail().capacity());
  }

  @Test
  void clearReleasesEveryParticleAndRestartsEmissionImmediately() {
    TireRubberTrail trail = new TireRubberTrail();
    trail.update(0.1f, true, 0, 10f, 20f, 0f, 100f);
    assertTrue(trail.particleCount() > 0);
    trail.clear();
    assertEquals(0, trail.particleCount());
    trail.update(0.1f, true, 0, 50f, 60f, 90f, 100f);
    assertEquals(2, trail.particleCount());
  }
}
