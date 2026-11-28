package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.graphics.Color;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;

/**
 * OVE-6 empty Hall of Fame.
 *
 * <p>No records are loaded, shown or invented: the list is always empty. Leaving Stage 1 creates no
 * race results. Pressing {@link GameInput#KEY_START} (Y) once asks the composition root to open
 * Stage 1. The OVE-7 attract loop is owned by the composition root; this screen has no timer.
 * The screen owns every LibGDX resource it creates and releases them in {@link #dispose()}.
 */
public final class HallOfFameScreen extends ScreenBase {

  public static final String TITLE = "Hall of Fame";
  public static final String PROMPT = "PRESS Y TO START";

  /** Explicit empty state; no fake records, no initials requested. */
  public static final String EMPTY_MESSAGE = "No records yet";

  private static final Color CLEAR_COLOR = new Color(0.08f, 0.09f, 0.12f, 1f);

  private final GameInput input;
  private final ScreenTransitionHandler transitions;

  public HallOfFameScreen(GameInput input, ScreenTransitionHandler transitions) {
    this.input = input;
    this.transitions = transitions;
  }

  @Override
  public void render(float delta) {
    if (input.justPressed(GameInput.KEY_START)) {
      transitions.onTransitionRequested(ScreenTransitionRequest.START_STAGE_ONE);
    }

    beginFrame(CLEAR_COLOR);
    drawCentered(titleFont, TITLE, WORLD_WIDTH / 2f, WORLD_HEIGHT * 0.62f, Color.WHITE);
    drawCentered(hintFont, PROMPT, WORLD_WIDTH / 2f, WORLD_HEIGHT * 0.30f, Color.WHITE);
    drawCentered(hintFont, EMPTY_MESSAGE, WORLD_WIDTH / 2f, WORLD_HEIGHT * 0.46f, Color.LIGHT_GRAY);
    endFrame();
  }
}
