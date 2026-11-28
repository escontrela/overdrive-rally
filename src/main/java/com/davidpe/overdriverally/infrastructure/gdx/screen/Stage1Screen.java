package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.davidpe.overdriverally.application.Stage1Session;
import com.davidpe.overdriverally.domain.effect.BrakingFeedback;
import com.davidpe.overdriverally.domain.effect.TireRubberTrail;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.AstraSpriteLayout;
import com.davidpe.overdriverally.domain.player.AstraSpriteSheet;
import com.davidpe.overdriverally.domain.player.EngineTransmission;
import com.davidpe.overdriverally.domain.track.Spawn;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.FollowCamera;
import com.davidpe.overdriverally.infrastructure.gdx.audio.EngineAudio;
import com.davidpe.overdriverally.infrastructure.gdx.audio.AstraBrakingAudio;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.OvalTerrainRenderer;
import java.util.function.BooleanSupplier;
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
 * terrain, draws the OVE-28 grass disturbance and OVE-27 smoke trail between the terrain and the car,
 * then the zoom-1 HUD. OVE-29 keeps the HUD in discrete top/bottom margins (title/camera top-left,
 * zoom/controls top-right, speed bottom-left, exit prompt bottom-right), never stacked over the
 * playable centre. No geometry/texture is built per frame.
 *
 * <p><b>Camera.</b> North-fixed follow camera (OVE-22) reusing the shared {@link CameraDistanceState}
 * levels; Page Up/Page Down edges change the world zoom and preserve it between Stage 1 visits. The
 * HUD stays at zoom 1. Resize updates both viewports.
 */
public final class Stage1Screen extends ScreenBase {

  public static final String TITLE = "Stage 1";
  public static final String PROMPT = "ESC TO EXIT";

  private static final String CONTROLS_GAS = "W/UP GAS  S/DOWN FRENO";
  private static final String CONTROLS_STEER = "A/D DIR  SPACE MANO";
  private static final String ZOOM_HINT = "PGUP / PGDN ZOOM";

  private static final Color CLEAR_COLOR = new Color(0.09f, 0.10f, 0.13f, 1f);
  /** Secondary HUD text: discreet but readable over asphalt, grass and the finish line. */
  private static final Color HUD_SECONDARY = new Color(0.82f, 0.86f, 0.90f, 1f);
  private static final Color ENGINE_METER_TRACK = new Color(0.04f, 0.05f, 0.07f, 0.78f);
  private static final Color ENGINE_METER_NORMAL = new Color(0.35f, 0.86f, 0.58f, 0.95f);
  private static final Color ENGINE_METER_REDLINE = new Color(0.94f, 0.29f, 0.24f, 0.95f);
  private static final Color ENGINE_METER_MARKER = new Color(1f, 1f, 1f, 1f);

  private static final TrackDefinition CIRCUIT = TrackDefinition.FIRST_CIRCUIT;
  private static final Spawn SPAWN = CIRCUIT.spawn();

  private final GameInput input;
  private final ScreenTransitionHandler transitions;
  private final CameraDistanceState cameraDistance;
  private final Stage1Session session;
  private final DoubleConsumer driving;
  private final BooleanSupplier sessionSuspended;
  private final EngineAudio engineAudio;

  /** World camera (north up, top-down); separate from the untouched text/HUD camera. */
  private final OrthographicCamera worldCamera = new OrthographicCamera();
  private final FitViewport worldViewport;
  private final FollowCamera followCamera;

  /** Resources created and owned by this screen (released in {@link #disposeExtra()}). */
  private final AstraSpriteSheet sprites;
  private final OvalTerrainRenderer renderer;

  /** OVE-27: one owned {@link ShapeRenderer} for the smoke pass and the bounded trail adapter. */
  private final ShapeRenderer smokeShapes;
  private final AstraSmokeEffect smokeEffect;
  private final AstraGrassEffect grassEffect;
  private final AstraTireRubberEffect tireRubberEffect = new AstraTireRubberEffect();
  private final BrakingFeedback brakingFeedback = new BrakingFeedback();
  private final AstraBrakingAudio brakingAudio;

