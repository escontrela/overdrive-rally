package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.Texture.TextureFilter;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.MathUtils;
import com.davidpe.overdriverally.application.menu.MenuAction;
import com.davidpe.overdriverally.application.menu.MenuModel;
import com.davidpe.overdriverally.application.menu.MenuOption;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;

/** Compact arcade welcome menu. The screen owns its artwork and render resources. */
public final class WelcomeScreen extends ScreenBase {

  public static final String BACKGROUND_PATH = "assets/images/screens/welcome-background-v1.png";
  public static final String LOGO_PATH = "assets/images/ui/overdrive-rally-logo-v1.png";
  public static final String TITLE = "Overdrive Rally";
  public static final String PRACTICE = "PRACTICE TRACK";
  public static final String WORKSHOP = "TALLER";
  public static final String HALL_OF_FAME = "HALL OF FAME";
  public static final String SETTINGS = "SETTINGS";
  public static final String HELP = "UP / DOWN SELECT     ENTER CONFIRM";
  public static final String SHORTCUTS = "H HALL OF FAME     Y PRACTICE     T TALLER     F1 SETTINGS";

  private static final float PANEL_X = 238f;
  private static final float PANEL_Y = 66f;
  private static final float PANEL_WIDTH = 324f;
  // Four rows at 34 + 6 gap plus 14 padding top/bottom (OVE-172 adds TALLER).
  private static final float PANEL_HEIGHT = 182f;
  private static final float ROW_X = PANEL_X + 14f;
  private static final float ROW_WIDTH = PANEL_WIDTH - 28f;
  private static final float ROW_HEIGHT = 34f;
  private static final float ROW_GAP = 6f;
  private static final Color PANEL_FILL = new Color(0.015f, 0.025f, 0.04f, 0.76f);
  private static final Color PANEL_EDGE = new Color(0.92f, 0.97f, 1f, 0.74f);
  private static final Color SELECTED = new Color(0.03f, 0.88f, 0.96f, 0.96f);
  private static final Color IDLE = new Color(1f, 0.55f, 0.08f, 0.92f);

  private final GameInput input;
  private final ScreenTransitionHandler transitions;
  private final Texture background;
  private final Texture logo;
  private final ShapeRenderer shapes = new ShapeRenderer();
  private final MenuModel menu = new MenuModel(java.util.List.of(
      new MenuOption("practice", PRACTICE),
      new MenuOption("workshop", WORKSHOP),
      new MenuOption("hall-of-fame", HALL_OF_FAME),
      new MenuOption("settings", SETTINGS)), 4);

  public WelcomeScreen(GameInput input, ScreenTransitionHandler transitions) {
    this.input = input;
    this.transitions = transitions;
    this.background = loadTexture(BACKGROUND_PATH);
    this.logo = loadTexture(LOGO_PATH);
    hintFont.getData().setScale(1f);
    hintFont.setUseIntegerPositions(true);
    hintFont.getRegion().getTexture().setFilter(TextureFilter.Nearest, TextureFilter.Nearest);
  }

  /** Currently focused menu option id (diagnostics/tests; interaction still goes through input). */
  public String selectedMenuId() {
    return menu.selectedId();
  }

