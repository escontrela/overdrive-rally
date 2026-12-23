package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.davidpe.overdriverally.infrastructure.gdx.VideoDisplaySettings.VideoMode;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import com.davidpe.overdriverally.application.menu.MenuAction;
import com.davidpe.overdriverally.application.menu.MenuModel;
import com.davidpe.overdriverally.application.menu.MenuOption;
import java.util.List;
import com.davidpe.overdriverally.domain.race.LapCoverageRequirement;

/**
 * Pure keyboard/menu state for the video Settings screen.
 *
 * <p>The screen draws two columns: paginated resolution rows on the left and camera rows plus
 * screen actions on the right. UP/DOWN traverse the flat entry list with wrap, and LEFT/RIGHT jump
 * between the two columns through {@link #moveColumn(int)}, remembering the last focused row of
 * each. Resolution ids include the refresh rate so a catalog with several rates for one resolution
 * keeps unique stable ids.
 */
public final class VideoSettingsMenuState {
  public static final int PAGE_SIZE = 10;

  public enum Action { SELECT_MODE, SELECT_CAMERA, CONTROLLER_SETTINGS, WINDOWED, FULLSCREEN, APPLY, REFRESH, TOGGLE_TRAINING_RIVAL, TOGGLE_INFINITE_FUEL, SELECT_LAP_COVERAGE, BACK }

  private static final CameraDistance[] CAMERA_LEVELS = CameraDistance.values();

  private List<VideoMode> modes = List.of();
  private final MenuModel navigation = new MenuModel(List.of(), PAGE_SIZE);
  private int selectedModeIndex = -1;
  private boolean targetFullscreen;
  private CameraDistance selectedCameraDistance = CameraDistance.DEFAULT;
  private boolean trainingRivalEnabled;
  private boolean infiniteFuel;
  private LapCoverageRequirement lapCoverage = LapCoverageRequirement.TRAINING_DEFAULT;
  private Action activatedAction;
  private int rememberedLeftEntry = -1;
  private int rememberedRightEntry = -1;

  public void replaceCatalog(List<VideoMode> modes, boolean fullscreen, VideoMode currentMode) {
    replaceCatalog(modes, fullscreen, currentMode, CameraDistance.DEFAULT);
  }

  public void replaceCatalog(List<VideoMode> modes, boolean fullscreen, VideoMode currentMode,
      CameraDistance cameraDistance) {
    String previousId = navigation.selectedId();
    this.modes = List.copyOf(modes == null ? List.of() : modes);
    targetFullscreen = fullscreen;
    selectedModeIndex = -1;
    selectedCameraDistance = cameraDistance != null ? cameraDistance : CameraDistance.DEFAULT;
    if (currentMode != null) {
      for (int i = 0; i < this.modes.size(); i++) {
        VideoMode candidate = this.modes.get(i);
        if (candidate.equals(currentMode)) {
          selectedModeIndex = i;
          break;
        }
        if (selectedModeIndex < 0 && candidate.width() == currentMode.width()
            && candidate.height() == currentMode.height()) {
          selectedModeIndex = i;
        }
      }
    }
    navigation.setOptions(allEntries());
    if (previousId != null) {
      for (int i = 0; i < navigation.options().size(); i++) {
        if (previousId.equals(navigation.options().get(i).id())) {
          navigation.setSelectedIndex(i);
          return;
        }
      }
    }
    if (selectedModeIndex >= 0) {
      navigation.setSelectedIndex(selectedModeIndex);
    }
  }

