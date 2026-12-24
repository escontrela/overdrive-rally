package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.davidpe.overdriverally.domain.race.DuelScore;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import java.util.Objects;

/** Frozen duel result. Unfinished racers never receive an invented finish time. */
public final class DuelResultScreen extends DuelPanelScreen {
  private final GameInput input;
  private final ScreenTransitionHandler transitions;
  private final DuelScore.Result result;
  private final String player;
  private final String rival;
  private final String circuit;

  public DuelResultScreen(GameInput input, ScreenTransitionHandler transitions,
      DuelScore.Result result, String player, String rival, String circuit) {
    this.input = Objects.requireNonNull(input);
    this.transitions = Objects.requireNonNull(transitions);
    this.result = Objects.requireNonNull(result);
    this.player = player;
    this.rival = rival;
    this.circuit = circuit;
  }

  @Override public void render(float delta) {
    if (input.justPressed(GameInput.KEY_EXIT) || input.justPressed(GameInput.KEY_CONFIRM)) {
      transitions.onTransitionRequested(ScreenTransitionRequest.EXIT_DUEL);
      return;
    }
    beginFrame(BG); endFrame();
    shapes.setProjectionMatrix(camera.combined);
    shapes.begin(ShapeRenderer.ShapeType.Filled);
    shapes.setColor(PANEL);
    shapes.rect(58, 334, 684, 124);
    shapes.rect(58, 200, 684, 112);
    shapes.rect(58, 76, 684, 112);
    shapes.setColor(AMBER);
    shapes.rect(58, 334, 5, 124);
    shapes.end();
    String headline = switch (result.outcome()) {
      case PLAYER -> "YOU WIN";
      case RIVAL -> "RIVAL WINS";
      case TIE -> "DEAD HEAT";
      case ABANDONED -> "DUEL ABANDONED";
    };
    batch.begin();
    duelLeft(true, "ONE TO ONE  /  RESULT", 58, 568, Color.WHITE);
    duelLeft(false, circuit + "  /  " + result.targetLaps() + (result.targetLaps() == 1 ? " LAP" : " LAPS"), 58, 520, MUTED);
    duelCentered(true, headline, 400, 431, AMBER);
    duelCentered(false, "DUEL TIME  " + format(result.elapsedSeconds()), 400, 369, Color.WHITE);
    participant("PLAYER  /  " + player, result.playerLaps(), result.playerFinishSeconds(), 286);
    participant("RIVAL  /  " + rival, result.rivalLaps(), result.rivalFinishSeconds(), 162);
    duelCentered(false, "ENTER / ESC   BACK TO MENU", 400, 48, CYAN);
    endFrame();
    drawJoyConIndicator(input);
  }

  private void participant(String label, int laps, double finish, float y) {
    duelLeft(false, label, 82, y, Color.WHITE);
    duelLeft(false, "VALID LAPS  " + laps + "/" + result.targetLaps(), 82, y - 45, MUTED);
    duelRight(false, Double.isFinite(finish) ? format(finish) : "NOT FINISHED", 718, y - 45, CYAN);
  }

  static String format(double seconds) {
    StringBuilder b = new StringBuilder();
    LapTimeFormat.append(b, seconds);
    return b.toString();
  }
}
