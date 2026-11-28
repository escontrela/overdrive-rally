package com.davidpe.overdriverally.infrastructure.gdx;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.Graphics.DisplayMode;
import com.badlogic.gdx.Graphics.Monitor;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;

/** Catalogues and applies video modes without changing the game's virtual viewport. */
public final class VideoDisplaySettings {

  private static final int WINDOW_FRAME_WIDTH = 64;
  private static final int WINDOW_FRAME_HEIGHT = 128;
  private static final int MIN_WINDOW_WIDTH = 320;
  private static final int MIN_WINDOW_HEIGHT = 240;

  /** Backend-independent display mode. Width and height describe the framebuffer mode. */
  public record VideoMode(int width, int height, int refreshRate) {
    public VideoMode {
      if (width <= 0 || height <= 0 || refreshRate < 0) {
        throw new IllegalArgumentException("Video mode dimensions and refresh rate are invalid");
      }
    }

    public String aspectRatio() {
      double ratio = (double) width / height;
      if (Math.abs(ratio - 16d / 9d) < 0.01d) {
        return "16:9";
      }
      if (Math.abs(ratio - 16d / 10d) < 0.01d) {
        return "16:10";
      }
      int divisor = gcd(width, height);
      return (width / divisor) + ":" + (height / divisor);
    }

    public String label() {
      String rate = refreshRate > 0 ? ", " + refreshRate + " Hz" : "";
      return width + " × " + height + " (" + aspectRatio() + rate + ")";
    }
  }

  public record DisplayCatalog(String monitorName, List<VideoMode> modes) {
    public DisplayCatalog {
      monitorName = monitorName == null || monitorName.isBlank() ? "Monitor actual" : monitorName;
      modes = List.copyOf(modes == null ? List.of() : modes);
    }
  }

  /** Window dimensions are logical; framebuffer dimensions expose HiDPI separately. */
  public record VideoState(boolean fullscreen, int windowWidth, int windowHeight,
      int framebufferWidth, int framebufferHeight, String monitorName, VideoMode displayMode) {}

  /** Result includes the backend state observed after success or recovery was attempted. */
  public record ApplyResult(boolean success, String message, VideoState state) {}

  /** Small seam for deterministic tests and for keeping LibGDX calls at the infrastructure edge. */
  public interface DisplayBackend {
    String monitorName();
    List<VideoMode> advertisedModes();
    VideoMode currentDisplayMode();
    boolean fullscreen();
    int logicalWidth();
    int logicalHeight();
    int framebufferWidth();
    int framebufferHeight();
    boolean supportsDisplayModeChange();
    boolean setFullscreen(VideoMode mode);
    boolean setWindowed(int width, int height);
    void setResizable(boolean resizable);
  }

  private final DisplayBackend backend;
  private int rememberedWindowWidth;
  private int rememberedWindowHeight;
  private VideoSettingsStore settingsStore;

  public VideoDisplaySettings() {
    this(new GdxDisplayBackend());
  }

  public VideoDisplaySettings(DisplayBackend backend) {
    this.backend = java.util.Objects.requireNonNull(backend);
  }

  /** Attaches the Overdrive Rally-only store used after successful changes and at startup. */
  public VideoDisplaySettings withSettingsStore(VideoSettingsStore settingsStore) {
    this.settingsStore = settingsStore;
    return this;
  }

  /** Queries the monitor currently owning the window on every call. */
  public DisplayCatalog catalog() {
    List<VideoMode> modes;
    try {
      modes = backend.advertisedModes();
    } catch (RuntimeException ignored) {
      modes = List.of();
    }
    return new DisplayCatalog(backend.monitorName(), distinctModes(modes));
  }

  public VideoState currentState() {
    VideoState state = observedState();
    if (!state.fullscreen() && state.windowWidth() > 0 && state.windowHeight() > 0) {
      rememberWindowSize(state.windowWidth(), state.windowHeight());
    }
    return state;
  }

