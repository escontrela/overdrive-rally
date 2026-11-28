package com.davidpe.overdriverally.infrastructure.gdx;

import com.badlogic.gdx.Screen;
import com.davidpe.overdriverally.application.Stage1Session;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.screen.HallOfFameScreen;
import com.davidpe.overdriverally.infrastructure.gdx.screen.ScreenTransitionHandler;
import com.davidpe.overdriverally.infrastructure.gdx.screen.Stage1Screen;
import com.davidpe.overdriverally.infrastructure.gdx.screen.VideoSettingsScreen;
import com.davidpe.overdriverally.infrastructure.gdx.screen.WelcomeScreen;
import java.util.function.DoubleConsumer;

/**
 * Creates application screens, wiring each to the shared input, transition handler and (for Stage 1)
 * the driving step and the per-entry {@link Stage1Session}.
 *
 * <p>OVE-12: owns <b>one</b> mutable in-memory {@link CameraDistanceState} for the whole session
 * and injects that <b>single instance</b> into every {@link Stage1Screen} it creates, so the chosen
 * {@link CameraDistance} is preserved when Stage 1 is recreated. Not static/global, not in the race
 * domain, not persisted to disk; this factory itself survives screen changes. Welcome and Hall of
 * Fame are not given camera state, a session or a driving step and never change the selection.
 */
public class ScreenFactory {

  private final GameInput input;
  private final ScreenTransitionHandler transitions;
  private final CameraDistanceState cameraDistance;
  private final DoubleConsumer driving;
  private final VideoDisplaySettings videoSettings;
  private final CameraDistanceSettingsStore cameraDistanceSettings;
  private CameraDistance defaultCameraDistance = CameraDistance.DEFAULT;
  private VideoDisplaySettings.ApplyResult pendingStartupRestore;

  /** Two-arg constructor: fresh {@link CameraDistanceState}, no driving step. */
  public ScreenFactory(GameInput input, ScreenTransitionHandler transitions) {
    this(input, transitions, new CameraDistanceState(), delta -> {}, null, null);
  }

  /** Test seam / explicit wiring: inject the single shared session camera-distance state. */
  public ScreenFactory(GameInput input, ScreenTransitionHandler transitions, CameraDistanceState cameraDistance) {
    this(input, transitions, cameraDistance, delta -> {}, null, null);
  }

  /** Wires the single driving step used by every Stage 1 entry. */
  public ScreenFactory(GameInput input, ScreenTransitionHandler transitions, DoubleConsumer driving) {
    this(input, transitions, new CameraDistanceState(), driving, null, null);
  }

  /** Full wiring: shared camera-distance state plus the driving step. */
  public ScreenFactory(GameInput input, ScreenTransitionHandler transitions, CameraDistanceState cameraDistance,
      DoubleConsumer driving) {
    this(input, transitions, cameraDistance, driving, null, null);
  }

  /** Test seam for the simulated video backend used by Settings tests. */
  public ScreenFactory(GameInput input, ScreenTransitionHandler transitions,
      CameraDistanceState cameraDistance, VideoDisplaySettings videoSettings) {
    this(input, transitions, cameraDistance, delta -> {}, videoSettings, null);
  }

  /** Test seam for the persisted Stage 1 camera default without constructing video resources. */
  public ScreenFactory(GameInput input, ScreenTransitionHandler transitions,
      CameraDistanceState cameraDistance, CameraDistanceSettingsStore cameraDistanceSettings) {
    this(input, transitions, cameraDistance, delta -> {}, null, cameraDistanceSettings);
  }

  /** Test seam for both video and camera-default persistence boundaries. */
  public ScreenFactory(GameInput input, ScreenTransitionHandler transitions,
      CameraDistanceState cameraDistance, DoubleConsumer driving,
      VideoDisplaySettings videoSettings, CameraDistanceSettingsStore cameraDistanceSettings) {
    this(input, transitions, cameraDistance, driving, videoSettings, cameraDistanceSettings, true);
  }

  private ScreenFactory(GameInput input, ScreenTransitionHandler transitions,
      CameraDistanceState cameraDistance, DoubleConsumer driving,
      VideoDisplaySettings videoSettings, CameraDistanceSettingsStore cameraDistanceSettings,
      boolean ignored) {
    this.input = input;
    this.transitions = transitions;
    this.cameraDistance = cameraDistance != null ? cameraDistance : new CameraDistanceState();
    this.driving = driving != null ? driving : delta -> {};
    this.videoSettings = videoSettings != null ? videoSettings
        : new VideoDisplaySettings().withSettingsStore(new LibGdxVideoSettingsStore());
    this.cameraDistanceSettings = cameraDistanceSettings != null ? cameraDistanceSettings
        : new LibGdxCameraDistanceSettingsStore();
  }

  /** Startup and attract rest screen. */
  public Screen createWelcomeScreen() {
    return new WelcomeScreen(input, transitions);
  }

  /** Stage 1; injects the per-entry session plus the shared camera state and driving step. */
  public Screen createStage1Screen(Stage1Session session) {
    prepareStage1CameraDistance();
    return new Stage1Screen(input, transitions, cameraDistance, session, driving);
  }

  /** Resets the shared session camera to the Settings default before a new Stage 1 entry. */
  void prepareStage1CameraDistance() {
    cameraDistance.resetTo(defaultCameraDistance);
  }

  public Screen createVideoSettingsScreen() {
    VideoDisplaySettings.ApplyResult startupRestore = consumeStartupRestore();
    return new VideoSettingsScreen(input, transitions, videoSettings, startupRestore,
        defaultCameraDistance, this::saveCameraDistanceDefault);
  }

  /** Restores saved video state after LibGDX has created the desktop backend. */
  public VideoDisplaySettings.ApplyResult restoreVideoSettings() {
    pendingStartupRestore = videoSettings.restoreSavedPreference();
    return pendingStartupRestore;
  }

  /** Loads the persisted Settings default; missing/corrupt values safely use CERCANA. */
  public CameraDistance restoreCameraDistance() {
    try {
      defaultCameraDistance = cameraDistanceSettings.load().orElse(CameraDistance.DEFAULT);
    } catch (RuntimeException unavailableOrCorrupt) {
      defaultCameraDistance = CameraDistance.DEFAULT;
    }
    return defaultCameraDistance;
  }

  /** Persists only a valid Settings selection; race controls never call this method. */
  public void saveCameraDistanceDefault(CameraDistance distance) {
    if (distance == null) return;
    defaultCameraDistance = distance;
    cameraDistanceSettings.save(distance);
  }

  /** Current persisted/default value presented by Settings. */
  public CameraDistance defaultCameraDistance() {
    return defaultCameraDistance;
  }

  VideoDisplaySettings.ApplyResult consumeStartupRestore() {
    VideoDisplaySettings.ApplyResult result = pendingStartupRestore;
    pendingStartupRestore = null;
    return result;
  }

  /** Empty Hall of Fame. */
  public Screen createHallOfFameScreen() {
    return new HallOfFameScreen(input, transitions);
  }

  /** The single session camera-distance state injected into every Stage 1 entry. */
  public CameraDistanceState cameraDistanceState() {
    return cameraDistance;
  }
}
