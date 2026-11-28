package com.davidpe.overdriverally.infrastructure.gdx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class VideoDisplaySettingsTest {

  @Test
  void catalogFiltersDuplicatesKeepsHighestHzSortsAndLabelsAspectRatios() {
    List<VideoDisplaySettings.VideoMode> modes = VideoDisplaySettings.distinctModes(List.of(
        new VideoDisplaySettings.VideoMode(1920, 1080, 60),
        new VideoDisplaySettings.VideoMode(1920, 1080, 144),
        new VideoDisplaySettings.VideoMode(1440, 900, 60),
        new VideoDisplaySettings.VideoMode(1920, 1200, 75)));

    assertEquals(List.of(
        new VideoDisplaySettings.VideoMode(1440, 900, 60),
        new VideoDisplaySettings.VideoMode(1920, 1080, 144),
        new VideoDisplaySettings.VideoMode(1920, 1200, 75)), modes);
    assertEquals("1920 × 1080 (16:9, 144 Hz)", modes.get(1).label());
    assertEquals("1920 × 1200 (16:10, 75 Hz)", modes.get(2).label());
  }

  @Test
  void emptyCatalogDoesNotInventUniversalModes() {
    FakeDisplayBackend backend = new FakeDisplayBackend();
    assertTrue(new VideoDisplaySettings(backend).catalog().modes().isEmpty());
  }

  @Test
  void staleSelectionIsRejectedAfterMonitorChanges() {
    FakeDisplayBackend backend = new FakeDisplayBackend();
    backend.advertised = List.of(new VideoDisplaySettings.VideoMode(1920, 1080, 60));
    VideoDisplaySettings settings = new VideoDisplaySettings(backend);
    VideoDisplaySettings.VideoMode stale = settings.catalog().modes().getFirst();
    backend.advertised = List.of(new VideoDisplaySettings.VideoMode(1280, 720, 60));
    VideoDisplaySettings.ApplyResult result = settings.applyFullscreen(stale);
    assertFalse(result.success());
    assertTrue(result.message().contains("no está disponible"));
    assertFalse(backend.fullscreen);
  }

  @Test
  void successfulFullscreenApplicationReturnsObservedState() {
    FakeDisplayBackend backend = new FakeDisplayBackend();
    backend.advertised = List.of(new VideoDisplaySettings.VideoMode(1920, 1080, 60));
    VideoDisplaySettings.ApplyResult result = new VideoDisplaySettings(backend)
        .applyFullscreen(backend.advertised.getFirst());
    assertTrue(result.success());
    assertTrue(result.state().fullscreen());
    assertEquals(1920, result.state().framebufferWidth());
  }

  @Test
  void falseOrExceptionRollsBackToPreviousWindow() {
    for (Failure failure : Failure.values()) {
      FakeDisplayBackend backend = new FakeDisplayBackend();
      backend.advertised = List.of(new VideoDisplaySettings.VideoMode(1920, 1080, 60));
      backend.setFullscreenFailure = failure;
      VideoDisplaySettings settings = new VideoDisplaySettings(backend);
      VideoDisplaySettings.ApplyResult result = settings.applyFullscreen(backend.advertised.getFirst());
      assertFalse(result.success(), failure.name());
      assertFalse(result.state().fullscreen(), failure.name());
      assertEquals(800, result.state().windowWidth(), failure.name());
      assertEquals(600, result.state().windowHeight(), failure.name());
    }
  }

  @Test
  void supportsDisplayModeChangeFalseAvoidsBackendMutation() {
    FakeDisplayBackend backend = new FakeDisplayBackend();
    backend.advertised = List.of(new VideoDisplaySettings.VideoMode(1920, 1080, 60));
    backend.supportsChange = false;
    VideoDisplaySettings.ApplyResult result = new VideoDisplaySettings(backend)
        .applyFullscreen(backend.advertised.getFirst());
    assertFalse(result.success());
    assertEquals(0, backend.fullscreenCalls);
  }

  @Test
  void windowedRestorationUsesSavedLogicalSizeAndExposesHidpiSeparately() {
    FakeDisplayBackend backend = new FakeDisplayBackend();
    backend.fullscreen = true;
    backend.logicalWidth = 1920;
    backend.logicalHeight = 1080;
    backend.framebufferWidth = 3840;
    backend.framebufferHeight = 2160;
    backend.currentMode = new VideoDisplaySettings.VideoMode(3840, 2160, 60);
    VideoDisplaySettings settings = new VideoDisplaySettings(backend);
    VideoDisplaySettings.ApplyResult result = settings.applyWindowed();
    assertTrue(result.success());
    assertEquals(800, result.state().windowWidth());
    assertEquals(600, result.state().windowHeight());
    assertEquals(800, result.state().framebufferWidth());
    assertEquals(600, result.state().framebufferHeight());
  }

  @Test
  void rollbackTrueWithoutFullscreenChangeFallsBackToSafeWindow() {
    FakeDisplayBackend backend = fullscreenBackend();
    backend.windowedOutcome = WindowedOutcome.TRUE_WITH_WRONG_SIZE_ONCE;
    backend.fullscreenOutcome = FullscreenOutcome.TRUE_WITHOUT_APPLY_ONCE;

    VideoDisplaySettings.ApplyResult result = new VideoDisplaySettings(backend).applyWindowed();

    assertFalse(result.success());
    assertFalse(result.state().fullscreen());
    assertEquals(800, result.state().windowWidth());
    assertEquals(600, result.state().windowHeight());
    assertEquals(1, backend.fullscreenCalls, "rollback must restore fullscreen");
    assertTrue(result.message().contains("No se pudo restaurar"));
  }

  @Test
  void trueWindowedResultWithWrongLogicalSizeIsRejectedAndRolledBack() {
    FakeDisplayBackend backend = fullscreenBackend();
    backend.windowedOutcome = WindowedOutcome.TRUE_WITH_WRONG_SIZE;

    VideoDisplaySettings.ApplyResult result = new VideoDisplaySettings(backend).applyWindowed();

    assertFalse(result.success());
    assertTrue(result.state().fullscreen());
    assertEquals(1, backend.fullscreenCalls, "rollback must restore fullscreen");
    assertEquals(1920, result.state().windowWidth());
    assertEquals(1080, result.state().windowHeight());
  }

  @Test
  void rollbackTrueWindowedWithoutChangeContinuesToSafeFallback() {
    FakeDisplayBackend backend = new FakeDisplayBackend();
    backend.advertised = List.of(new VideoDisplaySettings.VideoMode(1920, 1080, 60));
    backend.setFullscreenFailure = Failure.APPLIED_FALSE;
    backend.windowedOutcome = WindowedOutcome.TRUE_WITHOUT_APPLY_ONCE;

    VideoDisplaySettings.ApplyResult result = new VideoDisplaySettings(backend)
        .applyFullscreen(backend.advertised.getFirst());

    assertFalse(result.success());
    assertFalse(result.state().fullscreen());
    assertEquals(800, result.state().windowWidth());
    assertEquals(600, result.state().windowHeight());
  }

  @Test
  void windowSizeHonorsMarginsMinimumAndSavedSize() {
    assertEquals(new VideoDisplaySettings.WindowSize(900, 700),
        VideoDisplaySettings.restoredWindowSize(1440, 900, 900, 700));
    assertEquals(new VideoDisplaySettings.WindowSize(800, 600),
        VideoDisplaySettings.restoredWindowSize(1920, 1080, 0, 0));
    assertEquals(new VideoDisplaySettings.WindowSize(320, 240),
        VideoDisplaySettings.restoredWindowSize(300, 200, 0, 0));
  }

  private enum Failure { FALSE, EXCEPTION, APPLIED_FALSE }
  private enum FullscreenOutcome { APPLIED, TRUE_WITHOUT_APPLY_ONCE }
  private enum WindowedOutcome {
    APPLIED, TRUE_WITHOUT_APPLY_ONCE, TRUE_WITH_WRONG_SIZE, TRUE_WITH_WRONG_SIZE_ONCE
  }

  private static FakeDisplayBackend fullscreenBackend() {
    FakeDisplayBackend backend = new FakeDisplayBackend();
    backend.fullscreen = true;
    backend.logicalWidth = 1920;
    backend.logicalHeight = 1080;
    backend.framebufferWidth = 1920;
    backend.framebufferHeight = 1080;
    backend.currentMode = new VideoDisplaySettings.VideoMode(1920, 1080, 60);
    return backend;
  }

  private static final class FakeDisplayBackend implements VideoDisplaySettings.DisplayBackend {
    private List<VideoDisplaySettings.VideoMode> advertised = new ArrayList<>();
    private VideoDisplaySettings.VideoMode currentMode = new VideoDisplaySettings.VideoMode(1920, 1080, 60);
    private boolean fullscreen;
    private boolean supportsChange = true;
    private Failure setFullscreenFailure;
    private FullscreenOutcome fullscreenOutcome = FullscreenOutcome.APPLIED;
    private WindowedOutcome windowedOutcome = WindowedOutcome.APPLIED;
    private int logicalWidth = 800;
    private int logicalHeight = 600;
    private int framebufferWidth = 800;
    private int framebufferHeight = 600;
    private int fullscreenCalls;

    public String monitorName() { return "Fake monitor"; }
    public List<VideoDisplaySettings.VideoMode> advertisedModes() { return advertised; }
    public VideoDisplaySettings.VideoMode currentDisplayMode() { return currentMode; }
    public boolean fullscreen() { return fullscreen; }
    public int logicalWidth() { return logicalWidth; }
    public int logicalHeight() { return logicalHeight; }
    public int framebufferWidth() { return framebufferWidth; }
    public int framebufferHeight() { return framebufferHeight; }
    public boolean supportsDisplayModeChange() { return supportsChange; }
    public boolean setFullscreen(VideoDisplaySettings.VideoMode mode) {
      fullscreenCalls++;
      if (setFullscreenFailure == Failure.EXCEPTION) throw new IllegalStateException("rejected");
      if (setFullscreenFailure == Failure.FALSE) return false;
      if (fullscreenOutcome == FullscreenOutcome.TRUE_WITHOUT_APPLY_ONCE
          && fullscreenCalls == 1) {
        return true;
      }
      fullscreen = true;
      currentMode = mode;
      logicalWidth = mode.width();
      logicalHeight = mode.height();
      framebufferWidth = mode.width();
      framebufferHeight = mode.height();
      return setFullscreenFailure != Failure.APPLIED_FALSE;
    }
    public boolean setWindowed(int width, int height) {
      int callNumber = windowedCalls++;
      if (windowedOutcome == WindowedOutcome.TRUE_WITHOUT_APPLY_ONCE && callNumber == 0) {
        return true;
      }
      fullscreen = false;
      boolean wrongSize = windowedOutcome == WindowedOutcome.TRUE_WITH_WRONG_SIZE
          || (windowedOutcome == WindowedOutcome.TRUE_WITH_WRONG_SIZE_ONCE && callNumber == 0);
      logicalWidth = wrongSize ? 640 : width;
      logicalHeight = wrongSize ? 480 : height;
      framebufferWidth = logicalWidth;
      framebufferHeight = logicalHeight;
      return true;
    }
    public void setResizable(boolean resizable) {}

    private int windowedCalls;
  }
}