  /** Restores one saved preference only after querying the current monitor and backend. */
  public ApplyResult restoreSavedPreference() {
    try {
      Optional<VideoSettingsStore.SavedVideoPreference> saved = settingsStore == null
          ? Optional.empty() : settingsStore.load();
      if (saved.isEmpty()) {
        return new ApplyResult(true, "No hay preferencias de vídeo guardadas.", observedSafely());
      }
      VideoSettingsStore.SavedVideoPreference preference = saved.get();
      VideoState before = currentState();
      DisplayCatalog fresh = catalog();
      if (preference.monitorName() != null && !preference.monitorName().isBlank()
          && !preference.monitorName().equals(fresh.monitorName())) {
        return new ApplyResult(false, "El monitor guardado ya no está disponible; se mantiene un modo usable.", before);
      }
      if (preference.fullscreen()) {
        if (preference.mode() == null || supportedMode(fresh.modes(), preference.mode()).isEmpty()) {
          return new ApplyResult(false, "El modo guardado ya no está disponible; se mantiene un modo usable.", before);
        }
        return applyFullscreen(preference.mode());
      }
      return restoreWindowedPreference(before, preference.windowWidth(), preference.windowHeight());
    } catch (RuntimeException unavailableOrCorrupt) {
      return new ApplyResult(false,
          "No se pudo restaurar la preferencia; se mantiene un modo usable.", observedSafely());
    }
  }

  /** Applies only a mode in a fresh catalogue for the current monitor. */
  public ApplyResult applyFullscreen(VideoMode requested) {
    if (requested == null) {
      return failure("Selecciona un modo de pantalla disponible.");
    }
    if (!backend.supportsDisplayModeChange()) {
      return failure("Este sistema no permite cambiar el modo de pantalla.");
    }
    VideoMode supported = supportedMode(catalog().modes(), requested).orElse(null);
    if (supported == null) {
      return failure("Ese modo ya no está disponible en el monitor actual.");
    }

    VideoState before = currentState();
    if (!before.fullscreen()) {
      rememberWindowSize(before.windowWidth(), before.windowHeight());
    }
    try {
      if (backend.setFullscreen(supported)) {
        VideoState observed = observedState();
        if (observed.fullscreen() && supported.equals(observed.displayMode())) {
          persist(observed);
          return new ApplyResult(true, "Modo de pantalla aplicado.", observed);
        }
      }
    } catch (RuntimeException ignored) {
      // Rollback below is part of the public failure contract.
    }
    restore(before);
    return new ApplyResult(false,
        "No se pudo aplicar el modo de pantalla; se restauró un modo utilizable.", observedState());
  }

  /** Returns to the remembered logical window size, or a safe size within desktop margins. */
  public ApplyResult applyWindowed() {
    VideoState before = currentState();
    if (!before.fullscreen()) {
      persist(before);
      return new ApplyResult(true, "La aplicación ya está en ventana.", before);
    }
    VideoMode desktop = backend.currentDisplayMode();
    int desktopWidth = desktop == null ? before.framebufferWidth() : desktop.width();
    int desktopHeight = desktop == null ? before.framebufferHeight() : desktop.height();
    WindowSize size = restoredWindowSize(desktopWidth, desktopHeight,
        rememberedWindowWidth, rememberedWindowHeight);
    try {
      if (backend.setWindowed(size.width(), size.height())) {
        VideoState observed = observedState();
        if (!observed.fullscreen() && observed.windowWidth() == size.width()
            && observed.windowHeight() == size.height()) {
          backend.setResizable(true);
          rememberWindowSize(size.width(), size.height());
          persist(observed);
          return new ApplyResult(true, "Ventana restaurada.", observed);
        }
      }
    } catch (RuntimeException ignored) {
      // Preserve a usable fullscreen state when the windowed transition fails.
    }
    restore(before);
    return new ApplyResult(false,
        "No se pudo restaurar la ventana; se mantiene un modo utilizable.", observedState());
  }

