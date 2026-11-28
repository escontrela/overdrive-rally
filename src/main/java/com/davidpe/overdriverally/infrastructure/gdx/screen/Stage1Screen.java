package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.graphics.Color;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;

/**
 * OVE-6 empty placeholder for Stage 1.
 *
 * <p>No track, no car, no race logic. Pressing {@link GameInput#KEY_EXIT} (Esc) once asks the
 * composition root to leave Stage 1. Leaving creates no race results and no records; nothing is
 * written anywhere. The screen owns every LibGDX resource it creates and releases them in
 * {@link #dispose()}.
 */
public final class Stage1Screen extends ScreenBase {

  public static final String TITLE = "Stage 1";
  public static final String PROMPT = "ESC TO EXIT";

  private static final Color CLEAR_COLOR = new Color(0.09f, 0.10f, 0.13f, 1f);

  private final GameInput input;
  private final ScreenTransitionHandler transitions;

  public Stage1Screen(GameInput input, ScreenTransitionHandler transitions) {
    this.input = input;
    this.transitions = transitions;
  }

  @Override
  public void render(float delta) {
    if (input.justPressed(GameInput.KEY_EXIT)) {
      transitions.onTransitionRequested(ScreenTransitionRequest.EXIT_STAGE_ONE);
    }

    beginFrame(CLEAR_COLOR);
    drawCentered(titleFont, TITLE, WORLD_WIDTH / 2f, WORLD_HEIGHT * 0.62f, Color.WHITE);
    drawCentered(hintFont, PROMPT, WORLD_WIDTH / 2f, WORLD_HEIGHT * 0.38f, Color.WHITE);
    endFrame();
  }
}
