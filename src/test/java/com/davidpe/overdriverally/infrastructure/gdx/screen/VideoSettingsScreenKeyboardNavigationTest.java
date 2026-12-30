package com.davidpe.overdriverally.infrastructure.gdx.screen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.infrastructure.gdx.HeadlessGdx;
import com.davidpe.overdriverally.infrastructure.gdx.VideoDisplaySettings;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Keyboard navigation regression test for the two-column Settings screen: LEFT/RIGHT jump between
 * the resolution column and the right controls (camera rows plus screen actions), UP/DOWN keep
 * their flat traversal, ENTER still selects/applies and ESC still exits — without walking through
 * every resolution row first. Drives the production screen headless, like the Workshop tests.
 */
class VideoSettingsScreenKeyboardNavigationTest {

  @BeforeAll
  static void installHeadless() { HeadlessGdx.install(); }

  @AfterAll
  static void restoreHeadless() { HeadlessGdx.restore(); }

  @Test
  void leftRightReachTheControlsAndEnterStillAppliesAndReturns() {
    ScriptedKeys keys = new ScriptedKeys();
    GameInput input = new GameInput(keys);
    List<ScreenTransitionRequest> requests = new ArrayList<>();
    VideoDisplaySettings.VideoMode current = new VideoDisplaySettings.VideoMode(1920, 1080, 60);
    VideoSettingsScreen screen = newScreen(input, requests, List.of(
        new VideoDisplaySettings.VideoMode(1280, 720, 60),
        new VideoDisplaySettings.VideoMode(1920, 1080, 144),
        new VideoDisplaySettings.VideoMode(1600, 900, 60)), current);
    try {
      assertEquals(2, screen.menuState().selectedEntry(),
          "the current mode's row is highlighted first");

      tap(input, keys, screen, GameInput.KEY_RIGHT);
      assertEquals(3, screen.menuState().selectedEntry(),
          "RIGHT jumps straight to the camera column");
      assertTrue(screen.menuState().isCameraEntry(screen.menuState().selectedEntry()));
      int afterRight = screen.menuState().selectedEntry();
      tap(input, keys, screen, GameInput.KEY_RIGHT);
      assertEquals(afterRight, screen.menuState().selectedEntry(),
          "RIGHT again stays in the right column");

      for (int i = 0; i < screen.menuState().cameraEntryCount()+1; i++) tap(input, keys, screen, GameInput.KEY_DOWN);
      assertEquals(screen.menuState().modes().size()+screen.menuState().cameraEntryCount()+1, screen.menuState().selectedEntry(), "DOWN reaches the Windowed row");
      tap(input, keys, screen, GameInput.KEY_CONFIRM);
      assertTrue(screen.feedback().contains("Windowed"),
          "ENTER on the Windowed row still selects it");

      tap(input, keys, screen, GameInput.KEY_LEFT);
      assertEquals(2, screen.menuState().selectedEntry(),
          "LEFT returns to the resolution row the player left");
      int afterLeft = screen.menuState().selectedEntry();
      tap(input, keys, screen, GameInput.KEY_LEFT);
      assertEquals(afterLeft, screen.menuState().selectedEntry(),
          "LEFT again stays in the resolution column");

      tap(input, keys, screen, GameInput.KEY_RIGHT);
      assertEquals(screen.menuState().modes().size()+screen.menuState().cameraEntryCount()+1, screen.menuState().selectedEntry(),
          "RIGHT returns to the remembered control row, not the camera top");

      // ENTER on a camera row still saves the initial camera distance without leaving Settings.
      for (int i = 0; i < 3; i++) tap(input, keys, screen, GameInput.KEY_UP);
      assertTrue(screen.menuState().isCameraEntry(screen.menuState().selectedEntry()));
      tap(input, keys, screen, GameInput.KEY_CONFIRM);
      assertTrue(requests.isEmpty(),
          "arrow walks and ENTER on a camera row never request a screen change");
      assertTrue(screen.feedback().contains("Distancia inicial"),
          "the camera preference save is still reported");
    } finally {
      screen.dispose();
    }
  }

