package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.Texture.TextureFilter;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.math.MathUtils;
import com.davidpe.overdriverally.application.menu.MenuAction;
import com.davidpe.overdriverally.application.menu.MenuModel;
import com.davidpe.overdriverally.application.menu.MenuOption;
import com.davidpe.overdriverally.application.race.TrainingHallOfFameSession;
import com.davidpe.overdriverally.application.race.TrainingInitialsEditor;
import com.davidpe.overdriverally.domain.race.TrainingLapRecord;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import java.util.List;

/** Local training leaderboard and qualifying-lap initials entry. */
public final class HallOfFameScreen extends ScreenBase {

  public static final String BACKGROUND_PATH = "assets/images/screens/hall-of-fame-background-v1.png";
  private static final Color PANEL = new Color(0.008f, 0.018f, 0.035f, 0.86f);
  private static final Color PANEL_BORDER = new Color(0.78f, 0.93f, 0.98f, 0.8f);
  private static final Color CYAN = new Color(0.02f, 0.88f, 0.96f, 1f);
  private static final Color AMBER = new Color(1f, 0.55f, 0.08f, 0.95f);
  private static final Color WHITE = new Color(1f, 1f, 1f, 0.98f);
  private static final float PANEL_X = 104f;
  private static final float PANEL_Y = 102f;
  private static final float PANEL_WIDTH = 592f;
  private static final float PANEL_HEIGHT = 416f;

  private final GameInput input;
  private final ScreenTransitionHandler transitions;
  private final TrainingHallOfFameSession session;
  private final MenuModel menu = new MenuModel(List.of(
      new MenuOption("practice", "PRACTICE TRACK"),
      new MenuOption("back", "MAIN MENU")), 2);
  private final TrainingInitialsEditor initials = new TrainingInitialsEditor();
  private final ShapeRenderer shapes = new ShapeRenderer();
  private final Texture background;

  public HallOfFameScreen(GameInput input, ScreenTransitionHandler transitions,
      TrainingHallOfFameSession session) {
    this.input = input;
    this.transitions = transitions;
    this.session = session;
    this.background = loadBackground();
    titleFont.getData().setScale(1f);
    hintFont.getData().setScale(1f);
    titleFont.setUseIntegerPositions(true);
    hintFont.setUseIntegerPositions(true);
    titleFont.getRegion().getTexture().setFilter(TextureFilter.Nearest, TextureFilter.Nearest);
    hintFont.getRegion().getTexture().setFilter(TextureFilter.Nearest, TextureFilter.Nearest);
  }

  @Override
  public void render(float delta) {
    if (editingInitials()) {
      handleInitialsInput();
    } else {
      handleMenuInput();
    }
    drawBackground();
    if (editingInitials()) drawInitialsEntry();
    else drawLeaderboard();
  }

  private void handleMenuInput() {
    if (input.justPressed(GameInput.KEY_EXIT)) {
      transitions.onTransitionRequested(ScreenTransitionRequest.EXIT_HALL_OF_FAME);
      return;
    }
    if (input.justPressed(GameInput.KEY_START)) {
      transitions.onTransitionRequested(ScreenTransitionRequest.START_STAGE_ONE);
      return;
    }
    if (input.justPressed(GameInput.KEY_UP)) menu.apply(MenuAction.UP);
    else if (input.justPressed(GameInput.KEY_DOWN)) menu.apply(MenuAction.DOWN);
    else if (input.justPressed(GameInput.KEY_CONFIRM)) {
      String selected = menu.apply(MenuAction.CONFIRM).selectedId();
      transitions.onTransitionRequested("practice".equals(selected)
          ? ScreenTransitionRequest.START_STAGE_ONE : ScreenTransitionRequest.EXIT_HALL_OF_FAME);
    }
  }

  private void handleInitialsInput() {
    if (input.justPressed(GameInput.KEY_LEFT)) initials.move(-1);
    else if (input.justPressed(GameInput.KEY_RIGHT)) initials.move(1);
    else if (input.justPressed(GameInput.KEY_UP)) initials.cycle(1);
    else if (input.justPressed(GameInput.KEY_DOWN)) initials.cycle(-1);
    else if (input.justPressed(GameInput.KEY_CONFIRM) && session.confirm(initials.initials())) {
      transitions.onTransitionRequested(ScreenTransitionRequest.HALL_OF_FAME_ENTRY_SAVED);
    }
    // A qualifying candidate stays in the editor until it is saved, including storage retries.
  }

