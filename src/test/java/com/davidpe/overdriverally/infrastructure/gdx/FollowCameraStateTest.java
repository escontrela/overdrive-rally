package com.davidpe.overdriverally.infrastructure.gdx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.utils.GdxNativesLoader;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.AstraSpriteLayout;
import com.davidpe.overdriverally.domain.player.Heading;
import org.junit.jupiter.api.Test;

/** OVE-22: pure north-fixed follow camera state + OrthographicCamera adapter, no GL rendering. */
class FollowCameraStateTest {

  private static final float SPRITE = 52.76f; // full rotated cell half-extent

  private static Astra.Snapshot snap(float x, float y, float headingDegrees, float vx, float vy) {
    return new Astra.Snapshot(x, y, new Heading(headingDegrees), vx, vy, 0f, 0f,
        Astra.SteeringPose.STRAIGHT);
  }

  private static void settle(FollowCameraState state, Astra.Snapshot snap, float w, float h) {
    for (int i = 0; i < 200; i++) {
      state.update(snap, 0.05f, w, h);
    }
  }

  @Test
  void initialFramingPutsCarAtFiftyThirtyFive() {
    FollowCameraState state = new FollowCameraState(450f, -80f, 600f, SPRITE);
    assertEquals(450f, state.x(), 0f); // 50% horizontal -> no x offset
    assertEquals(-80f + 0.15f * 600f, state.y(), 1e-3f); // 35% vertical -> +0.15 * height
  }

  @Test
  void anticipationFollowsVelocityCardinalDirections() {
    // velocity * 0.20s, no clamp (maxAhead 130 > 20)
    float[][] cases = {
        {0f, 100f, 0f, 20f},     // north
        {100f, 0f, 20f, 0f},     // east
        {0f, -100f, 0f, -20f},   // south
        {-100f, 0f, -20f, 0f},   // west
    };
    for (float[] c : cases) {
      FollowCameraState state = new FollowCameraState(0f, 0f, 600f, SPRITE);
      settle(state, snap(0f, 0f, 0f, c[0], c[1]), 800f, 600f);
      assertEquals(c[2], state.aheadX(), 0.05f, "aheadX vx=" + c[0] + " vy=" + c[1]);
      assertEquals(c[3], state.aheadY(), 0.05f, "aheadY vx=" + c[0] + " vy=" + c[1]);
    }
  }

  @Test
  void anticipationFollowsDriftNotNose() {
    FollowCameraState state = new FollowCameraState(0f, 0f, 600f, SPRITE);
    // nose north (heading 0) but velocity south -> anticipation must look south
    settle(state, snap(0f, 0f, 0f, 0f, -100f), 800f, 600f);
    assertEquals(0f, state.aheadX(), 0.05f);
    assertEquals(-20f, state.aheadY(), 0.05f);
  }

  @Test
  void anticipationMagnitudeIsLimited() {
    FollowCameraState state = new FollowCameraState(0f, 0f, 600f, SPRITE);
    settle(state, snap(0f, 0f, 0f, 10000f, 10000f), 800f, 600f);
    float mag = (float) Math.hypot(state.aheadX(), state.aheadY());
    assertEquals(130f, mag, 0.5f); // capped at 130 (0.25*600 = 150 > 130)
  }

  @Test
  void anticipationLimitTracksVisibleDimensions() {
    assertEquals(130f, FollowCameraState.maxAnticipation(800f, 600f), 1e-3f);   // Cercana 4:3
    assertEquals(130f, FollowCameraState.maxAnticipation(900f, 675f), 1e-3f);   // Media 1.125
    assertEquals(130f, FollowCameraState.maxAnticipation(1000f, 750f), 1e-3f);  // Lejana 1.25
    assertEquals(112.5f, FollowCameraState.maxAnticipation(800f, 450f), 1e-3f); // 16:9, min side 450
    assertEquals(130f, FollowCameraState.maxAnticipation(1024f, 768f), 1e-3f);  // 4:3, min side 768 -> 150 -> 130
  }

  @Test
  void cameraConvergesNearCarWhenStoppedWithoutNorthOffset() {
    FollowCameraState state = new FollowCameraState(0f, 0f, 600f, SPRITE);
    settle(state, snap(0f, 100f, 0f, 0f, 100f), 800f, 600f); // driving north
    assertEquals(0f, state.initialWeight(), 1e-2f); // initial offset faded
    assertEquals(20f, state.aheadY(), 0.5f);        // anticipation north

    settle(state, snap(0f, 100f, 0f, 0f, 0f), 800f, 600f); // stopped
    assertEquals(0f, state.aheadY(), 0.5f);                 // anticipation gone
    assertEquals(100f, state.y(), 0.5f);                    // camera near car (no +0.15*h offset)
    assertEquals(0f, state.x(), 0.5f);
  }

  @Test
  void safeZoneCorrectionKeepsSpriteVisibleAfterLargeJump() {
    FollowCameraState state = new FollowCameraState(0f, 0f, 600f, SPRITE);
    state.update(snap(1000f, 0f, 0f, 0f, 0f), 1f / 60f, 800f, 600f);
    float safeHalf = 0.35f * 800f - SPRITE; // 280 - 52.76 = 227.24
    assertEquals(1000f - safeHalf, state.x(), 0.1f); // car clamped to the safe-zone edge
  }

  @Test
  void resetReframesAtSpawn() {
    FollowCameraState state = new FollowCameraState(450f, -80f, 600f, SPRITE);
    settle(state, snap(0f, 500f, 0f, 0f, 100f), 800f, 600f); // drive away
    state.reset(450f, -80f, 600f);
    assertEquals(450f, state.x(), 1e-3f);
    assertEquals(-80f + 0.15f * 600f, state.y(), 1e-3f);
    assertEquals(0f, state.aheadX(), 0f);
    assertEquals(0f, state.aheadY(), 0f);
    assertEquals(1f, state.initialWeight(), 0f);
  }

  @Test
  void invalidDtDoesNotAdvance() {
    FollowCameraState state = new FollowCameraState(0f, 0f, 600f, SPRITE);
    float x0 = state.x(), y0 = state.y();
    state.update(snap(100f, 100f, 0f, 100f, 100f), 0f, 800f, 600f);
    state.update(snap(100f, 100f, 0f, 100f, 100f), -1f, 800f, 600f);
    state.update(snap(100f, 100f, 0f, 100f, 100f), Float.NaN, 800f, 600f);
    assertEquals(x0, state.x(), 0f);
    assertEquals(y0, state.y(), 0f);
  }

  @Test
  void adapterAppliesPositionNorthUp() {
    GdxNativesLoader.load(); // This test must not depend on execution order.
    OrthographicCamera camera = new OrthographicCamera(800f, 600f);
    camera.zoom = CameraDistance.CERCANA.zoomFactor();
    FollowCamera follow = new FollowCamera(camera, 450f, -80f, SPRITE);
    follow.update(snap(450f, -80f, 0f, 0f, 0f), 0.1f);
    assertEquals(450f, camera.position.x, 1e-2f);
    assertEquals(-80f + 0.15f * 600f, camera.position.y, 1e-2f);
    assertEquals(0f, camera.up.x, 1e-6f);
    assertEquals(1f, camera.up.y, 1e-6f);
  }

  @Test
  void spriteHalfExtentUsesFullRotatedCell() {
    float extent = FollowCamera.spriteHalfExtent(AstraSpriteLayout.measured());
    // full cell ~74.6 world units square -> half diagonal ~52.7
    assertTrue(extent > 50f && extent < 55f, "extent=" + extent);
  }
}
