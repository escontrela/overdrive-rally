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
  private final DuelPreviewArt previews = new DuelPreviewArt();

  public DuelSetupScreen(GameInput input, ScreenTransitionHandler transitions, DuelSetup setup) {
    this.input = Objects.requireNonNull(input);
    this.transitions = Objects.requireNonNull(transitions);
    this.setup = Objects.requireNonNull(setup);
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
    shapes.setColor(AMBER); shapes.rect(58, 529, 5, 46);
    for (DuelSetup.Row row : DuelSetup.Row.values()) {
      float y = rowY(row);
      shapes.setColor(row == setup.row() ? SELECTED : PANEL);
      shapes.rect(58, y, 684, rowHeight(row));
      if (row == setup.row()) {
        shapes.setColor(CYAN); shapes.rect(58, y, 4, rowHeight(row));
      }
    }
    DuelPreviewArt.drawCircuit(shapes, selected.circuit().definition(), 378f, rowY(DuelSetup.Row.CIRCUIT) + rowHeight(DuelSetup.Row.CIRCUIT) / 2f);
    shapes.end();
    batch.begin();
    duelLeft(true, "TRAINING ONE TO ONE", 78, 572, Color.WHITE);
    previews.drawCar(batch, selected.player(), 378f, rowY(DuelSetup.Row.PLAYER) + rowHeight(DuelSetup.Row.PLAYER)/2f);
    previews.drawCar(batch, selected.rival(), 378f, rowY(DuelSetup.Row.RIVAL) + rowHeight(DuelSetup.Row.RIVAL)/2f);
    String[] labels = {"PLAYER", "RIVAL", "CIRCUIT", "VALID LAPS", "START DUEL"};
    String[] values = {selected.player().label(), selected.rival().label(), selected.circuit().descriptor().displayName(),
        Integer.toString(selected.laps()), "ENTER  >"};
    for (DuelSetup.Row row : DuelSetup.Row.values()) {
      float y = rowY(row);
      Color ink = row == setup.row() ? CYAN : Color.WHITE;
      duelLeft(false, labels[row.ordinal()], 82, y + rowHeight(row)/2f + 9f, ink);
      String value = values[row.ordinal()];
      if (row == setup.row() && setup.canChange()) value = "<  " + value + "  >";
      duelRight(false, value, 718, y + rowHeight(row)/2f + 9f, ink);
    }
    duelCentered(false, "ENTER  CONFIRM     ESC  BACK", 400, 46, MUTED);
    endFrame();
    drawJoyConIndicator(input);
  }

  private static float rowY(DuelSetup.Row row) {
    return switch(row) {
      case PLAYER -> 432f; case RIVAL -> 340f; case CIRCUIT -> 248f;
      case LAPS -> 168f; case START -> 88f;
    };
  }
  private static float rowHeight(DuelSetup.Row row) {
    return row == DuelSetup.Row.LAPS || row == DuelSetup.Row.START ? 66f : 80f;
  }
  @Override protected void disposePanelExtra() { previews.dispose(); }
}
