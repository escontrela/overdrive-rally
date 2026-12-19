package com.davidpe.overdriverally.infrastructure.gdx.screen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.infrastructure.gdx.HeadlessGdx;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** OVE-174 screen wiring headless: keyboard tabbing, Enter confirmation through the saver,
 * Esc exit, mouse tab/select clicks at the virtual 800x600 size, and the two-preview
 * (front + side only, no top-down) views layout. */
class WorkshopScreenTest {

  @BeforeAll
  static void installHeadless() { HeadlessGdx.install(); }

  @AfterAll
  static void restoreHeadless() { HeadlessGdx.restore(); }

  @Test
  void keyboardExploresWithoutConfirmingThenEnterOnSelectPersists() {
    ScriptedKeys keys = new ScriptedKeys();
    ScriptedMouse mouse = new ScriptedMouse();
    GameInput input = new GameInput(keys, mouse);
    List<String> saved = new ArrayList<>();
    List<ScreenTransitionRequest> requests = new ArrayList<>();
    WorkshopScreen screen = new WorkshopScreen(input, requests::add, CarCatalog.production(),
        CarCatalog.astra(), saved::add);
    try {
      screen.resize(800, 600);
      render(input, screen, 2);
      assertEquals(CarCatalog.ASTRA_ID, screen.openCarId());
      assertEquals(CarCatalog.ASTRA_ID, screen.activeCarId());

      tap(input, keys, screen, GameInput.KEY_RIGHT);
      assertEquals(CarCatalog.PORSCHE_ID, screen.openCarId(), "Right opens the Porsche tab");
      assertEquals(CarCatalog.ASTRA_ID, screen.activeCarId(), "exploring does not confirm");
      assertTrue(saved.isEmpty());

      tap(input, keys, screen, GameInput.KEY_DOWN);
      assertTrue(screen.state().isSelectFocused());
      tap(input, keys, screen, GameInput.KEY_CONFIRM);
      assertEquals(List.of(CarCatalog.PORSCHE_ID), saved, "Enter on SELECT persists once");
      assertEquals(CarCatalog.PORSCHE_ID, screen.activeCarId());
      assertTrue(screen.statusMessage().contains("selected"));

      tap(input, keys, screen, GameInput.KEY_EXIT);
      assertEquals(List.of(ScreenTransitionRequest.EXIT_WORKSHOP), requests);
    } finally {
      screen.dispose();
    }
  }

  @Test
  void mouseClickOpensTabAndConfirmsSelect() {
    ScriptedKeys keys = new ScriptedKeys();
    ScriptedMouse mouse = new ScriptedMouse();
    GameInput input = new GameInput(keys, mouse);
    List<String> saved = new ArrayList<>();
    WorkshopScreen screen = new WorkshopScreen(input, request -> {}, CarCatalog.production(),
        CarCatalog.astra(), saved::add);
    try {
      screen.resize(800, 600);
      render(input, screen, 2);
      // Virtual Porsche sidebar-entry centre (146, 345) -> raw screen pixels at 800x600.
      click(input, mouse, screen, 146, 600 - 345);
      assertEquals(CarCatalog.PORSCHE_ID, screen.openCarId());
      assertEquals(CarCatalog.ASTRA_ID, screen.activeCarId());

      // Virtual SELECT centre (146, 140).
      click(input, mouse, screen, 146, 600 - 140);
      assertEquals(List.of(CarCatalog.PORSCHE_ID), saved);
      assertEquals(CarCatalog.PORSCHE_ID, screen.activeCarId());

      // Clicking SELECTED again does not re-save.
      click(input, mouse, screen, 146, 600 - 140);
      assertEquals(1, saved.size());
    } finally {
      screen.dispose();
    }
  }

  @Test
  void saverFailureKeepsPreviousActiveCar() {
    ScriptedKeys keys = new ScriptedKeys();
    GameInput input = new GameInput(keys, new ScriptedMouse());
    WorkshopScreen screen = new WorkshopScreen(input, request -> {}, CarCatalog.production(),
        CarCatalog.astra(), id -> { throw new IllegalStateException("unavailable"); });
    try {
      screen.resize(800, 600);
      render(input, screen, 2);
      tap(input, keys, screen, GameInput.KEY_RIGHT);
      tap(input, keys, screen, GameInput.KEY_DOWN);
      tap(input, keys, screen, GameInput.KEY_CONFIRM);
      assertEquals(CarCatalog.ASTRA_ID, screen.activeCarId());
      assertNotNull(screen.statusMessage());
      assertTrue(screen.statusMessage().contains("Could not save"));
    } finally {
      screen.dispose();
    }
  }

  @Test
  void hitRectanglesStayInsideTheVirtualScreen() {
    assertEquals("GARAGE", WorkshopScreen.TITLE);
    assertEquals("SELECT", WorkshopScreen.SELECT_LABEL);
    assertEquals("SELECTED", WorkshopScreen.SELECTED_LABEL);
    assertEquals("GARAGE", WelcomeScreen.WORKSHOP);
    assertNotNull(WorkshopScreen.vehicleRect(0));
    assertNotNull(WorkshopScreen.selectRect());
    for (float[] rect : new float[][] {
        WorkshopScreen.vehicleRect(0), WorkshopScreen.vehicleRect(1),
        WorkshopScreen.selectRect(), WorkshopScreen.frontViewRect(),
        WorkshopScreen.sideViewRect(), WorkshopScreen.viewsRect()}) {
      assertTrue(rect[0] >= 0f && rect[1] >= 0f && rect[0] + rect[2] <= 800f
          && rect[1] + rect[3] <= 600f);
    }
    // The sidebar selector sits left of the views panel (views start at x=252).
    assertTrue(WorkshopScreen.vehicleRect(1)[0] + WorkshopScreen.vehicleRect(1)[2] < 252f);
    assertNull(null);
  }