  private void drawBackground() {
    beginFrame(Color.BLACK);
    if (background != null) {
      batch.setColor(Color.WHITE);
      batch.draw(background, 0f, 0f, WORLD_WIDTH, WORLD_HEIGHT);
    }
    endFrame();
  }

  private void drawLeaderboard() {
    drawCard(PANEL_X, PANEL_Y, PANEL_WIDTH, PANEL_HEIGHT);
    List<TrainingLapRecord> records = session.ranking().entries();
    for (int i = 0; i < records.size(); i++) {
      if (records.get(i).id().equals(session.registeredId())) drawHighlight(429f - i * 27f);
    }
    viewport.apply();
    camera.update();
    batch.setProjectionMatrix(camera.combined);
    batch.begin();
    drawCrispCentered(titleFont, "HALL OF FAME", WORLD_WIDTH / 2f, 490f, CYAN);
    drawCrispLeft(hintFont, "POS", 145f, 454f, PANEL_BORDER);
    drawCrispLeft(hintFont, "DRIVER", 244f, 454f, PANEL_BORDER);
    drawCrispRight(hintFont, "LAP TIME", 655f, 454f, PANEL_BORDER);

    if (records.isEmpty()) {
      String empty = session.writable() ? "NO RECORDS YET" : "RECORDS UNAVAILABLE";
      drawCrispCentered(hintFont, empty, WORLD_WIDTH / 2f, 323f, WHITE);
      if (!session.message().isBlank()) drawCrispCentered(hintFont, session.message(), WORLD_WIDTH / 2f, 296f, AMBER);
    } else {
      for (int i = 0; i < records.size(); i++) {
        TrainingLapRecord row = records.get(i);
        float y = 429f - i * 27f;
        boolean highlighted = row.id().equals(session.registeredId());
        Color color = highlighted ? CYAN : WHITE;
        drawCrispLeft(hintFont, String.format("%02d", i + 1), 145f, y, color);
        drawCrispLeft(hintFont, row.initials(), 244f, y, color);
        drawCrispRight(hintFont, formatTime(row.durationMillis()), 655f, y, color);
      }
    }

    String helper = "UP / DOWN SELECT     ENTER CONFIRM     Y PRACTICE     ESC BACK";
    drawCrispCentered(hintFont, helper, WORLD_WIDTH / 2f, 77f, WHITE);
    batch.end();
  }

  private void drawInitialsEntry() {
    drawCard(195f, 176f, 410f, 240f);
    shapes.setProjectionMatrix(camera.combined);
    shapes.begin(ShapeRenderer.ShapeType.Line);
    shapes.setColor(CYAN);
    for (int i = 0; i < TrainingInitialsEditor.LENGTH; i++) {
      if (initials.isSelected(i)) shapes.rect(WORLD_WIDTH / 2f - 66f + i * 49f, 252f, 35f, 38f);
    }
    shapes.end();
    viewport.apply();
    camera.update();
    batch.setProjectionMatrix(camera.combined);
    batch.begin();
    TrainingLapRecord candidate = session.pending().orElseThrow();
    drawCrispCentered(titleFont, "NEW LAP RECORD", WORLD_WIDTH / 2f, 374f, CYAN);
    drawCrispCentered(hintFont, "ENTER YOUR INITIALS", WORLD_WIDTH / 2f, 338f, WHITE);
    String time = formatTime(candidate.durationMillis());
    drawCrispCentered(hintFont, time, WORLD_WIDTH / 2f, 306f, AMBER);
    float firstX = WORLD_WIDTH / 2f - 66f;
    for (int i = 0; i < TrainingInitialsEditor.LENGTH; i++) {
      float x = firstX + i * 49f;
      String letter = Character.toString(initials.letterAt(i));
      titleFont.setColor(initials.isSelected(i) ? CYAN : WHITE);
      layout.setText(titleFont, letter);
      titleFont.draw(batch, layout, Math.round(x + (35f - layout.width) / 2f),
          Math.round(252f + (38f + layout.height) / 2f));
    }
    drawCrispCentered(hintFont, "LEFT / RIGHT: POSITION    UP / DOWN: LETTER", WORLD_WIDTH / 2f, 226f, WHITE);
    drawCrispCentered(hintFont, "ENTER: SAVE", WORLD_WIDTH / 2f, 207f, WHITE);
    if (!session.message().isBlank() && !"NEW RECORD SAVED".equals(session.message())) {
      drawCrispCentered(hintFont, session.message(), WORLD_WIDTH / 2f, 188f, AMBER);
    }
    batch.end();
  }

