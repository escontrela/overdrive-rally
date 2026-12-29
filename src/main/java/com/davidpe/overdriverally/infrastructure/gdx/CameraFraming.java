package com.davidpe.overdriverally.infrastructure.gdx;

import com.badlogic.gdx.graphics.OrthographicCamera;

/**
 * OVE-12 pure presentation framing for a top-down, north-up world camera.
 *
 * <p>{@link #frame(float, float, float, float, CameraDistance)} is a <b>pure calculation</b>: it
 * reads no camera, mutates nothing, does not touch any world model, and never modifies the
 * spawn/car position. {@link #apply(float, float, float, float, OrthographicCamera, CameraDistance)}
 * separately writes the computed framing onto a camera; it still does not mutate the spawn inputs
 * or any model.
 *
 * <p><b>Framing rule</b> (FitViewport, virtual 800x600 in Stage 1; letterbox bars excluded):
 * <ul>
 *   <li>{@code zoom = distance.zoomFactor()} (1 / 1.125 / 1.25 / 1.375 / 1.5 / 2.5).</li>
 *   <li>{@code visibleWidth  = viewportWidth  * zoom}; {@code visibleHeight = viewportHeight * zoom}.</li>
 *   <li>{@code cameraX = spawnX + (HORIZONTAL_FRACTION - 0.5) * visibleWidth}; with
 *       {@link #HORIZONTAL_FRACTION}=0.5 this is {@code cameraX = spawnX}: the car sits at
 *       <b>50% horizontal</b>.</li>
 *   <li>{@code cameraY = spawnY + (0.5 - VERTICAL_FRACTION) * visibleHeight}; with
 *       {@link #VERTICAL_FRACTION}=0.35 this is {@code cameraY = spawnY + 0.15 * visibleHeight}:
 *       the car sits at <b>35% vertical</b> (LibGDX screen origin bottom-left, bars excluded).</li>
 * </ul>
 *
 * <p>For spawn {@code (450, -80)} and 800x600 the car is always at 50%/35% and
 * {@code cameraX = 450}; {@code cameraY = 10 / 21.25 / 32.5 / 43.75 / 55} for
 * Cercana / Media / Lejana / Ultra lejana / Extrema lejana.
 * North is up: {@code camera.up = (0,1,0)} and {@code camera.direction = (0,0,-1)}; there is no
 * yaw. Camera zoom never rescales any HUD; this helper only frames the world camera.
 */
public final class CameraFraming {

  /** Car horizontal screen fraction: 50%. */
  public static final float HORIZONTAL_FRACTION = 0.5f;

  /** Car vertical screen fraction: 35% (LibGDX origin bottom-left; excludes letterbox bars). */
  public static final float VERTICAL_FRACTION = 0.35f;

  /** North-up world camera Y component. */
  public static final float UP_X = 0f;
  public static final float UP_Y = 1f;
  public static final float UP_Z = 0f;

  /** Top-down direction (looking straight down); no yaw. */
  public static final float DIR_X = 0f;
  public static final float DIR_Y = 0f;
  public static final float DIR_Z = -1f;

  private CameraFraming() {}

  /** Immutable result of a pure framing calculation. */
  public record Framing(float cameraX, float cameraY, float zoom) {}

  /**
   * Pure framing for a spawn point. Does not read or mutate any camera or model; does not modify
   * {@code spawnX}/{@code spawnY}. {@code null} distance falls back to {@link CameraDistance#DEFAULT}.
   */
  public static Framing frame(
      float spawnX, float spawnY, float viewportWidth, float viewportHeight, CameraDistance distance) {
    float zoom = (distance != null ? distance : CameraDistance.DEFAULT).zoomFactor();
    float visibleWidth = viewportWidth * zoom;
    float visibleHeight = viewportHeight * zoom;
    float cameraX = spawnX + (HORIZONTAL_FRACTION - 0.5f) * visibleWidth;
    float cameraY = spawnY + (0.5f - VERTICAL_FRACTION) * visibleHeight;
    return new Framing(cameraX, cameraY, zoom);
  }

  /** Applies {@link #frame} using the camera's current viewport size (800x600 for Stage 1). */
  public static Framing apply(
      float spawnX, float spawnY, OrthographicCamera camera, CameraDistance distance) {
    return apply(spawnX, spawnY, camera.viewportWidth, camera.viewportHeight, camera, distance);
  }

  /**
   * Computes pure framing and writes it to {@code camera}; updates the camera. North up, top-down,
   * no yaw. Does not mutate the spawn inputs or any model; world zoom does not affect HUD.
   */
  public static Framing apply(
      float spawnX,
      float spawnY,
      float viewportWidth,
      float viewportHeight,
      OrthographicCamera camera,
      CameraDistance distance) {
    Framing framing = frame(spawnX, spawnY, viewportWidth, viewportHeight, distance);
    camera.zoom = framing.zoom();
    camera.position.set(framing.cameraX(), framing.cameraY(), camera.position.z);
    camera.up.set(UP_X, UP_Y, UP_Z);
    camera.direction.set(DIR_X, DIR_Y, DIR_Z);
    camera.update();
    return framing;
  }
}
