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
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Garage (OVE-172/174): a compact left sidebar vehicle selector beside the large front and
 * side views of the browsed car, together with a polished technical-information panel, on the
 * delivered workshop background. The top-down driving atlas is intentionally not shown here:
 * it belongs to Stage 1 gameplay only and is loaded there from the same {@code ArtSet}; this
 * screen never loads it. The two previews share one floor line at the bottom of the views
 * panel (their preview boxes are roughly equal in prominence, scaled to fit without distortion).
 *
 * <p>Three states stay visually distinct: the open vehicle (filled sidebar entry), the focused
 * element (cyan outline, moved with Up/Down or the mouse, opened with Left/Right or a click)
 * and the confirmed active car (amber accent plus the sidebar active-car summary). Only SELECT
 * (or Enter on it) persists a new active car through the injected saver; browsing vehicles or
 * leaving with Esc changes nothing and there is no visible Back button. The screen owns the
 * background and the front/side view textures it loads and releases them in {@code disposeExtra()}.
 */
public final class WorkshopScreen extends ScreenBase {

  public static final String BACKGROUND_PATH = "assets/images/ui/garage/workshop-background-v1.jpg";
  public static final String TITLE = "GARAGE";
  public static final String SELECT_LABEL = "SELECT";
  public static final String SELECTED_LABEL = "SELECTED";

  private static final Color PANEL = new Color(0.008f, 0.018f, 0.035f, 0.86f);
  private static final Color VIEWS_PANEL = new Color(0.10f, 0.12f, 0.15f, 0.62f);
  private static final Color ENTRY = new Color(0.04f, 0.07f, 0.10f, 0.88f);
  private static final Color PANEL_BORDER = new Color(0.78f, 0.93f, 0.98f, 0.8f);
  private static final Color DIVIDER = new Color(0.78f, 0.93f, 0.98f, 0.32f);
  private static final Color CYAN = new Color(0.02f, 0.88f, 0.96f, 1f);
  private static final Color OPEN_FILL = new Color(0.02f, 0.48f, 0.58f, 0.45f);
  private static final Color AMBER = new Color(1f, 0.55f, 0.08f, 0.95f);
  private static final Color SELECT_READY = new Color(0.55f, 0.30f, 0.05f, 0.92f);
  private static final Color SELECT_DONE = new Color(0.05f, 0.35f, 0.22f, 0.92f);
  private static final Color WHITE = new Color(1f, 1f, 1f, 0.98f);
  private static final Color MUTED = new Color(0.78f, 0.86f, 0.9f, 0.82f);

  private static final float PANEL_X = 40f;
  private static final float PANEL_Y = 88f;
  private static final float PANEL_WIDTH = 720f;
  private static final float PANEL_HEIGHT = 452f;

  private static final float SIDEBAR_X = 56f;
  private static final float SIDEBAR_Y = 104f;
  private static final float SIDEBAR_WIDTH = 180f;
  private static final float SIDEBAR_HEIGHT = 420f;

  private static final float ENTRY_X = 68f;
  private static final float ENTRY_WIDTH = 156f;
  private static final float ENTRY_HEIGHT = 78f;
  private static final float ENTRY_FIRST_Y = 396f;
  private static final float ENTRY_STEP = 90f;

  private static final float VIEWS_X = 252f;
  private static final float VIEWS_Y = 308f;
  private static final float VIEWS_WIDTH = 500f;
  private static final float VIEWS_HEIGHT = 216f;

  // Two large, bottom-aligned previews filling the views panel: front on the left, side on
  // the right, both resting on the same floor line near the panel bottom. Box widths are
  // equal-ish (196 vs 272) so neither view is squeezed into a third of the panel; each image
  // is scaled to fit its box without distortion.
  private static final float FRONT_VIEW_X = 262f;
  private static final float FRONT_VIEW_Y = 320f;
  private static final float FRONT_VIEW_WIDTH = 196f;
  private static final float FRONT_VIEW_HEIGHT = 194f;

  private static final float SIDE_VIEW_X = 470f;
  private static final float SIDE_VIEW_Y = 320f;
  private static final float SIDE_VIEW_WIDTH = 272f;
  private static final float SIDE_VIEW_HEIGHT = 194f;

