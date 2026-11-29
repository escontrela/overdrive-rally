package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.Texture.TextureFilter;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.MathUtils;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import com.davidpe.overdriverally.infrastructure.gdx.VideoDisplaySettings;
import com.davidpe.overdriverally.infrastructure.gdx.VideoDisplaySettings.ApplyResult;
import com.davidpe.overdriverally.infrastructure.gdx.VideoDisplaySettings.DisplayCatalog;
import com.davidpe.overdriverally.infrastructure.gdx.VideoDisplaySettings.VideoMode;
import com.davidpe.overdriverally.infrastructure.gdx.VideoDisplaySettings.VideoState;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.application.menu.MenuAction;
import com.davidpe.overdriverally.application.menu.MenuResult;
import java.util.List;
import java.util.function.Consumer;

/** Video-only Settings screen; all screen replacement is requested through the composition root. */
public final class VideoSettingsScreen extends ScreenBase {
  public static final String TITLE = "SETTINGS";
  public static final String HELP = "UP / DOWN SELECT     ENTER APPLY     ESC BACK";
  public static final String EMPTY_CATALOG = "No hay modos disponibles para este monitor";

  private static final Color CLEAR_COLOR = new Color(0.015f, 0.025f, 0.07f, 1f);
  private static final float LIST_TOP = 360f;
  private static final float ROW_HEIGHT = 19f;
  private static final float RIGHT_COLUMN_X = 430f;
  private static final float CAMERA_TOP = 400f;
  private static final float CONTROLS_TOP = 285f;
  private static final Color PANEL_FILL = new Color(0.01f, 0.02f, 0.04f, 0.68f);
  private static final Color PANEL_EDGE = new Color(0.91f, 0.97f, 1f, 0.76f);
  private static final Color PANEL_ACCENT = new Color(0.02f, 0.82f, 0.91f, 0.92f);

  private final GameInput input;
  private final ScreenTransitionHandler transitions;
  private final VideoDisplaySettings videoSettings;
  private final ApplyResult startupRestore;
  private final Consumer<CameraDistance> cameraDistanceSaver;
  private final VideoSettingsMenuState menu = new VideoSettingsMenuState();
  private final Texture background = loadTexture(WelcomeScreen.BACKGROUND_PATH);
  private final Texture logo = loadTexture(WelcomeScreen.LOGO_PATH);
  private final ShapeRenderer shapes = new ShapeRenderer();
  private CameraDistance selectedCameraDistance;
  private String monitorName = "Monitor actual";
  private VideoState currentState;
  private String feedback = "";
  private boolean catalogLoaded;

  public VideoSettingsScreen(GameInput input, ScreenTransitionHandler transitions,
      VideoDisplaySettings videoSettings) {
    this(input, transitions, videoSettings, null);
  }

  public VideoSettingsScreen(GameInput input, ScreenTransitionHandler transitions,
      VideoDisplaySettings videoSettings, ApplyResult startupRestore) {
    this(input, transitions, videoSettings, startupRestore, CameraDistance.DEFAULT, distance -> {});
  }

  public VideoSettingsScreen(GameInput input, ScreenTransitionHandler transitions,
      VideoDisplaySettings videoSettings, ApplyResult startupRestore,
      CameraDistance selectedCameraDistance, Consumer<CameraDistance> cameraDistanceSaver) {
    this.input = input;
    this.transitions = transitions;
    this.videoSettings = videoSettings;
    this.startupRestore = startupRestore;
    this.selectedCameraDistance = selectedCameraDistance != null
        ? selectedCameraDistance : CameraDistance.DEFAULT;
    this.cameraDistanceSaver = cameraDistanceSaver != null ? cameraDistanceSaver : distance -> {};
    hintFont.getData().setScale(0.86f);
    hintFont.setUseIntegerPositions(true);
    hintFont.getRegion().getTexture().setFilter(TextureFilter.Nearest, TextureFilter.Nearest);
  }

  @Override
  public void show() {
    refreshCatalog();
    String startupMessage = startupFeedback(startupRestore);
    if (!startupMessage.isBlank()) feedback = startupMessage;
  }

  @Override
  public void render(float delta) {
    handleInput();
    beginFrame(CLEAR_COLOR);
    if (background != null) {
      batch.setColor(Color.WHITE);
      batch.draw(background, 0f, 0f, WORLD_WIDTH, WORLD_HEIGHT);
    }
    batch.end();
    drawPanels();
    batch.begin();
    drawContents();
    endFrame();
  }

  @Override
  protected void disposeExtra() {
    if (background != null) background.dispose();
    if (logo != null) logo.dispose();
    shapes.dispose();
  }

  VideoSettingsMenuState menuState() { return menu; }
  String feedback() { return feedback; }