  @Test
  void frontAndSidePreviewsAreLargeEqualIshAndShareAFloorLine() {
    float[] views = WorkshopScreen.viewsRect();
    float[] front = WorkshopScreen.frontViewRect();
    float[] side = WorkshopScreen.sideViewRect();
    // Both previews live inside the views panel, side by side with a clear gap.
    assertTrue(front[0] >= views[0] && front[1] >= views[1]
        && front[0] + front[2] <= views[0] + views[2]
        && front[1] + front[3] <= views[1] + views[3], "front preview inside views panel");
    assertTrue(side[0] >= views[0] && side[1] >= views[1]
        && side[0] + side[2] <= views[0] + views[2]
        && side[1] + side[3] <= views[1] + views[3], "side preview inside views panel");
    assertTrue(front[0] + front[2] < side[0], "front sits left of side");
    assertTrue(side[0] - (front[0] + front[2]) >= 8f, "previews are separated, not overlapping");
    // Equal-ish prominence: neither preview is squeezed to a third of the panel.
    assertTrue(front[2] >= 180f, "front preview is large, got width " + front[2]);
    assertTrue(side[2] >= 250f, "side preview is large, got width " + side[2]);
    float widthRatio = front[2] / side[2];
    assertTrue(widthRatio >= 0.6f && widthRatio <= 0.85f,
        "front/side widths are equal-ish, ratio=" + widthRatio);
    // Same floor line and same height band: both cars rest on one ground line.
    assertEquals(front[1], side[1], 0.001f, "previews share the floor line (bottom y)");
    assertEquals(front[3], side[3], 0.001f, "previews share the same height band");
    // The pair fills the panel width (no room left for a third preview).
    float usedWidth = side[0] + side[2] - front[0];
    assertTrue(usedWidth >= views[2] - 40f,
        "front+side fill the views panel width, used=" + usedWidth);
  }

  @Test
  void workshopLoadsNoTopDownPreview() {
    // Regression guard: the Workshop must not load or hold the driving top-down atlas.
    // (Stage1Screen still loads it for gameplay; this only covers the Workshop screen.)
    for (Class<?> viewClass : WorkshopScreen.class.getDeclaredClasses()) {
      if (!viewClass.getSimpleName().contains("Views")) continue;
      for (java.lang.reflect.Field field : viewClass.getDeclaredFields()) {
        String name = field.getName().toLowerCase(java.util.Locale.ROOT);
        assertTrue(!name.contains("top") && !name.contains("driving"),
            "Workshop view holder must not carry a top-down/driving field: " + field.getName());
      }
    }
    for (java.lang.reflect.Field field : WorkshopScreen.class.getDeclaredFields()) {
      String name = field.getName().toLowerCase(java.util.Locale.ROOT);
      assertTrue(!name.contains("topatlas") && !name.contains("topregion"),
          "WorkshopScreen must not hold a top-down preview: " + field.getName());
    }
    // No top-view accessor either.
    for (java.lang.reflect.Method method : WorkshopScreen.class.getDeclaredMethods()) {
      assertTrue(!method.getName().toLowerCase(java.util.Locale.ROOT).contains("topview")
          && !method.getName().toLowerCase(java.util.Locale.ROOT).contains("topregion"),
          "WorkshopScreen must not expose a top view: " + method.getName());
    }
  }

  private static void render(GameInput input, WorkshopScreen screen, int frames) {
    for (int i = 0; i < frames; i++) {
      input.poll();
      screen.render(1f / 60f);
    }
  }

  private static void tap(GameInput input, ScriptedKeys keys, WorkshopScreen screen, int key) {
    keys.tap(key);
    render(input, screen, 1);
    keys.clear();
    render(input, screen, 1);
  }

  private static void click(GameInput input, ScriptedMouse mouse, WorkshopScreen screen,
      int x, int y) {
    mouse.press(x, y);
    render(input, mouse, screen, 1);
    mouse.release();
    render(input, mouse, screen, 1);
  }

  private static void render(GameInput input, ScriptedMouse mouse, WorkshopScreen screen, int frames) {
    render(input, screen, frames);
  }

  private static final class ScriptedKeys implements GameInput.KeyState {
    private final Set<Integer> held = new HashSet<>();

    void tap(int key) { held.add(key); }

    void clear() { held.clear(); }

    @Override public boolean pressed(int key) { return held.contains(key); }

    @Override public boolean justPressed(int key) { return false; }
  }

  private static final class ScriptedMouse implements GameInput.MouseState {
    private final Set<Integer> held = new HashSet<>();
    private int x;
    private int y;

    void press(int x, int y) {
      this.x = x;
      this.y = y;
      held.add(GameInput.BUTTON_LEFT);
    }

    void release() { held.clear(); }

    @Override public int x() { return x; }

    @Override public int y() { return y; }

    @Override public boolean pressed(int button) { return held.contains(button); }

    @Override public boolean justPressed(int button) { return false; }
  }
}