  public List<VideoMode> modes() { return modes; }
  public int selectedEntry() { return navigation.selectedIndex(); }
  public int selectedModeIndex() { return selectedModeIndex; }
  public CameraDistance selectedCameraDistance() { return selectedCameraDistance; }
  void restoreSelectedCameraDistance(CameraDistance cameraDistance) {
    selectedCameraDistance = cameraDistance != null ? cameraDistance : CameraDistance.DEFAULT;
  }
  public boolean targetFullscreen() { return targetFullscreen; }
  public boolean trainingRivalEnabled() { return trainingRivalEnabled; }
  public void setTrainingRivalEnabled(boolean enabled) { trainingRivalEnabled = enabled; }
  public boolean infiniteFuel() { return infiniteFuel; }
  public void setInfiniteFuel(boolean infinite) { infiniteFuel = infinite; }
  public LapCoverageRequirement lapCoverage() { return lapCoverage; }
  public void setLapCoverage(LapCoverageRequirement requirement) { lapCoverage = requirement; }
  public int controlCount() { return 9; }
  public int cameraEntryCount() { return CAMERA_LEVELS.length; }
  public int entryCount() { return modes.size() + cameraEntryCount() + controlCount(); }
  public int pageStart() {
    int modeFocus = selectedEntry() < modes.size() ? selectedEntry()
        : Math.max(0, modes.size() - 1);
    return modes.isEmpty() ? 0 : Math.min(modeFocus / PAGE_SIZE * PAGE_SIZE,
        ((modes.size() - 1) / PAGE_SIZE) * PAGE_SIZE);
  }
  public int pageEnd() { return Math.min(modes.size(), pageStart() + PAGE_SIZE); }
  public int pageNumber() { return modes.isEmpty() ? 1 : pageStart() / PAGE_SIZE + 1; }
  public int pageCount() { return Math.max(1, (modes.size() + PAGE_SIZE - 1) / PAGE_SIZE); }

  public void move(int direction) {
    if (entryCount() == 0 || direction == 0) return;
    navigation.setSelectedIndex(Math.floorMod(selectedEntry() + direction, entryCount()));
    rememberColumnEntries();
  }

  /**
   * Keyboard fix for the two-column layout: LEFT/RIGHT jump between the resolution column and the
   * right controls (camera rows + screen actions). The last focused row of each column is
   * remembered, UP/DOWN keep their flat wrap traversal, and an empty resolution catalog keeps the
   * focus in the right column.
   *
   * @return {@code true} when the focus changed columns
   */
  public boolean moveColumn(int direction) {
    if (entryCount() == 0 || direction == 0) return false;
    int modeCount = modes.size();
    int current = selectedEntry();
    if (direction > 0) {
      if (current >= modeCount) return false; // already in the right column
      rememberedLeftEntry = current; // a later LEFT returns to this resolution row
      int target = rememberedRightEntry;
      if (target < modeCount || target >= entryCount()) {
        target = modeCount; // first camera row
      }
      navigation.setSelectedIndex(target);
      rememberColumnEntries();
      return true;
    }
    if (current < modeCount || modeCount == 0) {
      return false; // already in the left column, or no resolutions to return to
    }
    rememberedRightEntry = current; // a later RIGHT returns to this control row
    int target = rememberedLeftEntry;
    if (target < 0 || target >= modeCount) {
      target = Math.max(0, Math.min(selectedModeIndex, modeCount - 1));
    }
    navigation.setSelectedIndex(target);
    rememberColumnEntries();
    return true;
  }

  /** Keeps the last focused row of each column so LEFT/RIGHT return where the player left off. */
  private void rememberColumnEntries() {
    int current = selectedEntry();
    if (current < modes.size()) {
      rememberedLeftEntry = current;
    } else {
      rememberedRightEntry = current;
    }
  }

  public com.davidpe.overdriverally.application.menu.MenuResult navigate(MenuAction action) {
    var result = navigation.apply(action);
    rememberColumnEntries();
    if (result.kind() == com.davidpe.overdriverally.application.menu.MenuResult.Kind.CONFIRMED) {
      activatedAction = activate();
    }
    return result;
  }

  Action consumeActivatedAction() {
    Action action = activatedAction;
    activatedAction = null;
    return action == null ? activate() : action;
  }

  public void setTargetFullscreen(boolean fullscreen) { targetFullscreen = fullscreen; }

