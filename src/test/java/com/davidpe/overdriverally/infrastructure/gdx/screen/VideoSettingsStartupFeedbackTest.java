package com.davidpe.overdriverally.infrastructure.gdx.screen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.davidpe.overdriverally.infrastructure.gdx.VideoDisplaySettings;
import com.davidpe.overdriverally.infrastructure.gdx.VideoSettingsStore;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class VideoSettingsStartupFeedbackTest {
  private static final VideoDisplaySettings.VideoState USABLE_STATE =
      new VideoDisplaySettings.VideoState(false, 800, 600, 800, 600, "Monitor A", null);

  @Test
  void rejectedFullscreenRestorationProducesOneReadableStartupNotice() {
    VideoDisplaySettings.ApplyResult rejected = new VideoDisplaySettings.ApplyResult(
        false, "El modo guardado fue rechazado; se mantiene un modo usable.", USABLE_STATE);

    assertEquals("El modo guardado fue rechazado; se mantiene un modo usable.",
        VideoSettingsScreen.startupFeedback(rejected));
    assertEquals("", VideoSettingsScreen.startupFeedback(null), "consumed result is not replayed");
  }

  @Test
  void successfulOrAbsentRestorationDoesNotShowAnError() {
    VideoDisplaySettings.ApplyResult successful = new VideoDisplaySettings.ApplyResult(
        true, "Preferencia restaurada.", USABLE_STATE);

    assertEquals("", VideoSettingsScreen.startupFeedback(successful));
    assertEquals("", VideoSettingsScreen.startupFeedback(null));
  }

  @Test
  void rejectedFullscreenRestoreKeepsWelcomeUsableAndFeedsFirstSettingsOpening() {
    VideoDisplaySettings.VideoMode mode = new VideoDisplaySettings.VideoMode(1920, 1080, 144);
    VideoSettingsStore store = new MemoryStore(new VideoSettingsStore.SavedVideoPreference(
        true, mode, "Monitor A", 800, 600));
    VideoDisplaySettings settings = new VideoDisplaySettings(new RejectingBackend(mode))
        .withSettingsStore(store);

    VideoDisplaySettings.ApplyResult restore = settings.restoreSavedPreference();

    assertFalse(restore.success());
    assertFalse(restore.state().fullscreen(), "Welcome keeps a usable windowed state");
    assertEquals(restore.message(), VideoSettingsScreen.startupFeedback(restore));
    assertEquals("", VideoSettingsScreen.startupFeedback(null), "second Settings opening is clean");
  }

  private static final class MemoryStore implements VideoSettingsStore {
    private final SavedVideoPreference saved;
    MemoryStore(SavedVideoPreference saved) { this.saved = saved; }
    public Optional<SavedVideoPreference> load() { return Optional.of(saved); }
    public void save(SavedVideoPreference ignored) {}
  }

  private static final class RejectingBackend implements VideoDisplaySettings.DisplayBackend {
    private final VideoDisplaySettings.VideoMode mode;
    RejectingBackend(VideoDisplaySettings.VideoMode mode) { this.mode = mode; }
    public String monitorName() { return "Monitor A"; }
    public List<VideoDisplaySettings.VideoMode> advertisedModes() { return List.of(mode); }
    public VideoDisplaySettings.VideoMode currentDisplayMode() { return mode; }
    public boolean fullscreen() { return false; }
    public int logicalWidth() { return 800; }
    public int logicalHeight() { return 600; }
    public int framebufferWidth() { return 800; }
    public int framebufferHeight() { return 600; }
    public boolean supportsDisplayModeChange() { return true; }
    public boolean setFullscreen(VideoDisplaySettings.VideoMode ignored) { return false; }
    public boolean setWindowed(int width, int height) { return true; }
    public void setResizable(boolean resizable) {}
  }
}
