package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.davidpe.overdriverally.domain.race.DuelReport;
import com.davidpe.overdriverally.application.garage.CarDescriptor;
import com.davidpe.overdriverally.domain.race.DuelScore;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import java.util.Locale;
import java.util.Objects;

/** Frozen duel result, with a winner's trophy and both real lap histories on a shared scale. */
public final class DuelResultScreen extends DuelPanelScreen {
  private static final Color PLAYER_TINT = Color.valueOf("63d7ed");
  private static final Color RIVAL_TINT = Color.valueOf("f4bb63");
  private static final Color GRID = Color.valueOf("334151");
  private static final Color GOLD = Color.valueOf("ffd778");
  private static final Color DARK_GOLD = Color.valueOf("b17a2f");
  private static final float GRAPH_X = 135f, GRAPH_W = 584f, GRAPH_BOTTOM = 150f, GRAPH_H = 122f;
  private final GameInput input;
  private final ScreenTransitionHandler transitions;
  private final DuelReport report;
  private final DuelScore.Result result;
  private final DuelLapChart chart;
  private final CarDescriptor player;
  private final CarDescriptor rival;
  private final DuelPreviewArt previews = new DuelPreviewArt();
  private final String circuit;
  private int page;

  public DuelResultScreen(GameInput input, ScreenTransitionHandler transitions,
      DuelReport report, CarDescriptor player, CarDescriptor rival, String circuit) {
    this.input = Objects.requireNonNull(input);
    this.transitions = Objects.requireNonNull(transitions);
    this.report = Objects.requireNonNull(report);
    this.result = report.result();
    this.chart = new DuelLapChart(report);
    this.player = Objects.requireNonNull(player);
    this.rival = Objects.requireNonNull(rival);
    this.circuit = Objects.requireNonNull(circuit);
  }

  @Override public void render(float delta) {
    if (input.justPressed(GameInput.KEY_EXIT) || input.justPressed(GameInput.KEY_CONFIRM)) {
      transitions.onTransitionRequested(ScreenTransitionRequest.EXIT_DUEL);
      return;
    }
    if (input.justPressed(GameInput.KEY_LEFT) || input.justPressed(GameInput.KEY_UP))
      page = Math.max(0, page - 1);
    else if (input.justPressed(GameInput.KEY_RIGHT) || input.justPressed(GameInput.KEY_DOWN))
      page = Math.min(chart.pages() - 1, page + 1);

    beginFrame(BG); endFrame();
    shapes.setProjectionMatrix(camera.combined);
    shapes.begin(ShapeRenderer.ShapeType.Filled);
    shapes.setColor(PANEL);
    shapes.rect(58, 442, 684, 79);
    shapes.rect(58, 338, 336, 93);
    shapes.rect(406, 338, 336, 93);
    shapes.rect(58, 62, 684, 265);
    Color winner = result.outcome() == DuelScore.Outcome.PLAYER ? PLAYER_TINT
        : result.outcome() == DuelScore.Outcome.RIVAL ? RIVAL_TINT : MUTED;
    shapes.setColor(winner); shapes.rect(58, 442, 5, 79);
    shapes.setColor(PLAYER_TINT); shapes.rect(58, 338, 4, 93);
    shapes.setColor(RIVAL_TINT); shapes.rect(406, 338, 4, 93);
    if (report.hasWinner()) drawTrophy(105, 481);
    for (int i = 0; i <= 3; i++) {
      shapes.setColor(GRID);
      shapes.rect(GRAPH_X, GRAPH_BOTTOM + GRAPH_H * i / 3f, GRAPH_W, 1);
    }
    drawBars(true, PLAYER_TINT);
    drawBars(false, RIVAL_TINT);
    shapes.end();

    batch.begin();
    duelLeft(true, "DUEL RESULT", 58, 580, Color.WHITE);
    duelRight(false, circuit + "  /  " + result.targetLaps()
        + (result.targetLaps() == 1 ? " LAP" : " LAPS"), 742, 554, MUTED);
    String headline = switch (result.outcome()) {
      case PLAYER -> "YOU WIN";
      case RIVAL -> "RIVAL WINS";
      case TIE -> "DEAD HEAT";
      case ABANDONED -> "DUEL ABANDONED";
    };
    float left = report.hasWinner() ? 147 : 82;
    duelLeft(true, headline, left, 509, winner);
    if (report.hasWinner()) duelLeft(false,
        (result.outcome() == DuelScore.Outcome.PLAYER ? player : rival).label(), left, 468, Color.WHITE);
    duelRight(false, result.outcome() == DuelScore.Outcome.ABANDONED ? "DUEL TIME" : "WINNING TIME", 718, 503, MUTED);
    duelRight(true, format(result.elapsedSeconds()), 718, 478, Color.WHITE);
    participant("PLAYER", player, report.playerLaps().size(), result.playerFinishSeconds(), 58, PLAYER_TINT);
    participant("RIVAL", rival, report.rivalLaps().size(), result.rivalFinishSeconds(), 406, RIVAL_TINT);

    duelLeft(false, "LAP TIMES  /  LOWER IS BETTER", 76, 315, Color.WHITE);
    duelSmallRight("PLAYER", 639, 315, PLAYER_TINT);
    duelSmallRight("RIVAL", 718, 315, RIVAL_TINT);
    if (chart.count(page) == 0) {
      duelCentered(false, "NO VALID LAPS", 427, 229, MUTED);
    } else {
      for (int i = 0; i <= 3; i++) {
        double seconds = chart.minimum() + (chart.maximum() - chart.minimum()) * i / 3;
        duelSmallRight(String.format(Locale.ROOT, "%.1fs", seconds), 128,
            GRAPH_BOTTOM + GRAPH_H * i / 3f + 6, MUTED);
      }
      duelSmallLeft("PLAYER", 76, 114, PLAYER_TINT);
      duelSmallLeft("RIVAL", 76, 91, RIVAL_TINT);
      for (int i = 0; i < chart.count(page); i++) {
        int lap = chart.start(page) + i;
        float x = column(i);
        duelSmallCentered("L" + (lap + 1), x, 139, MUTED);
        duelSmallCentered(formatOrDash(chart.time(true, lap)), x, 114, PLAYER_TINT);
        duelSmallCentered(formatOrDash(chart.time(false, lap)), x, 91, RIVAL_TINT);
      }
    }
    if (chart.pages() > 1)
      duelLeft(false, "<  PAGE " + (page + 1) + "/" + chart.pages() + "  >", 58, 45, MUTED);
    duelRight(false, "ENTER / ESC   BACK TO MENU", 742, 45, CYAN);
    endFrame();
    drawJoyConIndicator(input);
  }

