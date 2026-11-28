package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.CameraFraming;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;

/**
 * Stage 1 (OVE-12 world camera + OVE-6 shell).
 *
 * <p><b>OVE-12 world camera.</b> A top-down, north-up {@link OrthographicCamera} on an 800x600
 * {@link FitViewport} (letterbox bars excluded). Three in-memory levels {@link CameraDistance}
 * (Cercana 1 / Media 1.125 / Lejana 1.25, default Cercana) scale only world zoom. The chosen
 * level lives in a single {@link CameraDistanceState} injected by the composition root and shared
 * across every recreated {@code Stage1Screen}; it is not static, not in the race domain, and not
 * persisted. No settings screen, no disk, no dynamic tracking, no HUD zoom, no OVE-13 scenario.
 *
 * <p>Framing is pure ({@link CameraFraming}) and applied in create ({@link #Stage1Screen}),
 * {@link #show()}, {@link #resize(int, int)} and after every level change, before drawing. Spawn
 * {@code (450, -80)} is framed at 50% horizontal / 35% vertical; spawn/model are never mutated;
 * north is up. On <b>Page Up</b> one action per press aleja un nivel; on <b>Page Down</b> acerca;
 * no wrap; a held key changes once until release/repress; reset on screen replacement blocks a key
 * held across transition. If Page Up and Page Down coincide in one frame, no change is applied
 * (deterministic; see {@link CameraDistanceState#applyInput(boolean, boolean)}). Only Stage 1
 * consumes these keys; Welcome/Hall do not. The existing HUD/text camera is untouched (zoom 1).
 *
 * <p><b>OVE-6 shell.</b> No track, no car, no race logic. Pressing {@link GameInput#KEY_EXIT}
 * (Esc) once asks the composition root to leave Stage 1; nothing is written anywhere. The screen
 * owns every LibGDX resource it creates and releases them in {@link #dispose()}.
 */
public final class Stage1Screen extends ScreenBase {

  public static final String TITLE = "Stage 1";
  public static final String PROMPT = "ESC TO EXIT";

  /**
   * Spawn used for framing. OVE-12 targets spawn {@code (450, -80)}.
   *
   * <p>main has no {@code Spawn}/world model type (that integration is OVE-13; see
   * {@code domain.track.OvalTrack}); rather than pulling OVE-10/11 code this is a minimal
   * in-scope constant. The pure {@link CameraFraming#frame} takes spawn as input and never
   * mutates it.
   */
  public static final float SPAWN_X = 450f;
  public static final float SPAWN_Y = -80f;

  private static final Color CLEAR_COLOR = new Color(0.09f, 0.10f, 0.13f, 1f);

  private final GameInput input;
  private final ScreenTransitionHandler transitions;
  private final CameraDistanceState cameraDistance;

  /** World camera (north up, top-down); separate from the untouched text/HUD camera. */
  private final OrthographicCamera worldCamera = new OrthographicCamera();
  private final FitViewport worldViewport;

  /** OVE-6 constructor; uses a private single state (prefer the shared constructor). */
  public Stage1Screen(GameInput input, ScreenTransitionHandler transitions) {
    this(input, transitions, new CameraDistanceState());
  }

  /** OVE-12 constructor; injects the single shared session {@link CameraDistanceState}. */
  public Stage1Screen(GameInput input, ScreenTransitionHandler transitions, CameraDistanceState cameraDistance) {
    this.input = input;
    this.transitions = transitions;
    this.cameraDistance = cameraDistance != null ? cameraDistance : new CameraDistanceState();
    this.worldViewport = new FitViewport(WORLD_WIDTH, WORLD_HEIGHT, worldCamera);
    applyFraming(); // create: frame before first frame
  }

  /** The single shared in-memory camera-distance state. */
  public CameraDistanceState cameraDistanceState() {
    return cameraDistance;
  }

  /** Current world-camera zoom level. */
  public CameraDistance cameraDistance() {
    return cameraDistance.current();
  }

  /** Framed world camera; north up, top-down, no yaw. */
  public OrthographicCamera worldCamera() {
    return worldCamera;
  }

  /** World viewport (800x600 FitViewport; letterbox excluded). */
  public FitViewport worldViewport() {
    return worldViewport;
  }

  @Override
  public void show() {
    applyFraming(); // show: re-apply before drawing
  }

  @Override
  public void render(float delta) {
    // Apply framing only when the level actually changes on a Page Up/Down edge (not per frame);
    // create/show/resize already applied framing.
    if (handleCameraInput()) {
      applyFraming(); // level change before drawing
    }

    if (input.justPressed(GameInput.KEY_EXIT)) {
      transitions.onTransitionRequested(ScreenTransitionRequest.EXIT_STAGE_ONE);
    }

    beginFrame(CLEAR_COLOR);
    // HUD/text uses the untouched text camera; world zoom does not rescale it.
    drawCentered(titleFont, TITLE, WORLD_WIDTH / 2f, WORLD_HEIGHT * 0.62f, Color.WHITE);
    drawCentered(hintFont, PROMPT, WORLD_WIDTH / 2f, WORLD_HEIGHT * 0.38f, Color.WHITE);
    endFrame();
  }

  @Override
  public void resize(int width, int height) {
    super.resize(width, height); // text viewport
    worldViewport.update(width, height, false);
    applyFraming(); // resize: re-apply before drawing
  }

  /**
   * Page Up aleja / Page Down acerca; rising-edge only; no wrap; held changes once; deterministic
   * no-change if both coincide. Does not use per-frame isKeyPressed.
   *
   * @return true only if {@link CameraDistanceState} actually changed level this frame, so framing
   *     is reapplied once per real change (never per frame)
   */
  private boolean handleCameraInput() {
    CameraDistance before = cameraDistance.current();
    boolean zoomOut = input.justPressed(GameInput.KEY_CAMERA_ZOOM_OUT);
    boolean zoomIn = input.justPressed(GameInput.KEY_CAMERA_ZOOM_IN);
    cameraDistance.applyInput(zoomOut, zoomIn);
    return cameraDistance.current() != before;
  }

  /** Applies pure OVE-12 framing to the world camera; never mutates spawn or any model. */
  private void applyFraming() {
    CameraFraming.apply(SPAWN_X, SPAWN_Y, WORLD_WIDTH, WORLD_HEIGHT, worldCamera, cameraDistance.current());
  }
}
