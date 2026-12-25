package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.Texture.TextureFilter;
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
 * Garage (OVE-172): layout faithful to the approved concept while keeping the app cyan/amber
 * style. A compact left sidebar holds one thumbnail vehicle card per car (amber accent on the
 * confirmed active car, cyan focus outline); the browsed car is shown large — front and side
 * views directly on the workshop background with no view panel, labels or framing — above a
 * full-width (main-area) TECHNICAL DATA section with clean aligned label/value rows. There is
 * no title, footer, help text or Back button; Escape returns.
 *
 * <p>Keyboard (production flow): Up/Down (and Left/Right) browse vehicles, previewing the car
 * and moving focus to its sidebar card. Enter <b>always confirms the currently previewed
 * vehicle</b>, even when its sidebar row has focus or the SELECT CAR button has focus — the
 * previewed car is the single source of truth, never the focused element. The prominent orange
 * SELECT CAR button shows its ENTER hint alongside. Only a successful confirmation through the
 * injected saver changes the persisted active car; browsing or leaving with Esc changes nothing.
 * The top-down driving atlas is gameplay-only (TrackScreen) and is never loaded here.
 */
public final class WorkshopScreen extends ScreenBase {

  public static final String BACKGROUND_PATH = "assets/images/ui/garage/workshop-background-v1.jpg";
  public static final String SELECT_LABEL = "SELECT CAR";
  public static final String ENTER_LABEL = "ENTER";
  public static final String SELECTED_LABEL = "SELECTED";
  public static final String TECHNICAL_DATA_LABEL = "TECHNICAL DATA";

  private static final Color SIDEBAR = new Color(0.008f, 0.018f, 0.035f, 0.84f);
  private static final Color TECH_PANEL = new Color(0.008f, 0.018f, 0.035f, 0.92f);
  private static final Color ENTRY = new Color(0.04f, 0.07f, 0.10f, 0.88f);
  private static final Color OPEN_FILL = new Color(0.02f, 0.48f, 0.58f, 0.45f);
  private static final Color ACTIVE_FILL = new Color(0.45f, 0.25f, 0.04f, 0.55f);
  private static final Color PANEL_BORDER = new Color(0.78f, 0.93f, 0.98f, 0.55f);
  private static final Color DIVIDER = new Color(0.02f, 0.88f, 0.96f, 0.35f);
  private static final Color ROW_LINE = new Color(0.78f, 0.93f, 0.98f, 0.22f);
  private static final Color CYAN = new Color(0.02f, 0.88f, 0.96f, 1f);
  private static final Color AMBER = new Color(1f, 0.55f, 0.08f, 1f);
  private static final Color BUTTON_TEXT = new Color(0.10f, 0.05f, 0.01f, 1f);
  private static final Color SELECT_DONE_FILL = new Color(0.05f, 0.35f, 0.22f, 0.92f);
  private static final Color WHITE = new Color(1f, 1f, 1f, 0.98f);
  private static final Color MUTED = new Color(0.78f, 0.86f, 0.9f, 0.82f);

  /** Left sidebar width; the main area (cars + technical data) starts at this x. */
  private static final float SIDEBAR_WIDTH = 176f;

  private static final float CARD_X = 14f;
  private static final float CARD_WIDTH = 148f;
  // Compact cards (OVE-178): four vehicles fit the 800x600 sidebar with the SELECT CAR
  // button and status text clear below the fourth card (cards at y492/386/280/174).
  private static final float CARD_HEIGHT = 96f;
  private static final float CARD_FIRST_TOP = 588f;
  private static final float CARD_STEP = 106f;

  private static final float SELECT_X = 14f;
  private static final float SELECT_Y = 36f;
  private static final float SELECT_WIDTH = 148f;
  private static final float SELECT_HEIGHT = 56f;

  private static final float TECH_X = SIDEBAR_WIDTH;
  private static final float TECH_Y = 0f;
  private static final float TECH_WIDTH = 800f - SIDEBAR_WIDTH;
  private static final float TECH_HEIGHT = 168f;

  // Large front+side previews on the workshop background, bottom-aligned on one shared floor
  // line just above the technical panel; no panel or labels around them.
  private static final float FRONT_VIEW_X = 200f;
  private static final float FRONT_VIEW_Y = 190f;
  private static final float FRONT_VIEW_WIDTH = 212f;
  private static final float FRONT_VIEW_HEIGHT = 252f;

  private static final float SIDE_VIEW_X = 428f;
  private static final float SIDE_VIEW_Y = 190f;
  private static final float SIDE_VIEW_WIDTH = 356f;
  private static final float SIDE_VIEW_HEIGHT = 252f;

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
      // Front and side Workshop views (side also serves as the sidebar card thumbnail).
      // The driving top-down atlas is deliberately not loaded here.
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

