package com.davidpe.overdriverally.infrastructure.gdx.screen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.effect.SandDustTrail;
import com.davidpe.overdriverally.domain.player.Astra;
import org.junit.jupiter.api.Test;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.TerrainMaterial;

/**
 * OVE-141: the graphics adapter forwards real sand contacts and real motion to the trail without
 * opening a GL pass. The adapter owns no native resource, so it can be exercised directly.
 */
final class AstraSandDustEffectTest {

  private static final float DT = 1f / 120f;
  private static final int ALL_WHEELS = 0b1111;

  private static Astra movingNorth() {
    Astra astra = new Astra(0f, 0f);
    astra.setVelocity(0f, 120f); // heading 0: forward +Y
    return astra;
  }

  @Test
  void movingSandContactsRaiseDustAndResetClears() {
    AstraSandDustEffect effect = new AstraSandDustEffect();
    effect.update(DT, ALL_WHEELS, movingNorth().snapshot());
    assertTrue(effect.hasPuffs());
    assertEquals(4, effect.puffCount(), "one first puff per sandy wheel");
    SandDustTrail.Puff first = effect.puff(0);
    assertTrue(first.alpha() > 0f && first.radius() >= SandDustTrail.MIN_RADIUS);

    effect.reset();
    assertEquals(0, effect.puffCount());
    assertFalse(effect.hasPuffs());
  }

  @Test
  void changingRunoffMaterialOnlyChangesTintAndRenderedOpacityRatherThanDustLifetimeOrEmission() {
    var sand = new AstraSandDustEffect();
    var gravel = new AstraSandDustEffect(TerrainMaterial.GRAVEL_DUST);
    assertEquals(TerrainMaterial.SAND_DUST, sand.dustColor());
    assertEquals(TerrainMaterial.GRAVEL_DUST, gravel.dustColor());
    var pose = movingNorth().snapshot();
    for (int i = 0; i < 120; i++) {
      int mask = i < 30 ? ALL_WHEELS : 0;
      sand.update(DT, mask, pose);
      gravel.update(DT, mask, pose);
      assertEquals(sand.puffCount(), gravel.puffCount());
      for (int n = 0; n < sand.puffCount(); n++) {
        assertEquals(sand.puff(n).alpha(), gravel.puff(n).alpha());
        assertEquals(sand.puff(n).radius(), gravel.puff(n).radius());
        assertEquals(sand.puff(n).x(), gravel.puff(n).x());
        assertEquals(sand.puff(n).y(), gravel.puff(n).y());
      }
    }
  }

  @Test
  void stoppedCarOnSandRaisesNothing() {
    AstraSandDustEffect effect = new AstraSandDustEffect();
    Astra parked = new Astra(0f, 0f);
    effect.update(DT, ALL_WHEELS, parked.snapshot());
    assertEquals(0, effect.puffCount(), "parked on sand emits no continuous cloud");
  }

  @Test
  void offSandMotionRaisesNothingAndNullSnapshotClears() {
    AstraSandDustEffect effect = new AstraSandDustEffect();
    effect.update(DT, 0, movingNorth().snapshot());
    assertEquals(0, effect.puffCount(), "asphalt/grass wheels raise no yellow dust");
    effect.update(DT, ALL_WHEELS, movingNorth().snapshot());
    assertTrue(effect.hasPuffs());
    effect.update(DT, ALL_WHEELS, null);
    assertEquals(0, effect.puffCount(), "a missing snapshot drops the cloud");
  }
}
