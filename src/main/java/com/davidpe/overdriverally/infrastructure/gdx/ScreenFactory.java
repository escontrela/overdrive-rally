package com.davidpe.overdriverally.infrastructure.gdx;

import com.badlogic.gdx.Screen;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.screen.HallOfFameScreen;
import com.davidpe.overdriverally.infrastructure.gdx.screen.ScreenTransitionHandler;
import com.davidpe.overdriverally.infrastructure.gdx.screen.Stage1Screen;
import com.davidpe.overdriverally.infrastructure.gdx.screen.VideoSettingsScreen;
import com.davidpe.overdriverally.infrastructure.gdx.screen.WelcomeScreen;

/**
 * Creates application screens, wiring each to the shared input and transition handler.
 *
 * <p>OVE-12: owns <b>one</b> mutable in-memory {@link CameraDistanceState} for the whole session
 * and injects that <b>single instance</b> into every {@link Stage1Screen} it creates, so the
 * chosen {@link CameraDistance} is preserved when Stage 1 is recreated. Not static/global, not in
 * the race domain, not persisted to disk; this factory itself survives screen changes. Welcome and
 * Hall of Fame are not given camera state and never change the selection.
 */
public class ScreenFactory {

  private final GameInput input;
  private final ScreenTransitionHandler transitions;
  private final CameraDistanceState cameraDistance;
  private final VideoDisplaySettings videoSettings;
  private VideoDisplaySettings.ApplyResult pendingStartupRestore;

  /** Two-arg constructor: owns a fresh single {@link CameraDistanceState} (Cercana default). */
  public ScreenFactory(GameInput input, ScreenTransitionHandler transitions) {
    this(input, transitions, new CameraDistanceState(), null);
  }

  /** Test seam / explicit wiring: inject the single shared session camera-distance state. */
  public ScreenFactory(GameInput input, ScreenTransitionHandler transitions, CameraDistanceState cameraDistance) {
    this(input, transitions, cameraDistance, null);
  }

  /** Test seam for the simulated video backend used by Settings tests. */
  public ScreenFactory(GameInput input, ScreenTransitionHandler transitions,
      CameraDistanceState cameraDistance, VideoDisplaySettings videoSettings) {
    this.input = input;
    this.transitions = transitions;
    this.cameraDistance = cameraDistance != null ? cameraDistance : new CameraDistanceState();
    this.videoSettings = videoSettings != null ? videoSettings
        : new VideoDisplaySettings().withSettingsStore(new LibGdxVideoSettingsStore());
  }

  /** Startup and attract rest screen. */
  public Screen createWelcomeScreen() {
    return new WelcomeScreen(input, transitions);
  }

  /** Stage 1; shares this factory's single in-memory camera-distance state. */
  public Screen createStage1Screen() {
    return new Stage1Screen(input, transitions, cameraDistance);
  }

  public Screen createVideoSettingsScreen() {
    VideoDisplaySettings.ApplyResult startupRestore = consumeStartupRestore();
    return new VideoSettingsScreen(input, transitions, videoSettings, startupRestore);
  }

  /** Restores saved video state after LibGDX has created the desktop backend. */
  public VideoDisplaySettings.ApplyResult restoreVideoSettings() {
    pendingStartupRestore = videoSettings.restoreSavedPreference();
    return pendingStartupRestore;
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