  private final java.util.function.LongSupplier savings;
  public WorkshopScreen(GameInput input, ScreenTransitionHandler transitions,
      CarCatalog catalog, CarDescriptor activeCar, CarSelectionSaver saver) {
    this(input,transitions,catalog,activeCar,saver,()->0L);
  }
  public WorkshopScreen(GameInput input, ScreenTransitionHandler transitions,
      CarCatalog catalog, CarDescriptor activeCar, CarSelectionSaver saver, java.util.function.LongSupplier savings) {
    this.savings=savings;
    this.input = input;
    this.transitions = transitions;
    this.state = new WorkshopState(catalog.cars(),
        activeCar != null ? activeCar.id() : catalog.defaultCar().id());
    this.saver = saver;
    this.background = loadTexture(BACKGROUND_PATH);
    for (CarDescriptor car : catalog.cars()) {
      views.add(new CarViews(car));
    }
    hintFont.getData().setScale(1f);
    hintFont.setUseIntegerPositions(true);
    hintFont.getRegion().getTexture().setFilter(TextureFilter.Nearest, TextureFilter.Nearest);
  }

  /** Pure navigation state (previewed vehicle vs active car vs focus) for diagnostics/tests. */
  public WorkshopState state() { return state; }

  public String openCarId() { return state.openCarId(); }

  public String activeCarId() { return state.activeCarId(); }

  public String statusMessage() { return statusMessage; }

  /** Sidebar vehicle-card rectangle {@code [x, y, width, height]} for a catalog index. */
  public static float[] vehicleRect(int carIndex) {
    return new float[] {CARD_X, CARD_FIRST_TOP - CARD_HEIGHT - carIndex * CARD_STEP,
        CARD_WIDTH, CARD_HEIGHT};
  }

  /** Sidebar entry rectangle; retained name for the vehicle selector hit tests. */
  public static float[] tabRect(int carIndex) {
    return vehicleRect(carIndex);
  }

  /** Prominent SELECT CAR button rectangle in the sidebar footer area. */
  public static float[] selectRect() {
    return new float[] {SELECT_X, SELECT_Y, SELECT_WIDTH, SELECT_HEIGHT};
  }

  /** Sidebar rectangle {@code [x, y, width, height]} (full height, flush left). */
  public static float[] sidebarRect() {
    return new float[] {0f, 0f, SIDEBAR_WIDTH, WORLD_HEIGHT};
  }

  /** Full-width (main-area) lower TECHNICAL DATA panel rectangle. */
  public static float[] techRect() {
    return new float[] {TECH_X, TECH_Y, TECH_WIDTH, TECH_HEIGHT};
  }

  /** Cars area above the technical panel: front+side previews live inside it. */
  public static float[] viewsRect() {
    return new float[] {SIDEBAR_WIDTH, TECH_HEIGHT, 800f - SIDEBAR_WIDTH,
        WORLD_HEIGHT - TECH_HEIGHT};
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
    drawJoyConIndicator(input);
  }

