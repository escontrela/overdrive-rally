package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.davidpe.overdriverally.application.race.TrainingSessionSummary;
import com.davidpe.overdriverally.domain.race.CompletedLap;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** Training report; owns its resources, reads only the frozen player session snapshot. */
public final class TrainingSummaryScreen extends ScreenBase {
  static final int PAGE_SIZE = 6;
  private static final Color BG = Color.valueOf("10161f");
  private static final Color PANEL = Color.valueOf("1a2330");
  private static final Color LINE = Color.valueOf("364354");
  private static final Color WHITE = Color.valueOf("f4f7f9");
  private static final Color MUTED = Color.valueOf("9fb0c2");
  private static final Color CYAN = Color.valueOf("63b7f5");
  private static final Color AMBER = Color.valueOf("f4bb63");
  private static final Color BEST_ROW = Color.valueOf("59452e");
  private final GameInput input;
  private final ScreenTransitionHandler transitions;
  private final TrainingSessionSummary summary;
  private final ShapeRenderer shapes = new ShapeRenderer();
  private final int bestNumber;
  private final double axisMax;
  private int page;

  public TrainingSummaryScreen(GameInput input, ScreenTransitionHandler transitions,
      TrainingSessionSummary summary) {
    this.input = Objects.requireNonNull(input);
    this.transitions = Objects.requireNonNull(transitions);
    this.summary = Objects.requireNonNull(summary);
    this.bestNumber = summary.bestLap().map(CompletedLap::number).orElse(-1);
    double max = summary.laps().stream().mapToDouble(CompletedLap::seconds).max().orElse(0);
    this.axisMax = Math.max(10, Math.ceil(max / 10) * 10);
    titleFont.getData().setScale(2f);
    hintFont.getData().setScale(1f);
  }

  static int pageCount(int laps) { return Math.max(1, (laps + PAGE_SIZE - 1) / PAGE_SIZE); }

  @Override public void render(float delta) {
    if (input.justPressed(GameInput.KEY_EXIT) || input.justPressed(GameInput.KEY_CONFIRM)) {
      transitions.onTransitionRequested(ScreenTransitionRequest.EXIT_TRAINING_SUMMARY);
    } else if (input.justPressed(GameInput.KEY_LEFT) || input.justPressed(GameInput.KEY_UP)) {
      page = Math.max(0, page - 1);
    } else if (input.justPressed(GameInput.KEY_RIGHT) || input.justPressed(GameInput.KEY_DOWN)) {
      page = Math.min(pageCount(summary.laps().size()) - 1, page + 1);
    }

    beginFrame(BG);
    endFrame();
    List<CompletedLap> laps = summary.laps();
    int from = page * PAGE_SIZE;
    List<CompletedLap> visible = laps.subList(from, Math.min(laps.size(), from + PAGE_SIZE));
    shapes.setProjectionMatrix(camera.combined);
    shapes.begin(ShapeRenderer.ShapeType.Filled);
    shapes.setColor(PANEL);
    shapes.rect(32, 455, 736, 70);
    shapes.rect(32, 248, 736, 195);
    shapes.rect(32, 47, 736, 189);
    shapes.setColor(LINE);
    for (int i = 1; i < 4; i++) shapes.rect(32 + 184 * i, 464, 1, 52);
    if (!visible.isEmpty()) drawGraphShapes(visible);
    for (int i = 0; i < visible.size(); i++) {
      if (visible.get(i).number() == bestNumber) {
        shapes.setColor(BEST_ROW);
        shapes.rect(42, 167 - i * 22, 716, 21);
      } else if (i % 2 == 0) {
        shapes.setColor(BG);
        shapes.rect(42, 167 - i * 22, 716, 21);
      }
    }
    shapes.end();

    batch.setProjectionMatrix(camera.combined);
    batch.begin();
    labelLeft(titleFont, "TRAINING SUMMARY", 32, 577, WHITE);
    labelLeft(hintFont, summary.circuit() + "  /  " + summary.car(), 32, 542, MUTED);
    metric(124, "VALID LAPS", Integer.toString(laps.size()), WHITE);
    metric(308, "BEST LAP", summary.bestLap().map(l -> format(l.seconds())).orElse("--"), AMBER);
    metric(492, "AVERAGE", summary.averageSeconds().isPresent()
        ? format(summary.averageSeconds().getAsDouble()) : "--", WHITE);
    metric(676, "GAIN VS FIRST", summary.improvementSeconds().isPresent()
        ? String.format(Locale.ROOT, "%.3f s", summary.improvementSeconds().getAsDouble()) : "--", CYAN);
    labelLeft(hintFont, "LAP TIMES  /  LOWER IS BETTER", 46, 429, MUTED);
    if (visible.isEmpty()) {
      labelCentered(titleFont, "NO VALID LAPS", 400, 360, WHITE);
      labelCentered(hintFont, "Complete a valid lap to see your progress.", 400, 316, MUTED);
    } else {
      drawGraphLabels(visible);
    }
    labelLeft(hintFont, "COMPLETED LAPS", 46, 224, MUTED);
    labelCentered(hintFont, "LAP", 85, 204, MUTED);
    labelCentered(hintFont, "TIME", 195, 204, MUTED);
    labelCentered(hintFont, "S1", 327, 204, MUTED);
    labelCentered(hintFont, "S2", 455, 204, MUTED);
    labelCentered(hintFont, "S3", 583, 204, MUTED);
    labelCentered(hintFont, "DELTA BEST", 700, 204, MUTED);
    double best = summary.bestLap().map(CompletedLap::seconds).orElse(0.0);
    for (int i = 0; i < visible.size(); i++) {
      CompletedLap lap = visible.get(i);
      float y = 184 - i * 22;
      Color color = lap.number() == bestNumber ? AMBER : WHITE;
      labelCentered(hintFont, Integer.toString(lap.number()), 85, y, color);
      labelCentered(hintFont, format(lap.seconds()), 195, y, color);
      labelCentered(hintFont, format(lap.sector1()), 327, y, color);
      labelCentered(hintFont, format(lap.sector2()), 455, y, color);
      labelCentered(hintFont, format(lap.sector3()), 583, y, color);
      labelCentered(hintFont, String.format(Locale.ROOT, "+%.3f", lap.seconds() - best), 700, y, color);
    }
    labelLeft(hintFont, "PAGE " + (page + 1) + " / " + pageCount(laps.size())
        + "    LEFT / RIGHT", 32, 31, MUTED);
    labelRight(hintFont, "ENTER / ESC   HALL OF FAME", 768, 31, CYAN);
    batch.end();
    drawJoyConIndicator(input);
  }

