package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.davidpe.overdriverally.application.TrackSession;
import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.application.garage.CarDescriptor;
import com.davidpe.overdriverally.application.race.RaceDriver;
import com.davidpe.overdriverally.application.ImpactCue;
import com.davidpe.overdriverally.application.race.TrainingNotificationCoordinator;
import com.davidpe.overdriverally.domain.ambient.BirdSnapshot;
import com.davidpe.overdriverally.domain.effect.BrakingFeedback;
import com.davidpe.overdriverally.domain.effect.TireSlipFeedback;
import com.davidpe.overdriverally.domain.effect.GrassTrail;
import com.davidpe.overdriverally.domain.effect.TireRubberTrail;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.Heading;
import com.davidpe.overdriverally.domain.player.AstraSpriteSheet;
import com.davidpe.overdriverally.domain.player.AstraSuspensionSheet;
import com.davidpe.overdriverally.domain.player.EngineTransmission;
import com.davidpe.overdriverally.domain.track.ControlTowerPlacement;
import com.davidpe.overdriverally.domain.track.Spawn;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TreePlacement;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.FollowCamera;
import com.davidpe.overdriverally.infrastructure.gdx.audio.EngineAudio;
import com.davidpe.overdriverally.infrastructure.gdx.audio.ImpactAudio;
import com.davidpe.overdriverally.infrastructure.gdx.audio.AstraBrakingAudio;
import com.davidpe.overdriverally.infrastructure.gdx.audio.RaceRadioAudio;
import com.davidpe.overdriverally.infrastructure.gdx.audio.StartSignalAudio;
import com.davidpe.overdriverally.application.race.StartCountdownCues;
import com.davidpe.overdriverally.application.race.RaceLeaderboard;
import com.davidpe.overdriverally.application.race.LastLapAnnouncement;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.BirdRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.BrakingPanelRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.ConeRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.ControlTowerRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.ProjectedShadowRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.ProjectedShadowStyle;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.GrandstandRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.GuardBarrierRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.PitLaneRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.PitServiceRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.PracticeTrackTerrainRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.TerrainMaterial;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.TrackScenePlan;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.StartGridRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.StartSignalRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.TreeRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.CircuitSceneryRenderer;
import com.davidpe.overdriverally.domain.race.TimeOfDay;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.NightLightingRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.VisualLightingProfile;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.WorldColorGrade;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.ContactOcclusionRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.CircuitLandscapeRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.ui.NotificationCard;
import com.davidpe.overdriverally.infrastructure.gdx.ui.NotificationCardState;
import com.davidpe.overdriverally.infrastructure.gdx.ui.TrackMinimap;
import java.util.List;
import java.util.OptionalLong;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;

/**
 * Stage 1: OVE-24 integration of driving, camera and HUD.
 *
 * <p><b>Ownership.</b> {@link ScreenBase} keeps owning the single {@code SpriteBatch} and the HUD
 * text/fonts; this screen adds the world camera/viewport, its own resources ({@link AstraSpriteSheet},
 * {@link PracticeTrackTerrainRenderer} and the OVE-75 {@link TrackMinimap}) and the injected
 * {@link TrackSession} plus driving step. No batch/font is duplicated and no {@link ScreenBase}
 * resource is disposed here.
 *
 * <p><b>Per-frame order.</b> input is sampled once by the composition root; then Esc first requests
 * the exit transition and skips the simulation this frame; otherwise the driving step advances the
 * physics; a single interpolated {@link Astra.Snapshot} is read and shared by the car, the
 * north-fixed {@link FollowCamera} and the minimap marker; the screen clears once, applies the world
 * viewport, renders the terrain, braking panels, grandstands, dynamic cones and the ambient bird's
 * ground shadow, draws the OVE-28 grass disturbance, the OVE-141 sand dust and the OVE-27 smoke
 * trail between the world and the car, draws the car, then the OVE-138 tree canopies (so foliage occludes the car passing
 * under a tree) and the elevated bird sprite, and finally the zoom-1 compact
 * translucent dashboard, lap times and the fixed upper-right minimap. No geometry/texture is built
 * per frame.
 *
 * <p><b>Camera.</b> North-fixed follow camera (OVE-22) reusing the shared {@link CameraDistanceState}
 * levels; Page Up/Page Down edges change the world zoom, and every effective change is saved
 * through the injected sink so gameplay, Settings and the next Stage 1 entry stay synchronized
 * (OVE-148). The HUD stays at zoom 1. Resize updates both viewports.
 */
public final class TrackScreen extends ScreenBase {

  private static final Color CLEAR_COLOR = new Color(0.09f, 0.10f, 0.13f, 1f);

  private final BitmapFont dialFont = new BitmapFont(Gdx.files.internal("assets/ui/hud-sans.fnt"));
  private final GameInput input;
  private final ScreenTransitionHandler transitions;
  private final CameraDistanceState cameraDistance;
  private final Consumer<CameraDistance> cameraDistanceSaver;
  private final TrackSession session;
  private final DoubleConsumer driving;
  private final BooleanSupplier sessionSuspended;
  private final EngineAudio engineAudio;
  private final ImpactAudio impactAudio;

  /** World camera (north up, top-down); separate from the untouched text/HUD camera. */
  private final OrthographicCamera worldCamera = new OrthographicCamera();
  private final FitViewport worldViewport;
  private final FollowCamera followCamera;

  /** OVE-172 confirmed Workshop car whose art this entry draws; physics/HUD are unchanged. */
  private final CarDescriptor selectedCar;
  private final CarDescriptor rivalCar;
  private RaceFieldArt raceArt;

  /** Resources created and owned by this screen (released in {@link #disposeExtra()}). */
  private final AstraSpriteSheet sprites;
  private final AstraSuspensionSheet suspensionSprites;
  /** Dedicated rival-only Subaru art, loaded once only when the persisted option enables it. */
  private final AstraSpriteSheet rivalSprites;
  private final AstraSuspensionSheet rivalSuspensionSprites;
  private AstraSuspensionSheet.FrameSet suspensionPose;
  /** Independent hysteresis state for the rival's own Subaru art. */
  private AstraSuspensionSheet.FrameSet rivalSuspensionPose;
  private final PracticeTrackTerrainRenderer renderer;
  private final BrakingPanelRenderer brakingPanels;
  private final GrandstandRenderer grandstands;
  private final GuardBarrierRenderer guardBarrier;
  private final PitLaneRenderer pitLane;
  private final StartGridRenderer startGrid;
  private final PitServiceRenderer pitServiceRenderer;
  private final ConeRenderer cones;
  private final ProjectedShadowRenderer carShadow;
  private final BirdRenderer birds;
  private final TreeRenderer trees;
  private final CircuitSceneryRenderer scenery;
  private final CircuitLandscapeRenderer landscape;
  private final NightLightingRenderer nightLighting;
  private final VisualLightingProfile visualLighting;
  private final WorldColorGrade worldGrade;
  private final ContactOcclusionRenderer contactOcclusion;
  private final List<TreePlacement> treePlacements;
  private final ControlTowerRenderer controlTowers;
  private final List<ControlTowerPlacement> controlTowerPlacements;

