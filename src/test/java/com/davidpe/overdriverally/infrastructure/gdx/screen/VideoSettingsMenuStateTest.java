package com.davidpe.overdriverally.infrastructure.gdx.screen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.infrastructure.gdx.VideoDisplaySettings.VideoMode;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class VideoSettingsMenuStateTest {

  @Test
  void emptyCatalogKeepsWindowedAndBackControlsAvailable() {
    VideoSettingsMenuState state = new VideoSettingsMenuState();
    state.replaceCatalog(List.of(), true, null);
    int cameras = state.cameraEntryCount();
    assertEquals(6, cameras, "six camera levels");

    assertEquals(cameras + 9, state.entryCount());
    state.move(cameras);
    assertEquals(VideoSettingsMenuState.Action.CONTROLLER_SETTINGS, state.activate());
    state.move(1);
    assertEquals(VideoSettingsMenuState.Action.WINDOWED, state.activate());
    state.move(-cameras);
    assertTrue(state.isCameraEntry(state.selectedEntry()), "camera rows stay available without display modes");
    assertEquals(VideoSettingsMenuState.Action.SELECT_CAMERA, state.activate());
    state.move(cameras + 3);
    assertEquals(VideoSettingsMenuState.Action.REFRESH, state.activate());
    state.move(4);
    assertEquals(VideoSettingsMenuState.Action.BACK, state.back());
    assertEquals(VideoSettingsMenuState.Action.BACK, state.activate());
  }

  @Test
  void arrowsWrapSelectionAndEnterHasPriorityOverModeRows() {
    VideoSettingsMenuState state = new VideoSettingsMenuState();
    List<VideoMode> modes = List.of(new VideoMode(1280, 720, 60), new VideoMode(1920, 1080, 144));
    state.replaceCatalog(modes, false, modes.get(1));

    assertEquals(1, state.selectedEntry(), "current mode is highlighted first");
    assertEquals(VideoSettingsMenuState.Action.SELECT_MODE, state.activate());
    assertEquals(1, state.selectedModeIndex());
    state.move(state.cameraEntryCount() + 2);
    assertEquals(VideoSettingsMenuState.Action.WINDOWED, state.activate());
    assertFalse(state.targetFullscreen());
    state.move(-2);
    assertEquals(VideoSettingsMenuState.Action.SELECT_CAMERA, state.activate());
    assertEquals(CameraDistance.ULTRA_EXTREMA, state.selectedCameraDistance());
    assertEquals("ULTRA EXTREMA [ACTUAL]", state.entryLabel(state.selectedEntry()));
    state.move(-1);
    assertEquals(VideoSettingsMenuState.Action.SELECT_CAMERA, state.activate());
    assertEquals(CameraDistance.EXTREMA_LEJANA, state.selectedCameraDistance());
    assertEquals("EXTREMA LEJANA [ACTUAL]", state.entryLabel(state.selectedEntry()));
    state.move(-1);
    assertEquals(VideoSettingsMenuState.Action.SELECT_CAMERA, state.activate());
    assertEquals(CameraDistance.ULTRA_LEJANA, state.selectedCameraDistance());
    assertEquals("ULTRA LEJANA [ACTUAL]", state.entryLabel(state.selectedEntry()));
    state.move(-1);
    assertEquals(VideoSettingsMenuState.Action.SELECT_CAMERA, state.activate());
    assertEquals(CameraDistance.LEJANA, state.selectedCameraDistance());
    state.move(-1);
    assertEquals(VideoSettingsMenuState.Action.SELECT_CAMERA, state.activate());
    assertEquals(CameraDistance.MEDIA, state.selectedCameraDistance());
    state.move(-1);
    assertEquals(VideoSettingsMenuState.Action.SELECT_CAMERA, state.activate());
    assertEquals(CameraDistance.CERCANA, state.selectedCameraDistance());
    state.move(-1);
    assertEquals(VideoSettingsMenuState.Action.SELECT_MODE, state.activate());
    state.move(-2);
    assertEquals(VideoSettingsMenuState.Action.BACK, state.activate());
    assertTrue(state.entryCount() > 0);
  }

  @Test
  void tenModePagesKeepControlsReachableAndPageFollowsSelection() {
    List<VideoMode> modes = new ArrayList<>();
    for (int i = 0; i < 23; i++) {
      modes.add(new VideoMode(800 + i * 10, 600, 60));
    }
    VideoSettingsMenuState state = new VideoSettingsMenuState();
    state.replaceCatalog(modes, true, modes.get(10));

    assertEquals(2, state.pageNumber());
    assertEquals(10, state.pageEnd() - state.pageStart());
    int windowedEntry = modes.size() + state.cameraEntryCount() + 1;
    state.move(windowedEntry - state.selectedEntry());
    assertEquals(VideoSettingsMenuState.Action.WINDOWED, state.activate());
    assertEquals(3, state.pageNumber(), "controls stay on the final page");
    assertEquals(3, state.pageCount());
    state.move(-(state.cameraEntryCount() + 1));
    assertEquals(modes.size(), state.selectedEntry(), "camera entries follow the paginated mode catalog");
    assertEquals(3, state.pageNumber(), "camera rows remain available on the final resolution page");
    assertEquals("CERCANA [ACTUAL]", state.entryLabel(state.selectedEntry()));
    assertEquals(VideoSettingsMenuState.Action.SELECT_CAMERA, state.activate());
    assertEquals(CameraDistance.CERCANA, state.selectedCameraDistance());
  }

  @Test
  void navigationResultConfirmsStableResolutionIdAndBackIsDistinct() {
    VideoSettingsMenuState state = new VideoSettingsMenuState();
    List<VideoMode> modes = List.of(new VideoMode(1280, 720, 60), new VideoMode(1920, 1080, 144));
    state.replaceCatalog(modes, false, modes.get(0));

    var confirmed = state.navigate(com.davidpe.overdriverally.application.menu.MenuAction.CONFIRM);
    assertEquals(com.davidpe.overdriverally.application.menu.MenuResult.Kind.CONFIRMED, confirmed.kind());
    assertEquals("resolution:1280x720@60", confirmed.selectedId());
    assertEquals(VideoSettingsMenuState.Action.SELECT_MODE, state.consumeActivatedAction());

    var back = state.navigate(com.davidpe.overdriverally.application.menu.MenuAction.BACK);
    assertEquals(com.davidpe.overdriverally.application.menu.MenuResult.Kind.BACK, back.kind());
    assertEquals(VideoSettingsMenuState.Action.BACK, state.back());
  }

  @Test
  void leftRightChangeColumnsAndRememberTheLastFocusedRow() {
    VideoSettingsMenuState state = new VideoSettingsMenuState();
    List<VideoMode> modes = List.of(new VideoMode(1280, 720, 60),
        new VideoMode(1920, 1080, 144), new VideoMode(1600, 900, 60));
    state.replaceCatalog(modes, false, modes.get(1));
    assertEquals(1, state.selectedEntry(), "current mode row is highlighted first");

    // UP/DOWN keep their flat traversal inside the resolution column.
    state.navigate(com.davidpe.overdriverally.application.menu.MenuAction.UP);
    assertEquals(0, state.selectedEntry());
    state.navigate(com.davidpe.overdriverally.application.menu.MenuAction.DOWN);
    assertEquals(1, state.selectedEntry());

    assertTrue(state.moveColumn(1), "RIGHT jumps to the right controls");
    assertEquals(3, state.selectedEntry(), "RIGHT lands on the first camera row");
    assertTrue(state.isCameraEntry(state.selectedEntry()));
    assertFalse(state.moveColumn(1), "RIGHT again stays in the right column");

    // UP/DOWN still cross between the columns when the focus walks past the boundaries.
    state.navigate(com.davidpe.overdriverally.application.menu.MenuAction.UP);
    assertEquals(2, state.selectedEntry(), "UP walks back into the last resolution row");
    state.navigate(com.davidpe.overdriverally.application.menu.MenuAction.DOWN);
    assertEquals(3, state.selectedEntry());

    for (int i = 0; i < state.cameraEntryCount() + 1; i++) {
      state.navigate(com.davidpe.overdriverally.application.menu.MenuAction.DOWN);
    }
    assertEquals(modes.size() + state.cameraEntryCount() + 1, state.selectedEntry(), "DOWN reaches the Windowed control row");

    assertTrue(state.moveColumn(-1), "LEFT returns to the resolution column");
    assertEquals(2, state.selectedEntry(), "LEFT returns to the last resolution row focused");
    assertFalse(state.moveColumn(-1), "LEFT again stays in the resolution column");

    assertTrue(state.moveColumn(1), "RIGHT returns to the remembered right row");
    assertEquals(modes.size() + state.cameraEntryCount() + 1, state.selectedEntry(), "the remembered control row is restored, not the top");
    assertEquals(VideoSettingsMenuState.Action.WINDOWED, state.activate());
  }

  @Test
  void emptyCatalogKeepsColumnMovesInTheRightControls() {
    VideoSettingsMenuState state = new VideoSettingsMenuState();
    state.replaceCatalog(List.of(), true, null);

    assertFalse(state.moveColumn(-1), "no resolutions to return to");
    assertFalse(state.moveColumn(1), "already in the right column");
    assertTrue(state.isCameraEntry(state.selectedEntry()));
    state.navigate(com.davidpe.overdriverally.application.menu.MenuAction.DOWN);
    assertEquals(VideoSettingsMenuState.Action.SELECT_CAMERA, state.activate());
  }

  @Test
  void resolutionIdsIncludeTheRefreshRateAndStayUnique() {
    VideoSettingsMenuState state = new VideoSettingsMenuState();
    // A catalog with several refresh rates for one resolution must keep unique stable ids;
    // MenuModel rejects duplicates, so building the options must not throw.
    List<VideoMode> modes = List.of(new VideoMode(1920, 1080, 60),
        new VideoMode(1920, 1080, 144), new VideoMode(1280, 720, 60));
    state.replaceCatalog(modes, false, modes.get(1));

    assertEquals(3 + state.cameraEntryCount() + 9, state.entryCount());
    var confirmed = state.navigate(com.davidpe.overdriverally.application.menu.MenuAction.CONFIRM);
    assertEquals("resolution:1920x1080@144", confirmed.selectedId());

    // Focus is preserved by the stable id when the catalog is refreshed.
    state.replaceCatalog(modes, false, modes.get(1));
    assertEquals(1, state.selectedEntry());
  }

  @Test
  void trainingRivalSettingIsOffByDefaultAndToggleableFromSettings() {
    VideoSettingsMenuState state = new VideoSettingsMenuState();
    state.replaceCatalog(List.of(), false, null);
    assertFalse(state.trainingRivalEnabled());
    state.move(state.cameraEntryCount()+5); // toggle after controller/screen actions.
    assertEquals(VideoSettingsMenuState.Action.TOGGLE_TRAINING_RIVAL, state.activate());
    assertTrue(state.trainingRivalEnabled());
    assertEquals("Rival de entrenamiento: ON", state.entryLabel(state.selectedEntry()));
  }

  @Test
  void infiniteFuelDefaultsOffAndHasAnIndependentToggle() {
    var state = new VideoSettingsMenuState();
    state.replaceCatalog(List.of(), false, null);
    assertFalse(state.infiniteFuel());
    state.move(state.cameraEntryCount()+6);
    assertEquals(VideoSettingsMenuState.Action.TOGGLE_INFINITE_FUEL, state.activate());
    assertTrue(state.infiniteFuel());
    assertFalse(state.trainingRivalEnabled());
    assertEquals("Combustible infinito: ON", state.entryLabel(state.selectedEntry()));
    assertEquals(VideoSettingsMenuState.Action.TOGGLE_INFINITE_FUEL, state.activate());
    assertFalse(state.infiniteFuel());
  }
}
