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

/** OVE-172/174 screen wiring headless: Up/Down browses the previewed vehicle, Enter directly
 *  confirms the previewed vehicle even when its sidebar row (or the SELECT CAR button) has
 *  focus, Esc returns, mouse cards/button clicks work at the virtual 800x600 size, and the
 *  concept layout rects (sidebar cards, unframed front+side views, full-width technical
 *  panel, SELECT CAR [ENTER] button) hold. */
class WorkshopScreenTest {

  @BeforeAll
  static void installHeadless() { HeadlessGdx.install(); }

  @AfterAll
  static void restoreHeadless() { HeadlessGdx.restore(); }

  @Test
  void downUpBrowsePreviewAndEnterOnSidebarRowConfirmsPreviewedCar() {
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

      tap(input, keys, screen, GameInput.KEY_DOWN);
      assertEquals(CarCatalog.PORSCHE_ID, screen.openCarId(), "Down previews the next vehicle");
      assertTrue(screen.state().isTabFocused(CarCatalog.PORSCHE_ID),
          "focus follows the previewed sidebar row");
      assertEquals(CarCatalog.ASTRA_ID, screen.activeCarId(), "browsing does not confirm");
      assertTrue(saved.isEmpty());

      tap(input, keys, screen, GameInput.KEY_DOWN);
      assertEquals(CarCatalog.AUDI_ID, screen.openCarId(), "Down previews the Audi");
      assertEquals(CarCatalog.ASTRA_ID, screen.activeCarId());

      tap(input, keys, screen, GameInput.KEY_DOWN);
      assertEquals(CarCatalog.MINI_ID, screen.openCarId(), "Down previews the MINI");
      assertEquals(CarCatalog.ASTRA_ID, screen.activeCarId());

      tap(input, keys, screen, GameInput.KEY_UP);
      assertEquals(CarCatalog.AUDI_ID, screen.openCarId(), "Up previews the previous vehicle");
      tap(input, keys, screen, GameInput.KEY_DOWN);
      assertEquals(CarCatalog.MINI_ID, screen.openCarId());

      // Regression: Enter while the previewed car's sidebar row has focus confirms it directly.
      assertTrue(screen.state().isTabFocused(CarCatalog.MINI_ID));
      tap(input, keys, screen, GameInput.KEY_CONFIRM);
      assertEquals(List.of(CarCatalog.MINI_ID), saved, "Enter on a focused row persists once");
      assertEquals(CarCatalog.MINI_ID, screen.activeCarId());
      assertTrue(screen.statusMessage().contains("selected"));

      // Enter also confirms the previewed car when the SELECT CAR button holds focus.
      tap(input, keys, screen, GameInput.KEY_UP);
      assertEquals(CarCatalog.AUDI_ID, screen.openCarId());
      hoverAt(input, mouse, screen, WorkshopScreen.selectRect());
      assertTrue(screen.state().isSelectFocused());
      tap(input, keys, screen, GameInput.KEY_CONFIRM);
      assertEquals(List.of(CarCatalog.MINI_ID, CarCatalog.AUDI_ID), saved);
      assertEquals(CarCatalog.AUDI_ID, screen.activeCarId());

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
      click(input, mouse, screen, WorkshopScreen.vehicleRect(1));
      assertEquals(CarCatalog.PORSCHE_ID, screen.openCarId());
      assertEquals(CarCatalog.ASTRA_ID, screen.activeCarId());

      click(input, mouse, screen, WorkshopScreen.vehicleRect(2));
      assertEquals(CarCatalog.AUDI_ID, screen.openCarId());
      assertEquals(CarCatalog.ASTRA_ID, screen.activeCarId());

      click(input, mouse, screen, WorkshopScreen.vehicleRect(3));
      assertEquals(CarCatalog.MINI_ID, screen.openCarId(), "the fourth card opens the MINI");
      assertEquals(CarCatalog.ASTRA_ID, screen.activeCarId());

      click(input, mouse, screen, WorkshopScreen.selectRect());
      assertEquals(List.of(CarCatalog.MINI_ID), saved);
      assertEquals(CarCatalog.MINI_ID, screen.activeCarId());

      // Clicking SELECTED again does not re-save.
      click(input, mouse, screen, WorkshopScreen.selectRect());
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
      tap(input, keys, screen, GameInput.KEY_DOWN);
      tap(input, keys, screen, GameInput.KEY_CONFIRM);
      assertEquals(CarCatalog.ASTRA_ID, screen.activeCarId());
      assertEquals(CarCatalog.PORSCHE_ID, screen.openCarId(), "preview is kept after failure");
      assertNotNull(screen.statusMessage());
      assertTrue(screen.statusMessage().contains("Could not save"));
    } finally {
      screen.dispose();
    }
  }

  @Test
  void hitRectanglesStayInsideTheVirtualScreen() {
    assertEquals("SELECT CAR", WorkshopScreen.SELECT_LABEL);
    assertEquals("ENTER", WorkshopScreen.ENTER_LABEL);
    assertEquals("SELECTED", WorkshopScreen.SELECTED_LABEL);
    assertEquals("TECHNICAL DATA", WorkshopScreen.TECHNICAL_DATA_LABEL);
    assertEquals("GARAGE", WelcomeScreen.WORKSHOP);
    assertNotNull(WorkshopScreen.vehicleRect(0));
    assertNotNull(WorkshopScreen.selectRect());
    for (float[] rect : new float[][] {
        WorkshopScreen.vehicleRect(0), WorkshopScreen.vehicleRect(1),
        WorkshopScreen.vehicleRect(2), WorkshopScreen.vehicleRect(3),
        WorkshopScreen.selectRect(),
        WorkshopScreen.sidebarRect(), WorkshopScreen.techRect(),
        WorkshopScreen.frontViewRect(),
        WorkshopScreen.sideViewRect(), WorkshopScreen.viewsRect()}) {
      assertTrue(rect[0] >= 0f && rect[1] >= 0f && rect[0] + rect[2] <= 800f
          && rect[1] + rect[3] <= 600f);
    }
    // Sidebar cards and the SELECT CAR button live in the sidebar, left of the main area.
    float mainX = WorkshopScreen.techRect()[0];
    assertTrue(WorkshopScreen.vehicleRect(2)[0] + WorkshopScreen.vehicleRect(2)[2] < mainX);
    assertTrue(WorkshopScreen.vehicleRect(3)[0] + WorkshopScreen.vehicleRect(3)[2] < mainX);
    assertTrue(WorkshopScreen.selectRect()[0] + WorkshopScreen.selectRect()[2] <= mainX);
    // All four cards fit stacked without overlap, and the fourth clears the SELECT button.
    for (int i = 0; i + 1 < CarCatalog.production().cars().size(); i++) {
      float[] upper = WorkshopScreen.vehicleRect(i);
      float[] lower = WorkshopScreen.vehicleRect(i + 1);
      assertTrue(upper[1] > lower[1] + lower[3],
          "cards " + i + " and " + (i + 1) + " must not overlap");
    }
    assertTrue(WorkshopScreen.vehicleRect(3)[1]
        > WorkshopScreen.selectRect()[1] + WorkshopScreen.selectRect()[3],
        "fourth card bottom must clear the SELECT CAR button");
    // The technical panel spans the full main-area width at the bottom of the screen.
    float[] tech = WorkshopScreen.techRect();
    assertEquals(800f, tech[0] + tech[2], 0.001f);
    assertEquals(0f, tech[1], 0.001f);
    assertNull(null);
  }

  @Test
  void frontAndSidePreviewsAreLargeEqualIshAndShareAFloorLine() {
    float[] views = WorkshopScreen.viewsRect();
    float[] front = WorkshopScreen.frontViewRect();
    float[] side = WorkshopScreen.sideViewRect();
    // Both previews live in the unframed cars area above the technical panel (no panel
    // around them), side by side with a clear gap.
    assertTrue(front[0] >= views[0] && front[1] >= views[1]
        && front[0] + front[2] <= views[0] + views[2]
        && front[1] + front[3] <= views[1] + views[3], "front preview inside cars area");
    assertTrue(side[0] >= views[0] && side[1] >= views[1]
        && side[0] + side[2] <= views[0] + views[2]
        && side[1] + side[3] <= views[1] + views[3], "side preview inside cars area");
    assertTrue(front[0] + front[2] < side[0], "front sits left of side");
    assertTrue(side[0] - (front[0] + front[2]) >= 8f, "previews are separated, not overlapping");
    // Large, equal-ish prominence: neither preview is squeezed to a sliver of the area.
    assertTrue(front[2] >= 190f, "front preview is large, got width " + front[2]);
    assertTrue(side[2] >= 320f, "side preview is large, got width " + side[2]);
    float widthRatio = front[2] / side[2];
    assertTrue(widthRatio >= 0.5f && widthRatio <= 0.75f,
        "front/side widths are equal-ish, ratio=" + widthRatio);
    // Same floor line and same height band: both cars rest on one ground line.
    assertEquals(front[1], side[1], 0.001f, "previews share the floor line (bottom y)");
    assertEquals(front[3], side[3], 0.001f, "previews share the same height band");
    // The pair fills the cars-area width.
    float usedWidth = side[0] + side[2] - front[0];
    assertTrue(usedWidth >= views[2] - 40f,
        "front+side fill the cars area width, used=" + usedWidth);
    // And both bottoms sit above the technical panel top.
    float[] tech = WorkshopScreen.techRect();
    assertTrue(front[1] >= tech[1] + tech[3], "previews sit above the technical panel");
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

  private static void hoverAt(GameInput input, ScriptedMouse mouse, WorkshopScreen screen,
      float[] rect) {
    float centerX = rect[0] + rect[2] / 2f;
    float centerY = rect[1] + rect[3] / 2f;
    mouse.move(Math.round(centerX), Math.round(600f - centerY));
    render(input, screen, 1);
  }

  private static void click(GameInput input, ScriptedMouse mouse, WorkshopScreen screen,
      float[] rect) {
    float centerX = rect[0] + rect[2] / 2f;
    float centerY = rect[1] + rect[3] / 2f;
    mouse.press(Math.round(centerX), Math.round(600f - centerY));
    render(input, screen, 1);
    mouse.release();
    render(input, screen, 1);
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

    void move(int x, int y) {
      this.x = x;
      this.y = y;
    }

    void release() { held.clear(); }

    @Override public int x() { return x; }

    @Override public int y() { return y; }

    @Override public boolean pressed(int button) { return held.contains(button); }

    @Override public boolean justPressed(int button) { return false; }
  }
}