  /** OVE-27: one owned {@link ShapeRenderer} for the smoke pass and the bounded trail adapter. */
  private final ShapeRenderer smokeShapes;
  private final AstraSmokeEffect smokeEffect;
  private final AstraGrassEffect grassEffect;
  private final AstraSandDustEffect sandDustEffect;
  private final AstraTireRubberEffect tireRubberEffect = new AstraTireRubberEffect();
  private final RivalSlideEffects rivalSlideEffects;
  private final SurfaceTrailPolicy surfaceTrails;
  private final BrakingFeedback brakingFeedback = new BrakingFeedback();
  private float slipWarningSeconds;
  private boolean slipWarningLit;

  private final TireSlipFeedback tireSlipFeedback = new TireSlipFeedback();
  private final AstraBrakingAudio brakingAudio;
  private final LastLapAnnouncement lastLapAnnouncement;
  private final RaceRadioAudio raceRadio;
  private final StartCountdownCues startCountdownCues;
  private final StartSignalAudio startSignalAudio;

  /** OVE-75: fixed upper-right HUD minimap; generic widget, Practice Track adapter at this seam. */
  private final TrackMinimap minimap;

  /**
   * OVE-171: generic trainer notification card (portrait owned here) and the Training lap
   * coordinator that feeds it plain messages. The card's pure animation state may be shared by
   * the factory so a message frozen by the initials modal resumes on the next Stage 1 entry.
   */
  private final NotificationCard trainerCard;
  private final TrainingNotificationCoordinator lapNotifications;

  private final LapTimerHud lapTimerHud = new LapTimerHud();
  private final DrivingHud drivingHud = new DrivingHud();

  /** OVE-6 constructor; a private session and no driving step (not used in production). */
  public TrackScreen(GameInput input, ScreenTransitionHandler transitions) {
    this(input, transitions, new CameraDistanceState());
  }

  /** OVE-12/OVE-13 constructor; a private session and no driving step. */
  public TrackScreen(GameInput input, ScreenTransitionHandler transitions, CameraDistanceState cameraDistance) {
    this(input, transitions, cameraDistance, new TrackSession(TrackDefinition.FIRST_CIRCUIT), delta -> {});
  }

  /** OVE-24 constructor: injects the per-entry session and the driving step. */
  public TrackScreen(GameInput input, ScreenTransitionHandler transitions, CameraDistanceState cameraDistance,
      TrackSession session, DoubleConsumer driving) {
    this(input, transitions, cameraDistance, session, driving, () -> false);
  }

  /** OVE-45 production wiring; the suspension supplier is the game's real pause/focus coordinator. */
  public TrackScreen(GameInput input, ScreenTransitionHandler transitions, CameraDistanceState cameraDistance,
      TrackSession session, DoubleConsumer driving, BooleanSupplier sessionSuspended) {
    this(input, transitions, cameraDistance, session, driving, sessionSuspended, distance -> {});
  }

  /**
   * OVE-148 production wiring: {@code cameraDistanceSaver} persists every effective in-game
   * Page Up/Page Down change through the same Settings boundary the Settings screen uses, so
   * the level selected while driving is the level Settings shows and the next entry starts at.
   * Test/harness constructors pass a no-op saver and keep the pure session behaviour.
   */
  public TrackScreen(GameInput input, ScreenTransitionHandler transitions, CameraDistanceState cameraDistance,
      TrackSession session, DoubleConsumer driving, BooleanSupplier sessionSuspended,
      Consumer<CameraDistance> cameraDistanceSaver) {
    this(input, transitions, cameraDistance, session, driving, sessionSuspended,
        cameraDistanceSaver, null, null);
  }

  /**
   * OVE-171 full wiring: {@code trainerState} is the generic card animation state (shared by the
   * factory across screens so the initials modal freezes rather than loses a message) and
   * {@code lapNotifications} is the per-entry Training coordinator with this circuit's persisted
   * reference. Either may be {@code null} for direct/test construction: a fresh state and a
   * no-prior-record coordinator feeding this screen's card are then created.
   */
  public TrackScreen(GameInput input, ScreenTransitionHandler transitions, CameraDistanceState cameraDistance,
      TrackSession session, DoubleConsumer driving, BooleanSupplier sessionSuspended,
      Consumer<CameraDistance> cameraDistanceSaver, NotificationCardState trainerState,
      TrainingNotificationCoordinator lapNotifications) {
    this(input, transitions, cameraDistance, session, driving, sessionSuspended,
        cameraDistanceSaver, trainerState, lapNotifications, CarCatalog.production().defaultCar());
  }

  /**
   * OVE-172 full wiring: {@code selectedCar} is the confirmed Workshop selection. Only the drawn
   * sprite set changes (base poses/lights plus suspension sets and lamp boxes); the session,
   * engine, controls, HUD, camera, track, effects, audio and footprint are exactly the Astra
   * ones, and session reset behaviour is untouched.
   */
  public TrackScreen(GameInput input, ScreenTransitionHandler transitions, CameraDistanceState cameraDistance,
      TrackSession session, DoubleConsumer driving, BooleanSupplier sessionSuspended,
      Consumer<CameraDistance> cameraDistanceSaver, NotificationCardState trainerState,
      TrainingNotificationCoordinator lapNotifications, CarDescriptor selectedCar) {
    this(input, transitions, cameraDistance, session, driving, sessionSuspended, cameraDistanceSaver,
        trainerState, lapNotifications, selectedCar, CarCatalog.trainingRival());
  }

  public TrackScreen(GameInput input, ScreenTransitionHandler transitions, CameraDistanceState cameraDistance,
      TrackSession session, DoubleConsumer driving, BooleanSupplier sessionSuspended,
      Consumer<CameraDistance> cameraDistanceSaver, NotificationCardState trainerState,
      TrainingNotificationCoordinator lapNotifications, CarDescriptor selectedCar, CarDescriptor rivalCar) {
    this(input, transitions, cameraDistance, session, driving, sessionSuspended, cameraDistanceSaver,
        trainerState, lapNotifications, selectedCar, rivalCar, null);
  }

