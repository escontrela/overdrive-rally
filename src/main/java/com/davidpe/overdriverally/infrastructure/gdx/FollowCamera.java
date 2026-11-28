package com.davidpe.overdriverally.infrastructure.gdx;

import com.badlogic.gdx.graphics.OrthographicCamera;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.AstraSpriteLayout;

/**
 * OVE-22 adapter that applies the {@link FollowCameraState} to a LibGDX {@link OrthographicCamera}.
 * North up, top-down, no yaw. Position comes from the shared snapshot state; the zoom is left to the
 * caller ({@link CameraDistance}) and is only read here to size the visible area. Never mutates the
 * snapshot or the world.
 */
public final class FollowCamera {

  private final OrthographicCamera camera;
  private final FollowCameraState state;

  public FollowCamera(OrthographicCamera camera, float spawnX, float spawnY, float spriteHalfExtent) {
    this.camera = camera;
    this.state = new FollowCameraState(spawnX, spawnY,
        camera.viewportHeight * camera.zoom, spriteHalfExtent);
    apply();
  }

  public OrthographicCamera camera() { return camera; }
  public FollowCameraState state() { return state; }

  /** Advances the state for one frame using the shared snapshot and applies it to the camera. */
  public void update(Astra.Snapshot snapshot, float deltaSeconds) {
    float visibleWidth = camera.viewportWidth * camera.zoom;
    float visibleHeight = camera.viewportHeight * camera.zoom;
    state.update(snapshot, deltaSeconds, visibleWidth, visibleHeight);
    apply();
  }

  /** Re-frames directly at the given point (reset to spawn); preserves the current zoom. */
  public void reset(float px, float py) {
    state.reset(px, py, camera.viewportHeight * camera.zoom);
    apply();
  }

  /** Re-applies the current state (call after a resize or a zoom change). */
  public void apply() {
    camera.position.set(state.x(), state.y(), 0f);
    camera.up.set(CameraFraming.UP_X, CameraFraming.UP_Y, CameraFraming.UP_Z);
    camera.direction.set(CameraFraming.DIR_X, CameraFraming.DIR_Y, CameraFraming.DIR_Z);
    camera.update();
  }

  /** Half-extent of the full (rotated) sprite cell, used by the safe-zone correction. */
  public static float spriteHalfExtent(AstraSpriteLayout layout) {
    return (float) Math.hypot(layout.drawnCellWidthWorld(), layout.drawnCellHeightWorld()) / 2f;
  }
}
