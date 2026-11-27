package com.davidpe.overdriverally.domain.player;

import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;

/** Player rally car state and sprite presentation. The car always faces up-screen. */
public final class Astra {
  public enum SteeringPose { STRAIGHT, LEFT, RIGHT }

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

  /** Draws the selected pose centered on Astra's world position. */
  public void draw(SpriteBatch batch, AstraSpriteSheet sprites) {
    TextureRegion region = sprites.region(steeringPose);
    float width = AstraSpriteSheet.CELL_WIDTH;
    float height = AstraSpriteSheet.CELL_HEIGHT;
    batch.draw(region, x - width / 2f, y - height / 2f, width, height);
  }
}