  private void metric(float x, String label, String value, Color color) {
    labelCentered(hintFont, label, x, 513, MUTED);
    labelCentered(titleFont, value, x, 491, color);
  }

  private void drawGraphShapes(List<CompletedLap> visible) {
    float x0 = 96, y0 = 275, height = 126, width = 650;
    shapes.setColor(LINE);
    for (int i = 0; i <= 4; i++) shapes.rect(x0, y0 + height * i / 4f, width, 1f);
    float slot = width / PAGE_SIZE;
    for (int i = 0; i < visible.size(); i++) {
      CompletedLap lap = visible.get(i);
      shapes.setColor(lap.number() == bestNumber ? AMBER : CYAN);
      float h = (float) (height * lap.seconds() / axisMax);
      shapes.rect(x0 + slot * i + slot * 0.24f, y0, slot * 0.52f, h);
    }
  }

  private void drawGraphLabels(List<CompletedLap> visible) {
    float x0 = 96, y0 = 275, height = 126, slot = 650f / PAGE_SIZE;
    for (int i = 0; i <= 4; i++) {
      labelRight(hintFont, String.format(Locale.ROOT, "%.0f s", axisMax * i / 4), 88,
          y0 + height * i / 4f + 6, MUTED);
    }
    for (int i = 0; i < visible.size(); i++) {
      CompletedLap lap = visible.get(i);
      labelCentered(hintFont, "L" + lap.number(), x0 + slot * (i + 0.5f), 269,
          lap.number() == bestNumber ? AMBER : MUTED);
    }
  }

  static String format(double seconds) {
    if (!Double.isFinite(seconds)) return "--";
    long ms = Math.round(seconds * 1000);
    return String.format(Locale.ROOT, "%d:%02d.%03d", ms / 60000, ms / 1000 % 60, ms % 1000);
  }

  // Measure and draw with the intended colour; no shadow is needed over the opaque panels.
  private void labelLeft(BitmapFont font, String text, float x, float y, Color color) {
    font.setColor(color);
    layout.setText(font, text);
    font.draw(batch, layout, x, y);
  }

  private void labelCentered(BitmapFont font, String text, float x, float y, Color color) {
    font.setColor(color);
    layout.setText(font, text);
    font.draw(batch, layout, x - layout.width / 2f, y);
  }

  private void labelRight(BitmapFont font, String text, float x, float y, Color color) {
    font.setColor(color);
    layout.setText(font, text);
    font.draw(batch, layout, x - layout.width, y);
  }

  @Override protected void disposeExtra() { shapes.dispose(); }
}