  static List<VideoMode> distinctModes(Collection<VideoMode> modes) {
    if (modes == null) {
      return List.of();
    }
    LinkedHashMap<String, VideoMode> best = new LinkedHashMap<>();
    for (VideoMode mode : modes) {
      if (mode == null || mode.width() <= 0 || mode.height() <= 0) {
        continue;
      }
      String key = mode.width() + "x" + mode.height();
      VideoMode current = best.get(key);
      if (current == null || mode.refreshRate() > current.refreshRate()) {
        best.put(key, mode);
      }
    }
    return best.values().stream()
        .sorted(Comparator.comparingInt(VideoMode::width).thenComparingInt(VideoMode::height))
        .toList();
  }

  static Optional<VideoMode> supportedMode(Collection<VideoMode> modes, VideoMode requested) {
    if (modes == null || requested == null) {
      return Optional.empty();
    }
    return modes.stream().filter(mode -> mode != null && mode.equals(requested)).findFirst();
  }

  static WindowSize restoredWindowSize(int desktopWidth, int desktopHeight,
      int previousWidth, int previousHeight) {
    int safeWidth = Math.max(MIN_WINDOW_WIDTH,
        Math.min((int) VirtualScreenSize.WIDTH, desktopWidth - WINDOW_FRAME_WIDTH));
    int safeHeight = Math.max(MIN_WINDOW_HEIGHT,
        Math.min((int) VirtualScreenSize.HEIGHT, desktopHeight - WINDOW_FRAME_HEIGHT));
    boolean previousFits = previousWidth >= MIN_WINDOW_WIDTH && previousHeight >= MIN_WINDOW_HEIGHT
        && previousWidth + WINDOW_FRAME_WIDTH <= desktopWidth
        && previousHeight + WINDOW_FRAME_HEIGHT <= desktopHeight;
    return previousFits ? new WindowSize(previousWidth, previousHeight)
        : new WindowSize(safeWidth, safeHeight);
  }

  record WindowSize(int width, int height) {}

  private ApplyResult failure(String message) {
    return new ApplyResult(false, message, currentState());
  }

  private ApplyResult restoreWindowedPreference(VideoState before, int width, int height) {
    if (width < MIN_WINDOW_WIDTH || height < MIN_WINDOW_HEIGHT) {
      return new ApplyResult(false, "La preferencia de ventana es inválida; se mantiene un modo usable.", before);
    }
    VideoMode desktop = backend.currentDisplayMode();
    int desktopWidth = desktop == null ? before.framebufferWidth() : desktop.width();
    int desktopHeight = desktop == null ? before.framebufferHeight() : desktop.height();
    WindowSize size = restoredWindowSize(desktopWidth, desktopHeight, width, height);
    try {
      if (backend.setWindowed(size.width(), size.height())) {
        VideoState observed = observedState();
        if (matchesWindowed(observed, size.width(), size.height())) {
          backend.setResizable(true);
          rememberWindowSize(size.width(), size.height());
          persist(observed);
          return new ApplyResult(true, "Preferencia de ventana restaurada.", observed);
        }
      }
    } catch (RuntimeException ignored) {
      // The current backend state is recovered below when possible.
    }
    restore(before);
    return new ApplyResult(false,
        "La preferencia de ventana fue rechazada; se mantiene un modo usable.", observedSafely());
  }

  private void persist(VideoState state) {
    if (settingsStore == null || state == null) return;
    int savedWidth = rememberedWindowWidth > 0 ? rememberedWindowWidth : state.windowWidth();
    int savedHeight = rememberedWindowHeight > 0 ? rememberedWindowHeight : state.windowHeight();
    settingsStore.save(new VideoSettingsStore.SavedVideoPreference(state.fullscreen(),
        state.fullscreen() ? state.displayMode() : null, state.monitorName(), savedWidth, savedHeight));
  }