  /** OVE-29: reused HUD text buffers, so the layout adds no per-frame String allocation. */
  private final StringBuilder levelText = new StringBuilder(24);
  private final StringBuilder speedText = new StringBuilder(24);
  private final StringBuilder engineText = new StringBuilder(32);
  private int speedTenths = Integer.MIN_VALUE;
  private int displayedGear = Integer.MIN_VALUE;
  private int displayedRpm = Integer.MIN_VALUE;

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
    this(input, transitions, cameraDistance, session, driving, () -> false);
  }

  /** OVE-45 production wiring; the suspension supplier is the game's real pause/focus coordinator. */
  public Stage1Screen(GameInput input, ScreenTransitionHandler transitions, CameraDistanceState cameraDistance,
      Stage1Session session, DoubleConsumer driving, BooleanSupplier sessionSuspended) {
    this.input = input;
    this.transitions = transitions;
    this.cameraDistance = cameraDistance != null ? cameraDistance : new CameraDistanceState();
    this.session = session;
    this.driving = driving != null ? driving : delta -> {};
    this.sessionSuspended = sessionSuspended != null ? sessionSuspended : () -> false;
    refreshLevelText(); // OVE-29: cache the camera name instead of concatenating every frame

    this.worldCamera.setToOrtho(false, WORLD_WIDTH, WORLD_HEIGHT);
    this.worldCamera.zoom = this.cameraDistance.current().zoomFactor();
    this.worldViewport = new FitViewport(WORLD_WIDTH, WORLD_HEIGHT, worldCamera);
    this.followCamera = new FollowCamera(worldCamera, SPAWN.position().x(), SPAWN.position().y(),
        FollowCamera.spriteHalfExtent(AstraSpriteLayout.measured()));

    // Astra is pure; the sprite sheet, renderer and smoke pass need a GL context. Build once, safely.
    AstraSpriteSheet createdSprites = null;
    OvalTerrainRenderer createdRenderer = null;
    ShapeRenderer createdSmokeShapes = null;
    AstraSmokeEffect createdSmokeEffect = null;
    AstraGrassEffect createdGrassEffect = null;
    EngineAudio createdEngineAudio = null;
    try {
      createdSprites = new AstraSpriteSheet();
      createdRenderer = new OvalTerrainRenderer(CIRCUIT);
      createdSmokeShapes = new ShapeRenderer();
      createdSmokeEffect = new AstraSmokeEffect(createdSprites.layout());
      createdGrassEffect = new AstraGrassEffect();
      createdEngineAudio = new EngineAudio();
    } catch (RuntimeException | Error failure) {
      if (createdEngineAudio != null) createdEngineAudio.dispose();
      if (createdGrassEffect != null) createdGrassEffect.reset();
      if (createdSmokeShapes != null) {
        try { createdSmokeShapes.dispose(); } catch (RuntimeException | Error ignored) { /* preserve */ }
      }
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
    this.smokeShapes = createdSmokeShapes;
    this.smokeEffect = createdSmokeEffect;
    this.grassEffect = createdGrassEffect;
    this.engineAudio = createdEngineAudio;
    this.brakingAudio = new AstraBrakingAudio();
  }

  /** The single shared in-memory camera-distance state. */
  public CameraDistanceState cameraDistanceState() {
    return cameraDistance;
  }

  /** Current world-camera zoom level. */
  public CameraDistance cameraDistance() {
    return cameraDistance.current();
  }

  /** OVE-27: number of live smoke puffs (diagnostics/tests; no GL pass). */
  int smokeSampleCount() {
    return smokeEffect.sampleCount();
  }

  /** OVE-27: true while the smoke trail is currently emitting. */
  boolean smokeEmitting() {
    return smokeEffect.isEmitting();
  }

  /** OVE-28 harness seam: live persistent grass marks, without exposing the renderer/resource. */
  int grassMoteCount() {
    return grassEffect.moteCount();
  }

  /** OVE-28 harness seam: live volatile grass particles. */
  int grassParticleCount() {
    return grassEffect.particleCount();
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

  /** Immediate lifecycle bridge; avoids waiting for another render when a window loses focus. */
  public void setSessionAudioSuspended(boolean suspended) {
    engineAudio.update(session.engineSnapshot(), 0f, !suspended);
  }

  /** OVE-27: leaving Stage 1 drops the smoke trail so no puff survives into another screen. */
  @Override
  public void hide() {
    smokeEffect.reset();
    engineAudio.stop();
    resetBrakingFeedback();
  }

  /** Stops one-shot effects on a lifecycle pause; focus loss is handled by neutralized input. */
  @Override
  public void pause() {
    resetBrakingFeedback();
  }

  @Override
  public void render(float delta) {
    // Camera level input (Page Up/Down edge); updates the world zoom only.
    handleCameraInput();

    // Esc first: request the exit and skip the simulation this frame.
    boolean exitRequested = input.justPressed(GameInput.KEY_EXIT);
    if (exitRequested) {
      transitions.onTransitionRequested(ScreenTransitionRequest.EXIT_STAGE_ONE);
    } else {
      driving.accept(delta); // physics steps (suspended-aware), once
    }

    // Single interpolated snapshot shared by the car and the camera.
    Astra.Snapshot snapshot = session.visualSnapshot();
    EngineTransmission.Snapshot engineSnapshot = session.engineSnapshot();
    if (exitRequested) {
      engineAudio.stop();
    } else {
      engineAudio.update(engineSnapshot, delta, !sessionSuspended.getAsBoolean());
    }

    // North-fixed camera follow, then clear once.
    followCamera.update(snapshot, delta);

    // OVE-28: actual wheel grass contacts create persistent motes and volatile particles.
    grassEffect.update(delta, session.grassMask(), snapshot);

    // OVE-27: emit only on effective acceleration with real motion; existing puffs keep fading.
    boolean smokeEmitting = !exitRequested
        && AstraSmokeEffect.isEmitting(input.drivingActions(), snapshot.speed());
    smokeEffect.update(delta, smokeEmitting, snapshot);

    // OVE-47: one sound cue per sustained-brake/handbrake episode; neutralized input means
    // focus-loss suspension, so no audio or new tire motes survive that boundary.
    if (exitRequested || input.neutralRequired()) {
      resetBrakingFeedback();
    } else {
      brakingAudio.update(delta);
      boolean playBrakeSound = brakingFeedback.update(input.drivingActions(), snapshot.speed(), delta);
      if (playBrakeSound) brakingAudio.playBrakeCue();
      // Rubber motes also follow a genuine lateral slip, even after the handbrake/brake is
      // released. Require both meaningful lateral velocity and a visible slip angle to avoid
      // leaving rubber during ordinary cornering.
      boolean drifting = TireRubberTrail.isDrifting(snapshot.speed(), snapshot.lateralSpeed(),
          snapshot.slipAngle());
      tireRubberEffect.update(delta, brakingFeedback.isActive() || drifting,
          session.grassMask(), snapshot);
    }

    ScreenUtils.clear(CLEAR_COLOR);
    // World viewport + terrain + smoke (under the car) + rotated sprite.
    worldViewport.apply();
    renderer.render(worldCamera);
    grassEffect.drawWorldPass(Gdx.gl, smokeShapes, worldCamera);
    smokeEffect.drawWorldPass(Gdx.gl, smokeShapes, worldCamera);
    tireRubberEffect.drawWorldPass(Gdx.gl, smokeShapes, worldCamera);
    batch.setProjectionMatrix(worldCamera.combined);
    batch.begin();
    snapshot.draw(batch, sprites);
    batch.end();

    // HUD (zoom 1, OVE-29): title/camera top-left, zoom/controls top-right, speed bottom-left,
    // exit prompt bottom-right. The playable centre stays free of text.
    viewport.apply();
    batch.setProjectionMatrix(camera.combined);
    batch.begin();
    drawLeft(titleFont, TITLE, Stage1HudLayout.TITLE.x(), Stage1HudLayout.TITLE.baselineY(),
        Color.WHITE);
    drawLeft(hintFont, levelText, Stage1HudLayout.CAMERA.x(), Stage1HudLayout.CAMERA.baselineY(),
        HUD_SECONDARY);
    drawRight(hintFont, ZOOM_HINT, Stage1HudLayout.ZOOM.x(), Stage1HudLayout.ZOOM.baselineY(),
        HUD_SECONDARY);
    drawRight(hintFont, CONTROLS_GAS, Stage1HudLayout.CONTROLS_GAS.x(),
        Stage1HudLayout.CONTROLS_GAS.baselineY(), HUD_SECONDARY);
    drawRight(hintFont, CONTROLS_STEER, Stage1HudLayout.CONTROLS_STEER.x(),
        Stage1HudLayout.CONTROLS_STEER.baselineY(), HUD_SECONDARY);
    drawLeft(titleFont, speedLabel(snapshot), Stage1HudLayout.SPEED.x(),
        Stage1HudLayout.SPEED.baselineY(), Color.WHITE);
    drawLeft(hintFont, engineLabel(engineSnapshot), Stage1HudLayout.ENGINE.x(),
        Stage1HudLayout.ENGINE.baselineY(), HUD_SECONDARY);
    drawRight(hintFont, PROMPT, Stage1HudLayout.PROMPT.x(), Stage1HudLayout.PROMPT.baselineY(),
        HUD_SECONDARY);
    batch.end();
    drawEngineMeter(engineSnapshot.rpm());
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
    if (grassEffect != null) {
      grassEffect.reset();
    }
    if (smokeEffect != null) {
      smokeEffect.reset(); // no puff survives into another session
    }
    if (engineAudio != null) {
      engineAudio.dispose();
    }
    if (tireRubberEffect != null) {
      tireRubberEffect.reset();
    }
    if (brakingAudio != null) {
      try {
        brakingAudio.dispose();
      } catch (RuntimeException e) {
        if (first == null) {
          first = e;
        }
      }
    }
    if (smokeShapes != null) {
      try {
        smokeShapes.dispose();
      } catch (RuntimeException e) {
        first = e;
      }
    }
    if (renderer != null) {
      try {
        renderer.dispose();
      } catch (RuntimeException e) {
        if (first == null) {
          first = e;
        }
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
      refreshLevelText();
    }
  }

  /** OVE-29: rebuilds the camera indicator only when the level changes (no per-frame allocation). */
  private void refreshLevelText() {
    levelText.setLength(0);
    levelText.append("CAMERA ").append(cameraDistance.current().displayName());
  }

  private void resetBrakingFeedback() {
    brakingFeedback.reset();
    tireRubberEffect.reset();
    brakingAudio.stop();
  }

  /**
   * OVE-29: speed in world units/second (no km/h conversion without an approved factor). The text
   * buffer is reused and only rewritten when the displayed tenth changes, so the HUD does not
   * allocate a String every frame.
   */
  private CharSequence speedLabel(Astra.Snapshot snapshot) {
    int tenths = Math.round(snapshot.speed() * 10f);
    if (tenths != speedTenths) {
      speedTenths = tenths;
      speedText.setLength(0);
      speedText.append("SPEED ").append(tenths / 10).append('.').append(tenths % 10)
          .append(" U/S");
    }
    return speedText;
  }

  /**
   * Gear and RPM are taken from the same interpolated snapshot sent to audio. The reusable text
   * buffer changes only when the integer values shown to the player change.
   */
  private CharSequence engineLabel(EngineTransmission.Snapshot snapshot) {
    int gear = snapshot.shifting() ? snapshot.shiftToGear() : snapshot.gear();
    int rpm = Math.round(snapshot.rpm());
    if (gear != displayedGear || rpm != displayedRpm) {
      displayedGear = gear;
      displayedRpm = rpm;
      engineText.setLength(0);
      engineText.append("GEAR ").append(gear).append("   RPM ").append(rpm);
    }
    return engineText;
  }

  /** Compact, zoom-independent RPM meter in the lower HUD margin; the number remains primary. */
  private void drawEngineMeter(float rpm) {
    float x = Stage1HudLayout.ENGINE_METER_X;
    float y = Stage1HudLayout.ENGINE_METER_Y;
    float width = Stage1HudLayout.ENGINE_METER_WIDTH;
    float height = Stage1HudLayout.ENGINE_METER_HEIGHT;
    float redlineX = x + width * EngineHudMeter.redlineStart();
    float markerX = x + width * EngineHudMeter.progress(rpm);

    smokeShapes.setProjectionMatrix(camera.combined);
    smokeShapes.begin(ShapeRenderer.ShapeType.Filled);
    smokeShapes.setColor(ENGINE_METER_TRACK);
    smokeShapes.rect(x, y, width, height);
    smokeShapes.setColor(ENGINE_METER_NORMAL);
    smokeShapes.rect(x, y, Math.max(0f, Math.min(markerX, redlineX) - x), height);
    if (markerX > redlineX) {
      smokeShapes.setColor(ENGINE_METER_REDLINE);
      smokeShapes.rect(redlineX, y, markerX - redlineX, height);
    }
    smokeShapes.setColor(ENGINE_METER_MARKER);
    smokeShapes.rect(markerX - 1f, y - 2f, 2f, height + 4f);
    smokeShapes.end();
  }
}
