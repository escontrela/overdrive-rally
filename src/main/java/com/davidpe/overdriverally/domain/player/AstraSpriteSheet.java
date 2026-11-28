package com.davidpe.overdriverally.domain.player;

import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Disposable;
import java.util.Objects;

/** Loads and owns Astra's three-frame transparent sprite sheet. */
public final class AstraSpriteSheet implements Disposable {
  public static final String INTERNAL_PATH = "assets/images/vehicles/astra-sprite-sheet-v1.png";
  public static final int CELL_WIDTH = 724;
  public static final int CELL_HEIGHT = 724;
  public static final int FRAME_COUNT = 3;

  private final Texture texture;
  private final TextureRegion[] poses;
  private final AstraSpriteLayout layout;

  public AstraSpriteSheet() {
    texture = new Texture(INTERNAL_PATH);
    if (texture.getWidth() != CELL_WIDTH * FRAME_COUNT || texture.getHeight() != CELL_HEIGHT) {
      texture.dispose();
      throw new IllegalStateException("Astra sprite sheet must be 2172x724 pixels");
    }
    TextureRegion[][] cells = TextureRegion.split(texture, CELL_WIDTH, CELL_HEIGHT);
    poses = cells[0];
    Objects.requireNonNull(poses);
    // Offline-measured visible bounds; no per-frame pixel scan, no PNG resolution change.
    layout = AstraSpriteLayout.measured();
  }

  public TextureRegion region(Astra.SteeringPose pose) {
    return poses[Objects.requireNonNull(pose, "pose").ordinal()];
  }

  /** Shared world-unit scale/pivot layout; PNG pixels stay separate from world units. */
  public AstraSpriteLayout layout() {
    return layout;
  }

  @Override
  public void dispose() {
    texture.dispose();
  }
}