  @Override
  public void render(float delta) {
    if (input.justPressed(GameInput.KEY_HALL_OF_FAME)) {
      transitions.onTransitionRequested(ScreenTransitionRequest.OPEN_HALL_OF_FAME);
      return;
    }
    if (input.justPressed(GameInput.KEY_SETTINGS)) {
      transitions.onTransitionRequested(ScreenTransitionRequest.OPEN_SETTINGS);
      return;
    }
    if (input.justPressed(GameInput.KEY_WORKSHOP)) {
      transitions.onTransitionRequested(ScreenTransitionRequest.OPEN_WORKSHOP);
      return;
    }
    if (input.justPressed(GameInput.KEY_START)) {
      transitions.onTransitionRequested(ScreenTransitionRequest.START_STAGE_ONE);
      return;
    }
    if (input.justPressed(GameInput.KEY_UP)) {
      menu.apply(MenuAction.UP);
    } else if (input.justPressed(GameInput.KEY_DOWN)) {
      menu.apply(MenuAction.DOWN);
    } else if (input.justPressed(GameInput.KEY_CONFIRM)) {
      String selectedId = menu.apply(MenuAction.CONFIRM).selectedId();
      ScreenTransitionRequest request = switch (selectedId) {
        case "practice" -> ScreenTransitionRequest.START_STAGE_ONE;
        case "workshop" -> ScreenTransitionRequest.OPEN_WORKSHOP;
        case "hall-of-fame" -> ScreenTransitionRequest.OPEN_HALL_OF_FAME;
        default -> ScreenTransitionRequest.OPEN_SETTINGS;
      };
      transitions.onTransitionRequested(request);
      return;
    }

    beginFrame(Color.BLACK);
    batch.setColor(Color.WHITE);
    if (background != null) batch.draw(background, 0f, 0f, WORLD_WIDTH, WORLD_HEIGHT);
    if (logo != null) batch.draw(logo, 258f, 405f, 284f, 108f);
    endFrame();

    drawMenuPanel();
    viewport.apply();
    camera.update();
    batch.setProjectionMatrix(camera.combined);
    batch.begin();
    for (int row = 0; row < menu.options().size(); row++) {
      drawMenuText(menu.options().get(row).label(), row);
    }
    drawCenteredLine(HELP, 46f);
    drawCenteredLine(SHORTCUTS, 24f);
    batch.end();
  }

  private void drawCenteredLine(String text, float baselineY) {
    layout.setText(hintFont, text);
    hintFont.setColor(Color.WHITE);
    hintFont.draw(batch, text, Math.round((WORLD_WIDTH - layout.width) / 2f), baselineY);
  }

  private void drawMenuText(String text, int row) {
    float y = rowY(row);
    layout.setText(hintFont, text);
    float x = Math.round((WORLD_WIDTH - layout.width) / 2f);
    float baseline = Math.round(y + (ROW_HEIGHT + layout.height) / 2f);
    hintFont.setColor(Color.WHITE);
    hintFont.draw(batch, text, x, baseline);
  }

  private static float rowY(int row) {
    return PANEL_Y + PANEL_HEIGHT - 14f - (row + 1) * ROW_HEIGHT - row * ROW_GAP;
  }

  @Override
  protected void disposeExtra() {
    if (background != null) background.dispose();
    if (logo != null) logo.dispose();
    shapes.dispose();
  }

  private void drawMenuPanel() {
    Gdx.gl.glEnable(GL20.GL_BLEND);
    Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
    shapes.setProjectionMatrix(camera.combined);
    shapes.begin(ShapeRenderer.ShapeType.Filled);
    shapes.setColor(PANEL_FILL);
    roundedRect(PANEL_X, PANEL_Y, PANEL_WIDTH, PANEL_HEIGHT, 10f, true);
    for (int i = 0; i < menu.options().size(); i++) {
      float y = rowY(i);
      shapes.setColor(i == menu.selectedIndex() ? SELECTED : IDLE);
      shapes.rect(ROW_X + 4f, y + 8f, 3f, ROW_HEIGHT - 16f);
    }
    shapes.end();
    shapes.begin(ShapeRenderer.ShapeType.Line);
    shapes.setColor(PANEL_EDGE);
    roundedRect(PANEL_X, PANEL_Y, PANEL_WIDTH, PANEL_HEIGHT, 10f, false);
    for (int i = 0; i < menu.options().size(); i++) {
      if (i != menu.selectedIndex()) continue;
      float y = rowY(i);
      roundedRect(ROW_X, y, ROW_WIDTH, ROW_HEIGHT, 7f, false);
    }
    shapes.end();
    Gdx.gl.glDisable(GL20.GL_BLEND);
  }

  /** Shared rounded perimeter for the translucent fill and fine HUD-style border. */
  private void roundedRect(float x, float y, float width, float height, float radius, boolean filled) {
    if (filled) {
      shapes.rect(x + radius, y, width - radius * 2f, height);
      shapes.rect(x, y + radius, radius, height - radius * 2f);
      shapes.rect(x + width - radius, y + radius, radius, height - radius * 2f);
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

  private static Texture loadTexture(String path) {
    try {
      Texture texture = new Texture(Gdx.files.internal(path));
      texture.setFilter(TextureFilter.Linear, TextureFilter.Linear);
      return texture;
    } catch (RuntimeException failure) {
      if (Gdx.app != null) Gdx.app.error("WelcomeScreen", "Could not load " + path, failure);
      return null;
    }
  }
}
