package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.AstraSpriteSheet;
import com.davidpe.overdriverally.domain.track.Spawn;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.CameraFraming;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.OvalTerrainRenderer;

/**
 * Stage 1: full OVE-13 integration of the world scenario, Astra and the world camera.
 *
 * <p><b>Ownership (Tech Lead decision).</b> {@link ScreenBase} keeps owning the <b>single</b>
 * {@link com.badlogic.gdx.graphics.g2d.SpriteBatch} and the HUD text/fonts; this screen adds only
 * the world camera + world {@link FitViewport} and its own resources ({@link AstraSpriteSheet} and
 * {@link OvalTerrainRenderer}), plus the domain {@link Astra} model. No batch/font is duplicated and
 * no {@link ScreenBase} resource is disposed here: {@link #disposeExtra()} releases only the
 * resources this screen created, with safe partial-construction cleanup.
 *
 * <p><b>Per-frame order.</b> Clear once; apply the world viewport/camera; render the terrain (the
 * renderer manages its own batches); <b>reuse the existing shared batch</b> to draw Astra and close
 * it; then switch to the HUD viewport/camera and draw the discreet help and camera level.
 * {@link ScreenBase#beginFrame(Color)} is <b>never</b> called after drawing the world (it would
 * clear the scene); the HUD viewport/camera is applied directly. No geometry/texture is built or
 * loaded per frame: terrain meshes, textures and the sprite sheet are all created once.
 *
 * <p><b>Camera.</b> Top-down north-up world camera on an 800x600 {@link FitViewport} (letterbox
 * bars excluded). Three in-memory levels {@link CameraDistance} (Cercana 1 / Media 1.125 / Lejana
 * 1.25, default Cercana) scale only world zoom; the chosen level lives in a single
 * {@link CameraDistanceState} injected by the composition root and shared across recreated
 * {@code Stage1Screen}s. Framing is pure ({@link CameraFraming}), applied in create/show/resize and
 * after each real level change. On <b>Page Up</b> one action per press aleja un nivel; on
 * <b>Page Down</b> acerca; no wrap; a held key changes once until release/repress; a key held across
 * a transition is blocked until released; if Page Up and Page Down coincide in one frame no change
 * is applied. Only Stage 1 consumes the camera keys.
 *
 * <p><b>Astra.</b> Created once from the shared authoritative {@link TrackDefinition#FIRST_CIRCUIT}
 * {@link Spawn} at {@code (450, -80)}, pose {@link Astra.SteeringPose#STRAIGHT}, nose {@code +Y}
 * (the spawn orientation). It stays immobile during the whole visit: driving keys are not consumed
 * and {@link Astra#steerLeft()}/{@link Astra#steerRight()} are never called. Its visible scale and
 * pivot come from {@link AstraSpriteSheet} ({@code AstraSpriteLayout}, OVE-10); the scenario uses
 * {@link OvalTerrainRenderer} (OVE-11).
 *
 * <p><b>Shell.</b> Pressing {@link GameInput#KEY_EXIT} (Esc) once asks the composition root to
 * leave Stage 1; nothing is written anywhere. The composition root still polls input once per
 * frame and applies transitions at the end of the frame; this screen never replaces itself and never
 * participates in the attract loop.
 */
public final class Stage1Screen extends ScreenBase {

  public static final String TITLE = "Stage 1";
  public static final String PROMPT = "ESC TO EXIT";

  /** Discreet camera-level/zoom hint drawn in the HUD. */
  private static final String ZOOM_HINT = "PGUP / PGDN ZOOM";

  private static final Color CLEAR_COLOR = new Color(0.09f, 0.10f, 0.13f, 1f);

  private static final TrackDefinition CIRCUIT = TrackDefinition.FIRST_CIRCUIT;
  private static final Spawn SPAWN = CIRCUIT.spawn();

  private final GameInput input;
  private final ScreenTransitionHandler transitions;
  private final CameraDistanceState cameraDistance;

  /** World camera (north up, top-down); separate from the untouched text/HUD camera. */
  private final OrthographicCamera worldCamera = new OrthographicCamera();
  private final FitViewport worldViewport;

  /** Astra model, pose STRAIGHT, spawn position + orientation from the shared configuration. */
  private final Astra car;

