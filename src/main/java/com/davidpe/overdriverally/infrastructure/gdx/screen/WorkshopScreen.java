package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.Texture.TextureFilter;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector2;
import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.application.garage.CarDescriptor;
import com.davidpe.overdriverally.application.garage.CarSelectionSaver;
import com.davidpe.overdriverally.application.garage.GamePerformance;
import com.davidpe.overdriverally.application.garage.WorkshopState;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.AstraSpriteLayout;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Workshop (OVE-172/174): one tab per car showing the front, side and top views of the same body
 * together with its technical sheet, on the delivered workshop background. The top view is the
 * straight normal frame of the driving atlas, cropped to its visible silhouette so the cell
 * padding does not shrink it.
 *
 * <p>Three states stay visually distinct: the open tab (filled), the focused element (cyan
 * outline, moved with Up/Down or the mouse, opened with Left/Right or a click) and the confirmed
 * active car (ACTIVO badge). Only SELECCIONAR (or Enter on it) persists a new active car through
 * the injected saver; exploring tabs or leaving with Esc/VOLVER changes nothing. The screen owns
 * the background and every view texture it loads and releases them in {@code disposeExtra()}.
 */
public final class WorkshopScreen extends ScreenBase {

  public static final String BACKGROUND_PATH = "assets/images/ui/garage/workshop-background-v1.jpg";
  public static final String TITLE = "TALLER";
  public static final String SELECT_LABEL = "SELECCIONAR";
  public static final String SELECTED_LABEL = "SELECCIONADO";
  public static final String BACK_LABEL = "VOLVER";

  private static final Color PANEL = new Color(0.008f, 0.018f, 0.035f, 0.86f);
  private static final Color VIEWS_PANEL = new Color(0.10f, 0.12f, 0.15f, 0.62f);
  private static final Color PANEL_BORDER = new Color(0.78f, 0.93f, 0.98f, 0.8f);
  private static final Color CYAN = new Color(0.02f, 0.88f, 0.96f, 1f);
  private static final Color OPEN_FILL = new Color(0.02f, 0.48f, 0.58f, 0.45f);
  private static final Color AMBER = new Color(1f, 0.55f, 0.08f, 0.95f);
  private static final Color SELECT_READY = new Color(0.55f, 0.30f, 0.05f, 0.92f);
  private static final Color SELECT_DONE = new Color(0.05f, 0.35f, 0.22f, 0.92f);
  private static final Color WHITE = new Color(1f, 1f, 1f, 0.98f);
  private static final Color MUTED = new Color(0.78f, 0.86f, 0.9f, 0.82f);

  private static final float TAB_Y = 498f;
  private static final float TAB_HEIGHT = 42f;
  private static final float TAB_WIDTH = 336f;
  private static final float TAB_ASTRA_X = 48f;
  private static final float TAB_PORSCHE_X = 416f;

  private static final float PANEL_X = 48f;
  private static final float PANEL_Y = 118f;
  private static final float PANEL_WIDTH = 704f;
  private static final float PANEL_HEIGHT = 362f;

  private static final float VIEWS_X = 64f;
  private static final float VIEWS_Y = 252f;
  private static final float VIEWS_WIDTH = 436f;
  private static final float VIEWS_HEIGHT = 220f;

  private static final float SPEC_X = 516f;
  private static final float SPEC_Y = 252f;
  private static final float SPEC_WIDTH = 220f;
  private static final float SPEC_HEIGHT = 220f;

  private static final float SELECT_X = 64f;
  private static final float BACK_X = 436f;
  private static final float BUTTON_Y = 176f;
  private static final float BUTTON_WIDTH = 300f;
  private static final float BUTTON_HEIGHT = 46f;

  private static final String FOOTER_KEYS =
      "IZQ/DER: PESTANA   ARRIBA/ABAJO: FOCO   ENTER: CONFIRMAR   ESC: VOLVER";
  private static final String FOOTER_MOUSE =
      "RATON: ELEGIR PESTANA, SELECCIONAR O VOLVER";

  private final GameInput input;
  private final ScreenTransitionHandler transitions;
  private final WorkshopState state;
  private final CarSelectionSaver saver;
  private final ShapeRenderer shapes = new ShapeRenderer();
  private final Texture background;
  private final List<CarViews> views = new ArrayList<>();
  private final Vector2 pointerWorld = new Vector2();
  private int lastMouseX = Integer.MIN_VALUE;
  private int lastMouseY = Integer.MIN_VALUE;
  private String statusMessage = "";

