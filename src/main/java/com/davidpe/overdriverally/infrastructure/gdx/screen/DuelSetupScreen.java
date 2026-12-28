package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.davidpe.overdriverally.application.race.DuelSetup;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import java.util.Objects;

/** Intermediate setup; all choices live in DuelSetup, not in the LibGDX screen. */
public final class DuelSetupScreen extends DuelPanelScreen {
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
        transitions.onTransitionRequested(ScreenTransitionRequest.OPEN_DUEL_BRIEFING);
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
    drawTimeIcon(selected.timeOfDay(), 378f, rowY(DuelSetup.Row.TIME_OF_DAY) + rowHeight(DuelSetup.Row.TIME_OF_DAY)/2f,
        setup.row() == DuelSetup.Row.TIME_OF_DAY);
    shapes.end();
    batch.begin();
    duelLeft(true, "TRAINING ONE TO ONE", 78, 572, Color.WHITE);
    previews.drawCar(batch, selected.player(), 378f, rowY(DuelSetup.Row.PLAYER) + rowHeight(DuelSetup.Row.PLAYER)/2f);
    previews.drawCar(batch, selected.rival(), 378f, rowY(DuelSetup.Row.RIVAL) + rowHeight(DuelSetup.Row.RIVAL)/2f);
    String[] labels = {"PLAYER", "RIVAL", "CIRCUIT", "VALID LAPS", "TIME OF DAY", "BRIEFING"};
    String[] values = {selected.player().label(), selected.rival().label(), selected.circuit().descriptor().displayName(),
        Integer.toString(selected.laps()), selected.timeOfDay().name(), "ENTER  >"};
    for (DuelSetup.Row row : DuelSetup.Row.values()) {
      float y = rowY(row);
      Color ink = row == setup.row() ? CYAN : Color.WHITE;
      duelLeft(false, labels[row.ordinal()], 82, y + rowHeight(row)/2f + 9f, ink);
      String value = values[row.ordinal()];
      if (row == DuelSetup.Row.RIVAL) {
        duelRight(false, selected.rivalDriver().name(), 718, y + rowHeight(row)/2f + 25f, ink);
      }
      if (row == setup.row() && setup.canChange()) value = "<  " + value + "  >";
      if (row == DuelSetup.Row.RIVAL) duelSmallRight(value, 718, y + rowHeight(row)/2f, ink);
      else duelRight(false, value, 718, y + rowHeight(row)/2f + 9f, ink);
    }
    duelCentered(false, "ENTER  CONFIRM     ESC  BACK", 400, 31, MUTED);
    endFrame();
    drawJoyConIndicator(input);
  }

  private static float rowY(DuelSetup.Row row) {
    return switch(row) {
      case PLAYER -> 440f; case RIVAL -> 352f; case CIRCUIT -> 264f;
      case LAPS -> 196f; case TIME_OF_DAY -> 128f; case START -> 60f;
    };
  }
  private static float rowHeight(DuelSetup.Row row) {
    return row == DuelSetup.Row.PLAYER || row == DuelSetup.Row.RIVAL || row == DuelSetup.Row.CIRCUIT ? 78f : 57f;
  }
  @Override protected void disposePanelExtra() { previews.dispose(); }
}