  static String startupFeedback(ApplyResult result) {
    return result != null && !result.success() ? result.message() : "";
  }

  private void handleInput() {
    if (input.justPressed(GameInput.KEY_EXIT)) {
      menu.navigate(MenuAction.BACK);
      transitions.onTransitionRequested(ScreenTransitionRequest.EXIT_SETTINGS);
      return;
    }
    if (input.justPressed(GameInput.KEY_UP)) menu.navigate(MenuAction.UP);
    if (input.justPressed(GameInput.KEY_DOWN)) menu.navigate(MenuAction.DOWN);
    if (input.justPressed(GameInput.KEY_CONFIRM)) {
      MenuResult result = menu.navigate(MenuAction.CONFIRM);
      if (result.kind() == MenuResult.Kind.CONFIRMED) activateSelection();
    }
  }

  private void activateSelection() {
    switch (menu.consumeActivatedAction()) {
      case SELECT_MODE -> feedback = "Modo seleccionado. Pulsa ENTER en Aplicar.";
      case SELECT_CAMERA -> {
        CameraDistance requestedDistance = menu.selectedCameraDistance();
        try {
          cameraDistanceSaver.accept(requestedDistance);
          selectedCameraDistance = requestedDistance;
          feedback = "Distancia inicial " + selectedCameraDistance.displayName() + " guardada.";
        } catch (RuntimeException failure) {
          menu.restoreSelectedCameraDistance(selectedCameraDistance);
          feedback = "No se pudo guardar la distancia inicial.";
        }
      }
      case WINDOWED, FULLSCREEN -> feedback = menu.targetFullscreen()
          ? "Fullscreen seleccionado. Pulsa ENTER en Aplicar."
          : "Windowed seleccionado. Pulsa ENTER en Aplicar.";
      case APPLY -> applySelection();
      case REFRESH -> refreshCatalog();
      case BACK -> transitions.onTransitionRequested(ScreenTransitionRequest.EXIT_SETTINGS);
    }
  }

  private void applySelection() {
    ApplyResult result;
    if (menu.targetFullscreen()) {
      VideoMode selected = menu.selectedModeIndex() >= 0
          ? menu.modes().get(menu.selectedModeIndex()) : null;
      result = videoSettings.applyFullscreen(selected);
    } else {
      result = videoSettings.applyWindowed();
    }
    currentState = result.state();
    feedback = result.message();
    if (!result.success()) refreshCatalog();
  }

  private void refreshCatalog() {
    try {
      DisplayCatalog catalog = videoSettings.catalog();
      currentState = videoSettings.currentState();
      monitorName = catalog.monitorName();
      menu.replaceCatalog(catalog.modes(), currentState.fullscreen(), currentState.displayMode(),
          selectedCameraDistance);
      feedback = catalog.modes().isEmpty() ? EMPTY_CATALOG : "Lista actualizada.";
    } catch (RuntimeException failure) {
      currentState = null;
      monitorName = "Monitor actual";
      menu.replaceCatalog(List.of(), false, null, selectedCameraDistance);
      feedback = "No se pudo consultar el monitor; vuelve con ESC.";
    }
    catalogLoaded = true;
  }

  private void drawContents() {
    if (logo != null) batch.draw(logo, 320f, 519f, 160f, 53f);
    layout.setText(hintFont, TITLE);
    hintFont.setColor(Color.CYAN);
    hintFont.draw(batch, TITLE, Math.round((WORLD_WIDTH - layout.width) / 2f), 500f);
    hintFont.setColor(Color.CYAN);
    hintFont.draw(batch, "VIDEO", 42f, 435f);
    hintFont.setColor(Color.LIGHT_GRAY);
    hintFont.draw(batch, "Monitor: " + monitorName, 42f, 414f);
    hintFont.draw(batch, currentModeText(), 42f, 392f);

    int start = menu.pageStart();
    int end = menu.pageEnd();
    int modeCount = menu.modes().size();
    int cameraStart = modeCount;
    int controlStart = modeCount + menu.cameraEntryCount();
    if (!catalogLoaded) {
      hintFont.draw(batch, "Cargando catalogo...", 42f, LIST_TOP);
    } else if (modeCount == 0) {
      hintFont.setColor(Color.ORANGE);
      hintFont.draw(batch, EMPTY_CATALOG, 42f, LIST_TOP);
    } else {
      for (int index = start; index < end; index++) {
        boolean selected = menu.selectedEntry() == index;
        String label = displayLabel(menu.modes().get(index));
        drawRow(label, 42f, LIST_TOP - (index - start) * ROW_HEIGHT, selected);
      }
      if (menu.pageCount() > 1) {
        hintFont.draw(batch, "Pagina " + menu.pageNumber() + "/" + menu.pageCount(), 42f, 165f);
      }
    }

    // Keep the camera preference and display actions in a fixed right column. They stay visible
    // while the resolution list pages on the left, including when the catalog is empty.
    hintFont.setColor(Color.CYAN);
    hintFont.draw(batch, "CAMERA - DISTANCIA INICIAL", RIGHT_COLUMN_X, 435f);
    for (int i = 0; i < menu.cameraEntryCount(); i++) {
      int entry = cameraStart + i;
      boolean selected = menu.selectedEntry() == entry;
      drawRow(menu.entryLabel(entry), RIGHT_COLUMN_X, CAMERA_TOP - i * ROW_HEIGHT, selected);
    }
    hintFont.setColor(Color.CYAN);
    hintFont.draw(batch, "PANTALLA", RIGHT_COLUMN_X, 310f);
    for (int i = 0; i < menu.controlCount(); i++) {
      int entry = controlStart + i;
      boolean selected = menu.selectedEntry() == entry;
      drawRow(menu.entryLabel(entry), RIGHT_COLUMN_X, CONTROLS_TOP - i * ROW_HEIGHT, selected);
    }

    if (!feedback.isBlank()) {
      hintFont.setColor(Color.YELLOW);
      hintFont.draw(batch, feedback, 32f, 78f);
    }
    hintFont.setColor(Color.LIGHT_GRAY);
    hintFont.draw(batch, HELP, 32f, 46f);
  }