  private static final class CarViews {
    private final Texture front;
    private final Texture side;
    private final Texture topAtlas;
    private final TextureRegion frontRegion;
    private final TextureRegion sideRegion;
    private final TextureRegion topRegion;

    private CarViews(CarDescriptor car) {
      this.front = loadTexture(car.frontPath());
      this.side = loadTexture(car.sidePath());
      this.topAtlas = loadTexture(car.drivingArt().normalPath());
      this.frontRegion = front == null ? null : new TextureRegion(front);
      this.sideRegion = side == null ? null : new TextureRegion(side);
      if (topAtlas != null) {
        // Crop to the straight pose visible silhouette so cell padding does not shrink it.
        AstraSpriteLayout.VisibleBoundsPx bounds = car.drivingArt().layout()
            .visibleBoundsPx(Astra.SteeringPose.STRAIGHT);
        this.topRegion = new TextureRegion(topAtlas,
            bounds.minX(), bounds.minY(), bounds.widthPx(), bounds.heightPx());
      } else {
        this.topRegion = null;
      }
    }

    private void dispose() {
      if (front != null) front.dispose();
      if (side != null) side.dispose();
      if (topAtlas != null) topAtlas.dispose();
    }
  }

  public WorkshopScreen(GameInput input, ScreenTransitionHandler transitions,
      CarCatalog catalog, CarDescriptor activeCar, CarSelectionSaver saver) {
    this.input = input;
    this.transitions = transitions;
    this.state = new WorkshopState(catalog.cars(),
        activeCar != null ? activeCar.id() : catalog.defaultCar().id());
    this.saver = saver;
    this.background = loadTexture(BACKGROUND_PATH);
    for (CarDescriptor car : catalog.cars()) {
      views.add(new CarViews(car));
    }
    titleFont.getData().setScale(1.6f);
    hintFont.getData().setScale(1f);
    titleFont.setUseIntegerPositions(true);
    hintFont.setUseIntegerPositions(true);
    titleFont.getRegion().getTexture().setFilter(TextureFilter.Nearest, TextureFilter.Nearest);
    hintFont.getRegion().getTexture().setFilter(TextureFilter.Nearest, TextureFilter.Nearest);
  }

  /** Pure navigation state (open tab vs active car vs focus) for diagnostics/tests. */
  public WorkshopState state() { return state; }

  public String openCarId() { return state.openCarId(); }

  public String activeCarId() { return state.activeCarId(); }

  public String statusMessage() { return statusMessage; }

  /** Tab rectangle {@code [x, y, width, height]} for a catalog index (mouse hit tests). */
  public static float[] tabRect(int carIndex) {
    float x = carIndex == 0 ? TAB_ASTRA_X : TAB_PORSCHE_X;
    return new float[] {x, TAB_Y, TAB_WIDTH, TAB_HEIGHT};
  }

  public static float[] selectRect() {
    return new float[] {SELECT_X, BUTTON_Y, BUTTON_WIDTH, BUTTON_HEIGHT};
  }

  public static float[] backRect() {
    return new float[] {BACK_X, BUTTON_Y, BUTTON_WIDTH, BUTTON_HEIGHT};
  }

  static boolean contains(float[] rect, float x, float y) {
    return x >= rect[0] && x <= rect[0] + rect[2] && y >= rect[1] && y <= rect[1] + rect[3];
  }

  @Override
  public void render(float delta) {
    handleInput();
    drawBackground();
    drawPanels();
    drawViewsAndText();
  }

  private void handleInput() {
    if (input.justPressed(GameInput.KEY_EXIT)) {
      transitions.onTransitionRequested(ScreenTransitionRequest.EXIT_WORKSHOP);
      return;
    }
    handlePointer();
    if (input.justPressed(GameInput.KEY_LEFT)) {
      state.openAdjacentTab(-1);
    } else if (input.justPressed(GameInput.KEY_RIGHT)) {
      state.openAdjacentTab(1);
    } else if (input.justPressed(GameInput.KEY_UP)) {
      state.moveFocus(-1);
    } else if (input.justPressed(GameInput.KEY_DOWN)) {
      state.moveFocus(1);
    } else if (input.justPressed(GameInput.KEY_CONFIRM)) {
      activateFocused();
    }
  }

