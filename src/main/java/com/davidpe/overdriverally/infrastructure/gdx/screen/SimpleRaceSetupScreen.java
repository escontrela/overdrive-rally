package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.davidpe.overdriverally.application.race.SimpleRaceSetup;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;

/** Presentation of a catalog-backed race selection. */
public final class SimpleRaceSetupScreen extends DuelPanelScreen {
  private final GameInput input;
  private final ScreenTransitionHandler transitions;
  private final SimpleRaceSetup setup;
  private final DuelPreviewArt previews = new DuelPreviewArt();
  public SimpleRaceSetupScreen(GameInput input, ScreenTransitionHandler transitions, SimpleRaceSetup setup) {
    this.input = input; this.transitions = transitions; this.setup = setup;
  }
  @Override public void render(float delta) {
    if (input.justPressed(GameInput.KEY_EXIT)) {
      transitions.onTransitionRequested(ScreenTransitionRequest.EXIT_SIMPLE_RACE); return;
    }
    if (input.justPressed(GameInput.KEY_UP)) setup.move(-1);
    else if (input.justPressed(GameInput.KEY_DOWN)) setup.move(1);
    else if (input.justPressed(GameInput.KEY_LEFT)) setup.change(-1);
    else if (input.justPressed(GameInput.KEY_RIGHT)) setup.change(1);
    else if (input.justPressed(GameInput.KEY_CONFIRM)) {
      if (setup.row() == SimpleRaceSetup.Row.START) {
        transitions.onTransitionRequested(ScreenTransitionRequest.START_QUALIFYING); return;
      }
      setup.move(1);
    }
    var selected = setup.selection();
    beginFrame(BG); endFrame();
    shapes.setProjectionMatrix(camera.combined);
    shapes.begin(ShapeRenderer.ShapeType.Filled);
    shapes.setColor(AMBER); shapes.rect(58, 529, 5, 46);
    for (var row : SimpleRaceSetup.Row.values()) {
      shapes.setColor(row == setup.row() ? SELECTED : PANEL);
      shapes.rect(58, rowY(row), 684, 64);
      if (row == setup.row()) { shapes.setColor(CYAN); shapes.rect(58, rowY(row), 4, 64); }
    }
    DuelPreviewArt.drawCircuit(shapes, selected.circuit().definition(), 375, rowY(SimpleRaceSetup.Row.CIRCUIT)+32);
    drawTimeIcon(selected.timeOfDay(), 375f, rowY(SimpleRaceSetup.Row.TIME_OF_DAY)+32,
        setup.row() == SimpleRaceSetup.Row.TIME_OF_DAY);
    shapes.end();
    batch.begin();
    duelLeft(true, "SIMPLE RACE", 78, 572, Color.WHITE);
    previews.drawCar(batch, selected.player(), 375, rowY(SimpleRaceSetup.Row.CAR)+32, 90);
    String[] labels = {"PLAYER", "CIRCUIT", "TIME OF DAY", "RACE LAPS", "QUALIFYING"};
    String[] values = {selected.player().label(), selected.circuit().descriptor().displayName(),
        selected.timeOfDay().name(), Integer.toString(selected.laps()), "ENTER  >"};
    for (var row : SimpleRaceSetup.Row.values()) {
      Color color = row == setup.row() ? CYAN : Color.WHITE;
      duelLeft(false, labels[row.ordinal()], 82, rowY(row)+40, color);
      String value = values[row.ordinal()];
      if (row == setup.row() && setup.canChange()) value = "<  " + value + "  >";
      duelRight(false, value, 718, rowY(row)+40, color);
    }
    duelSmallCentered(selected.drivers().size()+" DRIVERS  /  QUALIFYING  /  RACE", 400, 111, AMBER);
    duelCentered(false, "ENTER  CONFIRM     ESC  BACK", 400, 31, MUTED);
    endFrame(); drawJoyConIndicator(input);
  }
  private static float rowY(SimpleRaceSetup.Row row) { return 455 - 77 * row.ordinal(); }
  @Override protected void disposePanelExtra() { previews.dispose(); }
}
