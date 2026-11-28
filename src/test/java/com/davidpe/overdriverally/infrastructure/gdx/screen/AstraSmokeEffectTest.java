package com.davidpe.overdriverally.infrastructure.gdx.screen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.AstraSpriteLayout;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import org.junit.jupiter.api.Test;

/**
 * OVE-27: smoke emission trigger and rear emission point, without opening a GL pass. The GL adapter
 * owns no native resource, so it can be exercised directly.
 */
class AstraSmokeEffectTest {

  private static final float DT = 1f / 120f;

  private static Astra movingNorth() {
    Astra astra = new Astra(0f, 0f);
    astra.setVelocity(0f, 100f); // heading 0: forward +Y
    return astra;
  }

  @Test
  void emitsOnlyOnEngineThrustWithRealMotion() {
    DrivingActions throttle = new DrivingActions(1f, 0f, 0f, false);
    assertTrue(AstraSmokeEffect.isEmitting(throttle, 100f));
    assertFalse(AstraSmokeEffect.isEmitting(DrivingActions.neutral(), 100f),
        "released throttle stops emission");
    assertFalse(AstraSmokeEffect.isEmitting(throttle, 0f), "stopped car stops emission");
    assertFalse(AstraSmokeEffect.isEmitting(new DrivingActions(1f, 1f, 0f, false), 100f),
        "braking stops emission");
    assertFalse(AstraSmokeEffect.isEmitting(new DrivingActions(1f, 0f, 0f, true), 100f),
        "handbrake stops emission");
    assertFalse(AstraSmokeEffect.isEmitting(null, 100f));
  }

  @Test
  void tailPointSitsBehindTheHeading() {
    Astra astra = new Astra(10f, 20f);
    AstraSmokeEffect.Tail tail = new AstraSmokeEffect.Tail();

    astra.setHeadingDegrees(0f); // forward +Y
    AstraSmokeEffect.tailPoint(astra.snapshot(), 32f, tail);
    assertEquals(10f, tail.x(), 1e-4f);
    assertEquals(-12f, tail.y(), 1e-4f);

    astra.setHeadingDegrees(90f); // forward +X
    AstraSmokeEffect.tailPoint(astra.snapshot(), 32f, tail);
    assertEquals(-22f, tail.x(), 1e-4f);
    assertEquals(20f, tail.y(), 1e-4f);
  }

  @Test
  void updateEmitsBehindTheCarAndResetClears() {
    AstraSmokeEffect effect = new AstraSmokeEffect(AstraSpriteLayout.measured());
    Astra astra = movingNorth();

    effect.update(DT, true, astra.snapshot());
    assertEquals(1, effect.sampleCount());
    assertTrue(effect.isEmitting());
    assertEquals(0f, effect.sample(0).x(), 1e-4f);
    assertEquals(-32f, effect.sample(0).y(), 1e-4f, "behind the car at half visible length");

    effect.reset();
    assertEquals(0, effect.sampleCount());
    assertFalse(effect.isEmitting());
  }

  @Test
  void notEmittingAddsNothing() {
    AstraSmokeEffect effect = new AstraSmokeEffect(AstraSpriteLayout.measured());
    effect.update(DT, false, movingNorth().snapshot());
    assertEquals(0, effect.sampleCount());
    assertFalse(effect.isEmitting());
  }

  @Test
  void nullSnapshotClearsTheTrail() {
    AstraSmokeEffect effect = new AstraSmokeEffect(AstraSpriteLayout.measured());
    effect.update(DT, true, movingNorth().snapshot());
    assertEquals(1, effect.sampleCount());
    effect.update(DT, true, null);
    assertEquals(0, effect.sampleCount());
  }

  @Test
  void rejectsMissingLayoutOrArguments() {
    assertThrows(IllegalArgumentException.class, () -> new AstraSmokeEffect(null));
    assertThrows(IllegalArgumentException.class,
        () -> AstraSmokeEffect.tailPoint(null, 32f, new AstraSmokeEffect.Tail()));
  }
}
