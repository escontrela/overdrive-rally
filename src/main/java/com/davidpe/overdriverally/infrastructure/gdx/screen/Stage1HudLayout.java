package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.davidpe.overdriverally.infrastructure.gdx.VirtualScreenSize;

/**
 * OVE-29: fixed HUD anchors in the 800x600 virtual space, distributed between the top and bottom
 * margins so no block is stacked over the playable centre.
 *
 * <p>The anchors are pure constants: no GL, no window size and no world-camera zoom are involved.
 * {@code ScreenBase} maps this virtual space with a {@code FitViewport}, so the same coordinates are
 * used at 4:3 and at 16:9 (letterboxed), and resizing never moves the text inside the usable area.
 * Left blocks start at {@link #LEFT_X}; right blocks end at {@link #RIGHT_X}. The middle of the
 * screen (around x=400, y=300) is intentionally left free for the car and the track.
 */
final class Stage1HudLayout {

  /** Horizontal alignment of a block relative to its anchor. */
  enum Align {
    LEFT,
    RIGHT
  }

  /** One HUD block: anchor x, baseline y and which side of the anchor the text grows from. */
  record Anchor(float x, float baselineY, Align align) {
    Anchor {
      if (!Float.isFinite(x) || !Float.isFinite(baselineY)) {
        throw new IllegalArgumentException("HUD anchor must be finite");
      }
      if (align == null) {
        throw new IllegalArgumentException("HUD alignment is required");
      }
    }
  }

  /** Margin from the left/right virtual edges. */
  static final float MARGIN_X = 20f;

  /** First top line; the title font is large, so the baseline stays a little below the edge. */
  static final float TOP_BASELINE = VirtualScreenSize.HEIGHT - 36f;

  /** Second top line, shared by the camera indicator and the gas/brake controls. */
  static final float TOP_LINE_2 = TOP_BASELINE - 26f;

  /** Third top line, only the steering/handbrake controls. */
  static final float TOP_LINE_3 = TOP_LINE_2 - 22f;

  /** Bottom-left speed readout, large enough to read while driving. */
  static final float BOTTOM_SPEED_BASELINE = 92f;

  /** Motor readout shares the bottom-left margin with speed, below it. */
  static final float BOTTOM_ENGINE_BASELINE = 58f;

  /** Compact RPM meter stays in the lower margin, clear of the car and exit prompt. */
  static final float ENGINE_METER_X = MARGIN_X;
  static final float ENGINE_METER_Y = 20f;
  static final float ENGINE_METER_WIDTH = 250f;
  static final float ENGINE_METER_HEIGHT = 6f;

  /** Bottom-right exit prompt, on the lower edge. */
  static final float BOTTOM_PROMPT_BASELINE = 32f;

  static final float LEFT_X = MARGIN_X;
  static final float RIGHT_X = VirtualScreenSize.WIDTH - MARGIN_X;

  static final Anchor TITLE = new Anchor(LEFT_X, TOP_BASELINE, Align.LEFT);
  static final Anchor CAMERA = new Anchor(LEFT_X, TOP_LINE_2, Align.LEFT);
  static final Anchor ZOOM = new Anchor(RIGHT_X, TOP_BASELINE, Align.RIGHT);
  static final Anchor CONTROLS_GAS = new Anchor(RIGHT_X, TOP_LINE_2, Align.RIGHT);
  static final Anchor CONTROLS_STEER = new Anchor(RIGHT_X, TOP_LINE_3, Align.RIGHT);
  static final Anchor SPEED = new Anchor(LEFT_X, BOTTOM_SPEED_BASELINE, Align.LEFT);
  static final Anchor ENGINE = new Anchor(LEFT_X, BOTTOM_ENGINE_BASELINE, Align.LEFT);
  static final Anchor PROMPT = new Anchor(RIGHT_X, BOTTOM_PROMPT_BASELINE, Align.RIGHT);

  private Stage1HudLayout() {}
}