  @Test
  void upDownStillTraverseResolutionsAndEnterBackStillExits() {
    ScriptedKeys keys = new ScriptedKeys();
    GameInput input = new GameInput(keys);
    List<ScreenTransitionRequest> requests = new ArrayList<>();
    VideoDisplaySettings.VideoMode current = new VideoDisplaySettings.VideoMode(1920, 1080, 60);
    VideoSettingsScreen screen = newScreen(input, requests, List.of(
        new VideoDisplaySettings.VideoMode(1280, 720, 60),
        new VideoDisplaySettings.VideoMode(1920, 1080, 144),
        new VideoDisplaySettings.VideoMode(1600, 900, 60)), current);
    try {
      assertEquals(2, screen.menuState().selectedEntry());

      tap(input, keys, screen, GameInput.KEY_UP);
      assertEquals(1, screen.menuState().selectedEntry(), "UP follows the sorted catalog");
      tap(input, keys, screen, GameInput.KEY_UP);
      assertEquals(0, screen.menuState().selectedEntry(), "UP still moves inside the list");
      tap(input, keys, screen, GameInput.KEY_CONFIRM);
      assertEquals(0, screen.menuState().selectedModeIndex(),
          "ENTER still selects the focused resolution");

      // Flat traversal across the whole list still works, column jumps notwithstanding.
      for (int i = 0; i < screen.menuState().entryCount()-1; i++) tap(input, keys, screen, GameInput.KEY_DOWN);
      assertEquals(screen.menuState().entryCount()-1, screen.menuState().selectedEntry(), "DOWN reaches the final Volver row");

      tap(input, keys, screen, GameInput.KEY_CONFIRM);
      assertEquals(List.of(ScreenTransitionRequest.EXIT_SETTINGS), requests,
          "ENTER on the Volver row still exits Settings");
    } finally {
      screen.dispose();
    }
  }

  @Test
  void emptyCatalogKeepsArrowNavigationInsideTheRightControls() {
    ScriptedKeys keys = new ScriptedKeys();
    GameInput input = new GameInput(keys);
    List<ScreenTransitionRequest> requests = new ArrayList<>();
    VideoSettingsScreen screen = newScreen(input, requests, List.of(),
        new VideoDisplaySettings.VideoMode(1920, 1080, 60));
    try {
      assertEquals(0, screen.menuState().selectedEntry(),
          "focus starts on the camera column when there are no modes");

      tap(input, keys, screen, GameInput.KEY_LEFT);
      assertEquals(0, screen.menuState().selectedEntry(), "LEFT stays in the right column");
      tap(input, keys, screen, GameInput.KEY_RIGHT);
      assertEquals(0, screen.menuState().selectedEntry(), "RIGHT stays in the right column");

      for (int i = 0; i < screen.menuState().cameraEntryCount(); i++) tap(input, keys, screen, GameInput.KEY_DOWN);
      assertEquals(screen.menuState().cameraEntryCount(), screen.menuState().selectedEntry(), "DOWN still reaches the controls");

      tap(input, keys, screen, GameInput.KEY_EXIT);
      assertEquals(List.of(ScreenTransitionRequest.EXIT_SETTINGS), requests, "ESC still exits");
    } finally {
      screen.dispose();
    }
  }

  @Test
  void helpExplainsTheTwoColumnNavigation() {
    assertTrue(VideoSettingsScreen.HELP.contains("LEFT / RIGHT"),
        "the help line documents the column keys");
    assertTrue(VideoSettingsScreen.HELP.contains("UP / DOWN"),
        "the help line documents UP/DOWN");
    assertTrue(VideoSettingsScreen.HELP.contains("ENTER"));
    assertTrue(VideoSettingsScreen.HELP.contains("ESC"));
  }

  @Test
  void trainingRivalToggleSavesASettingForTheNextTrainingEntry() {
    ScriptedKeys keys = new ScriptedKeys();
    GameInput input = new GameInput(keys);
    List<Boolean> saves = new ArrayList<>();
    VideoSettingsScreen screen = new VideoSettingsScreen(input, request -> {},
        new VideoDisplaySettings(new FakeBackend(List.of(),
            new VideoDisplaySettings.VideoMode(800, 600, 60))), null,
        com.davidpe.overdriverally.infrastructure.gdx.CameraDistance.DEFAULT, distance -> {},
        settings -> {}, saves::add);
    try {
      screen.show();
      screen.resize(800, 600);
      screen.menuState().move(Math.floorMod(screen.menuState().cameraEntryCount()+5 - screen.menuState().selectedEntry(),
          screen.menuState().entryCount()));
      tap(input, keys, screen, GameInput.KEY_CONFIRM);
      assertEquals(List.of(true), saves);
      assertEquals("Rival de entrenamiento: ON", screen.menuState().entryLabel(screen.menuState().cameraEntryCount()+5));
      assertTrue(screen.feedback().contains("se aplica al iniciar Training"));
    } finally {
      screen.dispose();
    }
  }

