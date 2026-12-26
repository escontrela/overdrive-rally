package com.davidpe.overdriverally.domain.player;

import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Disposable;
import java.util.Objects;

/**
 * Loads and owns a car's normal, brake-light and reverse-light three-frame transparent sprite
 * sheets (OVE-172/175: Astra by default, Porsche 911 Carrera when {@link #PORSCHE} is passed).
 *
 * <p>All three atlases are validated and uploaded once when the owning screen is created. Draw reads
 * only cached {@link TextureRegion}s; no texture is created or loaded in {@code render()}. The
 * normal sheet is untouched by brake/reverse composition; the braking and reverse sheets are
 * deterministic composites of the approved light regions over the exact original pixels. Switching
 * among them reuses the same {@link AstraSpriteLayout} pivot and scale, and every body (Astra or
 * Porsche) shares the single simulation footprint.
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
   * OVE-156 local lamp/halo rectangles for Astra, in cell PNG pixels ({@code x0,y0,x1,y1}
   * inclusive), the same approved masks used to compose the braking/reverse sheets. The renderer
   * pastes these patches over an auxiliary suspension pose so lit lamps survive single-pose
   * selection. Kept as the default (Astra) boxes for existing callers/tests; other bodies carry
   * their own boxes in their {@link ArtSet} (see {@link #PORSCHE}).
   */
  public static final int[][] LAMP_BOXES = {
      {215, 533, 318, 645},
      {402, 531, 510, 643},
      {318, 531, 406, 583},
  };

  /** Complete driving-art set for one selectable body: six atlases, lamp boxes and layout. */
  public record ArtSet(String normalPath, String brakingPath, String reversePath,
      String rollLeftPath, String rollRightPath, String noseDivePath,
      int[][] lampBoxes, AstraSpriteLayout layout) {
    public ArtSet {
      Objects.requireNonNull(normalPath, "normalPath");
      Objects.requireNonNull(brakingPath, "brakingPath");
      Objects.requireNonNull(reversePath, "reversePath");
      Objects.requireNonNull(rollLeftPath, "rollLeftPath");
      Objects.requireNonNull(rollRightPath, "rollRightPath");
      Objects.requireNonNull(noseDivePath, "noseDivePath");
      Objects.requireNonNull(layout, "layout");
      if (lampBoxes == null || lampBoxes.length == 0) {
        throw new IllegalArgumentException("lamp boxes are required");
      }
      lampBoxes = copyBoxes(lampBoxes);
      for (int[] box : lampBoxes) {
        if (box == null || box.length != 4 || box[0] < 0 || box[1] < 0
            || box[2] < box[0] || box[3] < box[1] || box[2] >= CELL_WIDTH
            || box[3] >= CELL_HEIGHT) {
          throw new IllegalArgumentException("lamp box must be an inclusive cell rectangle");
        }
      }
    }

    private static int[][] copyBoxes(int[][] boxes) {
      int[][] copy = new int[boxes.length][];
      for (int i = 0; i < boxes.length; i++) {
        copy[i] = boxes[i] == null ? null : boxes[i].clone();
      }
      return copy;
    }
  }

  /** Astra base sets plus its three auxiliary suspension sets (the historical default). */
  public static final ArtSet ASTRA = new ArtSet(INTERNAL_PATH, BRAKING_INTERNAL_PATH,
      REVERSE_INTERNAL_PATH,
      "assets/images/vehicles/astra-suspension-roll-left-v1.png",
      "assets/images/vehicles/astra-suspension-roll-right-v1.png",
      "assets/images/vehicles/astra-suspension-nose-dive-v1.png",
      LAMP_BOXES, AstraSpriteLayout.measured());

  /**
   * OVE-175 Porsche 911 Carrera sets (ed7a62e). Lamp boxes are the published inclusive Porsche
   * rear-lamp rectangles; the braking/reverse atlases differ from the normal atlas only inside
   * them (verified by pixel tests).
   */
  public static final ArtSet PORSCHE = new ArtSet(
      "assets/images/vehicles/porsche-911-carrera-sprite-sheet-v1.png",
      "assets/images/vehicles/porsche-911-carrera-sprite-sheet-braking-v1.png",
      "assets/images/vehicles/porsche-911-carrera-sprite-sheet-reverse-v1.png",
      "assets/images/vehicles/porsche-911-carrera-sprite-sheet-roll-left-v1.png",
      "assets/images/vehicles/porsche-911-carrera-sprite-sheet-roll-right-v1.png",
      "assets/images/vehicles/porsche-911-carrera-sprite-sheet-nose-dive-v1.png",
      new int[][] {
          {245, 567, 287, 606},
          {436, 567, 478, 606},
      },
      AstraSpriteLayout.measuredPorsche());

  /**
   * Audi Q3 Sportback sets (OVE-172), generated deterministically from the single PO top
   * view by {@code scripts/PrepareAudiQ3Assets.java}: lamp boxes are the published inclusive
   * rear-lamp rectangles (measured red clusters plus halo margin); the braking/reverse
   * atlases differ from the normal atlas only inside them, and every set's LEFT/RIGHT cells
   * are pixel-identical to its STRAIGHT cell outside the front-wheel zones.
   */
  public static final ArtSet AUDI = new ArtSet(
      "assets/images/vehicles/audi-q3-sportback-sprite-sheet-v1.png",
      "assets/images/vehicles/audi-q3-sportback-sprite-sheet-braking-v1.png",
      "assets/images/vehicles/audi-q3-sportback-sprite-sheet-reverse-v1.png",
      "assets/images/vehicles/audi-q3-sportback-sprite-sheet-roll-left-v1.png",
      "assets/images/vehicles/audi-q3-sportback-sprite-sheet-roll-right-v1.png",
      "assets/images/vehicles/audi-q3-sportback-sprite-sheet-nose-dive-v1.png",
      new int[][] {
          {235, 570, 316, 647},
          {407, 569, 488, 647},
      },
      AstraSpriteLayout.measuredAudi());

  /**
   * MINI John Cooper Works sets (OVE-178), generated deterministically from the PO combined
   * sheet's top view by {@code scripts/PrepareMiniAssets.java}: lamp boxes are the published
   * inclusive rear-lamp rectangles (measured red clusters plus halo margin); the
   * braking/reverse atlases differ from the normal atlas only inside them, and every set's
   * LEFT/RIGHT cells are pixel-identical to its STRAIGHT cell outside the front-wheel zones.
   */
  public static final ArtSet MINI = new ArtSet(
      "assets/images/vehicles/mini-john-cooper-works-sprite-sheet-v1.png",
      "assets/images/vehicles/mini-john-cooper-works-sprite-sheet-braking-v1.png",
      "assets/images/vehicles/mini-john-cooper-works-sprite-sheet-reverse-v1.png",
      "assets/images/vehicles/mini-john-cooper-works-sprite-sheet-roll-left-v1.png",
      "assets/images/vehicles/mini-john-cooper-works-sprite-sheet-roll-right-v1.png",
      "assets/images/vehicles/mini-john-cooper-works-sprite-sheet-nose-dive-v1.png",
      new int[][] {
          {235, 591, 286, 645},
          {438, 591, 486, 645},
      },
      AstraSpriteLayout.measuredMini());

  /** OVE-199 rival-only Subaru Impreza GC8/22B art; deliberately absent from the Garage catalog. */
  public static final ArtSet SUBARU_IMPREZA_GC8_TRAINING_RIVAL = new ArtSet(
      "assets/images/vehicles/subaru-impreza-gc8-training-rival-normal-v1.png",
      "assets/images/vehicles/subaru-impreza-gc8-training-rival-braking-v1.png",
      "assets/images/vehicles/subaru-impreza-gc8-training-rival-reverse-v1.png",
      "assets/images/vehicles/subaru-impreza-gc8-training-rival-roll-left-v1.png",
      "assets/images/vehicles/subaru-impreza-gc8-training-rival-roll-right-v1.png",
      "assets/images/vehicles/subaru-impreza-gc8-training-rival-nose-dive-v1.png",
      new int[][] {{225, 565, 309, 631}, {414, 565, 498, 631}},
      AstraSpriteLayout.measuredSubaru());

  /** OVE-213 driver-only classic rally models, regenerated from docs/art/race-classics-source-v1.png. */
  public static final ArtSet LANCIA_DELTA = classic("lancia-delta-integrale",
      new int[][] {{211, 48, 512, 668}, {205, 48, 512, 668}, {211, 48, 516, 668}}, new int[][] {{231, 615, 275, 637}, {445, 615, 490, 637}});
  public static final ArtSet FORD_ESCORT = classic("ford-escort-rs-cosworth",
      new int[][] {{210, 48, 513, 668}, {206, 48, 513, 668}, {210, 48, 517, 668}}, new int[][] {{226, 605, 286, 632}, {438, 605, 498, 632}});
  public static final ArtSet PEUGEOT_205 = classic("peugeot-205-t16",
      new int[][] {{209, 48, 514, 668}, {209, 48, 515, 668}, {207, 48, 514, 668}}, new int[][] {{236, 618, 280, 640}, {444, 618, 490, 640}});
  public static final ArtSet TOYOTA_CELICA = classic("toyota-celica-gt-four",
      new int[][] {{211, 48, 512, 668}, {211, 48, 512, 668}, {210, 48, 512, 668}}, new int[][] {{232, 615, 310, 635}, {414, 615, 492, 635}});

  private static ArtSet classic(String id, int[][] bounds, int[][] lamps) {
    var poses = new java.util.EnumMap<Astra.SteeringPose, AstraSpriteLayout.VisibleBoundsPx>(Astra.SteeringPose.class);
    for (var pose : Astra.SteeringPose.values()) {
      int[] b = bounds[pose.ordinal()];
      poses.put(pose, new AstraSpriteLayout.VisibleBoundsPx(b[0], b[1], b[2], b[3]));
    }
    String prefix = "assets/images/vehicles/" + id + "-";
    return new ArtSet(prefix + "normal-v1.png", prefix + "braking-v1.png", prefix + "reverse-v1.png",
        prefix + "roll-left-v1.png", prefix + "roll-right-v1.png", prefix + "nose-dive-v1.png",
        lamps, new AstraSpriteLayout(CELL_WIDTH, CELL_HEIGHT, poses));
  }

  private final ArtSet art;
  private final Texture normalTexture;
  private final Texture brakingTexture;
  private final Texture reverseTexture;
  private final TextureRegion[] normalPoses;
  private final TextureRegion[] brakingPoses;
  private final TextureRegion[] reversePoses;
  private final TextureRegion[][] brakingLampPatches;
  private final TextureRegion[][] reverseLampPatches;
  private final int[][] lampBoxes;
  private final AstraSpriteLayout layout;

  /** Astra sheet (historical default). */
  public AstraSpriteSheet() {
    this(ASTRA);
  }

  /** Loads the three base atlases of {@code art} once and validates the 2172x724 contract. */
  public AstraSpriteSheet(ArtSet art) {
    this.art = Objects.requireNonNull(art, "art");
    Texture createdNormal = null;
    Texture createdBraking = null;
    Texture createdReverse = null;
    try {
      createdNormal = new Texture(art.normalPath());
      createdBraking = new Texture(art.brakingPath());
      createdReverse = new Texture(art.reversePath());
      requireSheetSize(createdNormal, art.normalPath());
      requireSheetSize(createdBraking, art.brakingPath());
      requireSheetSize(createdReverse, art.reversePath());
      this.normalPoses = split(createdNormal);
      this.brakingPoses = split(createdBraking);
      this.reversePoses = split(createdReverse);
      this.lampBoxes = art.lampBoxes();
      this.brakingLampPatches = lampPatches(this.brakingPoses);
      this.reverseLampPatches = lampPatches(this.reversePoses);
      this.normalTexture = createdNormal;
      this.brakingTexture = createdBraking;
      this.reverseTexture = createdReverse;
      // Offline-measured visible bounds for this body; no per-frame pixel scan.
      this.layout = art.layout();
    } catch (RuntimeException | Error failure) {
      // Dispose every texture if upload or validation fails after any of them was created.
      disposeQuietly(createdNormal);
      disposeQuietly(createdBraking);
      disposeQuietly(createdReverse);
      throw failure;
    }
  }

  /** The art set this sheet was loaded from. */
  public ArtSet art() {
    return art;
  }

  /** Inclusive lamp rectangles (cell PNG pixels) of this body, used to compose lit lamps. */
  public int[][] lampBoxes() {
    return lampBoxes;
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
    if (boxIndex < 0 || boxIndex >= lampBoxes.length) {
      throw new IllegalArgumentException("lamp box index out of range");
    }
    TextureRegion[][] patches = switch (lightState) {
      case BRAKING -> brakingLampPatches;
      case REVERSE -> reverseLampPatches;
      case NORMAL -> throw new IllegalArgumentException("normal sheet has no lit lamp patches");
    };
    return patches[pose.ordinal()][boxIndex];
  }

  private TextureRegion[][] lampPatches(TextureRegion[] poses) {
    TextureRegion[][] patches = new TextureRegion[FRAME_COUNT][lampBoxes.length];
    for (int pose = 0; pose < FRAME_COUNT; pose++) {
      for (int box = 0; box < lampBoxes.length; box++) {
        int[] b = lampBoxes[box];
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
      throw new IllegalStateException("Sprite sheet must contain three cells");
    }
    return poses;
  }

  private static void requireSheetSize(Texture texture, String path) {
    if (texture.getWidth() != CELL_WIDTH * FRAME_COUNT
        || texture.getHeight() != CELL_HEIGHT) {
      throw new IllegalStateException(
          "Sprite sheet " + path + " must be 2172x724 pixels");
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
