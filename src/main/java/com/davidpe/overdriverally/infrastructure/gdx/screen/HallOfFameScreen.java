package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.Texture.TextureFilter;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.MathUtils;
import com.davidpe.overdriverally.application.menu.MenuAction;
import com.davidpe.overdriverally.application.menu.MenuOption;
import com.davidpe.overdriverally.application.menu.MenuResult;
import com.davidpe.overdriverally.application.race.HallOfFameNavigation;
import com.davidpe.overdriverally.application.race.HallOfFameNavigation.Panel;
import com.davidpe.overdriverally.application.race.HallOfFameQuery;
import com.davidpe.overdriverally.application.race.HallOfFameQuery.PendingRecord;
import com.davidpe.overdriverally.application.race.TrainingInitialsEditor;
import com.davidpe.overdriverally.domain.race.TrainingLapRecord;
import com.davidpe.overdriverally.domain.track.CircuitDescriptor;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import java.util.List;

/**
 * Local training leaderboard per circuit with a left circuit selector and the existing Top 10 table
 * on the right. Focus and confirmed selection are distinct; changing the consulted circuit only
 * loads its table and never writes or creates a candidate. The pending initials record stays bound
 * to the circuit that produced it even when other circuits are browsed.
 */
public final class HallOfFameScreen extends ScreenBase {

  public static final String BACKGROUND_PATH = "assets/images/screens/hall-of-fame-background-v1.png";

  private static final Color PANEL = new Color(0.008f, 0.018f, 0.035f, 0.86f);
  private static final Color PANEL_BORDER = new Color(0.78f, 0.93f, 0.98f, 0.8f);
  private static final Color CYAN = new Color(0.02f, 0.88f, 0.96f, 1f);
  private static final Color AMBER = new Color(1f, 0.55f, 0.08f, 0.95f);
  private static final Color WHITE = new Color(1f, 1f, 1f, 0.98f);
  private static final Color MUTED = new Color(0.78f, 0.86f, 0.9f, 0.82f);
  private static final Color SELECTED_FILL = new Color(0.02f, 0.48f, 0.58f, 0.32f);
  private static final Color ROW_HIGHLIGHT = new Color(0.02f, 0.48f, 0.58f, 0.24f);

  private static final float SIDEBAR_X = 40f;
  private static final float SIDEBAR_Y = 84f;
  private static final float SIDEBAR_WIDTH = 192f;
  private static final float SIDEBAR_HEIGHT = 436f;
  private static final float SIDEBAR_ROWS_TOP = SIDEBAR_Y + SIDEBAR_HEIGHT - 60f;
  private static final float SIDEBAR_ROW_HEIGHT = 34f;
  private static final float SIDEBAR_ROW_GAP = 4f;
  private static final int VISIBLE_CIRCUITS = HallOfFameNavigation.DEFAULT_VISIBLE_CIRCUITS;

  private static final float TABLE_X = 248f;
  private static final float TABLE_Y = 84f;
  private static final float TABLE_WIDTH = 512f;
  private static final float TABLE_HEIGHT = 436f;
  private static final float TABLE_POS_X = TABLE_X + 24f;
  private static final float TABLE_DRIVER_X = TABLE_X + 120f;
  private static final float TABLE_TIME_RIGHT = TABLE_X + TABLE_WIDTH - 24f;
  private static final float TABLE_ROWS_TOP = 432f;
  private static final float TABLE_ROW_STEP = 27f;

  private final GameInput input;
  private final ScreenTransitionHandler transitions;
  private final HallOfFameQuery query;
  private final HallOfFameNavigation navigation;
  private final TrainingInitialsEditor initials = new TrainingInitialsEditor();
  private final ShapeRenderer shapes = new ShapeRenderer();
  private final Texture background;

