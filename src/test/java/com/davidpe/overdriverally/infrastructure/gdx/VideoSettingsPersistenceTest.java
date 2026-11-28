package com.davidpe.overdriverally.infrastructure.gdx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class VideoSettingsPersistenceTest {
  private static final VideoDisplaySettings.VideoMode FULL_HD =
      new VideoDisplaySettings.VideoMode(1920, 1080, 144);

  @Test
  void successfulApplicationRoundTripsOnlyThroughTheRallyStore() {
    MemoryStore store = new MemoryStore();
    FakeBackend backend = new FakeBackend(List.of(FULL_HD));
    VideoDisplaySettings settings = new VideoDisplaySettings(backend).withSettingsStore(store);

    VideoDisplaySettings.ApplyResult result = settings.applyFullscreen(FULL_HD);

    assertTrue(result.success());
    assertEquals(new VideoSettingsStore.SavedVideoPreference(true, FULL_HD, "Monitor A", 800, 600),
        store.value);
    assertEquals(store.value, store.load().orElseThrow());
  }

  @Test
  void absentOrCorruptPreferencesAreIgnoredWithoutBackendMutation() {
    for (VideoSettingsStore.SavedVideoPreference corrupt : List.of(
        new VideoSettingsStore.SavedVideoPreference(true, null, "Monitor A", 800, 600),
        new VideoSettingsStore.SavedVideoPreference(false, null, "Monitor A", 100, 100))) {
      MemoryStore store = new MemoryStore(corrupt);
      FakeBackend backend = new FakeBackend(List.of(FULL_HD));
      VideoDisplaySettings.ApplyResult result =
          new VideoDisplaySettings(backend).withSettingsStore(store).restoreSavedPreference();
      assertFalse(result.success());
      assertEquals(0, backend.fullscreenCalls + backend.windowedCalls);
      assertEquals(corrupt, store.value, "failed restoration must not rewrite preferences");
    }

    FakeBackend absentBackend = new FakeBackend(List.of(FULL_HD));
    VideoDisplaySettings.ApplyResult absent = new VideoDisplaySettings(absentBackend)
        .withSettingsStore(new MemoryStore()).restoreSavedPreference();
    assertTrue(absent.success());
    assertEquals(0, absentBackend.fullscreenCalls + absentBackend.windowedCalls);
  }

  @Test
  void unavailableMonitorModeDoesNotAttemptOrPersistAStalePreference() {
    VideoSettingsStore.SavedVideoPreference saved =
        new VideoSettingsStore.SavedVideoPreference(true, FULL_HD, "Monitor A", 800, 600);
    MemoryStore store = new MemoryStore(saved);
    FakeBackend backend = new FakeBackend(List.of(new VideoDisplaySettings.VideoMode(1280, 720, 60)));
    VideoDisplaySettings.ApplyResult result =
        new VideoDisplaySettings(backend).withSettingsStore(store).restoreSavedPreference();

    assertFalse(result.success());
    assertEquals(0, backend.fullscreenCalls);
    assertEquals(saved, store.value);
  }

  @Test
  void rejectedRestoreLeavesUsableStateAndDoesNotPersistFailure() {
    VideoSettingsStore.SavedVideoPreference saved =
        new VideoSettingsStore.SavedVideoPreference(true, FULL_HD, "Monitor A", 800, 600);
    MemoryStore store = new MemoryStore(saved);
    FakeBackend backend = new FakeBackend(List.of(FULL_HD));
    backend.rejectFullscreen = true;
    VideoDisplaySettings.ApplyResult result =
        new VideoDisplaySettings(backend).withSettingsStore(store).restoreSavedPreference();

    assertFalse(result.success());
    assertFalse(result.state().fullscreen());
    assertEquals(saved, store.value);
  }

  @Test
  void savedWindowSizeIsRestoredAfterBackendBecomesAvailable() {
    VideoSettingsStore.SavedVideoPreference saved =
        new VideoSettingsStore.SavedVideoPreference(false, null, "Monitor A", 700, 500);
    MemoryStore store = new MemoryStore(saved);
    FakeBackend backend = new FakeBackend(List.of(FULL_HD));
    VideoDisplaySettings.ApplyResult result =
        new VideoDisplaySettings(backend).withSettingsStore(store).restoreSavedPreference();

    assertTrue(result.success());
    assertFalse(result.state().fullscreen());
    assertEquals(700, result.state().windowWidth());
    assertEquals(500, result.state().windowHeight());
  }

  private static final class MemoryStore implements VideoSettingsStore {
    private SavedVideoPreference value;
    MemoryStore() {}
    MemoryStore(SavedVideoPreference value) { this.value = value; }
    public Optional<SavedVideoPreference> load() { return Optional.ofNullable(value); }
    public void save(SavedVideoPreference preference) { value = preference; }
  }

  private static final class FakeBackend implements VideoDisplaySettings.DisplayBackend {
    private final List<VideoDisplaySettings.VideoMode> advertised;
    private VideoDisplaySettings.VideoMode currentMode = FULL_HD;
    private boolean fullscreen;
    private boolean rejectFullscreen;
    private int logicalWidth = 800;
    private int logicalHeight = 600;
    private int fullscreenCalls;
    private int windowedCalls;

    FakeBackend(List<VideoDisplaySettings.VideoMode> advertised) {
      this.advertised = new ArrayList<>(advertised);
    }
    public String monitorName() { return "Monitor A"; }
    public List<VideoDisplaySettings.VideoMode> advertisedModes() { return advertised; }
    public VideoDisplaySettings.VideoMode currentDisplayMode() { return currentMode; }
    public boolean fullscreen() { return fullscreen; }
    public int logicalWidth() { return logicalWidth; }
    public int logicalHeight() { return logicalHeight; }
    public int framebufferWidth() { return logicalWidth; }
    public int framebufferHeight() { return logicalHeight; }
    public boolean supportsDisplayModeChange() { return true; }
    public boolean setFullscreen(VideoDisplaySettings.VideoMode mode) {
      fullscreenCalls++;
      if (rejectFullscreen) return false;
      fullscreen = true;
      currentMode = mode;
      logicalWidth = mode.width();
      logicalHeight = mode.height();
      return true;
    }
    public boolean setWindowed(int width, int height) {
      windowedCalls++;
      fullscreen = false;
      logicalWidth = width;
      logicalHeight = height;
      return true;
    }
    public void setResizable(boolean resizable) {}
  }
}