  private void restore(VideoState before) {
    try {
      if (before.fullscreen() && before.displayMode() != null
          && backend.setFullscreen(before.displayMode())
          && matchesFullscreen(observedState(), before.displayMode())) {
        return;
      }
      if (!before.fullscreen() && backend.setWindowed(before.windowWidth(), before.windowHeight())
          && matchesWindowed(observedState(), before.windowWidth(), before.windowHeight())) {
        backend.setResizable(true);
        return;
      }
      VideoMode desktop = backend.currentDisplayMode();
      int width = desktop == null ? before.framebufferWidth() : desktop.width();
      int height = desktop == null ? before.framebufferHeight() : desktop.height();
      WindowSize safe = restoredWindowSize(width, height, rememberedWindowWidth, rememberedWindowHeight);
      if (backend.setWindowed(safe.width(), safe.height())
          && matchesWindowed(observedState(), safe.width(), safe.height())) {
        backend.setResizable(true);
        rememberWindowSize(safe.width(), safe.height());
      }
    } catch (RuntimeException ignored) {
      // The observed state is returned even when the backend cannot recover further.
    }
  }

  private static boolean matchesFullscreen(VideoState observed, VideoMode expectedMode) {
    return observed.fullscreen() && expectedMode.equals(observed.displayMode());
  }

  private static boolean matchesWindowed(VideoState observed, int expectedWidth, int expectedHeight) {
    return !observed.fullscreen() && observed.windowWidth() == expectedWidth
        && observed.windowHeight() == expectedHeight;
  }

  private VideoState observedState() {
    return new VideoState(backend.fullscreen(), backend.logicalWidth(), backend.logicalHeight(),
        backend.framebufferWidth(), backend.framebufferHeight(), backend.monitorName(),
        backend.currentDisplayMode());
  }

  private VideoState observedSafely() {
    try {
      return observedState();
    } catch (RuntimeException unavailable) {
      return new VideoState(false, 0, 0, 0, 0, "Monitor actual", null);
    }
  }

  private void rememberWindowSize(int width, int height) {
    if (width >= MIN_WINDOW_WIDTH && height >= MIN_WINDOW_HEIGHT) {
      rememberedWindowWidth = width;
      rememberedWindowHeight = height;
    }
  }

  private static int gcd(int first, int second) {
    while (second != 0) {
      int remainder = first % second;
      first = second;
      second = remainder;
    }
    return first;
  }

  private static final class GdxDisplayBackend implements DisplayBackend {
    private Graphics graphics() { return Gdx.graphics; }
    private Monitor monitor() { return graphics().getMonitor(); }
    public String monitorName() { Monitor m = monitor(); return m == null ? null : m.name; }
    public List<VideoMode> advertisedModes() {
      DisplayMode[] modes = monitor() == null ? graphics().getDisplayModes() : graphics().getDisplayModes(monitor());
      List<VideoMode> result = new ArrayList<>();
      if (modes != null) for (DisplayMode mode : modes) if (mode != null) result.add(new VideoMode(mode.width, mode.height, mode.refreshRate));
      return result;
    }
    public VideoMode currentDisplayMode() {
      DisplayMode mode = monitor() == null ? graphics().getDisplayMode() : graphics().getDisplayMode(monitor());
      return mode == null ? null : new VideoMode(mode.width, mode.height, mode.refreshRate);
    }
    public boolean fullscreen() { return graphics().isFullscreen(); }
    public int logicalWidth() { return graphics().getWidth(); }
    public int logicalHeight() { return graphics().getHeight(); }
    public int framebufferWidth() { return graphics().getBackBufferWidth(); }
    public int framebufferHeight() { return graphics().getBackBufferHeight(); }
    public boolean supportsDisplayModeChange() { return graphics().supportsDisplayModeChange(); }
    public boolean setFullscreen(VideoMode mode) {
      for (DisplayMode candidate : monitor() == null ? graphics().getDisplayModes() : graphics().getDisplayModes(monitor())) {
        if (candidate.width == mode.width() && candidate.height == mode.height && candidate.refreshRate == mode.refreshRate()) {
          return graphics().setFullscreenMode(candidate);
        }
      }
      return false;
    }
    public boolean setWindowed(int width, int height) { return graphics().setWindowedMode(width, height); }
    public void setResizable(boolean resizable) { graphics().setResizable(resizable); }
  }
}
