package com.davidpe.overdriverally.domain.player;

import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Disposable;
import java.util.Objects;

/**
 * Loads and owns Astra's normal, brake-light and reverse-light three-frame transparent sprite
 * sheets.
 *
 * <p>All three atlases are validated and uploaded once when the owning screen is created. Draw reads
 * only cached {@link TextureRegion}s; no texture is created or loaded in {@code render()}. The
 * normal sheet is untouched by OVE-99/111; the braking and reverse sheets are deterministic
 * composites of the approved light regions over the exact original pixels. Switching among them
 * reuses the same {@link AstraSpriteLayout} pivot and scale.
 */
public final class AstraSpriteSheet implements Disposable {
  public static final String INTERNAL_PATH = "assets/images/vehicles/astra-sprite-sheet-v1.png";
  public static final String BRAKING_INTERNAL_PATH =
      "assets/images/vehicles/astra-sprite-sheet-braking-v1.png";
  public static final String REVERSE_INTERNAL_PATH =
      "assets/images/vehicles/astra-sprite-sheet-reverse-v1.png";
  public static final int CELL_WIDTH = 724;
  public static final int CELL_HEIGHT = 724;
  public static final int FRAME_COUNT = 3;

  /**
   * OVE-156 local lamp/halo rectangles in cell PNG pixels ({@code x0,y0,x1,y1} inclusive), the
   * same approved masks used to compose the braking/reverse sheets. The renderer pastes these
   * patches over an auxiliary suspension pose so lit lamps survive single-pose selection.
   */
  public static final int[][] LAMP_BOXES = {
      {215, 533, 318, 645},
      {402, 531, 510, 643},
      {318, 531, 406, 583},
  };

  private final Texture normalTexture;
  private final Texture brakingTexture;
  private final Texture reverseTexture;
  private final TextureRegion[] normalPoses;
  private final TextureRegion[] brakingPoses;
  private final TextureRegion[] reversePoses;
  private final TextureRegion[][] brakingLampPatches;
  private final TextureRegion[][] reverseLampPatches;
  private final AstraSpriteLayout layout;

  public AstraSpriteSheet() {
    Texture createdNormal = null;
    Texture createdBraking = null;
    Texture createdReverse = null;
    try {
      createdNormal = new Texture(INTERNAL_PATH);
      createdBraking = new Texture(BRAKING_INTERNAL_PATH);
      createdReverse = new Texture(REVERSE_INTERNAL_PATH);
      requireSheetSize(createdNormal, INTERNAL_PATH);
      requireSheetSize(createdBraking, BRAKING_INTERNAL_PATH);
      requireSheetSize(createdReverse, REVERSE_INTERNAL_PATH);
      this.normalPoses = split(createdNormal);
      this.brakingPoses = split(createdBraking);
      this.reversePoses = split(createdReverse);
      this.brakingLampPatches = lampPatches(this.brakingPoses);
      this.reverseLampPatches = lampPatches(this.reversePoses);
      this.normalTexture = createdNormal;
      this.brakingTexture = createdBraking;
      this.reverseTexture = createdReverse;
      // Offline-measured visible bounds; no per-frame pixel scan, no PNG resolution change.
      this.layout = AstraSpriteLayout.measured();
    } catch (RuntimeException | Error failure) {
      // Dispose every texture if upload or validation fails after any of them was created.
      disposeQuietly(createdNormal);
      disposeQuietly(createdBraking);
      disposeQuietly(createdReverse);
      throw failure;
    }
  }

  /** Normal (lights off) region for the pose. */
  public TextureRegion region(Astra.SteeringPose pose) {
    return region(pose, false);
  }

  /** Selects the normal or brake-light region for the pose; all sheets share one layout. */
  public TextureRegion region(Astra.SteeringPose pose, boolean brakingLights) {
    Objects.requireNonNull(pose, "pose");
    return (brakingLights ? brakingPoses : normalPoses)[pose.ordinal()];
  }

  /** OVE-111: explicit normal / braking / reverse light selection for the pose. */
  public TextureRegion region(Astra.SteeringPose pose, Astra.LightState lightState) {
    Objects.requireNonNull(pose, "pose");
    Objects.requireNonNull(lightState, "lightState");
    TextureRegion[] poses = switch (lightState) {
      case NORMAL -> normalPoses;
      case BRAKING -> brakingPoses;
      case REVERSE -> reversePoses;
    };
    return poses[pose.ordinal()];
  }

  /** Cached lamp patch for a pose/box of the braking or reverse sheet (no per-frame allocation). */
  public TextureRegion lampPatch(Astra.SteeringPose pose, Astra.LightState lightState, int boxIndex) {
    Objects.requireNonNull(pose, "pose");
    Objects.requireNonNull(lightState, "lightState");
    if (boxIndex < 0 || boxIndex >= LAMP_BOXES.length) {
      throw new IllegalArgumentException("lamp box index out of range");
    }
    TextureRegion[][] patches = switch (lightState) {
      case BRAKING -> brakingLampPatches;
      case REVERSE -> reverseLampPatches;
      case NORMAL -> throw new IllegalArgumentException("normal sheet has no lit lamp patches");
    };
    return patches[pose.ordinal()][boxIndex];
  }

  private static TextureRegion[][] lampPatches(TextureRegion[] poses) {
    TextureRegion[][] patches = new TextureRegion[FRAME_COUNT][LAMP_BOXES.length];
    for (int pose = 0; pose < FRAME_COUNT; pose++) {
      for (int box = 0; box < LAMP_BOXES.length; box++) {
        int[] b = LAMP_BOXES[box];
        patches[pose][box] = new TextureRegion(poses[pose], b[0], b[1], b[2] - b[0] + 1, b[3] - b[1] + 1);
      }
    }
    return patches;
  }

  /** Shared world-unit scale/pivot layout; PNG pixels stay separate from world units. */
  public AstraSpriteLayout layout() {
    return layout;
  }

  @Override
  public void dispose() {
    normalTexture.dispose();
    brakingTexture.dispose();
    reverseTexture.dispose();
  }

  private static TextureRegion[] split(Texture texture) {
    TextureRegion[][] cells = TextureRegion.split(texture, CELL_WIDTH, CELL_HEIGHT);
    TextureRegion[] poses = cells[0];
    if (poses == null || poses.length != FRAME_COUNT) {
      throw new IllegalStateException("Astra sprite sheet must contain three cells");
    }
    return poses;
  }

  private static void requireSheetSize(Texture texture, String path) {
    if (texture.getWidth() != CELL_WIDTH * FRAME_COUNT
        || texture.getHeight() != CELL_HEIGHT) {
      throw new IllegalStateException(
          "Astra sprite sheet " + path + " must be 2172x724 pixels");
    }
  }

  private static void disposeQuietly(Texture texture) {
    if (texture != null) {
      try {
        texture.dispose();
      } catch (RuntimeException | Error ignored) {
        // Preserve the original construction failure.
      }
    }
  }
}