  /** Resources created and owned by this screen (released in {@link #disposeExtra()}). */
  private final AstraSpriteSheet sprites;
  private final OvalTerrainRenderer renderer;

  /** OVE-6 constructor; uses a private single state (prefer the shared constructor). */
  public Stage1Screen(GameInput input, ScreenTransitionHandler transitions) {
    this(input, transitions, new CameraDistanceState());
  }

  /** OVE-12/OVE-13 constructor; injects the single shared session {@link CameraDistanceState}. */
  public Stage1Screen(GameInput input, ScreenTransitionHandler transitions, CameraDistanceState cameraDistance) {
    this.input = input;
    this.transitions = transitions;
    this.cameraDistance = cameraDistance != null ? cameraDistance : new CameraDistanceState();
    this.worldViewport = new FitViewport(WORLD_WIDTH, WORLD_HEIGHT, worldCamera);

    // Astra is pure; the sprite sheet and renderer need a GL context. Build them once, safely:
    // on partial construction failure every already-created resource is released independently
    // (cleanup exceptions swallowed) so the original failure is preserved.
    this.car = new Astra(SPAWN.position().x(), SPAWN.position().y());
    AstraSpriteSheet createdSprites = null;
    OvalTerrainRenderer createdRenderer = null;
    try {
      createdSprites = new AstraSpriteSheet();
      createdRenderer = new OvalTerrainRenderer(CIRCUIT);
    } catch (RuntimeException | Error failure) {
      if (createdRenderer != null) {
        try { createdRenderer.dispose(); } catch (RuntimeException | Error ignored) { /* preserve */ }
      }
      if (createdSprites != null) {
        try { createdSprites.dispose(); } catch (RuntimeException | Error ignored) { /* preserve */ }
      }
      throw failure;
    }
    this.sprites = createdSprites;
    this.renderer = createdRenderer;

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

    // 1) Clear once.
    ScreenUtils.clear(CLEAR_COLOR);

    // 2) World viewport + camera.
    worldViewport.apply();

    // 3) Terrain: grass -> asphalt -> kerbs -> finish (the renderer owns and balances its batches).
    renderer.render(worldCamera);

    // 4) Car: reuse the single shared batch (world projection), then close it.
    batch.setProjectionMatrix(worldCamera.combined);
    batch.begin();
    // STRAIGHT pose, nose +Y == the spawn orientation from the shared configuration; no steering.
    car.draw(batch, sprites);
    batch.end();

    // 5) HUD viewport + camera, discreet help and level. Never beginFrame() after the world.
    viewport.apply();
    batch.setProjectionMatrix(camera.combined);
    batch.begin();
    drawCentered(titleFont, TITLE, WORLD_WIDTH / 2f, WORLD_HEIGHT * 0.94f, Color.WHITE);
    drawCentered(hintFont, levelLabel(), WORLD_WIDTH / 2f, WORLD_HEIGHT * 0.86f, Color.WHITE);
    drawCentered(hintFont, ZOOM_HINT, WORLD_WIDTH / 2f, WORLD_HEIGHT * 0.80f, Color.WHITE);
    drawCentered(hintFont, PROMPT, WORLD_WIDTH / 2f, WORLD_HEIGHT * 0.06f, Color.WHITE);
    batch.end();
  }

  @Override
  public void resize(int width, int height) {
    super.resize(width, height); // text viewport
    worldViewport.update(width, height, false);
    applyFraming(); // resize: re-apply before drawing
  }

  /** Releases only the resources this screen created; safe against partial construction. */
  @Override
  protected void disposeExtra() {
    RuntimeException first = null;
    if (renderer != null) {
      try {
        renderer.dispose();
      } catch (RuntimeException e) {
        first = e;
      }
    }
    if (sprites != null) {
      try {
        sprites.dispose();
      } catch (RuntimeException e) {
        if (first == null) {
          first = e;
        }
      }
    }
    if (first != null) {
      throw first;
    }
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
    CameraFraming.apply(SPAWN.position().x(), SPAWN.position().y(),
        WORLD_WIDTH, WORLD_HEIGHT, worldCamera, cameraDistance.current());
  }

  /** Discreet level label for the HUD, derived from the shared in-memory state. */
  private String levelLabel() {
    return "CAMERA " + cameraDistance.current().name();
  }
}