  @Test
  void lapCoverageSelectionCyclesAndSavesWithoutChangingOtherSettings() {
    ScriptedKeys keys = new ScriptedKeys();
    GameInput input = new GameInput(keys);
    List<ScreenTransitionRequest> requests = new ArrayList<>();
    List<Integer> saves = new ArrayList<>();
    VideoSettingsScreen screen = newScreen(input, requests, List.of(),
        new VideoDisplaySettings.VideoMode(800, 600, 60));
    try {
      screen.setLapCoverageSettings(
          com.davidpe.overdriverally.domain.race.LapCoverageRequirement.TRAINING_DEFAULT,
          value -> saves.add(value.minimumPercent()));
      screen.menuState().move(screen.menuState().cameraEntryCount()+7 - screen.menuState().selectedEntry());
      assertEquals("Pista valida minima: 85%", screen.menuState().entryLabel(screen.menuState().cameraEntryCount()+7));
      for (int i = 0; i < 7; i++) tap(input, keys, screen, GameInput.KEY_CONFIRM);
      assertEquals(List.of(90, 95, 100, 70, 75, 80, 85), saves);
      assertEquals("Pista valida minima: 85%", screen.menuState().entryLabel(screen.menuState().cameraEntryCount()+7));
      assertTrue(requests.isEmpty());
      screen.setLapCoverageSettings(new com.davidpe.overdriverally.domain.race.LapCoverageRequirement(90),
          value -> { throw new IllegalStateException("store unavailable"); });
      tap(input, keys, screen, GameInput.KEY_CONFIRM);
      assertEquals(90, screen.menuState().lapCoverage().minimumPercent());
      assertTrue(screen.feedback().contains("No se pudo guardar"));
    } finally {
      screen.dispose();
    }
  }

  private static VideoSettingsScreen newScreen(GameInput input,
      List<ScreenTransitionRequest> requests, List<VideoDisplaySettings.VideoMode> advertised,
      VideoDisplaySettings.VideoMode current) {
    VideoDisplaySettings settings = new VideoDisplaySettings(
        new FakeBackend(advertised, current));
    VideoSettingsScreen screen = new VideoSettingsScreen(input, requests::add, settings);
    screen.show();
    screen.resize(800, 600);
    return screen;
  }

  private static void render(GameInput input, VideoSettingsScreen screen, int frames) {
    for (int i = 0; i < frames; i++) {
      input.poll();
      screen.render(1f / 60f);
    }
  }

  private static void tap(GameInput input, ScriptedKeys keys, VideoSettingsScreen screen, int key) {
    keys.tap(key);
    render(input, screen, 1);
    keys.clear();
    render(input, screen, 1);
  }

  private static final class ScriptedKeys implements GameInput.KeyState {
    private final Set<Integer> held = new HashSet<>();

    void tap(int key) { held.add(key); }

    void clear() { held.clear(); }

    @Override public boolean pressed(int key) { return held.contains(key); }

    @Override public boolean justPressed(int key) { return false; }
  }

  private static final class FakeBackend implements VideoDisplaySettings.DisplayBackend {
    private final List<VideoDisplaySettings.VideoMode> advertised;
    private final VideoDisplaySettings.VideoMode current;

    FakeBackend(List<VideoDisplaySettings.VideoMode> advertised,
        VideoDisplaySettings.VideoMode current) {
      this.advertised = List.copyOf(advertised);
      this.current = current;
    }

    public String monitorName() { return "Fake monitor"; }
    public List<VideoDisplaySettings.VideoMode> advertisedModes() { return advertised; }
    public VideoDisplaySettings.VideoMode currentDisplayMode() { return current; }
    public boolean fullscreen() { return false; }
    public int logicalWidth() { return 800; }
    public int logicalHeight() { return 600; }
    public int framebufferWidth() { return 800; }
    public int framebufferHeight() { return 600; }
    public boolean supportsDisplayModeChange() { return true; }
    public boolean setFullscreen(VideoDisplaySettings.VideoMode mode) { return false; }
    public boolean setWindowed(int width, int height) { return true; }
    public void setResizable(boolean resizable) {}
  }
}