  public Action activate() {
    int selectedEntry = selectedEntry();
    if (selectedEntry < modes.size()) {
      selectedModeIndex = selectedEntry;
      return Action.SELECT_MODE;
    }
    int cameraStart = modes.size();
    if (selectedEntry < cameraStart + cameraEntryCount()) {
      selectedCameraDistance = CAMERA_LEVELS[selectedEntry - cameraStart];
      return Action.SELECT_CAMERA;
    }
    return switch (selectedEntry - cameraStart - cameraEntryCount()) {
      case 0 -> Action.CONTROLLER_SETTINGS;
      case 1 -> { targetFullscreen = false; yield Action.WINDOWED; }
      case 2 -> { targetFullscreen = true; yield Action.FULLSCREEN; }
      case 3 -> Action.APPLY;
      case 4 -> Action.REFRESH;
      case 5 -> { trainingRivalEnabled = !trainingRivalEnabled; yield Action.TOGGLE_TRAINING_RIVAL; }
      case 6 -> { infiniteFuel = !infiniteFuel; yield Action.TOGGLE_INFINITE_FUEL; }
      case 7 -> Action.SELECT_LAP_COVERAGE;
      default -> Action.BACK;
    };
  }

  /** Back is intentionally separate from the selectable rows so Esc always remains available. */
  public Action back() { return Action.BACK; }

  public boolean isCameraEntry(int entry) {
    return entry >= modes.size() && entry < modes.size() + cameraEntryCount();
  }

  public String entryLabel(int entry) {
    if (entry < modes.size()) return modes.get(entry).label();
    if (isCameraEntry(entry)) {
      CameraDistance level = CAMERA_LEVELS[entry - modes.size()];
      return level.displayName()
          + (level == selectedCameraDistance ? " [ACTUAL]" : "");
    }
    return switch (entry - modes.size() - cameraEntryCount()) {
      case 0 -> "Joy-Con / Controles";
      case 1 -> "Windowed";
      case 2 -> "Fullscreen";
      case 3 -> "Aplicar";
      case 4 -> "Refresh";
      case 5 -> "Rival de entrenamiento: " + (trainingRivalEnabled ? "ON" : "OFF");
      case 6 -> "Combustible infinito: " + (infiniteFuel ? "ON" : "OFF");
      case 7 -> "Pista valida minima: " + lapCoverage.minimumPercent() + "%";
      default -> "Volver";
    };
  }

  private List<MenuOption> allEntries() {
    java.util.ArrayList<MenuOption> entries = new java.util.ArrayList<>(entryCount());
    // The refresh rate is part of the stable id: a catalog that ever lists several rates for one
    // resolution keeps unique ids (MenuModel rejects duplicates) and preserves focus by mode.
    for (VideoMode mode : modes) entries.add(new MenuOption(
        "resolution:" + mode.width() + "x" + mode.height() + "@" + mode.refreshRate(),
        mode.label()));
    for (CameraDistance distance : CAMERA_LEVELS) entries.add(new MenuOption(
        "camera:" + distance.name(), distance.displayName()));
    entries.add(new MenuOption("controller-settings", "Joy-Con / Controles"));
    entries.add(new MenuOption("windowed", "Windowed"));
    entries.add(new MenuOption("fullscreen", "Fullscreen"));
    entries.add(new MenuOption("apply", "Aplicar"));
    entries.add(new MenuOption("refresh", "Refresh"));
    entries.add(new MenuOption("training-rival", "Rival de entrenamiento: "
        + (trainingRivalEnabled ? "ON" : "OFF")));
    entries.add(new MenuOption("infinite-fuel", "Combustible infinito: " + (infiniteFuel ? "ON" : "OFF")));
    entries.add(new MenuOption("lap-coverage", "Pista valida minima: " + lapCoverage.minimumPercent() + "%"));
    entries.add(new MenuOption("back", "Volver"));
    return entries;
  }
}
