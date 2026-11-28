package com.davidpe.overdriverally.domain.player;

import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import java.util.Objects;

/**
 * Player rally car state and sprite presentation.
 *
 * <p>Astra's model position is the visible center of the car, not the center of transparent
 * sprite margins. The car faces up-screen (north, +Y) with no art inversion; pose
 * ({@link SteeringPose}) does not move the anchor. Drawing uses one shared uniform scale and one
 * shared pivot for all poses (see {@link AstraSpriteLayout}); world units are separate from PNG
 * pixels. {@link #draw(SpriteBatch, AstraSpriteSheet, float)} may rotate around that same pivot;
 * it creates no steering/turning system. STRAIGHT is the initial pose.
 */
public final class Astra {
  public enum SteeringPose { STRAIGHT, LEFT, RIGHT }

  /** Straight orientation in degrees; no inversion. Rotation, if any, is around the shared pivot. */
  public static final float ORIENTATION_UP_SCREEN_DEGREES = AstraSpriteLayout.ORIENTATION_UP_SCREEN_DEGREES;

  private float x;
  private float y;
  private SteeringPose steeringPose = SteeringPose.STRAIGHT;

  public Astra(float x, float y) {
    setPosition(x, y);
  }

  public float x() { return x; }
  public float y() { return y; }
  public SteeringPose steeringPose() { return steeringPose; }

  public void setPosition(float x, float y) {
    if (!Float.isFinite(x) || !Float.isFinite(y)) {
      throw new IllegalArgumentException("Astra position must be finite");
    }
    this.x = x;
    this.y = y;
  }

  public void steerLeft() { steeringPose = SteeringPose.LEFT; }
  public void steerRight() { steeringPose = SteeringPose.RIGHT; }
  public void straightenWheels() { steeringPose = SteeringPose.STRAIGHT; }

  /** Draws the selected pose anchored so the visible center sits on Astra's world position. */
  public void draw(SpriteBatch batch, AstraSpriteSheet sprites) {
    draw(batch, sprites, ORIENTATION_UP_SCREEN_DEGREES);
  }

  /**
   * Draws the selected pose anchored on Astra's world position, rotated by {@code
   * orientationDegrees} around the same shared pivot. Full cell is drawn unflipped; no texture is
   * loaded here.
   */
  public void draw(SpriteBatch batch, AstraSpriteSheet sprites, float orientationDegrees) {
    Objects.requireNonNull(batch, "batch");
    Objects.requireNonNull(sprites, "sprites");
    if (!Float.isFinite(orientationDegrees)) {
      throw new IllegalArgumentException("orientationDegrees must be finite");
    }
    TextureRegion region = sprites.region(steeringPose);
    AstraSpriteLayout layout = sprites.layout();
    float width = layout.drawnCellWidthWorld();
    float height = layout.drawnCellHeightWorld();
    float originX = x + layout.originOffsetXWorld();
    float originY = y + layout.originOffsetYWorld();
    batch.draw(region, originX, originY,
        layout.pivotWorldX(), layout.pivotWorldY(),
        width, height, 1f, 1f, orientationDegrees);
  }
}
