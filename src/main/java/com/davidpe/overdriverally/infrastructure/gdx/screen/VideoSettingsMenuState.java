package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.davidpe.overdriverally.infrastructure.gdx.VideoDisplaySettings.VideoMode;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import java.util.List;

/** Pure keyboard/menu state for the video Settings screen. */
public final class VideoSettingsMenuState {
  public static final int PAGE_SIZE = 10;

  public enum Action { SELECT_MODE, SELECT_CAMERA, WINDOWED, FULLSCREEN, APPLY, REFRESH, BACK }

  private static final CameraDistance[] CAMERA_LEVELS = CameraDistance.values();

  private List<VideoMode> modes = List.of();
  private int selectedEntry;
  private int selectedModeIndex = -1;
  private boolean targetFullscreen;
  private CameraDistance selectedCameraDistance = CameraDistance.DEFAULT;

  public void replaceCatalog(List<VideoMode> modes, boolean fullscreen, VideoMode currentMode) {
    replaceCatalog(modes, fullscreen, currentMode, CameraDistance.DEFAULT);
  }

  public void replaceCatalog(List<VideoMode> modes, boolean fullscreen, VideoMode currentMode,
      CameraDistance cameraDistance) {
    this.modes = List.copyOf(modes == null ? List.of() : modes);
    targetFullscreen = fullscreen;
    selectedEntry = 0;
    selectedModeIndex = -1;
    selectedCameraDistance = cameraDistance != null ? cameraDistance : CameraDistance.DEFAULT;
    if (currentMode != null) {
      for (int i = 0; i < this.modes.size(); i++) {
        VideoMode candidate = this.modes.get(i);
        if (candidate.equals(currentMode)
            || (candidate.width() == currentMode.width() && candidate.height() == currentMode.height())) {
          selectedEntry = i;
          selectedModeIndex = i;
          break;
        }
      }
    }
  }

  public List<VideoMode> modes() { return modes; }
  public int selectedEntry() { return selectedEntry; }
  public int selectedModeIndex() { return selectedModeIndex; }
  public CameraDistance selectedCameraDistance() { return selectedCameraDistance; }
  void restoreSelectedCameraDistance(CameraDistance cameraDistance) {
    selectedCameraDistance = cameraDistance != null ? cameraDistance : CameraDistance.DEFAULT;
  }
  public boolean targetFullscreen() { return targetFullscreen; }
  public int controlCount() { return 5; }
  public int cameraEntryCount() { return CAMERA_LEVELS.length; }
  public int entryCount() { return modes.size() + cameraEntryCount() + controlCount(); }
  public int pageStart() {
    return modes.isEmpty() ? 0 : Math.min(selectedEntry / PAGE_SIZE * PAGE_SIZE,
        ((modes.size() - 1) / PAGE_SIZE) * PAGE_SIZE);
  }
  public int pageEnd() { return Math.min(modes.size(), pageStart() + PAGE_SIZE); }
  public int pageNumber() { return modes.isEmpty() ? 1 : pageStart() / PAGE_SIZE + 1; }
  public int pageCount() { return Math.max(1, (modes.size() + PAGE_SIZE - 1) / PAGE_SIZE); }

  public void move(int direction) {
    if (entryCount() == 0 || direction == 0) return;
    selectedEntry = Math.floorMod(selectedEntry + direction, entryCount());
  }

  public void setTargetFullscreen(boolean fullscreen) { targetFullscreen = fullscreen; }

  public Action activate() {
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
      case 0 -> { targetFullscreen = false; yield Action.WINDOWED; }
      case 1 -> { targetFullscreen = true; yield Action.FULLSCREEN; }
      case 2 -> Action.APPLY;
      case 3 -> Action.REFRESH;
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
      case 0 -> "Windowed";
      case 1 -> "Fullscreen";
      case 2 -> "Aplicar";
      case 3 -> "Refresh";
      default -> "Volver";
    };
  }
}