  private void handlePointer() {
    int rawX = input.mouseX();
    int rawY = input.mouseY();
    boolean moved = rawX != lastMouseX || rawY != lastMouseY;
    lastMouseX = rawX;
    lastMouseY = rawY;
    if (!moved && !input.mouseJustClicked()) return;
    viewport.unproject(pointerWorld.set(rawX, rawY));
    float x = pointerWorld.x;
    float y = pointerWorld.y;
    if (input.mouseJustClicked()) {
      for (int i = 0; i < state.cars().size(); i++) {
        if (contains(tabRect(i), x, y)) {
          state.openCar(state.cars().get(i).id());
          return;
        }
      }
      if (contains(selectRect(), x, y)) {
        attemptConfirm();
        return;
      }
      if (contains(backRect(), x, y)) {
        transitions.onTransitionRequested(ScreenTransitionRequest.EXIT_WORKSHOP);
      }
      return;
    }
    // Hover only moves focus (distinct from the open tab), and only while the pointer moves.
    for (int i = 0; i < state.cars().size(); i++) {
      if (contains(tabRect(i), x, y)) {
        state.setFocusIndex(i);
        return;
      }
    }
    if (contains(selectRect(), x, y)) {
      state.setFocusIndex(state.cars().size());
    } else if (contains(backRect(), x, y)) {
      state.setFocusIndex(state.cars().size() + 1);
    }
  }

  private void activateFocused() {
    if (state.isSelectFocused()) {
      attemptConfirm();
    } else if (state.isBackFocused()) {
      transitions.onTransitionRequested(ScreenTransitionRequest.EXIT_WORKSHOP);
    } else {
      state.focusedCarId().ifPresent(state::openCar);
    }
  }

  private void attemptConfirm() {
    CarDescriptor open = state.openCar();
    if (state.openIsActive()) {
      statusMessage = open.label() + " ya es el coche activo";
      return;
    }
    try {
      saver.save(open.id());
    } catch (RuntimeException failure) {
      statusMessage = "No se pudo guardar la seleccion";
      return;
    }
    state.confirmActive();
    statusMessage = open.label() + " seleccionado";
  }

  private void drawBackground() {
    beginFrame(Color.BLACK);
    if (background != null) {
      batch.setColor(Color.WHITE);
      batch.draw(background, 0f, 0f, WORLD_WIDTH, WORLD_HEIGHT);
    }
    endFrame();
  }

  private void drawPanels() {
    boolean blendWasEnabled = Gdx.gl.glIsEnabled(GL20.GL_BLEND);
    enableBlend(blendWasEnabled);
    shapes.setProjectionMatrix(camera.combined);
    shapes.begin(ShapeRenderer.ShapeType.Filled);
    shapes.setColor(PANEL);
    roundedRect(PANEL_X, PANEL_Y, PANEL_WIDTH, PANEL_HEIGHT, 12f, true);
    shapes.setColor(VIEWS_PANEL);
    roundedRect(VIEWS_X, VIEWS_Y, VIEWS_WIDTH, VIEWS_HEIGHT, 10f, true);
    shapes.setColor(PANEL);
    roundedRect(SPEC_X, SPEC_Y, SPEC_WIDTH, SPEC_HEIGHT, 10f, true);
    for (int i = 0; i < state.cars().size(); i++) {
      float[] rect = tabRect(i);
      shapes.setColor(state.isOpen(state.cars().get(i).id()) ? OPEN_FILL : PANEL);
      roundedRect(rect[0], rect[1], rect[2], rect[3], 9f, true);
      if (state.isActive(state.cars().get(i).id())) {
        shapes.setColor(AMBER);
        shapes.rect(rect[0] + 10f, rect[1] + 3f, rect[2] - 20f, 4f);
      }
    }
    shapes.setColor(state.openIsActive() ? SELECT_DONE : SELECT_READY);
    roundedRect(SELECT_X, BUTTON_Y, BUTTON_WIDTH, BUTTON_HEIGHT, 9f, true);
    shapes.setColor(PANEL);
    roundedRect(BACK_X, BUTTON_Y, BUTTON_WIDTH, BUTTON_HEIGHT, 9f, true);
    shapes.end();

    shapes.begin(ShapeRenderer.ShapeType.Line);
    shapes.setColor(PANEL_BORDER);
    roundedRect(PANEL_X, PANEL_Y, PANEL_WIDTH, PANEL_HEIGHT, 12f, false);
    roundedRect(VIEWS_X, VIEWS_Y, VIEWS_WIDTH, VIEWS_HEIGHT, 10f, false);
    roundedRect(SPEC_X, SPEC_Y, SPEC_WIDTH, SPEC_HEIGHT, 10f, false);
    for (int i = 0; i < state.cars().size(); i++) {
      float[] rect = tabRect(i);
      shapes.setColor(PANEL_BORDER);
      roundedRect(rect[0], rect[1], rect[2], rect[3], 9f, false);
    }
    shapes.setColor(PANEL_BORDER);
    roundedRect(SELECT_X, BUTTON_Y, BUTTON_WIDTH, BUTTON_HEIGHT, 9f, false);
    roundedRect(BACK_X, BUTTON_Y, BUTTON_WIDTH, BUTTON_HEIGHT, 9f, false);
    drawFocusOutlines();
    shapes.end();
    restoreBlend(blendWasEnabled);
  }