  private void handleInput() {
    if (input.justPressed(GameInput.KEY_EXIT)) {
      transitions.onTransitionRequested(ScreenTransitionRequest.EXIT_WORKSHOP);
      return;
    }
    handlePointer();
    if (input.justPressed(GameInput.KEY_UP)) {
      state.openAdjacentTab(-1);
    } else if (input.justPressed(GameInput.KEY_DOWN)) {
      state.openAdjacentTab(1);
    } else if (input.justPressed(GameInput.KEY_LEFT)) {
      state.openAdjacentTab(-1);
    } else if (input.justPressed(GameInput.KEY_RIGHT)) {
      state.openAdjacentTab(1);
    } else if (input.justPressed(GameInput.KEY_CONFIRM)) {
      // Enter confirms the currently previewed vehicle directly, regardless of which
      // element (sidebar row or SELECT CAR button) currently holds keyboard focus.
      attemptConfirm();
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
    // Hover previews the vehicle (same browsing as Up/Down) and focuses its card.
    for (int i = 0; i < state.cars().size(); i++) {
      if (contains(vehicleRect(i), x, y)) {
        state.openCar(state.cars().get(i).id());
        return;
      }
    }
    if (contains(selectRect(), x, y)) {
      state.setFocusIndex(state.cars().size());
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
    // Sidebar (flush left, full height) and the lower technical panel: flat dark surfaces,
    // no oversized outer frame; the cars sit directly on the workshop background.
    shapes.setColor(SIDEBAR);
    shapes.rect(0f, 0f, SIDEBAR_WIDTH, WORLD_HEIGHT);
    shapes.setColor(TECH_PANEL);
    shapes.rect(TECH_X, TECH_Y, TECH_WIDTH, TECH_HEIGHT);
    shapes.setColor(SIDEBAR);
    roundedRect(572f, 550f, 211f, 36f, 8f, true);
    for (int i = 0; i < state.cars().size(); i++) {
      float[] rect = vehicleRect(i);
      boolean open = state.isOpen(state.cars().get(i).id());
      boolean active = state.isActive(state.cars().get(i).id());
      shapes.setColor(active ? ACTIVE_FILL : open ? OPEN_FILL : ENTRY);
      roundedRect(rect[0], rect[1], rect[2], rect[3], 9f, true);
      if (active) {
        shapes.setColor(AMBER);
        shapes.rect(rect[0] + 5f, rect[1] + 10f, 4f, rect[3] - 20f);
      }
    }
    shapes.setColor(state.openIsActive() ? SELECT_DONE_FILL : AMBER);
    roundedRect(SELECT_X, SELECT_Y, SELECT_WIDTH, SELECT_HEIGHT, 10f, true);
    shapes.end();

    shapes.begin(ShapeRenderer.ShapeType.Line);
    shapes.setColor(CYAN);
    shapes.line(SIDEBAR_WIDTH, 0f, SIDEBAR_WIDTH, WORLD_HEIGHT);
    shapes.line(TECH_X, TECH_Y + TECH_HEIGHT, 800f, TECH_Y + TECH_HEIGHT);
    for (int i = 0; i < state.cars().size(); i++) {
      float[] rect = vehicleRect(i);
      boolean open = state.isOpen(state.cars().get(i).id());
      boolean active = state.isActive(state.cars().get(i).id());
      shapes.setColor(active ? AMBER : open ? CYAN : PANEL_BORDER);
      roundedRect(rect[0], rect[1], rect[2], rect[3], 9f, false);
    }
    shapes.setColor(state.openIsActive() ? CYAN : AMBER);
    roundedRect(SELECT_X, SELECT_Y, SELECT_WIDTH, SELECT_HEIGHT, 10f, false);
    shapes.setColor(DIVIDER);
    shapes.line(TECH_X + 224f, TECH_Y + 20f, TECH_X + 224f, TECH_Y + 124f);
    shapes.line(TECH_X + 400f, TECH_Y + 20f, TECH_X + 400f, TECH_Y + 124f);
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
      roundedRect(SELECT_X - 3f, SELECT_Y - 3f, SELECT_WIDTH + 6f, SELECT_HEIGHT + 6f, 11f, false);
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
    // Sidebar card thumbnails (side profile) for every vehicle.
    for (int i = 0; i < views.size(); i++) {
      float[] rect = vehicleRect(i);
      drawBottomFit(views.get(i).sideRegion, rect[0] + 8f, rect[1] + 44f, rect[2] - 16f, 50f);
    }
    if (carViews != null) {
      float[] frontRect = frontViewRect();
      float[] sideRect = sideViewRect();
      drawBottomFit(carViews.frontRegion, frontRect[0], frontRect[1], frontRect[2], frontRect[3]);
      drawBottomFit(carViews.sideRegion, sideRect[0], sideRect[1], sideRect[2], sideRect[3]);
    }
    batch.end();

    batch.begin();
    drawSidebarText();
    drawSpecText(open);
    drawSelectText();
    drawCenteredScaled(.80f,"SAVINGS: "+savings.getAsLong()+" EUR",677f,573f,CYAN);
    batch.end();
    hintFont.getData().setScale(1f);
  }

  private void drawSelectText() {
    float centerX = SELECT_X + SELECT_WIDTH / 2f;
    if (state.openIsActive()) {
      drawCenteredScaled(1f, SELECTED_LABEL, centerX, SELECT_Y + 36f, WHITE);
    } else {
      drawCenteredScaled(1.05f, SELECT_LABEL, centerX, SELECT_Y + 38f, BUTTON_TEXT);
      drawCenteredScaled(0.68f, "[" + ENTER_LABEL + "]", centerX, SELECT_Y + 17f, BUTTON_TEXT);
    }
  }

  private void drawSidebarText() {
    for (int i = 0; i < state.cars().size(); i++) {
      float[] rect = vehicleRect(i);
      CarDescriptor car = state.cars().get(i);
      boolean openVehicle = state.isOpen(car.id());
      // Long labels (e.g. MINI JOHN COOPER WORKS) shrink until they wrap into the two-line
      // label band under the thumbnail instead of spilling past the card bottom.
      float labelScale = 0.85f;
      List<String> lines = wrapLines(car.label().toUpperCase(Locale.ROOT), labelScale,
          rect[2] - 24f);
      while (lines.size() > 2 && labelScale > 0.6f) {
        labelScale -= 0.07f;
        lines = wrapLines(car.label().toUpperCase(Locale.ROOT), labelScale, rect[2] - 24f);
      }
      float baseline = lines.size() > 1 ? rect[1] + 32f : rect[1] + 26f;
      for (String line : lines) {
        float width = measuredWidth(labelScale, line);
        drawLeftScaled(labelScale, line, rect[0] + (rect[2] - width) / 2f, baseline,
            openVehicle ? WHITE : MUTED);
        baseline -= 17f;
      }
      // The active car is marked by its amber fill/border/bar only (no extra active text).
    }
    if (!statusMessage.isBlank()) {
      // Between the fourth card (bottom y174) and the SELECT CAR button (top y92).
      drawWrappedCentered(0.7f, statusMessage, SELECT_X + SELECT_WIDTH / 2f, 156f,
          SELECT_WIDTH - 8f, 15f, AMBER, 3);
    }
  }

  private int indexOfOpen() {
    for (int i = 0; i < state.cars().size(); i++) {
      if (state.cars().get(i).id().equals(state.openCarId())) return i;
    }
    return -1;
  }

  /** Lower full-width TECHNICAL DATA section: three clean label/value columns, no car name. */
  private void drawSpecText(CarDescriptor car) {
    float headerX = TECH_X + 24f;
    drawLeftScaled(1.12f, TECHNICAL_DATA_LABEL, headerX, TECH_Y + TECH_HEIGHT - 24f, WHITE);
    float rowsTop = TECH_Y + TECH_HEIGHT - 76f;

    // Column 1: dimensions.
    float col1X = TECH_X + 24f;
    float col1Right = TECH_X + 208f;
    drawLeftScaled(0.95f, "DIMENSIONS", col1X, TECH_Y + TECH_HEIGHT - 52f, CYAN);
    float rowY = rowsTop;
    rowY = drawSpecRow("LENGTH", dimensionValue(car.lengthMm()), col1X, col1Right, rowY);
    rowY = drawSpecRow("WIDTH", dimensionValue(car.widthMm()), col1X, col1Right, rowY);
    drawSpecRow("HEIGHT", dimensionValue(car.heightMm()), col1X, col1Right, rowY);

    // Column 2: wheelbase.
    float col2X = TECH_X + 240f;
    float col2Right = TECH_X + 384f;
    drawLeftScaled(0.95f, "WHEELBASE", col2X, TECH_Y + TECH_HEIGHT - 52f, CYAN);
    if (car.wheelbaseMm() == null) {
      // Long unconfirmed text would collide with its label; stack it below instead.
      drawLeftScaled(0.78f, "WHEELBASE", col2X, rowsTop, MUTED);
      drawLeftScaled(0.7f, CarDescriptor.UNCONFIRMED, col2X, rowsTop - 22f, WHITE);
    } else {
      drawSpecRow("WHEELBASE", car.wheelbaseMm() + " mm", col2X, col2Right, rowsTop);
    }

    // Column 3: shared in-game performance (+ weight, the concept's fourth row).
    float col3X = TECH_X + 416f;
    float col3Right = TECH_X + TECH_WIDTH - 24f;
    drawLeftScaled(0.85f, "IN-GAME PERFORMANCE", col3X, TECH_Y + TECH_HEIGHT - 52f, CYAN);
    rowY = rowsTop;
    rowY = drawSpecRow("TOP SPEED", GamePerformance.topSpeedText(), col3X, col3Right, rowY);
    rowY = drawSpecRow("0-100 KM/H", GamePerformance.zeroTo100Text(), col3X, col3Right, rowY);
    rowY = drawSpecRow("FORWARD GEARS", String.valueOf(GamePerformance.FORWARD_GEARS),
        col3X, col3Right, rowY);
    drawSpecRow("WEIGHT", car.weightKg() == null ? CarDescriptor.UNCONFIRMED
        : car.weightKg() + " kg", col3X, col3Right, rowY);
  }

  private float drawSpecRow(String label, String value, float x, float rightX, float baselineY) {
    drawLeftScaled(0.78f, label, x, baselineY, MUTED);
    boolean unconfirmed = CarDescriptor.UNCONFIRMED.equals(value);
    float scale = unconfirmed ? 0.7f : 0.9f;
    drawLeftScaled(scale, value, rightX - measuredWidth(scale, value), baselineY, WHITE);
    return baselineY - 24f;
  }

  private static String dimensionValue(Integer value) {
    return value == null ? CarDescriptor.UNCONFIRMED : value + " mm";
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

  private void drawCenteredScaled(float scale, String text, float centerX, float baselineY,
      Color color) {
    float width = measuredWidth(scale, text);
    drawLeftScaled(scale, text, centerX - width / 2f, baselineY, color);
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