  public HallOfFameScreen(GameInput input, ScreenTransitionHandler transitions,
      HallOfFameQuery query) {
    this.input = input;
    this.transitions = transitions;
    this.query = query;
    // Entry is the only read point for the retained selection. Never performed per frame.
    query.enter();
    String initialCircuit = query.pending().map(pending -> pending.circuit().id())
        .orElse(query.selected().id());
    this.navigation = new HallOfFameNavigation(query.catalog(), initialCircuit, VISIBLE_CIRCUITS);
    this.background = loadBackground();
    titleFont.getData().setScale(2f);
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
      handleNavigationInput();
    }
    drawBackground();
    if (editingInitials()) drawInitialsEntry();
    else drawLeaderboard();
  }

  private void handleNavigationInput() {
    if (input.justPressed(GameInput.KEY_EXIT)) {
      transitions.onTransitionRequested(ScreenTransitionRequest.EXIT_HALL_OF_FAME);
      return;
    }
    if (input.justPressed(GameInput.KEY_START)) {
      transitions.onTransitionRequested(ScreenTransitionRequest.START_STAGE_ONE);
      return;
    }
    if (input.justPressed(GameInput.KEY_LEFT)) {
      navigation.moveLeft();
      return;
    }
    if (input.justPressed(GameInput.KEY_RIGHT)) {
      navigation.moveRight();
      return;
    }
    if (input.justPressed(GameInput.KEY_UP)) {
      if (navigation.panel() == Panel.CIRCUITS) navigation.applyCircuit(MenuAction.UP);
      else navigation.applyTable(MenuAction.UP);
      return;
    }
    if (input.justPressed(GameInput.KEY_DOWN)) {
      if (navigation.panel() == Panel.CIRCUITS) navigation.applyCircuit(MenuAction.DOWN);
      else navigation.applyTable(MenuAction.DOWN);
      return;
    }
    if (!input.justPressed(GameInput.KEY_CONFIRM)) return;
    if (navigation.panel() == Panel.CIRCUITS) {
      MenuResult result = navigation.applyCircuit(MenuAction.CONFIRM);
      if (result.selectedId() != null) {
        // One read on explicit confirmation; this never writes or creates a candidate.
        query.select(result.selectedId());
      }
      return;
    }
    String action = navigation.applyTable(MenuAction.CONFIRM).selectedId();
    transitions.onTransitionRequested(HallOfFameNavigation.ACTION_PRACTICE.equals(action)
        ? ScreenTransitionRequest.START_STAGE_ONE
        : ScreenTransitionRequest.EXIT_HALL_OF_FAME);
  }

  private void handleInitialsInput() {
    if (input.justPressed(GameInput.KEY_LEFT)) initials.move(-1);
    else if (input.justPressed(GameInput.KEY_RIGHT)) initials.move(1);
    else if (input.justPressed(GameInput.KEY_UP)) initials.cycle(1);
    else if (input.justPressed(GameInput.KEY_DOWN)) initials.cycle(-1);
    else if (input.justPressed(GameInput.KEY_CONFIRM) && query.confirmPending(initials.initials())) {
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
    drawPanels();
    viewport.apply();
    camera.update();
    batch.setProjectionMatrix(camera.combined);
    batch.begin();
    drawCrispCentered(titleFont, "HALL OF FAME", WORLD_WIDTH / 2f, 566f, WHITE);
    drawCrispLeft(hintFont, "CIRCUITS", SIDEBAR_X + 16f, 496f, PANEL_BORDER);
    drawSidebarText();
    drawTableText();
    drawCrispCentered(hintFont, footerHelp(), WORLD_WIDTH / 2f, 52f, WHITE);
    batch.end();
  }

  private void drawPanels() {
    boolean blendWasEnabled = Gdx.gl.glIsEnabled(GL20.GL_BLEND);
    enableBlend(blendWasEnabled);
    shapes.setProjectionMatrix(camera.combined);
    shapes.begin(ShapeRenderer.ShapeType.Filled);
    shapes.setColor(PANEL);
    roundedRect(SIDEBAR_X, SIDEBAR_Y, SIDEBAR_WIDTH, SIDEBAR_HEIGHT, 12f, true);
    roundedRect(TABLE_X, TABLE_Y, TABLE_WIDTH, TABLE_HEIGHT, 12f, true);
    drawSelectedCircuitFill();
    drawRegisteredRowFill();
    drawTableActionFill();
    shapes.end();
    shapes.begin(ShapeRenderer.ShapeType.Line);
    shapes.setColor(navigation.panel() == Panel.CIRCUITS ? CYAN : PANEL_BORDER);
    roundedRect(SIDEBAR_X, SIDEBAR_Y, SIDEBAR_WIDTH, SIDEBAR_HEIGHT, 12f, false);
    shapes.setColor(navigation.panel() == Panel.TABLE ? CYAN : PANEL_BORDER);
    roundedRect(TABLE_X, TABLE_Y, TABLE_WIDTH, TABLE_HEIGHT, 12f, false);
    drawFocusOutline();
    drawTableActionOutline();
    shapes.end();
    restoreBlend(blendWasEnabled);
  }

  private void drawSelectedCircuitFill() {
    List<MenuOption> options = navigation.circuitOptions();
    int start = navigation.visibleStart();
    int end = navigation.visibleEnd();
    for (int i = start; i < end; i++) {
      if (!navigation.isSelected(options.get(i).id())) continue;
      float y = sidebarRowY(i - start);
      shapes.setColor(SELECTED_FILL);
      shapes.rect(SIDEBAR_X + 10f, y, SIDEBAR_WIDTH - 20f, SIDEBAR_ROW_HEIGHT);
    }
  }

  private void drawFocusOutline() {
    List<MenuOption> options = navigation.circuitOptions();
    int start = navigation.visibleStart();
    int end = navigation.visibleEnd();
    for (int i = start; i < end; i++) {
      if (!navigation.isFocused(options.get(i).id())) continue;
      float y = sidebarRowY(i - start);
      shapes.setColor(navigation.panel() == Panel.CIRCUITS ? CYAN : MUTED);
      roundedRect(SIDEBAR_X + 8f, y - 1f, SIDEBAR_WIDTH - 16f,
          SIDEBAR_ROW_HEIGHT + 2f, 7f, false);
    }
  }

  private void drawRegisteredRowFill() {
    String registered = query.registeredId();
    if (registered == null) return;
    List<TrainingLapRecord> records = query.ranking().entries();
    for (int i = 0; i < records.size(); i++) {
      if (!registered.equals(records.get(i).id())) continue;
      float baseline = TABLE_ROWS_TOP - i * TABLE_ROW_STEP;
      shapes.setColor(ROW_HIGHLIGHT);
      shapes.rect(TABLE_X + 16f, baseline - 15f, TABLE_WIDTH - 32f, 22f);
    }
  }

  private void drawTableActionFill() {
    if (navigation.panel() != Panel.TABLE) return;
    shapes.setColor(SELECTED_FILL);
    shapes.rect(tableActionX(navigation.selectedActionId()) - 4f, 142f, 176f, 24f);
  }

  private void drawTableActionOutline() {
    if (navigation.panel() != Panel.TABLE) return;
    shapes.setColor(CYAN);
    roundedRect(tableActionX(navigation.selectedActionId()) - 4f, 142f, 176f, 24f, 6f, false);
  }

  private void drawSidebarText() {
    List<MenuOption> options = navigation.circuitOptions();
    int start = navigation.visibleStart();
    int end = navigation.visibleEnd();
    for (int i = start; i < end; i++) {
      MenuOption option = options.get(i);
      float baseline = baselineForRow(sidebarRowY(i - start));
      boolean selected = navigation.isSelected(option.id());
      boolean focused = navigation.isFocused(option.id());
      Color color = selected ? CYAN : focused ? WHITE : MUTED;
      if (selected) drawCrispLeft(hintFont, ">", SIDEBAR_X + 12f, baseline, CYAN);
      drawCrispLeft(hintFont, option.label(), SIDEBAR_X + 26f, baseline, color);
    }
    String window = (start + 1) + "-" + end + " / " + options.size();
    drawCrispCentered(hintFont, window, SIDEBAR_X + SIDEBAR_WIDTH / 2f,
        SIDEBAR_Y + 14f, MUTED);
  }

  private void drawTableText() {
    CircuitDescriptor circuit = query.selected();
    drawCrispLeft(titleFont, circuit.displayName(), TABLE_X + 20f, 494f, CYAN);
    drawCrispLeft(hintFont, "POS", TABLE_POS_X, 458f, PANEL_BORDER);
    drawCrispLeft(hintFont, "DRIVER", TABLE_DRIVER_X, 458f, PANEL_BORDER);
    drawCrispRight(hintFont, "LAP TIME", TABLE_TIME_RIGHT, 458f, PANEL_BORDER);

    List<TrainingLapRecord> records = query.ranking().entries();
    if (records.isEmpty()) {
      String empty = query.hasError() ? "RECORDS UNAVAILABLE" : "NO RECORDS YET";
      drawCrispCentered(hintFont, empty, TABLE_X + TABLE_WIDTH / 2f, 320f,
          query.hasError() ? AMBER : WHITE);
      if (!query.message().isBlank()) {
        drawCrispCentered(hintFont, query.message(), TABLE_X + TABLE_WIDTH / 2f, 292f, AMBER);
      }
    } else {
      for (int i = 0; i < records.size(); i++) {
        TrainingLapRecord row = records.get(i);
        float y = TABLE_ROWS_TOP - i * TABLE_ROW_STEP;
        boolean highlighted = row.id().equals(query.registeredId());
        Color color = highlighted ? CYAN : WHITE;
        drawCrispLeft(hintFont, String.format("%02d", i + 1), TABLE_POS_X, y, color);
        drawCrispLeft(hintFont, row.initials(), TABLE_DRIVER_X, y, color);
        drawCrispRight(hintFont, formatTime(row.durationMillis()), TABLE_TIME_RIGHT, y, color);
      }
      if (query.hasError() && !query.message().isBlank()) {
        drawCrispCentered(hintFont, query.message(), TABLE_X + TABLE_WIDTH / 2f, 112f, AMBER);
      }
    }

    drawTableAction(HallOfFameNavigation.ACTION_PRACTICE, "PRACTICE TRACK");
    drawTableAction(HallOfFameNavigation.ACTION_BACK, "MAIN MENU");
  }

  private void drawTableAction(String id, String label) {
    Color color = navigation.panel() == Panel.TABLE && id.equals(navigation.selectedActionId())
        ? CYAN : MUTED;
    drawCrispLeft(hintFont, label, tableActionX(id), 158f, color);
  }

  private void drawInitialsEntry() {
    drawCard(195f, 176f, 410f, 248f);
    PendingRecord pending = query.pending().orElseThrow();
    shapes.setProjectionMatrix(camera.combined);
    boolean blendWasEnabled = Gdx.gl.glIsEnabled(GL20.GL_BLEND);
    enableBlend(blendWasEnabled);
    shapes.begin(ShapeRenderer.ShapeType.Line);
    shapes.setColor(CYAN);
    for (int i = 0; i < TrainingInitialsEditor.LENGTH; i++) {
      if (initials.isSelected(i)) shapes.rect(WORLD_WIDTH / 2f - 66f + i * 49f, 252f, 35f, 38f);
    }
    shapes.end();
    restoreBlend(blendWasEnabled);
    viewport.apply();
    camera.update();
    batch.setProjectionMatrix(camera.combined);
    batch.begin();
    TrainingLapRecord candidate = pending.record();
    drawCrispCentered(titleFont, "NEW LAP RECORD", WORLD_WIDTH / 2f, 386f, CYAN);
    drawCrispCentered(hintFont, pending.circuit().displayName(), WORLD_WIDTH / 2f, 356f, CYAN);
    drawCrispCentered(hintFont, "ENTER YOUR INITIALS", WORLD_WIDTH / 2f, 330f, WHITE);
    drawCrispCentered(hintFont, formatTime(candidate.durationMillis()), WORLD_WIDTH / 2f, 302f,
        AMBER);
    float firstX = WORLD_WIDTH / 2f - 66f;
    for (int i = 0; i < TrainingInitialsEditor.LENGTH; i++) {
      float x = firstX + i * 49f;
      String letter = Character.toString(initials.letterAt(i));
      titleFont.setColor(initials.isSelected(i) ? CYAN : WHITE);
      layout.setText(titleFont, letter);
      titleFont.draw(batch, layout, Math.round(x + (35f - layout.width) / 2f),
          Math.round(252f + (38f + layout.height) / 2f));
    }
    drawCrispCentered(hintFont, "LEFT / RIGHT: POSITION    UP / DOWN: LETTER",
        WORLD_WIDTH / 2f, 222f, WHITE);
    drawCrispCentered(hintFont, "ENTER: SAVE", WORLD_WIDTH / 2f, 202f, WHITE);
    if (!query.message().isBlank() && !"NEW RECORD SAVED".equals(query.message())) {
      drawCrispCentered(hintFont, query.message(), WORLD_WIDTH / 2f, 184f, AMBER);
    }
    batch.end();
  }

  private String footerHelp() {
    if (navigation.panel() == Panel.CIRCUITS) {
      return "UP / DOWN FOCUS     ENTER LOAD     RIGHT TABLE     ESC MAIN MENU";
    }
    return "UP / DOWN ACTION     ENTER CONFIRM     LEFT CIRCUITS     ESC MAIN MENU";
  }

  private static float sidebarRowY(int visibleRow) {
    return SIDEBAR_ROWS_TOP - (visibleRow + 1) * SIDEBAR_ROW_HEIGHT
        - visibleRow * SIDEBAR_ROW_GAP;
  }

  private float baselineForRow(float y) {
    layout.setText(hintFont, "Ag");
    return Math.round(y + (SIDEBAR_ROW_HEIGHT + layout.height) / 2f);
  }

  private static float tableActionX(String actionId) {
    return HallOfFameNavigation.ACTION_PRACTICE.equals(actionId)
        ? TABLE_X + 30f : TABLE_X + 224f;
  }

  private boolean editingInitials() {
    return query.editingInitials();
  }

  private static String formatTime(long millis) {
    long minutes = millis / 60_000L;
    long seconds = (millis / 1_000L) % 60L;
    long remainder = millis % 1_000L;
    return String.format("%d:%02d.%03d", minutes, seconds, remainder);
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

  private void drawCard(float x, float y, float width, float height) {
    boolean blendWasEnabled = Gdx.gl.glIsEnabled(GL20.GL_BLEND);
    enableBlend(blendWasEnabled);
    shapes.setProjectionMatrix(camera.combined);
    shapes.begin(ShapeRenderer.ShapeType.Filled);
    shapes.setColor(PANEL);
    roundedRect(x, y, width, height, 12f, true);
    shapes.end();
    shapes.begin(ShapeRenderer.ShapeType.Line);
    shapes.setColor(PANEL_BORDER);
    roundedRect(x, y, width, height, 12f, false);
    shapes.end();
    restoreBlend(blendWasEnabled);
  }

  private void roundedRect(float x, float y, float width, float height, float radius,
      boolean filled) {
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
            cx + radius * MathUtils.cosDeg(angle + 9f),
            cy + radius * MathUtils.sinDeg(angle + 9f));
      }
    }
  }

  private static void enableBlend(boolean alreadyEnabled) {
    if (alreadyEnabled) return;
    Gdx.gl.glEnable(GL20.GL_BLEND);
    Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
  }

  private static void restoreBlend(boolean wasEnabled) {
    if (!wasEnabled) Gdx.gl.glDisable(GL20.GL_BLEND);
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