  private static final float INFO_X = 252f;
  private static final float INFO_Y = 104f;
  private static final float INFO_WIDTH = 500f;
  private static final float INFO_HEIGHT = 188f;

  private static final float SELECT_X = 68f;
  private static final float BUTTON_Y = 116f;
  private static final float BUTTON_WIDTH = 156f;
  private static final float BUTTON_HEIGHT = 48f;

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
    private final TextureRegion frontRegion;
    private final TextureRegion sideRegion;

    private CarViews(CarDescriptor car) {
      // Front and side Workshop views only. The driving top-down atlas ({@code car.drivingArt()})
      // is deliberately not loaded here; Stage1Screen owns it for gameplay.
      this.front = loadTexture(car.frontPath());
      this.side = loadTexture(car.sidePath());
      this.frontRegion = front == null ? null : new TextureRegion(front);
      this.sideRegion = side == null ? null : new TextureRegion(side);
    }

    private void dispose() {
      if (front != null) front.dispose();
      if (side != null) side.dispose();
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

  /** Pure navigation state (open vehicle vs active car vs focus) for diagnostics/tests. */
  public WorkshopState state() { return state; }

  public String openCarId() { return state.openCarId(); }

  public String activeCarId() { return state.activeCarId(); }

  public String statusMessage() { return statusMessage; }

  /** Sidebar vehicle-entry rectangle {@code [x, y, width, height]} for a catalog index. */
  public static float[] vehicleRect(int carIndex) {
    return new float[] {ENTRY_X, ENTRY_FIRST_Y - carIndex * ENTRY_STEP,
        ENTRY_WIDTH, ENTRY_HEIGHT};
  }

  /** Sidebar entry rectangle; retained name for the vehicle selector hit tests. */
  public static float[] tabRect(int carIndex) {
    return vehicleRect(carIndex);
  }

  public static float[] selectRect() {
    return new float[] {SELECT_X, BUTTON_Y, BUTTON_WIDTH, BUTTON_HEIGHT};
  }

  /** Views panel rectangle {@code [x, y, width, height]} holding the front and side previews. */
  public static float[] viewsRect() {
    return new float[] {VIEWS_X, VIEWS_Y, VIEWS_WIDTH, VIEWS_HEIGHT};
  }

  /** Front-preview box {@code [x, y, width, height]}; its bottom is the shared floor line. */
  public static float[] frontViewRect() {
    return new float[] {FRONT_VIEW_X, FRONT_VIEW_Y, FRONT_VIEW_WIDTH, FRONT_VIEW_HEIGHT};
  }

  /** Side-preview box {@code [x, y, width, height]}; same bottom as {@link #frontViewRect()}. */
  public static float[] sideViewRect() {
    return new float[] {SIDE_VIEW_X, SIDE_VIEW_Y, SIDE_VIEW_WIDTH, SIDE_VIEW_HEIGHT};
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
        if (contains(vehicleRect(i), x, y)) {
          state.openCar(state.cars().get(i).id());
          return;
        }
      }
      if (contains(selectRect(), x, y)) {
        attemptConfirm();
      }
      return;
    }
    // Hover only moves focus (distinct from the open vehicle), and only while the pointer moves.
    for (int i = 0; i < state.cars().size(); i++) {
      if (contains(vehicleRect(i), x, y)) {
        state.setFocusIndex(i);
        return;
      }
    }
    if (contains(selectRect(), x, y)) {
      state.setFocusIndex(state.cars().size());
    }
  }

  private void activateFocused() {
    if (state.isSelectFocused()) {
      attemptConfirm();
    } else {
      state.focusedCarId().ifPresent(state::openCar);
    }
  }

  private void attemptConfirm() {
    CarDescriptor open = state.openCar();
    if (state.openIsActive()) {
      statusMessage = open.label() + " is already the active car";
      return;
    }
    try {
      saver.save(open.id());
    } catch (RuntimeException failure) {
      statusMessage = "Could not save selection";
      return;
    }
    state.confirmActive();
    statusMessage = open.label() + " selected";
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
    roundedRect(SIDEBAR_X, SIDEBAR_Y, SIDEBAR_WIDTH, SIDEBAR_HEIGHT, 10f, true);
    shapes.setColor(PANEL);
    roundedRect(INFO_X, INFO_Y, INFO_WIDTH, INFO_HEIGHT, 10f, true);
    shapes.setColor(VIEWS_PANEL);
    roundedRect(VIEWS_X, VIEWS_Y, VIEWS_WIDTH, VIEWS_HEIGHT, 10f, true);
    for (int i = 0; i < state.cars().size(); i++) {
      float[] rect = vehicleRect(i);
      shapes.setColor(state.isOpen(state.cars().get(i).id()) ? OPEN_FILL : ENTRY);
      roundedRect(rect[0], rect[1], rect[2], rect[3], 9f, true);
      if (state.isActive(state.cars().get(i).id())) {
        shapes.setColor(AMBER);
        shapes.rect(rect[0] + 5f, rect[1] + 10f, 4f, rect[3] - 20f);
      }
    }
    shapes.setColor(state.openIsActive() ? SELECT_DONE : SELECT_READY);
    roundedRect(SELECT_X, BUTTON_Y, BUTTON_WIDTH, BUTTON_HEIGHT, 9f, true);
    shapes.end();

    shapes.begin(ShapeRenderer.ShapeType.Line);
    shapes.setColor(PANEL_BORDER);
    roundedRect(PANEL_X, PANEL_Y, PANEL_WIDTH, PANEL_HEIGHT, 12f, false);
    roundedRect(SIDEBAR_X, SIDEBAR_Y, SIDEBAR_WIDTH, SIDEBAR_HEIGHT, 10f, false);
    roundedRect(VIEWS_X, VIEWS_Y, VIEWS_WIDTH, VIEWS_HEIGHT, 10f, false);
    roundedRect(INFO_X, INFO_Y, INFO_WIDTH, INFO_HEIGHT, 10f, false);
    for (int i = 0; i < state.cars().size(); i++) {
      float[] rect = vehicleRect(i);
      shapes.setColor(PANEL_BORDER);
      roundedRect(rect[0], rect[1], rect[2], rect[3], 9f, false);
    }
    shapes.setColor(PANEL_BORDER);
    roundedRect(SELECT_X, BUTTON_Y, BUTTON_WIDTH, BUTTON_HEIGHT, 9f, false);
    shapes.setColor(DIVIDER);
    shapes.line(SIDEBAR_X + 16f, SIDEBAR_Y + SIDEBAR_HEIGHT - 38f,
        SIDEBAR_X + SIDEBAR_WIDTH - 16f, SIDEBAR_Y + SIDEBAR_HEIGHT - 38f);
    shapes.line(SIDEBAR_X + 16f, 288f, SIDEBAR_X + SIDEBAR_WIDTH - 16f, 288f);
    shapes.line(INFO_X + 174f, INFO_Y + 16f, INFO_X + 174f, INFO_Y + INFO_HEIGHT - 16f);
    shapes.line(INFO_X + 360f, INFO_Y + 16f, INFO_X + 360f, INFO_Y + INFO_HEIGHT - 16f);
    drawFocusOutlines();
    shapes.end();
    restoreBlend(blendWasEnabled);
  }

  private void drawFocusOutlines() {
    shapes.setColor(CYAN);
    for (int i = 0; i < state.cars().size(); i++) {
      if (!state.isTabFocused(state.cars().get(i).id())) continue;
      float[] rect = vehicleRect(i);
      roundedRect(rect[0] - 3f, rect[1] - 3f, rect[2] + 6f, rect[3] + 6f, 11f, false);
    }
    if (state.isSelectFocused()) {
      roundedRect(SELECT_X - 3f, BUTTON_Y - 3f, BUTTON_WIDTH + 6f, BUTTON_HEIGHT + 6f, 11f, false);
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
      float[] frontRect = frontViewRect();
      float[] sideRect = sideViewRect();
      drawBottomFit(carViews.frontRegion, frontRect[0], frontRect[1], frontRect[2], frontRect[3]);
      drawBottomFit(carViews.sideRegion, sideRect[0], sideRect[1], sideRect[2], sideRect[3]);
    }
    batch.end();

    batch.begin();
    drawCrispCentered(titleFont, TITLE, WORLD_WIDTH / 2f, 560f, WHITE);
    drawSidebarText();
    drawSpecText(open);
    drawCrispCentered(hintFont, state.openIsActive() ? SELECTED_LABEL : SELECT_LABEL,
        SELECT_X + BUTTON_WIDTH / 2f, BUTTON_Y + 31f, WHITE);
    batch.end();
    hintFont.getData().setScale(1f);
  }

  private void drawSidebarText() {
    float centerX = SIDEBAR_X + SIDEBAR_WIDTH / 2f;
    drawLeftScaled(0.9f, "VEHICLES", SIDEBAR_X + 16f, 502f, CYAN);
    for (int i = 0; i < state.cars().size(); i++) {
      float[] rect = vehicleRect(i);
      CarDescriptor car = state.cars().get(i);
      boolean openVehicle = state.isOpen(car.id());
      List<String> lines = wrapLines(car.label().toUpperCase(Locale.ROOT), 0.95f,
          rect[2] - 28f);
      float baseline = lines.size() > 1 ? rect[1] + 48f : rect[1] + 44f;
      for (String line : lines) {
        float width = measuredWidth(0.95f, line);
        drawLeftScaled(0.95f, line, rect[0] + (rect[2] - width) / 2f, baseline,
            openVehicle ? WHITE : MUTED);
        baseline -= 19f;
      }
    }
    drawWrappedCentered(0.78f, "ACTIVE CAR", centerX, 268f, ENTRY_WIDTH - 24f, 14f, MUTED, 1);
    drawWrappedCentered(0.95f, state.activeCar().label(), centerX, 246f, ENTRY_WIDTH - 24f,
        18f, WHITE, 2);
    if (!statusMessage.isBlank()) {
      drawWrappedCentered(0.7f, statusMessage, centerX, 204f, ENTRY_WIDTH - 24f, 16f, AMBER, 3);
    }
  }

  private int indexOfOpen() {
    for (int i = 0; i < state.cars().size(); i++) {
      if (state.cars().get(i).id().equals(state.openCarId())) return i;
    }
    return -1;
  }

  private void drawSpecText(CarDescriptor car) {
    float x = INFO_X + 16f;
    float y = INFO_Y + INFO_HEIGHT - 28f;
    y = drawWrappedLeft(1.15f, car.label(), x, y, 146f, 20f, CYAN, 2);
    y -= 6f;
    y = drawWrappedLeft(0.78f, car.variantNote(), x, y, 146f, 15f, MUTED, 3);
    y -= 10f;
    if (state.openIsActive()) {
      drawWrappedLeft(0.85f, "Active vehicle", x, y, 146f, 16f, CYAN, 2);
    } else {
      drawWrappedLeft(0.85f, "Active: " + state.activeCar().label(), x, y, 146f, 16f, AMBER, 3);
    }

    float dimensionsX = INFO_X + 186f;
    float dimensionsRight = INFO_X + 348f;
    drawLeftScaled(0.95f, "DIMENSIONS", dimensionsX, INFO_Y + INFO_HEIGHT - 28f, CYAN);
    float rowY = INFO_Y + INFO_HEIGHT - 50f;
    rowY = drawSpecRow("LENGTH", dimensionValue(car.lengthMm()), dimensionsX, dimensionsRight, rowY);
    rowY = drawSpecRow("WIDTH", dimensionValue(car.widthMm()), dimensionsX, dimensionsRight, rowY);
    rowY = drawSpecRow("HEIGHT", dimensionValue(car.heightMm()), dimensionsX, dimensionsRight, rowY);
    if (car.wheelbaseMm() != null) {
      rowY = drawSpecRow("WHEELBASE", car.wheelbaseMm() + " mm", dimensionsX, dimensionsRight, rowY);
    }
    if (car.weightKg() != null) {
      drawSpecRow("WEIGHT (DIN)", car.weightKg() + " kg", dimensionsX, dimensionsRight, rowY);
    }

    float performanceX = INFO_X + 372f;
    drawLeftScaled(0.8f, "PERFORMANCE", performanceX, INFO_Y + INFO_HEIGHT - 28f, CYAN);
    drawPerformanceRow("TOP SPEED", GamePerformance.topSpeedText(), performanceX,
        INFO_Y + INFO_HEIGHT - 48f);
    drawPerformanceRow("0-100 KM/H", GamePerformance.zeroTo100Text(), performanceX,
        INFO_Y + INFO_HEIGHT - 98f);
    drawPerformanceRow("FORWARD GEARS", String.valueOf(GamePerformance.FORWARD_GEARS),
        performanceX, INFO_Y + INFO_HEIGHT - 148f);
  }

  private float drawSpecRow(String label, String value, float x, float rightX, float baselineY) {
    drawLeftScaled(0.78f, label, x, baselineY, MUTED);
    boolean unconfirmed = CarDescriptor.UNCONFIRMED.equals(value);
    float scale = unconfirmed ? 0.7f : 0.88f;
    drawLeftScaled(scale, value, rightX - measuredWidth(scale, value), baselineY, WHITE);
    return baselineY - 24f;
  }

  private void drawPerformanceRow(String label, String value, float x, float labelBaselineY) {
    drawLeftScaled(0.72f, label, x, labelBaselineY, MUTED);
    drawLeftScaled(1f, value, x, labelBaselineY - 20f, WHITE);
  }

  private static String dimensionValue(Integer value) {
    return value == null ? CarDescriptor.UNCONFIRMED : value + " mm";
  }

  private float drawWrappedLeft(float scale, String text, float x, float baselineY,
      float maxWidth, float lineHeight, Color color, int maxLines) {
    List<String> lines = wrapLines(text, scale, maxWidth);
    int drawn = Math.min(lines.size(), maxLines);
    for (int i = 0; i < drawn; i++) {
      drawLeftScaled(scale, lines.get(i), x, baselineY - i * lineHeight, color);
    }
    return baselineY - drawn * lineHeight;
  }

  private void drawWrappedCentered(float scale, String text, float centerX, float baselineY,
      float maxWidth, float lineHeight, Color color, int maxLines) {
    List<String> lines = wrapLines(text, scale, maxWidth);
    int drawn = Math.min(lines.size(), maxLines);
    for (int i = 0; i < drawn; i++) {
      String line = lines.get(i);
      float width = measuredWidth(scale, line);
      drawLeftScaled(scale, line, centerX - width / 2f, baselineY - i * lineHeight, color);
    }
  }

  private List<String> wrapLines(String text, float scale, float maxWidth) {
    List<String> lines = new ArrayList<>();
    String current = "";
    for (String word : text.split(" ")) {
      if (word.isEmpty()) continue;
      if (current.isEmpty()) {
        current = word;
      } else if (measuredWidth(scale, current + " " + word) <= maxWidth) {
        current = current + " " + word;
      } else {
        lines.add(current);
        current = word;
      }
    }
    if (!current.isEmpty()) lines.add(current);
    hintFont.getData().setScale(1f);
    return lines;
  }

  /**
   * Draws {@code region} scaled to fit the box (aspect preserved), centred horizontally and
   * resting on the box bottom ({@code y}) so the front and side previews share a floor line.
   */
  private void drawBottomFit(TextureRegion region, float x, float y, float width, float height) {
    if (region == null) return;
    float imageWidth = region.getRegionWidth();
    float imageHeight = region.getRegionHeight();
    if (imageWidth <= 0f || imageHeight <= 0f) return;
    float scale = Math.min(width / imageWidth, height / imageHeight);
    float drawnWidth = imageWidth * scale;
    float drawnHeight = imageHeight * scale;
    batch.setColor(Color.WHITE);
    batch.draw(region, x + (width - drawnWidth) / 2f, y, drawnWidth, drawnHeight);
  }

  private void drawCrispCentered(BitmapFont font, CharSequence text, float centerX,
      float baselineY, Color color) {
    // Scales are set once in the constructor (title 1.6, hint 1); drawLeftScaled restores hint.
    font.setColor(color);
    layout.setText(font, text);
    font.draw(batch, layout, Math.round(centerX - layout.width / 2f), Math.round(baselineY));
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