  private void drawRow(String text, float x, float baseline, boolean selected) {
    hintFont.setColor(selected ? Color.CYAN : Color.WHITE);
    hintFont.draw(batch, (selected ? "> " : "  ") + text, x, baseline);
  }

  private String currentModeText() {
    if (currentState == null) return "Modo: no disponible";
    if (currentState.fullscreen() && currentState.displayMode() != null) {
      return "Modo: Fullscreen " + displayLabel(currentState.displayMode());
    }
    return "Modo: Windowed " + currentState.windowWidth() + " x " + currentState.windowHeight();
  }

  /** The default BitmapFont does not contain the multiplication glyph; keep labels readable. */
  private static String displayLabel(VideoMode mode) {
    return mode.label().replace(" × ", " x ");
  }

  private void drawPanels() {
    Gdx.gl.glEnable(GL20.GL_BLEND);
    Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
    shapes.setProjectionMatrix(camera.combined);
    shapes.begin(ShapeRenderer.ShapeType.Filled);
    shapes.setColor(0f, 0.01f, 0.025f, 0.17f);
    shapes.rect(0f, 0f, WORLD_WIDTH, WORLD_HEIGHT);
    shapes.setColor(PANEL_FILL);
    roundedPanel(22f, 95f, 378f, 360f, 10f, true);
    roundedPanel(410f, 95f, 368f, 360f, 10f, true);
    shapes.setColor(PANEL_ACCENT);
    shapes.rect(36f, 424f, 4f, 13f);
    shapes.rect(422f, 424f, 4f, 13f);
    shapes.end();
    shapes.begin(ShapeRenderer.ShapeType.Line);
    shapes.setColor(PANEL_EDGE);
    roundedPanel(22f, 95f, 378f, 360f, 10f, false);
    roundedPanel(410f, 95f, 368f, 360f, 10f, false);
    shapes.end();
    Gdx.gl.glDisable(GL20.GL_BLEND);
  }

  private void roundedPanel(float x, float y, float width, float height, float radius,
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
    roundedCorner(x + radius, y + radius, radius, 180f, filled);
    roundedCorner(x + width - radius, y + radius, radius, 270f, filled);
    roundedCorner(x + width - radius, y + height - radius, radius, 0f, filled);
    roundedCorner(x + radius, y + height - radius, radius, 90f, filled);
  }

  private void roundedCorner(float cx, float cy, float radius, float start, boolean filled) {
    if (filled) {
      shapes.arc(cx, cy, radius, start, 90f, 8);
      return;
    }
    for (int i = 0; i < 10; i++) {
      float angle = start + i * 9f;
      shapes.line(cx + radius * MathUtils.cosDeg(angle), cy + radius * MathUtils.sinDeg(angle),
          cx + radius * MathUtils.cosDeg(angle + 9f), cy + radius * MathUtils.sinDeg(angle + 9f));
    }
  }

  private static Texture loadTexture(String path) {
    try {
      Texture texture = new Texture(Gdx.files.internal(path));
      texture.setFilter(TextureFilter.Linear, TextureFilter.Linear);
      return texture;
    } catch (RuntimeException failure) {
      if (Gdx.app != null) Gdx.app.error("VideoSettingsScreen", "Could not load " + path, failure);
      return null;
    }
  }
}
