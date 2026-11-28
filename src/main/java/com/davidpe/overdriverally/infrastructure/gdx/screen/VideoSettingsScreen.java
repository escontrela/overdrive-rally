package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.graphics.Color;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import com.davidpe.overdriverally.infrastructure.gdx.VideoDisplaySettings;
import com.davidpe.overdriverally.infrastructure.gdx.VideoDisplaySettings.ApplyResult;
import com.davidpe.overdriverally.infrastructure.gdx.VideoDisplaySettings.DisplayCatalog;
import com.davidpe.overdriverally.infrastructure.gdx.VideoDisplaySettings.VideoMode;
import com.davidpe.overdriverally.infrastructure.gdx.VideoDisplaySettings.VideoState;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import java.util.List;
import java.util.function.Consumer;

/** Video-only Settings screen; all screen replacement is requested through the composition root. */
public final class VideoSettingsScreen extends ScreenBase {
  public static final String TITLE = "VIDEO SETTINGS";
  public static final String HELP = "UP/DOWN: elegir   ENTER: activar/aplicar   ESC: volver";
  public static final String EMPTY_CATALOG = "No hay modos disponibles para este monitor";

  private static final Color CLEAR_COLOR = new Color(0.015f, 0.025f, 0.07f, 1f);
  private static final float LIST_TOP = 458f;
  private static final float ROW_HEIGHT = 24f;

  private final GameInput input;
  private final ScreenTransitionHandler transitions;
  private final VideoDisplaySettings videoSettings;
  private final ApplyResult startupRestore;
  private final Consumer<CameraDistance> cameraDistanceSaver;
  private final VideoSettingsMenuState menu = new VideoSettingsMenuState();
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
    drawContents();
    endFrame();
  }

  VideoSettingsMenuState menuState() { return menu; }
  String feedback() { return feedback; }

  static String startupFeedback(ApplyResult result) {
    return result != null && !result.success() ? result.message() : "";
  }

  private void handleInput() {
    if (input.justPressed(GameInput.KEY_EXIT)) {
      transitions.onTransitionRequested(ScreenTransitionRequest.EXIT_SETTINGS);
      return;
    }
    if (input.justPressed(GameInput.KEY_UP)) menu.move(-1);
    if (input.justPressed(GameInput.KEY_DOWN)) menu.move(1);
    if (input.justPressed(GameInput.KEY_CONFIRM)) activateSelection();
  }

  private void activateSelection() {
    switch (menu.activate()) {
      case SELECT_MODE -> feedback = "Modo seleccionado. Pulsa ENTER en Aplicar.";
      case SELECT_CAMERA -> {
        selectedCameraDistance = menu.selectedCameraDistance();
        cameraDistanceSaver.accept(selectedCameraDistance);
        feedback = "Distancia inicial " + selectedCameraDistance.name() + " guardada.";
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
      menu.replaceCatalog(List.of(), false, null);
      feedback = "No se pudo consultar el monitor; vuelve con ESC.";
    }
    catalogLoaded = true;
  }

  private void drawContents() {
    drawCentered(titleFont, TITLE, WORLD_WIDTH / 2f, 565f, Color.CYAN);
    hintFont.setColor(Color.LIGHT_GRAY);
    hintFont.draw(batch, "Monitor: " + monitorName, 32f, 532f);
    hintFont.draw(batch, currentModeText(), 32f, 507f);
    hintFont.draw(batch, HELP, 32f, 480f);

    int start = menu.pageStart();
    int end = menu.pageEnd();
    if (!catalogLoaded || menu.modes().isEmpty()) {
      drawCentered(hintFont, EMPTY_CATALOG, WORLD_WIDTH / 2f, LIST_TOP, Color.ORANGE);
    } else {
      for (int index = start; index < end; index++) {
        boolean selected = menu.selectedEntry() == index;
        drawRow(menu.entryLabel(index).replace(" × ", " x "), index - start, selected);
      }
      hintFont.draw(batch, "Página " + menu.pageNumber() + "/" + menu.pageCount(), 650f, 190f);
    }
    if (!feedback.isBlank()) {
      hintFont.setColor(Color.YELLOW);
      hintFont.draw(batch, feedback, 32f, 82f);
    }
    hintFont.setColor(Color.LIGHT_GRAY);
    hintFont.draw(batch, "ESC: Volver al menú principal", 32f, 48f);
  }

  private void drawRow(String text, int row, boolean selected) {
    hintFont.setColor(selected ? Color.YELLOW : Color.WHITE);
    hintFont.draw(batch, (selected ? "> " : "  ") + text, 52f, LIST_TOP - row * ROW_HEIGHT);
  }

  private String currentModeText() {
    if (currentState == null) return "Modo actual: no disponible";
    if (currentState.fullscreen() && currentState.displayMode() != null) {
      return "Modo actual: Fullscreen " + displayLabel(currentState.displayMode());
    }
    return "Modo actual: Windowed " + currentState.windowWidth() + " x "
        + currentState.windowHeight() + " (lógico; framebuffer "
        + currentState.framebufferWidth() + " x " + currentState.framebufferHeight() + ")";
  }

  /** The default BitmapFont does not contain the multiplication glyph; keep labels readable. */
  private static String displayLabel(VideoMode mode) {
    return mode.label().replace(" × ", " x ");
  }
}
