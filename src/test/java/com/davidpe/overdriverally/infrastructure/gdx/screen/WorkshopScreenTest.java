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
 * Esc exit, and mouse tab/select clicks at the virtual 800x600 size. */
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
        WorkshopScreen.selectRect()}) {
      assertTrue(rect[0] >= 0f && rect[1] >= 0f && rect[0] + rect[2] <= 800f
          && rect[1] + rect[3] <= 600f);
    }
    // The sidebar selector sits left of the views panel (views start at x=252).
    assertTrue(WorkshopScreen.vehicleRect(1)[0] + WorkshopScreen.vehicleRect(1)[2] < 252f);
    assertNull(null);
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
