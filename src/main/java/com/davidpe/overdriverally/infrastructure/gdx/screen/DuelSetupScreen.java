package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.davidpe.overdriverally.application.race.DuelSetup;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import java.util.Objects;

/** Intermediate setup; all choices live in DuelSetup, not in the LibGDX screen. */
public final class DuelSetupScreen extends DuelPanelScreen {
  private static final Color SELECTED = Color.valueOf("254052");
  private final GameInput input;
  private final ScreenTransitionHandler transitions;
  private final DuelSetup setup;
  private final String player;

  public DuelSetupScreen(GameInput input, ScreenTransitionHandler transitions, DuelSetup setup, String player) {
    this.input = Objects.requireNonNull(input);
    this.transitions = Objects.requireNonNull(transitions);
    this.setup = Objects.requireNonNull(setup);
    this.player = Objects.requireNonNull(player);
  }

  @Override public void render(float delta) {
    if (input.justPressed(GameInput.KEY_EXIT)) {
      transitions.onTransitionRequested(ScreenTransitionRequest.EXIT_DUEL);
      return;
    }
    if (input.justPressed(GameInput.KEY_UP)) setup.move(-1);
    else if (input.justPressed(GameInput.KEY_DOWN)) setup.move(1);
    else if (input.justPressed(GameInput.KEY_LEFT)) setup.change(-1);
    else if (input.justPressed(GameInput.KEY_RIGHT)) setup.change(1);
    else if (input.justPressed(GameInput.KEY_CONFIRM)) {
      if (setup.row() == DuelSetup.Row.START) {
        transitions.onTransitionRequested(ScreenTransitionRequest.START_DUEL);
        return;
      }
      setup.move(1);
    }

    var selected = setup.selection();
    beginFrame(BG);
    endFrame();
    shapes.setProjectionMatrix(camera.combined);
    shapes.begin(ShapeRenderer.ShapeType.Filled);
    shapes.setColor(AMBER); shapes.rect(58, 510, 5, 65);
    for (DuelSetup.Row row : DuelSetup.Row.values()) {
      float y = 425 - row.ordinal() * 88;
      shapes.setColor(row == setup.row() ? SELECTED : PANEL);
      shapes.rect(58, y, 684, 73);
      if (row == setup.row()) {
        shapes.setColor(CYAN); shapes.rect(58, y, 4, 73);
      }
    }
    shapes.end();
    batch.begin();
    duelLeft(true, "TRAINING ONE TO ONE", 78, 570, Color.WHITE);
    duelLeft(false, "PLAYER  /  " + player, 78, 526, MUTED);
    String[] labels = {"RIVAL", "CIRCUIT", "VALID LAPS", "START DUEL"};
    String[] values = {selected.rival().label(), selected.circuit().descriptor().displayName(),
        Integer.toString(selected.laps()), "ENTER  >"};
    for (DuelSetup.Row row : DuelSetup.Row.values()) {
      float y = 425 - row.ordinal() * 88;
      Color ink = row == setup.row() ? CYAN : Color.WHITE;
      duelLeft(false, labels[row.ordinal()], 82, y + 44, ink);
      String value = values[row.ordinal()];
      if (row == setup.row() && setup.canChange()) value = "<  " + value + "  >";
      duelRight(false, value, 718, y + 44, ink);
    }
    duelCentered(false, "UP / DOWN  SELECT      LEFT / RIGHT  CHANGE", 400, 99, MUTED);
    duelCentered(false, "ENTER  CONFIRM     ESC  BACK", 400, 66, MUTED);
    endFrame();
    drawJoyConIndicator(input);
  }

}