  private void drawFocusOutlines() {
    shapes.setColor(CYAN);
    for (int i = 0; i < state.cars().size(); i++) {
      if (!state.isTabFocused(state.cars().get(i).id())) continue;
      float[] rect = tabRect(i);
      roundedRect(rect[0] - 3f, rect[1] - 3f, rect[2] + 6f, rect[3] + 6f, 11f, false);
    }
    if (state.isSelectFocused()) {
      roundedRect(SELECT_X - 3f, BUTTON_Y - 3f, BUTTON_WIDTH + 6f, BUTTON_HEIGHT + 6f, 11f, false);
    }
    if (state.isBackFocused()) {
      roundedRect(BACK_X - 3f, BUTTON_Y - 3f, BUTTON_WIDTH + 6f, BUTTON_HEIGHT + 6f, 11f, false);
    }
  }

  private void drawViewsAndText() {
    viewport.apply();
    camera.update();
    batch.setProjectionMatrix(camera.combined);
    CarDescriptor open = state.openCar();
    int openIndex = indexOfOpen();
    CarViews carViews = openIndex >= 0 ? views.get(openIndex) : null;

    batch.begin();
    if (carViews != null) {
      // Front / top / side columns inside the views panel (labels drawn below the images).
      drawFit(carViews.frontRegion, 72f, 296f, 120f, 140f);
      drawFit(carViews.topRegion, 204f, 284f, 100f, 164f);
      drawFit(carViews.sideRegion, 316f, 336f, 176f, 100f);
    }
    batch.end();

    batch.begin();
    drawCrispCentered(titleFont, TITLE, WORLD_WIDTH / 2f, 558f, WHITE);
    for (int i = 0; i < state.cars().size(); i++) {
      float[] rect = tabRect(i);
      CarDescriptor car = state.cars().get(i);
      boolean openTab = state.isOpen(car.id());
      drawCrispCentered(hintFont, car.label().toUpperCase(Locale.ROOT),
          rect[0] + rect[2] / 2f, rect[1] + 27f, openTab ? WHITE : MUTED);
      if (state.isActive(car.id())) {
        drawCrispRightScaled(0.62f, "ACTIVO", rect[0] + rect[2] - 12f, rect[1] + 25f, AMBER);
      }
    }
    if (carViews != null) {
      drawCrispCentered(hintFont, "FRONTAL", 132f, 272f, MUTED);
      drawCrispCentered(hintFont, "CENITAL", 254f, 272f, MUTED);
      drawCrispCentered(hintFont, "LATERAL", 404f, 272f, MUTED);
    }
    drawSpecText(open);
    drawCrispCentered(hintFont, state.openIsActive() ? SELECTED_LABEL : SELECT_LABEL,
        SELECT_X + BUTTON_WIDTH / 2f, BUTTON_Y + 30f, WHITE);
    drawCrispCentered(hintFont, BACK_LABEL, BACK_X + BUTTON_WIDTH / 2f, BUTTON_Y + 30f, WHITE);
    if (!statusMessage.isBlank()) {
      drawCrispCentered(hintFont, statusMessage, WORLD_WIDTH / 2f, 150f, AMBER);
    }
    drawCrispCentered(hintFont, FOOTER_KEYS, WORLD_WIDTH / 2f, 48f, WHITE);
    drawCrispCentered(hintFont, FOOTER_MOUSE, WORLD_WIDTH / 2f, 26f, MUTED);
    batch.end();
    hintFont.getData().setScale(1f);
  }

  private int indexOfOpen() {
    for (int i = 0; i < state.cars().size(); i++) {
      if (state.cars().get(i).id().equals(state.openCarId())) return i;
    }
    return -1;
  }