  private void participant(String role, CarDescriptor car, int laps, double finish, float x, Color tint) {
    duelSmallLeft(role, x + 17, 419, tint);
    duelLeft(false, car.label(), x + 17, 393, Color.WHITE);
    previews.drawCar(batch, car, x + 273, 402f, 86f);
    duelSmallLeft("VALID LAPS  " + laps + "/" + result.targetLaps(), x + 17, 369, MUTED);
    duelSmallRight(Double.isFinite(finish) ? format(finish) : "NOT FINISHED", x + 319, 369, tint);
    if (laps == 0) duelSmallLeft("NO VALID LAPS", x + 17, 350, MUTED);
  }

  /** Small vector trophy, shown only when there is an actual winner. */
  private void drawTrophy(float x, float y) {
    shapes.setColor(DARK_GOLD);
    shapes.circle(x - 20, y + 9, 10, 24);
    shapes.circle(x + 20, y + 9, 10, 24);
    shapes.setColor(PANEL);
    shapes.circle(x - 20, y + 9, 6, 24);
    shapes.circle(x + 20, y + 9, 6, 24);
    shapes.setColor(GOLD);
    shapes.rect(x - 19, y + 2, 38, 21);
    shapes.triangle(x - 19, y + 2, x + 19, y + 2, x, y - 15);
    shapes.rect(x - 3, y - 23, 6, 13);
    shapes.setColor(DARK_GOLD);
    shapes.rect(x - 13, y - 29, 26, 6);
    shapes.setColor(GOLD);
    shapes.rect(x - 17, y - 31, 34, 3);
    shapes.setColor(Color.valueOf("fff1b7"));
    shapes.rect(x - 17, y + 18, 30, 2);
  }

  private float column(int local) {
    return GRAPH_X + GRAPH_W * (local + 0.5f) / chart.count(page);
  }

  /** Grouped columns from the zero baseline. A missing lap has no bar at all. */
  private void drawBars(boolean forPlayer, Color tint) {
    for (int i = 0; i < chart.count(page); i++) {
      var bar = chart.bar(page, i, forPlayer, GRAPH_W);
      if (bar.isEmpty()) continue;
      var value = bar.get();
      shapes.setColor(tint);
      shapes.rect(GRAPH_X + value.center() - value.width() / 2f, GRAPH_BOTTOM,
          value.width(), GRAPH_H * (float) value.fraction());
    }
  }

  @Override protected void disposePanelExtra() { previews.dispose(); }

  private static String formatOrDash(double seconds) {
    return Double.isFinite(seconds) ? format(seconds) : "--";
  }
  static String format(double seconds) {
    StringBuilder b = new StringBuilder();
    LapTimeFormat.append(b, seconds);
    return b.toString();
  }
}
