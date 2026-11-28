package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.davidpe.overdriverally.application.Stage1Session;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.AstraSpriteLayout;
import com.davidpe.overdriverally.domain.player.AstraSpriteSheet;
import com.davidpe.overdriverally.domain.track.Spawn;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.FollowCamera;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.OvalTerrainRenderer;
import java.util.function.DoubleConsumer;

/**
 * Stage 1: OVE-24 integration of driving, camera and HUD.
 *
 * <p><b>Ownership.</b> {@link ScreenBase} keeps owning the single {@code SpriteBatch} and the HUD
 * text/fonts; this screen adds the world camera/viewport, its own resources ({@link AstraSpriteSheet}
 * and {@link OvalTerrainRenderer}) and the injected {@link Stage1Session} plus driving step. No
 * batch/font is duplicated and no {@link ScreenBase} resource is disposed here.
 *
 * <p><b>Per-frame order.</b> input is sampled once by the composition root; then Esc first requests
 * the exit transition and skips the simulation this frame; otherwise the driving step advances the
 * physics; a single interpolated {@link Astra.Snapshot} is read and shared by the car and the
 * north-fixed {@link FollowCamera}; the screen clears once, applies the world viewport, renders the
 * terrain, draws the rotated sprite, then the zoom-1 HUD. No geometry/texture is built per frame.
 *
 * <p><b>Camera.</b> North-fixed follow camera (OVE-22) reusing the shared {@link CameraDistanceState}
 * levels; Page Up/Page Down edges change the world zoom and preserve it between Stage 1 visits. The
 * HUD stays at zoom 1. Resize updates both viewports.
 */
public final class Stage1Screen extends ScreenBase {

  public static final String TITLE = "Stage 1";
  public static final String PROMPT = "ESC TO EXIT";

  private static final String CONTROLS = "W/UP GAS  S/DOWN FRENO  A/D DIR  SPACE MANO";
  private static final String ZOOM_HINT = "PGUP / PGDN ZOOM";

  private static final Color CLEAR_COLOR = new Color(0.09f, 0.10f, 0.13f, 1f);

  private static final TrackDefinition CIRCUIT = TrackDefinition.FIRST_CIRCUIT;
  private static final Spawn SPAWN = CIRCUIT.spawn();

  private final GameInput input;
  private final ScreenTransitionHandler transitions;
  private final CameraDistanceState cameraDistance;
  private final Stage1Session session;
  private final DoubleConsumer driving;

  /** World camera (north up, top-down); separate from the untouched text/HUD camera. */
  private final OrthographicCamera worldCamera = new OrthographicCamera();
  private final FitViewport worldViewport;
  private final FollowCamera followCamera;

  /** Resources created and owned by this screen (released in {@link #disposeExtra()}). */
  private final AstraSpriteSheet sprites;
  private final OvalTerrainRenderer renderer;

  /** OVE-6 constructor; a private session and no driving step (not used in production). */
  public Stage1Screen(GameInput input, ScreenTransitionHandler transitions) {
    this(input, transitions, new CameraDistanceState());
  }

  /** OVE-12/OVE-13 constructor; a private session and no driving step. */
  public Stage1Screen(GameInput input, ScreenTransitionHandler transitions, CameraDistanceState cameraDistance) {
    this(input, transitions, cameraDistance, new Stage1Session(TrackDefinition.FIRST_CIRCUIT), delta -> {});
  }

  /** OVE-24 constructor: injects the per-entry session and the driving step. */
  public Stage1Screen(GameInput input, ScreenTransitionHandler transitions, CameraDistanceState cameraDistance,
      Stage1Session session, DoubleConsumer driving) {
    this.input = input;
    this.transitions = transitions;
    this.cameraDistance = cameraDistance != null ? cameraDistance : new CameraDistanceState();
    this.session = session;
    this.driving = driving != null ? driving : delta -> {};

    this.worldCamera.setToOrtho(false, WORLD_WIDTH, WORLD_HEIGHT);
    this.worldCamera.zoom = this.cameraDistance.current().zoomFactor();
    this.worldViewport = new FitViewport(WORLD_WIDTH, WORLD_HEIGHT, worldCamera);
    this.followCamera = new FollowCamera(worldCamera, SPAWN.position().x(), SPAWN.position().y(),
        FollowCamera.spriteHalfExtent(AstraSpriteLayout.measured()));

    // Astra is pure; the sprite sheet and renderer need a GL context. Build them once, safely.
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
    // FollowCamera is already framed at the spawn; nothing to re-apply.
  }

  @Override
  public void render(float delta) {
    // Camera level input (Page Up/Down edge); updates the world zoom only.
    handleCameraInput();

    // Esc first: request the exit and skip the simulation this frame.
    if (input.justPressed(GameInput.KEY_EXIT)) {
      transitions.onTransitionRequested(ScreenTransitionRequest.EXIT_STAGE_ONE);
    } else {
      driving.accept(delta); // physics steps (suspended-aware), once
    }

    // Single interpolated snapshot shared by the car and the camera.
    Astra.Snapshot snapshot = session.visualSnapshot();

    // North-fixed camera follow, then clear once.
    followCamera.update(snapshot, delta);
    ScreenUtils.clear(CLEAR_COLOR);

    // World viewport + terrain + rotated sprite.
    worldViewport.apply();
    renderer.render(worldCamera);
    batch.setProjectionMatrix(worldCamera.combined);
    batch.begin();
    snapshot.draw(batch, sprites);
    batch.end();

    // HUD (zoom 1).
    viewport.apply();
    batch.setProjectionMatrix(camera.combined);
    batch.begin();
    drawCentered(titleFont, TITLE, WORLD_WIDTH / 2f, WORLD_HEIGHT * 0.94f, Color.WHITE);
    drawCentered(hintFont, levelLabel(), WORLD_WIDTH / 2f, WORLD_HEIGHT * 0.88f, Color.WHITE);
    drawCentered(hintFont, CONTROLS, WORLD_WIDTH / 2f, WORLD_HEIGHT * 0.82f, Color.WHITE);
    drawCentered(hintFont, ZOOM_HINT, WORLD_WIDTH / 2f, WORLD_HEIGHT * 0.76f, Color.WHITE);
    drawCentered(hintFont, speedLabel(snapshot), WORLD_WIDTH / 2f, WORLD_HEIGHT * 0.70f, Color.WHITE);
    drawCentered(hintFont, PROMPT, WORLD_WIDTH / 2f, WORLD_HEIGHT * 0.06f, Color.WHITE);
    batch.end();
  }

  @Override
  public void resize(int width, int height) {
    super.resize(width, height); // HUD/text viewport
    worldViewport.update(width, height, false);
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

  /** Page Up/Page Down edges; no wrap; held changes once; deterministic tie-break. */
  private void handleCameraInput() {
    CameraDistance before = cameraDistance.current();
    boolean zoomOut = input.justPressed(GameInput.KEY_CAMERA_ZOOM_OUT);
    boolean zoomIn = input.justPressed(GameInput.KEY_CAMERA_ZOOM_IN);
    cameraDistance.applyInput(zoomOut, zoomIn);
    if (cameraDistance.current() != before) {
      worldCamera.zoom = cameraDistance.current().zoomFactor();
    }
  }

  /** Discreet level label for the HUD. */
  private String levelLabel() {
    return "CAMERA " + cameraDistance.current().name();
  }

  /** Speed in world units/second (no km/h conversion without an approved factor). */
  private static String speedLabel(Astra.Snapshot snapshot) {
    return String.format("SPEED %.1f U/S", snapshot.speed());
  }
}