  /** Render-thread construction from an optionally precomputed GL-free presentation plan. */
  public TrackScreen(GameInput input, ScreenTransitionHandler transitions, CameraDistanceState cameraDistance,
      TrackSession session, DoubleConsumer driving, BooleanSupplier sessionSuspended,
      Consumer<CameraDistance> cameraDistanceSaver, NotificationCardState trainerState,
      TrainingNotificationCoordinator lapNotifications, CarDescriptor selectedCar, CarDescriptor rivalCar,
      TrackScenePlan preparedScene) {
    this.rivalCar = java.util.Objects.requireNonNull(rivalCar);
    this.selectedCar = selectedCar != null ? selectedCar : CarCatalog.production().defaultCar();
    this.input = input;
    this.transitions = transitions;
    this.cameraDistance = cameraDistance != null ? cameraDistance : new CameraDistanceState();
    this.cameraDistanceSaver = cameraDistanceSaver != null ? cameraDistanceSaver : distance -> {};
    this.session = session;
    this.driving = driving != null ? driving : delta -> {};
    this.sessionSuspended = sessionSuspended != null ? sessionSuspended : () -> false;
    titleFont.getData().setScale(1.28f);
    hintFont.getData().setScale(0.82f);
    dialFont.getRegion().getTexture().setFilter(
        com.badlogic.gdx.graphics.Texture.TextureFilter.Linear,
        com.badlogic.gdx.graphics.Texture.TextureFilter.Linear);

    this.worldCamera.setToOrtho(false, WORLD_WIDTH, WORLD_HEIGHT);
    this.worldCamera.zoom = this.cameraDistance.current().zoomFactor();
    this.worldViewport = new FitViewport(WORLD_WIDTH, WORLD_HEIGHT, worldCamera);
    TrackDefinition circuit = session.definition();
    TerrainMaterial terrainMaterial = TerrainMaterial.forCircuit(circuit);
    this.sandDustEffect = new AstraSandDustEffect(terrainMaterial.runoffDust());
    this.surfaceTrails = SurfaceTrailPolicy.forTheme(circuit.sceneryConfiguration().landscape().theme());
    this.rivalSlideEffects = new RivalSlideEffects(terrainMaterial.runoffDust(), surfaceTrails);
    this.startGrid = new StartGridRenderer(circuit.startGrid());
    var spawn = session.astra().snapshot();
    this.followCamera = new FollowCamera(worldCamera, spawn.x(), spawn.y(),
        FollowCamera.spriteHalfExtent(this.selectedCar.drivingArt().layout()));

    // Astra is pure; the sprite sheet, renderer and smoke pass need a GL context. Build once, safely.
    AstraSpriteSheet createdSprites = null;
    AstraSuspensionSheet createdSuspension = null;
    AstraSpriteSheet createdRivalSprites = null;
    AstraSuspensionSheet createdRivalSuspension = null;
    PracticeTrackTerrainRenderer createdRenderer = null;
    BrakingPanelRenderer createdBrakingPanels = null;
    GrandstandRenderer createdGrandstands = null;
    GuardBarrierRenderer createdGuardBarrier = null;
    PitLaneRenderer createdPitLane = null;
    PitServiceRenderer createdPitServiceRenderer = null;
    ConeRenderer createdCones = null;
    ProjectedShadowRenderer createdCarShadow = null;
    BirdRenderer createdBirds = null;
    TreeRenderer createdTrees = null;
    CircuitSceneryRenderer createdScenery = null;
    NightLightingRenderer createdNightLighting = null;
    WorldColorGrade createdWorldGrade = null;
    ContactOcclusionRenderer createdContactOcclusion = null;
    this.visualLighting = VisualLightingProfile.forTime(session.timeOfDay());
    var scene = preparedScene == null ? TrackScenePlan.prepare(session) : preparedScene;
    scene.requireMatches(session);
    this.landscape = new CircuitLandscapeRenderer(scene.landscape());
    this.treePlacements = scene.trees();
    ControlTowerRenderer createdControlTowers = null;
    TrackMinimap createdMinimap = null;
    NotificationCard createdTrainerCard = null;
    ShapeRenderer createdSmokeShapes = null;
    AstraSmokeEffect createdSmokeEffect = null;
    AstraGrassEffect createdGrassEffect = null;
    EngineAudio createdEngineAudio = null;
    try {
      createdSprites = new AstraSpriteSheet(this.selectedCar.drivingArt());
      createdSuspension = AstraSuspensionSheet.tryLoad(this.selectedCar.drivingArt());
      if (session.trainingRivalEnabled()) {
        var rivalArt = rivalCar.drivingArt();
        createdRivalSprites = new AstraSpriteSheet(rivalArt);
        createdRivalSuspension = AstraSuspensionSheet.tryLoad(rivalArt);
      }
      if(session.isRace()) raceArt=new RaceFieldArt(session.raceDrivers());
      createdRenderer = new PracticeTrackTerrainRenderer(circuit, terrainMaterial);
      createdBrakingPanels = new BrakingPanelRenderer(circuit.planBrakingPanels().panels());
      createdGrandstands = new GrandstandRenderer(circuit.grandstands());
      createdGuardBarrier = new GuardBarrierRenderer(circuit.runoff().barrier());
      var raceLiveries = new java.util.ArrayList<com.davidpe.overdriverally.application.garage.TeamLivery>();
      if(session.isRace()) { raceLiveries.add(this.selectedCar.livery());
        session.raceDrivers().stream().filter(driver->!driver.player()).forEach(driver->raceLiveries.add(driver.car().livery()));
      }
      createdPitLane = new PitLaneRenderer(circuit.pitLane(), TerrainMaterial.RALLY_FINE,
          this.selectedCar.livery(), rivalCar.livery(), session.raceStalls(), raceLiveries,
          com.davidpe.overdriverally.infrastructure.gdx.scenery.RoadEdgePaint.forCircuit(circuit));
      createdPitServiceRenderer = new PitServiceRenderer();
      createdCones = new ConeRenderer();
      createdCarShadow = new ProjectedShadowRenderer(new ProjectedShadowStyle(
          1f, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f));
      createdBirds = new BirdRenderer();
      createdTrees = new TreeRenderer(visualLighting.foliageScatter());
      var placements = scene.placements();
      createdScenery = new CircuitSceneryRenderer(placements);
      createdContactOcclusion = new ContactOcclusionRenderer(placements, treePlacements, visualLighting, circuit);
      createdWorldGrade = new WorldColorGrade(visualLighting);
      if (session.timeOfDay() == TimeOfDay.NIGHT) {
        createdNightLighting = new NightLightingRenderer(
            scene.lights(), 960, 720);
      }
      createdControlTowers = new ControlTowerRenderer();
      createdMinimap = new TrackMinimap(new PracticeTrackMinimapPath(circuit.track()),
          WORLD_WIDTH, WORLD_HEIGHT);
      // OVE-146: parallel pit route as a dimmer spur under the single vehicle marker; the main
      // loop keeps its uniform scale (the spur lies inside its bounds).
      if (!circuit.pitLane().isEmpty()) {
        createdMinimap.setSpurPath(new PitLaneMinimapPath(circuit.pitLane()));
      }
      createdTrainerCard = new NotificationCard(
          trainerState != null ? trainerState : new NotificationCardState());
      createdSmokeShapes = new ShapeRenderer();
      createdSmokeEffect = new AstraSmokeEffect(createdSprites.layout());
      createdGrassEffect = new AstraGrassEffect();
      createdEngineAudio = new EngineAudio();
    } catch (RuntimeException | Error failure) {
      if (createdTrainerCard != null) createdTrainerCard.dispose();
      if (createdEngineAudio != null) createdEngineAudio.dispose();
      if (createdGrassEffect != null) createdGrassEffect.reset();
      if (createdSmokeShapes != null) {
        try { createdSmokeShapes.dispose(); } catch (RuntimeException | Error ignored) { /* preserve */ }
      }
      if (createdMinimap != null) {
        try { createdMinimap.dispose(); } catch (RuntimeException | Error ignored) { /* preserve */ }
      }
      if (createdWorldGrade != null) {
        try { createdWorldGrade.dispose(); } catch (RuntimeException | Error ignored) { /* preserve */ }
      }
      if (createdContactOcclusion != null) {
        try { createdContactOcclusion.dispose(); } catch (RuntimeException | Error ignored) { /* preserve */ }
      }
      if (createdNightLighting != null) {
        try { createdNightLighting.dispose(); } catch (RuntimeException | Error ignored) { /* preserve */ }
      }
      if (createdScenery != null) {
        try { createdScenery.dispose(); } catch (RuntimeException | Error ignored) { /* preserve */ }
      }
      if (createdTrees != null) {
        try { createdTrees.dispose(); } catch (RuntimeException | Error ignored) { /* preserve */ }
      }
      if (createdControlTowers != null) {
        try { createdControlTowers.dispose(); } catch (RuntimeException | Error ignored) { /* preserve */ }
      }
      if (createdBirds != null) {
        try { createdBirds.dispose(); } catch (RuntimeException | Error ignored) { /* preserve */ }
      }
      if (createdCones != null) {
        try { createdCones.dispose(); } catch (RuntimeException | Error ignored) { /* preserve */ }
      }
      if (createdCarShadow != null) {
        try { createdCarShadow.dispose(); } catch (RuntimeException | Error ignored) { /* preserve */ }
      }
      if (createdGuardBarrier != null) {
        try { createdGuardBarrier.dispose(); } catch (RuntimeException | Error ignored) { /* preserve */ }
      }
      if (createdPitLane != null) {
        try { createdPitLane.dispose(); } catch (RuntimeException | Error ignored) { /* preserve */ }
      }
      if (createdPitServiceRenderer != null) {
        try { createdPitServiceRenderer.dispose(); } catch (RuntimeException | Error ignored) { /* preserve */ }
      }
      if (createdGrandstands != null) {
        try { createdGrandstands.dispose(); } catch (RuntimeException | Error ignored) { /* preserve */ }
      }
      if (createdBrakingPanels != null) {
        try { createdBrakingPanels.dispose(); } catch (RuntimeException | Error ignored) { /* preserve */ }
      }
      if (createdRenderer != null) {
        try { createdRenderer.dispose(); } catch (RuntimeException | Error ignored) { /* preserve */ }
      }
      if (createdSuspension != null) {
        try { createdSuspension.dispose(); } catch (RuntimeException | Error ignored) { /* preserve */ }
      }
      if (raceArt != null) { try { raceArt.close(); } catch (RuntimeException | Error ignored) {} }
      if (createdRivalSuspension != null) {
        try { createdRivalSuspension.dispose(); } catch (RuntimeException | Error ignored) { /* preserve */ }
      }
      if (createdRivalSprites != null) {
        try { createdRivalSprites.dispose(); } catch (RuntimeException | Error ignored) { /* preserve */ }
      }
      if (createdSprites != null) {
        try { createdSprites.dispose(); } catch (RuntimeException | Error ignored) { /* preserve */ }
      }
      throw failure;
    }
    this.sprites = createdSprites;
    this.suspensionSprites = createdSuspension;
    this.rivalSprites = createdRivalSprites;
    this.rivalSuspensionSprites = createdRivalSuspension;
    this.renderer = createdRenderer;
    this.brakingPanels = createdBrakingPanels;
    this.grandstands = createdGrandstands;
    this.guardBarrier = createdGuardBarrier;
    this.pitLane = createdPitLane;
    this.pitServiceRenderer = createdPitServiceRenderer;
    this.cones = createdCones;
    this.carShadow = createdCarShadow;
    this.birds = createdBirds;
    this.trees = createdTrees;
    this.scenery = createdScenery;
    this.nightLighting = createdNightLighting;
    this.worldGrade = createdWorldGrade;
    this.contactOcclusion = createdContactOcclusion;
    this.controlTowers = createdControlTowers;
    this.controlTowerPlacements = circuit.controlTowers();
    this.minimap = createdMinimap;
    this.trainerCard = createdTrainerCard;
    this.lapNotifications = lapNotifications != null ? lapNotifications
        : new TrainingNotificationCoordinator(OptionalLong.empty(), createdTrainerCard::show);
    this.smokeShapes = createdSmokeShapes;
    this.smokeEffect = createdSmokeEffect;
    this.grassEffect = createdGrassEffect;
    this.engineAudio = createdEngineAudio;
    this.impactAudio = new ImpactAudio();
    this.brakingAudio = new AstraBrakingAudio();
    this.lastLapAnnouncement = session.isRace() ? new LastLapAnnouncement() : null;
    this.raceRadio = session.isRace() ? new RaceRadioAudio() : null;
    boolean competitive = session.isRace() || session.isDuel();
    this.startCountdownCues = competitive ? new StartCountdownCues() : null;
    this.startSignalAudio = competitive ? new StartSignalAudio() : null;
  }