  /** Draw once: GlyphLayout caches vertex colors, so prepare it after setting the color. */
  private void drawCrispCentered(BitmapFont font, CharSequence text, float centerX,
      float baselineY, Color color) {
    font.setColor(color);
    layout.setText(font, text);
    font.draw(batch, layout, Math.round(centerX - layout.width / 2f), Math.round(baselineY));
  }

  private void drawCrispLeft(BitmapFont font, CharSequence text, float x,
      float baselineY, Color color) {
    font.setColor(color);
    layout.setText(font, text);
    font.draw(batch, layout, Math.round(x), Math.round(baselineY));
  }

  private void drawCrispRight(BitmapFont font, CharSequence text, float rightX,
      float baselineY, Color color) {
    font.setColor(color);
    layout.setText(font, text);
    font.draw(batch, layout, Math.round(rightX - layout.width), Math.round(baselineY));
  }

  private void drawHighlight(float baseline) {
    shapes.setProjectionMatrix(camera.combined);
    Gdx.gl.glEnable(GL20.GL_BLEND);
    Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
    shapes.begin(ShapeRenderer.ShapeType.Filled);
    shapes.setColor(new Color(0.02f, 0.48f, 0.58f, 0.24f));
    layout.setText(hintFont, "0123456789");
    shapes.rect(130f, baseline - layout.height - 5f, 540f, layout.height + 10f);
    shapes.end();
    Gdx.gl.glDisable(GL20.GL_BLEND);
  }

  private void drawCard(float x, float y, float width, float height) {
    Gdx.gl.glEnable(GL20.GL_BLEND);
    Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
    shapes.setProjectionMatrix(camera.combined);
    shapes.begin(ShapeRenderer.ShapeType.Filled);
    shapes.setColor(PANEL);
    roundedRect(x, y, width, height, 12f, true);
    shapes.end();
    shapes.begin(ShapeRenderer.ShapeType.Line);
    shapes.setColor(PANEL_BORDER);
    roundedRect(x, y, width, height, 12f, false);
    shapes.end();
    Gdx.gl.glDisable(GL20.GL_BLEND);
  }

  private void roundedRect(float x, float y, float width, float height, float radius, boolean filled) {
    if (filled) {
      shapes.rect(x + radius, y, width - 2f * radius, height);
      shapes.rect(x, y + radius, radius, height - 2f * radius);
      shapes.rect(x + width - radius, y + radius, radius, height - 2f * radius);
    } else {
      shapes.line(x + radius, y, x + width - radius, y);
      shapes.line(x + radius, y + height, x + width - radius, y + height);
      shapes.line(x, y + radius, x, y + height - radius);
      shapes.line(x + width, y + radius, x + width, y + height - radius);
    }
    corner(x + radius, y + radius, radius, 180f, filled);
    corner(x + width - radius, y + radius, radius, 270f, filled);
    corner(x + width - radius, y + height - radius, radius, 0f, filled);
    corner(x + radius, y + height - radius, radius, 90f, filled);
  }

  private void corner(float cx, float cy, float radius, float start, boolean filled) {
    if (filled) {
      shapes.arc(cx, cy, radius, start, 90f, 8);
    } else {
      for (int i = 0; i < 10; i++) {
        float angle = start + i * 9f;
        shapes.line(cx + radius * MathUtils.cosDeg(angle), cy + radius * MathUtils.sinDeg(angle),
            cx + radius * MathUtils.cosDeg(angle + 9f), cy + radius * MathUtils.sinDeg(angle + 9f));
      }
    }
  }

  private boolean editingInitials() {
    return session.pending().filter(record -> session.ranking().qualifies(record.durationMillis())).isPresent();
  }

  private static String formatTime(long millis) {
    long minutes = millis / 60_000L;
    long seconds = (millis / 1_000L) % 60L;
    long remainder = millis % 1_000L;
    return String.format("%d:%02d.%03d", minutes, seconds, remainder);
  }

  private static Texture loadBackground() {
    try {
      Texture texture = new Texture(Gdx.files.internal(BACKGROUND_PATH));
      texture.setFilter(TextureFilter.Linear, TextureFilter.Linear);
      return texture;
    } catch (RuntimeException failure) {
      if (Gdx.app != null) Gdx.app.error("HallOfFameScreen", "Could not load " + BACKGROUND_PATH, failure);
      return null;
    }
  }

  @Override
  protected void disposeExtra() {
    if (background != null) background.dispose();
    shapes.dispose();
  }
}