  private void drawSpecText(CarDescriptor car) {
    float x = SPEC_X + 14f;
    float y = SPEC_Y + SPEC_HEIGHT - 22f;
    drawLeftScaled(1.25f, car.label(), x, y, CYAN);
    y -= 19f;
    drawLeftScaled(0.72f, car.variantNote(), x, y, MUTED);
    y -= 17f;
    if (state.openIsActive()) {
      drawLeftScaled(0.9f, "Coche activo", x, y, CYAN);
    } else {
      drawLeftScaled(0.9f, "Activo: " + state.activeCar().label(), x, y, AMBER);
    }
    y -= 22f;
    drawLeftScaled(1f, "Dimensiones", x, y, CYAN);
    y -= 18f;
    drawLeftScaled(0.9f, car.dimensionsText(), x, y, WHITE);
    if (car.wheelbaseMm() != null) {
      y -= 17f;
      drawLeftScaled(0.9f, "Distancia entre ejes: " + car.wheelbaseMm() + " mm", x, y, WHITE);
    }
    if (car.weightKg() != null) {
      y -= 17f;
      drawLeftScaled(0.9f, "Peso (DIN): " + car.weightKg() + " kg", x, y, WHITE);
    }
    y -= 22f;
    drawLeftScaled(1f, "Prestaciones en juego", x, y, CYAN);
    y -= 18f;
    drawLeftScaled(0.9f, "Velocidad maxima: " + GamePerformance.topSpeedText(), x, y, WHITE);
    y -= 17f;
    drawLeftScaled(0.9f, "0-100 km/h: " + GamePerformance.zeroTo100Text(), x, y, WHITE);
    y -= 17f;
    drawLeftScaled(0.9f, "Marchas adelante: " + GamePerformance.FORWARD_GEARS, x, y, WHITE);
  }

  private void drawFit(TextureRegion region, float x, float y, float width, float height) {
    if (region == null) return;
    drawFitRegion(region, x, y, width, height);
  }

  private void drawFitRegion(TextureRegion region, float x, float y, float width, float height) {
    float imageWidth = region.getRegionWidth();
    float imageHeight = region.getRegionHeight();
    if (imageWidth <= 0f || imageHeight <= 0f) return;
    float scale = Math.min(width / imageWidth, height / imageHeight);
    float drawnWidth = imageWidth * scale;
    float drawnHeight = imageHeight * scale;
    batch.setColor(Color.WHITE);
    batch.draw(region, x + (width - drawnWidth) / 2f, y + (height - drawnHeight) / 2f,
        drawnWidth, drawnHeight);
  }

  private void drawCrispCentered(BitmapFont font, CharSequence text, float centerX,
      float baselineY, Color color) {
    // Scales are set once in the constructor (title 1.6, hint 1); drawLeftScaled restores hint.
    font.setColor(color);
    layout.setText(font, text);
    font.draw(batch, layout, Math.round(centerX - layout.width / 2f), Math.round(baselineY));
  }

  private void drawCrispRightScaled(float scale, String text, float rightX, float baselineY,
      Color color) {
    drawLeftScaled(scale, text, rightX - measuredWidth(scale, text), baselineY, color);
  }

  private float measuredWidth(float scale, String text) {
    hintFont.getData().setScale(scale);
    layout.setText(hintFont, text);
    return layout.width;
  }

  private void drawLeftScaled(float scale, String text, float x, float baselineY, Color color) {
    hintFont.getData().setScale(scale);
    hintFont.setColor(color);
    layout.setText(hintFont, text);
    hintFont.draw(batch, layout, Math.round(x), Math.round(baselineY));
    hintFont.getData().setScale(1f);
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
            cx + radius * MathUtils.cosDeg(angle + 9f), cy + radius * MathUtils.sinDeg(angle + 9f));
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

  private static Texture loadTexture(String path) {
    try {
      Texture texture = new Texture(Gdx.files.internal(path));
      texture.setFilter(TextureFilter.Linear, TextureFilter.Linear);
      return texture;
    } catch (RuntimeException failure) {
      if (Gdx.app != null) Gdx.app.error("WorkshopScreen", "Could not load " + path, failure);
      return null;
    }
  }

  @Override
  protected void disposeExtra() {
    if (background != null) background.dispose();
    for (CarViews carViews : views) {
      carViews.dispose();
    }
    views.clear();
    shapes.dispose();
  }
}