  /** The single shared in-memory camera-distance state. */
  public CameraDistanceState cameraDistanceState() {
    return cameraDistance;
  }

  /** OVE-172 confirmed Workshop car drawn by this entry (Astra for direct/test construction). */
  public CarDescriptor selectedCar() {
    return selectedCar;
  }

  /** Current world-camera zoom level. */
  public CameraDistance cameraDistance() {
    return cameraDistance.current();
  }

  /** OVE-171 generic trainer card owned by this screen (portrait texture released on dispose). */
  public NotificationCard trainerCard() {
    return trainerCard;
  }

  /** OVE-171 per-entry Training lap coordinator feeding {@link #trainerCard()}. */
  public TrainingNotificationCoordinator lapNotifications() {
    return lapNotifications;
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

  /** OVE-103 harness seam: a persistent mark in logical oldest-to-newest order. */
  GrassTrail.Mote grassMote(int index) {
    return grassEffect.mote(index);
  }

  /** OVE-28 harness seam: live volatile grass particles. */
  int grassParticleCount() {
    return grassEffect.particleCount();
  }

  /** OVE-141 evidence seam: live sand dust puffs, without exposing the renderer/resource. */
  public int sandDustPuffCount() {
    return sandDustEffect.puffCount();
  }

  /** OVE-141 harness seam: a live dust puff in logical oldest-to-newest order. */
  com.davidpe.overdriverally.domain.effect.SandDustTrail.Puff sandDustPuff(int index) {
    return sandDustEffect.puff(index);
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
    engineAudio.update(session.engineSnapshot(), 0f, !suspended && !session.playerFuel().empty());
    if (suspended) { impactAudio.stop(); session.drainImpactCues(); }
    if (suspended && raceRadio != null) raceRadio.stop();
    if (suspended && startSignalAudio != null) startSignalAudio.stop();
  }

  /** OVE-27: leaving Stage 1 drops the smoke trail so no puff survives into another screen. */
  @Override
  public void hide() {
    smokeEffect.reset();
    sandDustEffect.reset();
    rivalSlideEffects.reset();
    engineAudio.stop();
    impactAudio.stop();
    session.drainImpactCues();
    if (raceRadio != null) raceRadio.stop();
    if (startSignalAudio != null) startSignalAudio.stop();
    resetBrakingFeedback();
  }

  /** Stops one-shot effects on a lifecycle pause; focus loss is handled by neutralized input. */
  @Override
  public void pause() {
    impactAudio.stop();
    session.drainImpactCues();
    if (raceRadio != null) raceRadio.stop();
    if (startSignalAudio != null) startSignalAudio.stop();
    resetBrakingFeedback();
  }

  @Override
  public void render(float delta) {
    // Camera level input (Page Up/Down edge); updates the world zoom only.
    handleCameraInput();
    // Esc first: request the exit and skip the simulation this frame.
    boolean exitRequested = input.justPressed(GameInput.KEY_EXIT);
    if (exitRequested) {
      transitions.onTransitionRequested(session.isRace() ? ScreenTransitionRequest.SHOW_SIMPLE_RACE_RESULT :
          session.isDuel() ? ScreenTransitionRequest.SHOW_DUEL_RESULT : ScreenTransitionRequest.EXIT_STAGE_ONE);
    } else {
      if (!input.neutralRequired() && !sessionSuspended.getAsBoolean()
          && input.justPressed(GameInput.KEY_STABILITY_CONTROL_TOGGLE)) {
        input.toggleStabilityControl();
      }
      if (!input.neutralRequired() && !sessionSuspended.getAsBoolean()
          && input.justPressed(GameInput.KEY_PRACTICE_GHOST)) {
        session.togglePracticeGhost();
      }
      driving.accept(delta); // physics steps (suspended-aware), once
      if (session.raceResult() != null) {
        transitions.onTransitionRequested(ScreenTransitionRequest.SHOW_SIMPLE_RACE_RESULT);
        engineAudio.stop();
        impactAudio.stop();
        session.drainImpactCues();
        if (raceRadio != null) raceRadio.stop();
        if (startSignalAudio != null) startSignalAudio.stop();
        return;
      }
      if (session.duelResult() != null) {
        transitions.onTransitionRequested(ScreenTransitionRequest.SHOW_DUEL_RESULT);
        engineAudio.stop();
        impactAudio.stop();
        session.drainImpactCues();
        if (startSignalAudio != null) startSignalAudio.stop();
        return;
      }
    }

    // OVE-171: observe the authoritative lap counter once per frame (the coordinator deduplicates
    // it and delivers at most one message per valid lap), then advance the card animation only
    // while driving is active. Pause/focus suspension and the exit frame freeze the animation;
    // while the initials modal owns the player this screen is gone and nothing updates the shared
    // state, so the message resumes on the next Stage 1 entry instead of expiring unseen.
    boolean notificationsActive = !exitRequested && !sessionSuspended.getAsBoolean()
        && !input.neutralRequired();
    if (!exitRequested && !session.isDuel() && !session.isRace()) {
      lapNotifications.observeCompletedLaps(session.lapTimer().completedLaps(),
          session.lapTimer().lastSeconds(), session.lapTimer().lastLapInvalid());
    }
    trainerCard.update(Math.max(0f, Math.min(delta, 0.1f)), notificationsActive);
    scenery.advanceIdle(delta, notificationsActive);
    if (startSignalAudio != null) {
      if (!notificationsActive) startSignalAudio.stop();
      else startSignalAudio.play(startCountdownCues.observe(session.competitiveCountdownNumber(),
          session.startLightSignal().aspect()));
    }
    if (raceRadio != null) {
      if (!notificationsActive) raceRadio.stop();
      else if (lastLapAnnouncement.observe(session.playerLapProgress(),
          session.lapTimer().running() && !session.raceStarting())) raceRadio.playLastLap();
    }

    // Single interpolated snapshot shared by the car and the camera.
    Astra.Snapshot snapshot = session.visualSnapshot();
    EngineTransmission.Snapshot engineSnapshot = session.engineSnapshot();
    var playerFuel = session.playerFuel();
    if (exitRequested) {
      engineAudio.stop();
    } else {
      engineAudio.update(engineSnapshot, delta, !sessionSuspended.getAsBoolean() && !playerFuel.empty());
    }

    var impactCues=session.drainImpactCues();
    if (notificationsActive) impactAudio.update(delta,impactCues,snapshot.x(),snapshot.y());
    else impactAudio.stop();

    // North-fixed camera follow, then clear once.
    followCamera.update(snapshot, delta);

    // OVE-28: actual wheel grass contacts create persistent motes and volatile particles.
    grassEffect.update(delta, surfaceTrails.grassContacts(session.grassMask(), session.sandMask()), snapshot);

    // OVE-141: moving sand-wheel contacts raise the persistent material-colored dust cloud; a stopped
    // car or a wheel off the sand lays nothing, and live puffs keep dissipating in the world.
    sandDustEffect.update(delta, session.sandMask(), snapshot);

    // OVE-27/157: exhaust puffs on effective acceleration, plus tire smoke on genuine slip
    // (wheelspin/drift) with real motion; existing puffs keep fading when emission stops.
    boolean tireSlipping = TireSlipFeedback.isSlipping(snapshot.rearSlipRatio(),
        snapshot.slipAngle(), snapshot.speed());
    boolean smokeEmitting = !exitRequested
        && ((!playerFuel.empty() && AstraSmokeEffect.isEmitting(input.drivingActions(), snapshot.speed()))
            || tireSlipping);
    smokeEffect.update(delta, smokeEmitting, snapshot);

    // OVE-47: one sound cue per sustained-brake/handbrake episode; neutralized input means
    // focus-loss suspension, so no audio or new tire motes survive that boundary.
    if (exitRequested || input.neutralRequired()) {
      resetBrakingFeedback();
    } else {
      brakingAudio.update(delta);
      boolean playBrakeSound = brakingFeedback.update(input.drivingActions(), snapshot.speed(),
          delta, snapshot.reverseEngaged());
      if (playBrakeSound) brakingAudio.playBrakeCue();
      // OVE-157: sustained wheelspin/drift reuses the same guarded squeal voice (approved WAV
      // and volume preserved; the single-voice guard prevents duplicated transients).
      boolean playTireSound = tireSlipFeedback.update(snapshot.rearSlipRatio(),
          snapshot.slipAngle(), snapshot.speed(), delta);
      if (playTireSound) brakingAudio.playBrakeCue();
      // Rubber motes also follow genuine slip (drift or wheelspin), even without braking.
      // Require meaningful slip to avoid leaving rubber during ordinary cornering.
      boolean drifting = TireRubberTrail.isDrifting(snapshot.speed(), snapshot.lateralSpeed(),
          snapshot.slipAngle());
      tireRubberEffect.update(delta, surfaceTrails.rubberContacts(
          brakingFeedback.isActive() || drifting || tireSlipping || tireSlipFeedback.isActive(),
          session.grassMask(), session.sandMask()), snapshot);
    }

    boolean warnSlip = !input.stabilityControlEnabled() && !exitRequested
        && !input.neutralRequired() && !sessionSuspended.getAsBoolean()
        && (tireSlipping || tireSlipFeedback.isActive());
    if (warnSlip) {
      slipWarningSeconds = (slipWarningSeconds + Math.max(0f, Math.min(delta, 0.1f))) % 0.32f;
      slipWarningLit = slipWarningSeconds < 0.16f;
    } else {
      slipWarningSeconds = 0f;
      slipWarningLit = false;
    }

    var rival = session.trainingRivalSnapshot();
    var fieldViews = session.raceRivalViews();
    if (exitRequested || sessionSuspended.getAsBoolean() || input.neutralRequired()) {
      rivalSlideEffects.reset();
    } else {
      rivalSlideEffects.update(delta, session.rivalEffectViews(),
          id -> raceArt == null ? rivalSprites.layout() : raceArt.layout(id));
      for(var impact:impactCues) {
        if(impact.kind()==ImpactCue.Kind.CONE)continue;
        for(var source:impact.sources()) {
          if(RaceDriver.PLAYER_ID.equals(source.driverId())) {
            tireRubberEffect.emitImpactFragments(impact,source,selectedCar.livery().rgb());
          } else {
            var livery=raceArt==null?rivalCar.livery():raceArt.livery(source.driverId());
            rivalSlideEffects.emitImpactFragments(impact,source,livery.rgb());
          }
        }
      }
    }
    var fieldLights = new java.util.ArrayList<NightLightingRenderer.VehicleLights>();
    NightLightingRenderer.VehicleLights playerLights = null, rivalLights = null;
    if (nightLighting != null) {
      playerLights = NightLightingRenderer.VehicleLights.from(snapshot, sprites.layout());
      if (rival != null) rivalLights = NightLightingRenderer.VehicleLights.from(rival, rivalSprites.layout());
      fieldLights.add(playerLights);
      if (raceArt != null) fieldLights.addAll(raceArt.lights(fieldViews));
      else if (rivalLights != null) fieldLights.add(rivalLights);
      nightLighting.prepareField(worldCamera,fieldLights);
    }
    ScreenUtils.clear(CLEAR_COLOR);
    // The world alone is captured in a color target (night map prepared outside it).
    worldViewport.apply();
    worldGrade.begin(worldViewport, CLEAR_COLOR);
    try {
      renderer.render(worldCamera);
      landscape.render(smokeShapes, worldCamera);
      // OVE-139: pit lane band, apron, markings, separation blocks and buildings share the
      // authoritative sampled layout with sampling and lap validation; drawn over the terrain.
      pitLane.render(worldCamera);
      startGrid.drawGround(smokeShapes, worldCamera);
      // OVE-91: cached world-space braking signs, under the car and effects, on the grass only.
      brakingPanels.render(worldCamera);
      // Ground projections before elevated objects; the night pass has no global sun.
      contactOcclusion.drawSunStatic(worldCamera);
      // OVE-93: empty grandstands derive meshes from the same geometry as their collision pieces.
      grandstands.render(worldCamera);
      // OVE-132: guard barrier drawn from the same runs as its collision pieces.
      guardBarrier.render(worldCamera);
      contactOcclusion.drawStatic(worldCamera);
      scenery.render(batch, worldCamera);
      if (nightLighting != null) nightLighting.drawFixtures(smokeShapes, worldCamera);
      // OVE-160–OVE-164: elevated oval control towers derive sprite, rotation and footprint from
      // the same placements as their collision stadium; ground pass, before cones and the car.
      controlTowers.render(worldCamera, controlTowerPlacements);
      // OVE-104: cones read only the session's interpolated views; shadows stay at ground level.
      cones.render(worldCamera, session.coneRenderStates());
      // OVE-200: pit crew states are advanced by TrackSession fixed steps and rendered as read-only
      // silhouettes around their assigned stall, including when the stall is outside the viewport.
      if (raceArt != null) pitServiceRenderer.render(batch, worldCamera, session.pitServiceRenderStates(),
          state -> state.owner() == TrackSession.PitServiceRenderState.Owner.PLAYER ? selectedCar.livery() : raceArt.livery(state.driverId()));
      else pitServiceRenderer.render(batch, worldCamera, session.pitServiceRenderStates(),
          selectedCar.livery(), rivalCar.livery());
      // OVE-110: the ambient bird's projected shadow is ground furniture, so it goes under effects
      // and the car; the elevated sprite is drawn after the car further down this method.
      BirdSnapshot bird = session.birdRenderState();
      birds.renderShadow(worldCamera, bird);
      grassEffect.drawWorldPass(Gdx.gl, smokeShapes, worldCamera);
      sandDustEffect.drawWorldPass(Gdx.gl, smokeShapes, worldCamera);
      smokeEffect.drawWorldPass(Gdx.gl, smokeShapes, worldCamera);
      tireRubberEffect.drawWorldPass(Gdx.gl, smokeShapes, worldCamera);
      rivalSlideEffects.draw(Gdx.gl, smokeShapes, worldCamera);
      // Keep Astra's shadow visible over the effects when the car is sliding with stability off.
      drawSuspensionShadow(snapshot);
      contactOcclusion.begin(worldCamera);
      try {
        contactOcclusion.drawVehicle(snapshot, sprites.layout());
        if (rival != null) contactOcclusion.drawVehicle(rival, rivalSprites.layout());
        if (raceArt != null) for (var view:fieldViews)
          contactOcclusion.drawVehicle(view.pose(), raceArt.layout(view.id()));
      } finally { contactOcclusion.end(); }
      batch.setProjectionMatrix(worldCamera.combined);
      batch.begin();
      var ghost = session.practiceGhostPose();
      if (ghost != null) {
        float packedColor = batch.getPackedColor();
        batch.setColor(0.65f, 0.9f, 1f, 0.42f);
        Astra.drawPose(batch, sprites, Astra.SteeringPose.STRAIGHT,
            ghost.x(), ghost.y(), new Heading(ghost.heading()).spriteRotationDegrees());
        batch.setPackedColor(packedColor);
      }
      if (rival != null) {
        float packedColor = batch.getPackedColor();
        batch.setColor(Color.WHITE);
        rivalSuspensionPose = rival.draw(batch, rivalSprites, rivalSuspensionSprites,
            rivalSuspensionPose);
        batch.setPackedColor(packedColor);
      }
      if(raceArt != null) raceArt.draw(batch, fieldViews);
      suspensionPose = snapshot.draw(batch, sprites, suspensionSprites, suspensionPose);
      batch.end();
      startGrid.drawOverhead(smokeShapes, worldCamera, session.startLightSignal());
      // OVE-138: canopies draw over the car so foliage occludes it when passing under a tree;
      // placements sit only in deep grass clearings, far from the driving surface.
      trees.render(worldCamera, treePlacements);
      // OVE-110: the bird flies above Astra, so its sprite is the last world element.
      birds.renderSprite(worldCamera, bird);
      if (nightLighting != null) {
        nightLighting.composite(worldCamera);
        nightLighting.drawAtmosphere(worldCamera,fieldLights,visualLighting.atmosphere());
        nightLighting.drawEmittersField(smokeShapes,worldCamera,fieldLights);
        startGrid.drawNightEmitters(smokeShapes, worldCamera, session.startLightSignal());
      }

    } finally { worldGrade.end(); }
    worldViewport.apply(); // FBO ends on the backbuffer; restore letterbox viewport.
    worldGrade.draw(worldCamera);

    // OVE-51: compact translucent dashboard; navigation and keyboard hints stay off the playfield.
    viewport.apply();
    batch.setProjectionMatrix(camera.combined);
    drivingHud.draw(smokeShapes, batch, camera.combined, dialFont, snapshot.speed(),
        engineSnapshot, playerFuel, input.stabilityControlEnabled(), slipWarningLit,
        session.practiceGhostVisible(), input.drivingActions().handbrake(), session.playerSlipstream());
    titleFont.getData().setScale(1.28f);
    lapTimerHud.draw(session.playerLapProgress(), session.lapTimer(), session.sectorTiming(),
        Math.max(0f, delta),
        batch, smokeShapes, hintFont, 20f, WORLD_HEIGHT - 20f, session.isDuel(), session.duelGapSeconds(),
        session.racePhase(), session.isRace() ? RaceLeaderboard.from(session.raceStandings(), session.raceDrivers())
            : java.util.List.of());
    // OVE-75: the same interpolated visual snapshot drives the car, camera and minimap marker.
    minimap.updateVehicle(snapshot.x(), snapshot.y(), snapshot.headingDegrees());
    var rivalForMap = session.trainingRivalSnapshot();
    if (rivalForMap == null) minimap.clearRival();
    else minimap.updateRival(rivalForMap.x(), rivalForMap.y());
    if(session.isRace())minimap.setRaceMarkers(fieldViews.stream().map(v ->
        new com.davidpe.overdriverally.domain.track.TrackPoint(v.pose().x(),v.pose().y())).toList());
    minimap.render(camera);

    // Trainer card anchors independently at lower-left; the circular dashboard is lower-right.
    NotificationCard.Layout trainerLayout = NotificationCard.layout(viewport.getWorldWidth(),
        viewport.getWorldHeight(), Stage1HudLayout.WIDTH, Stage1HudLayout.HEIGHT,
        Stage1HudLayout.BOTTOM);
    if (!session.isDuel() && !session.isRace()) trainerCard.render(batch, smokeShapes, hintFont, trainerLayout);
    else if (session.duelStarting() || session.raceStarting()) {
      // Only the start countdown is needed in the world. The gap lives within LAPS.
      float scaleX = dialFont.getData().scaleX, scaleY = dialFont.getData().scaleY;
      Color previousColor = new Color(dialFont.getColor());
      dialFont.getData().setScale(0.35f);
      dialFont.setColor(Color.valueOf("f4bb63"));
      layout.setText(dialFont, "START IN " + session.competitiveCountdownNumber());
      batch.begin();
      dialFont.draw(batch, layout, (WORLD_WIDTH - layout.width) / 2f, WORLD_HEIGHT / 2f + 90f);
      batch.end();
      dialFont.getData().setScale(scaleX, scaleY);
      dialFont.setColor(previousColor);
    }
    if (StartSignalRenderer.repeatNeeded(session.isDuel() || session.isRace(),
        startGrid.signalFullyVisible(worldCamera), session.competitiveElapsedSeconds())) {
      StartSignalRenderer.drawRepeat(smokeShapes, camera.combined, WORLD_WIDTH / 2f,
          WORLD_HEIGHT / 2f + 108f, session.startLightSignal());
    }
  }

  @Override
  public void resize(int width, int height) {
    super.resize(width, height); // HUD/text viewport
    worldViewport.update(width, height, false);
    minimap.resize(viewport.getWorldWidth(), viewport.getWorldHeight());
  }

  /** Releases only the resources this screen created; safe against partial construction. */
  @Override
  protected void disposeExtra() {
    dialFont.dispose();
    RuntimeException first = null;
    if (grassEffect != null) {
      grassEffect.reset();
    }
    if (smokeEffect != null) {
      smokeEffect.reset(); // no puff survives into another session
    }
    sandDustEffect.reset(); // no sand puff survives into another session
    rivalSlideEffects.reset();
    if (engineAudio != null) {
      engineAudio.dispose();
    }
    if (tireRubberEffect != null) {
      tireRubberEffect.reset();
    }
    if (trainerCard != null) {
      try {
        trainerCard.dispose();
      } catch (RuntimeException e) {
        if (first == null) {
          first = e;
        }
      }
    }
    if (minimap != null) {
      try {
        minimap.dispose();
      } catch (RuntimeException e) {
        if (first == null) {
          first = e;
        }
      }
    }
    if (raceRadio != null) raceRadio.dispose();
    if (startSignalAudio != null) startSignalAudio.dispose();
    impactAudio.dispose();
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
    if (birds != null) {
      try {
        birds.dispose();
      } catch (RuntimeException e) {
        if (first == null) {
          first = e;
        }
      }
    }
    if (worldGrade != null) {
      try { worldGrade.dispose(); } catch (RuntimeException e) { if (first == null) first = e; }
    }
    if (contactOcclusion != null) {
      try { contactOcclusion.dispose(); } catch (RuntimeException e) { if (first == null) first = e; }
    }
    if (nightLighting != null) {
      try { nightLighting.dispose(); } catch (RuntimeException e) { if (first == null) first = e; }
    }
    if (scenery != null) {
      try {
        scenery.dispose();
      } catch (RuntimeException e) {
        if (first == null) first = e;
      }
    }
    if (trees != null) {
      try {
        trees.dispose();
      } catch (RuntimeException e) {
        if (first == null) {
          first = e;
        }
      }
    }
    if (controlTowers != null) {
      try {
        controlTowers.dispose();
      } catch (RuntimeException e) {
        if (first == null) {
          first = e;
        }
      }
    }
    if (cones != null) {
      try {
        cones.dispose();
      } catch (RuntimeException e) {
        if (first == null) {
          first = e;
        }
      }
    }
    if (carShadow != null) {
      try {
        carShadow.dispose();
      } catch (RuntimeException e) {
        if (first == null) {
          first = e;
        }
      }
    }
    if (guardBarrier != null) {
      try {
        guardBarrier.dispose();
      } catch (RuntimeException e) {
        if (first == null) {
          first = e;
        }
      }
    }
    if (pitLane != null) {
      try {
        pitLane.dispose();
      } catch (RuntimeException e) {
        if (first == null) {
          first = e;
        }
      }
    }
    if (pitServiceRenderer != null) {
      try {
        pitServiceRenderer.dispose();
      } catch (RuntimeException e) {
        if (first == null) first = e;
      }
    }
    if (grandstands != null) {
      try {
        grandstands.dispose();
      } catch (RuntimeException e) {
        if (first == null) {
          first = e;
        }
      }
    }
    if (brakingPanels != null) {
      try {
        brakingPanels.dispose();
      } catch (RuntimeException e) {
        if (first == null) {
          first = e;
        }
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
    if (suspensionSprites != null) {
      try {
        suspensionSprites.dispose();
      } catch (RuntimeException e) {
        if (first == null) {
          first = e;
        }
      }
    }
    if (raceArt != null) {
      try { raceArt.close(); } catch (RuntimeException e) { if (first == null) first=e; }
    }
    if (rivalSuspensionSprites != null) {
      try {
        rivalSuspensionSprites.dispose();
      } catch (RuntimeException e) {
        if (first == null) first = e;
      }
    }
    if (rivalSprites != null) {
      try {
        rivalSprites.dispose();
      } catch (RuntimeException e) {
        if (first == null) first = e;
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
   * Page Up/Page Down edges; no wrap; held changes once; deterministic tie-break. An effective
   * change updates the world zoom and is saved through the Settings boundary (OVE-148) so the
   * in-game level, the persisted Settings selection and the next entry never disagree. A saver
   * failure (preferences unavailable) never breaks driving: the session zoom stands and the
   * previous persisted default simply stays in force for the next entry.
   */
  private void handleCameraInput() {
    CameraDistance before = cameraDistance.current();
    boolean zoomOut = input.justPressed(GameInput.KEY_CAMERA_ZOOM_OUT);
    boolean zoomIn = input.justPressed(GameInput.KEY_CAMERA_ZOOM_IN);
    cameraDistance.applyInput(zoomOut, zoomIn);
    if (cameraDistance.current() != before) {
      worldCamera.zoom = cameraDistance.current().zoomFactor();
      try {
        cameraDistanceSaver.accept(cameraDistance.current());
      } catch (RuntimeException saveFailure) {
        // Session zoom stands; Settings keeps its previous default (OVE-148 sync is best-effort
        // against an unavailable store, never at the cost of the driving frame).
      }
    }
  }

  private void resetBrakingFeedback() {
    brakingFeedback.reset();
    tireSlipFeedback.reset();
    tireRubberEffect.reset();
    brakingAudio.stop();
  }

  /** Soft ground shadow from the physical pitch/roll, anchored to the wheel contact plane. */
  private void drawSuspensionShadow(Astra.Snapshot snapshot) {
    float roll = Math.max(-1f, Math.min(1f, snapshot.rollNorm()));
    float pitch = Math.max(-1f, Math.min(1f, snapshot.pitchNorm()));
    float lift = Math.max(0f, Math.min(1f, 0.35f * Math.abs(pitch) + 0.55f * Math.abs(roll)));
    float vehicleWidth = sprites.layout().visibleWidthWorld(snapshot.steeringPose());
    float vehicleLength = sprites.layout().visibleLengthWorld(snapshot.steeringPose());
    // Keep the projection on the ground, but let it trail and move away from the unloaded side.
    // Both offsets use the car's local axes, so the shadow rotates with the chassis around bends.
    float x = snapshot.x() - snapshot.forwardX() * vehicleLength * 0.16f
        - snapshot.rightX() * roll * vehicleWidth * 0.72f
        + snapshot.forwardX() * pitch * vehicleLength * 0.18f;
    float y = snapshot.y() - snapshot.forwardY() * vehicleLength * 0.16f
        - snapshot.rightY() * roll * vehicleWidth * 0.72f
        + snapshot.forwardY() * pitch * vehicleLength * 0.18f;
    float width = vehicleWidth * (1.55f + 0.12f * lift);
    float length = vehicleLength * (1.65f + 0.22f * lift);
    carShadow.begin(worldCamera);
    try {
      float opacity = 1f - 0.28f * lift;
      carShadow.drawOriented(x, y, width * 1.12f, length * 1.08f,
          snapshot.spriteRotationDegrees(), 0.24f * opacity);
      carShadow.drawOriented(x, y, width, length,
          snapshot.spriteRotationDegrees(), 0.38f * opacity);
    } finally {
      carShadow.end();
    }
  }
}
