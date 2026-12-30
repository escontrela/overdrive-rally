package com.davidpe.overdriverally.infrastructure.gdx;

import com.badlogic.gdx.Screen;
import com.davidpe.overdriverally.application.race.DuelSetup;
import com.davidpe.overdriverally.application.race.RaceBriefing;
import com.davidpe.overdriverally.infrastructure.gdx.screen.RaceBriefingScreen;
import com.davidpe.overdriverally.infrastructure.gdx.screen.ScreenTransitionRequest;
import com.davidpe.overdriverally.application.race.SimpleRaceSetup;
import com.davidpe.overdriverally.application.track.PlayableCircuit;
import com.davidpe.overdriverally.application.race.RaceDriver;
import com.davidpe.overdriverally.application.race.RaceRivalCatalog;
import com.davidpe.overdriverally.domain.race.RaceScore;
import com.davidpe.overdriverally.domain.race.RacePrizes;
import com.davidpe.overdriverally.infrastructure.gdx.screen.SimpleRaceSetupScreen;
import com.davidpe.overdriverally.infrastructure.gdx.screen.SimpleRaceResultsScreen;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.infrastructure.gdx.screen.DuelSetupScreen;
import com.davidpe.overdriverally.infrastructure.gdx.screen.DuelResultScreen;
import java.util.List;
import com.davidpe.overdriverally.domain.race.LapCoverageRequirement;
import com.davidpe.overdriverally.application.race.PracticeGhost;
import com.davidpe.overdriverally.application.race.PracticeSetup;
import com.davidpe.overdriverally.infrastructure.gdx.screen.PracticeSetupScreen;
import com.davidpe.overdriverally.infrastructure.persistence.LocalPracticeGhostStore;
import com.davidpe.overdriverally.application.TrackSession;
import com.davidpe.overdriverally.application.race.HallOfFameQuery;
import com.davidpe.overdriverally.application.race.TrainingHallOfFameRepository;
import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.application.garage.CarDescriptor;
import com.davidpe.overdriverally.application.garage.CarSelectionStore;
import com.davidpe.overdriverally.application.race.TrainingNotificationCoordinator;
import com.davidpe.overdriverally.application.race.TrainingSessionSummary;
import com.davidpe.overdriverally.infrastructure.gdx.screen.TrainingSummaryScreen;
import com.davidpe.overdriverally.application.track.CircuitCatalog;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.input.ControllerSettings;
import com.davidpe.overdriverally.infrastructure.gdx.screen.HallOfFameScreen;
import com.davidpe.overdriverally.infrastructure.gdx.screen.ScreenTransitionHandler;
import com.davidpe.overdriverally.infrastructure.gdx.screen.TrackScreen;
import com.davidpe.overdriverally.infrastructure.gdx.screen.VideoSettingsScreen;
import com.davidpe.overdriverally.infrastructure.gdx.screen.WelcomeScreen;
import com.davidpe.overdriverally.infrastructure.gdx.screen.WorkshopScreen;
import com.davidpe.overdriverally.infrastructure.gdx.ui.NotificationCardState;
import com.davidpe.overdriverally.infrastructure.persistence.LocalTrainingHallOfFameRepository;
import java.util.function.DoubleConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.function.Consumer;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.TrackScenePlan;

/**
 * Creates application screens, wiring each to the shared input, transition handler and (for Stage 1)
 * the driving step and the per-entry {@link TrackSession}.
 *
 * <p>OVE-12/35: owns <b>one</b> mutable in-memory {@link CameraDistanceState} for the active session
 * and injects it into each {@link TrackScreen}. A separately persisted Settings default is applied
 * when a new Stage 1 session starts; Welcome and Hall of Fame do not receive or change camera state.
 * OVE-148: an effective Page Up/Page Down change during gameplay saves through the same persisted
 * default ({@link #saveCameraDistanceDefault}), so in-game level, Settings selection and the next
 * entry always agree and the choice survives a restart.
 */
public class ScreenFactory {

  private final GameInput input;
  private final ScreenTransitionHandler transitions;
  private final CameraDistanceState cameraDistance;
  private final DoubleConsumer driving;
  private final VideoDisplaySettings videoSettings;
  private final CameraDistanceSettingsStore cameraDistanceSettings;
  private final ControllerSettingsStore controllerSettingsStore;
  private final TrainingRivalSettingsStore trainingRivalSettingsStore =
      new LibGdxTrainingRivalSettingsStore();
  private final BooleanSupplier sessionSuspended;
  private final CircuitCatalog circuitCatalog;
  private final HallOfFameQuery hallOfFame;
  private final CarSelectionStore carSelectionStore;
  private final CarCatalog carCatalog;
  /**
   * OVE-172 confirmed Workshop selection. In-memory mirror of the persisted value: it changes
   * only in {@link #saveCarSelection} after the store succeeds, and at {@link
   * #restoreCarSelection()} startup (missing/stale values fall back to Astra).
   */
  private CarDescriptor activeCar;
  private PracticeSetup practiceSetup;
  private DuelSetup duelSetup;
  private DuelSetup.Selection pendingDuel;
  private DuelSetup.Selection activeDuel;
  private SimpleRaceSetup simpleRaceSetup;
  private SimpleRaceSetup.Selection pendingRace;
  private SimpleRaceSetup.Selection activeRace;
  private RaceScore.Result qualifyingResult;
  private String raceEventId;
  private final LibGdxRaceSavingsStore savings = new LibGdxRaceSavingsStore();

  /**
   * OVE-177: car frozen at actual Stage 1 entry for {@link #raceEntrySession}. A record is
   * attributed to the car the player entered the race with — the same descriptor handed to that
   * {@code TrackScreen} — never to whatever the Workshop confirms afterwards.
   */
  private TrackSession raceEntrySession;
  private String raceEntryCarId;
  /**
   * OVE-171 shared pure animation state for the generic trainer card. It has no native resources,
   * so it can outlive a Stage 1 screen: while the initials modal owns the player no screen updates
   * it (its animation is frozen), and the next Stage 1 entry resumes the same message.
   */
  private final NotificationCardState trainerNotifications = new NotificationCardState();
  private boolean trainerMessagePreservedForInitials;
  private CameraDistance defaultCameraDistance = CameraDistance.DEFAULT;
  private ControllerSettings controllerSettings = ControllerSettings.DEFAULTS;
  private boolean trainingRivalEnabled;
  private final FuelSettingsStore fuelSettingsStore = new LibGdxFuelSettingsStore();
  private boolean infiniteFuel;
  private final LapCoverageSettingsStore lapCoverageStore = new LapCoverageSettingsStore();
  private VideoDisplaySettings.ApplyResult pendingStartupRestore;

  /** Two-arg constructor: fresh {@link CameraDistanceState}, no driving step. */
  public ScreenFactory(GameInput input, ScreenTransitionHandler transitions) {
    this(input, transitions, new CameraDistanceState(), delta -> {}, null, null, () -> false, true);
  }

  /** Test seam / explicit wiring: inject the single shared session camera-distance state. */
  public ScreenFactory(GameInput input, ScreenTransitionHandler transitions, CameraDistanceState cameraDistance) {
    this(input, transitions, cameraDistance, delta -> {}, null, null, () -> false, true);
  }

  /** Wires the single driving step used by every Stage 1 entry. */
  public ScreenFactory(GameInput input, ScreenTransitionHandler transitions, DoubleConsumer driving) {
    this(input, transitions, new CameraDistanceState(), driving, null, null, () -> false, true);
  }

  /** Production wiring: also supplies the real focus/pause suspension state to the Stage 1 audio. */
  public ScreenFactory(GameInput input, ScreenTransitionHandler transitions, DoubleConsumer driving,
      BooleanSupplier sessionSuspended) {
    this(input, transitions, new CameraDistanceState(), driving, null, null, sessionSuspended, true);
  }

  /** Full wiring: shared camera-distance state plus the driving step. */
  public ScreenFactory(GameInput input, ScreenTransitionHandler transitions, CameraDistanceState cameraDistance,
      DoubleConsumer driving) {
    this(input, transitions, cameraDistance, driving, null, null, () -> false, true);
  }

  /** Test seam for the simulated video backend used by Settings tests. */
  public ScreenFactory(GameInput input, ScreenTransitionHandler transitions,
      CameraDistanceState cameraDistance, VideoDisplaySettings videoSettings) {
    this(input, transitions, cameraDistance, delta -> {}, videoSettings, null, () -> false, true);
  }

  /** Test seam for the persisted Stage 1 camera default without constructing video resources. */
  public ScreenFactory(GameInput input, ScreenTransitionHandler transitions,
      CameraDistanceState cameraDistance, CameraDistanceSettingsStore cameraDistanceSettings) {
    this(input, transitions, cameraDistance, delta -> {}, null, cameraDistanceSettings, () -> false, true);
  }

  /** Test seam for the persisted Workshop car selection without constructing graphic resources. */
  public ScreenFactory(GameInput input, ScreenTransitionHandler transitions,
      CameraDistanceState cameraDistance, CarSelectionStore carSelectionStore) {
    this(input, transitions, cameraDistance, delta -> {}, null, null, () -> false,
        true, null, CircuitCatalog.production(), carSelectionStore);
  }

  /** Test/alternate-profile seam for the local training ranking repository. */
  public ScreenFactory(GameInput input, ScreenTransitionHandler transitions,
      CameraDistanceState cameraDistance,
      TrainingHallOfFameRepository trainingHallOfFameRepository) {
    this(input, transitions, cameraDistance, delta -> {}, null, null, () -> false,
        true, trainingHallOfFameRepository, CircuitCatalog.production(), null);
  }

  /** Test seam combining an isolated Hall of Fame repository with an in-memory car store. */
  public ScreenFactory(GameInput input, ScreenTransitionHandler transitions,
      CameraDistanceState cameraDistance,
      TrainingHallOfFameRepository trainingHallOfFameRepository, CarSelectionStore carSelectionStore) {
    this(input, transitions, cameraDistance, delta -> {}, null, null, () -> false,
        true, trainingHallOfFameRepository, CircuitCatalog.production(), carSelectionStore);
  }

  /** Test seam for a small injected circuit catalog without adding production circuits. */
  public ScreenFactory(GameInput input, ScreenTransitionHandler transitions,
      CameraDistanceState cameraDistance,
      TrainingHallOfFameRepository trainingHallOfFameRepository, CircuitCatalog circuitCatalog) {
    this(input, transitions, cameraDistance, delta -> {}, null, null, () -> false,
        true, trainingHallOfFameRepository, circuitCatalog, null);
  }

  /** Test seam for both video and camera-default persistence boundaries. */
  public ScreenFactory(GameInput input, ScreenTransitionHandler transitions,
      CameraDistanceState cameraDistance, DoubleConsumer driving,
      VideoDisplaySettings videoSettings, CameraDistanceSettingsStore cameraDistanceSettings) {
    this(input, transitions, cameraDistance, driving, videoSettings, cameraDistanceSettings,
        () -> false, true);
  }

  private ScreenFactory(GameInput input, ScreenTransitionHandler transitions,
      CameraDistanceState cameraDistance, DoubleConsumer driving,
      VideoDisplaySettings videoSettings, CameraDistanceSettingsStore cameraDistanceSettings,
      BooleanSupplier sessionSuspended,
      boolean ignored) {
    this(input, transitions, cameraDistance, driving, videoSettings, cameraDistanceSettings,
        sessionSuspended, ignored, null, CircuitCatalog.production(), null);
  }

  private ScreenFactory(GameInput input, ScreenTransitionHandler transitions,
      CameraDistanceState cameraDistance, DoubleConsumer driving,
      VideoDisplaySettings videoSettings, CameraDistanceSettingsStore cameraDistanceSettings,
      BooleanSupplier sessionSuspended, boolean ignored,
      TrainingHallOfFameRepository trainingHallOfFameRepository, CircuitCatalog circuitCatalog,
      CarSelectionStore carSelectionStore) {
    this.input = input;
    this.transitions = transitions;
    this.cameraDistance = cameraDistance != null ? cameraDistance : new CameraDistanceState();
    this.driving = driving != null ? driving : delta -> {};
    this.videoSettings = videoSettings != null ? videoSettings
        : new VideoDisplaySettings().withSettingsStore(new LibGdxVideoSettingsStore());
    this.cameraDistanceSettings = cameraDistanceSettings != null ? cameraDistanceSettings
        : new LibGdxCameraDistanceSettingsStore();
    this.controllerSettingsStore = new LibGdxControllerSettingsStore();
    this.sessionSuspended = sessionSuspended != null ? sessionSuspended : () -> false;
    TrainingHallOfFameRepository repository = trainingHallOfFameRepository != null
        ? trainingHallOfFameRepository : new LocalTrainingHallOfFameRepository();
    this.circuitCatalog = circuitCatalog != null ? circuitCatalog : CircuitCatalog.production();
    this.hallOfFame = new HallOfFameQuery(this.circuitCatalog, repository);
    this.carSelectionStore = carSelectionStore != null ? carSelectionStore
        : new LibGdxCarSelectionStore();
    this.carCatalog = CarCatalog.production();
    this.activeCar = this.carCatalog.defaultCar();
  }

  /** Register playable definitions with their existing product catalog descriptors. */
  public DuelSetup newDuelSetup() {
    pendingDuel = null;
    duelSetup = new DuelSetup(carCatalog.cars(), selectedCar().id(), RaceRivalCatalog.production(), duelPlayableCircuits().stream()
        .map(c -> new DuelSetup.CircuitChoice(c.descriptor(),c.definition())).toList());
    return duelSetup;
  }

  public Screen createDuelSetupScreen() {
    return new DuelSetupScreen(input, transitions, newDuelSetup());
  }

  public RaceBriefing prepareDuelBriefing() {
    pendingDuel = java.util.Objects.requireNonNull(duelSetup, "Duel configuration").selection();
    return RaceBriefing.from(pendingDuel);
  }

  public Screen createDuelBriefingScreen() {
    return new RaceBriefingScreen(input, transitions, prepareDuelBriefing(),
        ScreenTransitionRequest.START_DUEL, ScreenTransitionRequest.CANCEL_DUEL_BRIEFING);
  }

  public void cancelDuelBriefing() { pendingDuel = null; }
  public Screen resumeDuelSetupScreen() {
    cancelDuelBriefing();
    return new DuelSetupScreen(input, transitions, java.util.Objects.requireNonNull(duelSetup));
  }

  /** Render-thread snapshot of settings/selection; only build() runs on the loading worker.
   * Activation publishes the fully prepared session on the render thread. */
  public record SessionPreparation(Supplier<TrackSession> build, Consumer<TrackSession> activate) {
    public TrackSession createSynchronously() {
      var session=build.get();activate.accept(session);return session;
    }
  }

  public SessionPreparation prepareDuelSession() {
    if (pendingDuel == null) throw new IllegalStateException("Confirm duel briefing first");
    activeDuel = pendingDuel;
    pendingDuel = null;
    var selection=activeDuel;
    var coverage=restoreLapCoverageRequirement();
    boolean infinite=restoreFuelSettings();
    return new SessionPreparation(()->{
      var session = new TrackSession(selection.circuit().definition(), coverage);
      session.configureDuel(selection.laps(), selection.timeOfDay(), selection.rivalDriver());
      session.configureFuel(selection.player().fuelSpec(), selection.rival().fuelSpec(), infinite);
      return session;
    },session->{});
  }

  public TrackSession createDuelSession() { return prepareDuelSession().createSynchronously(); }

  public Screen createDuelTrackScreen(TrackSession session) { return createDuelTrackScreen(session,null); }

  public Screen createDuelTrackScreen(TrackSession session,TrackScenePlan scene) {
    prepareStage1CameraDistance();
    return new TrackScreen(input, transitions, cameraDistance, session, driving, sessionSuspended,
        this::saveCameraDistanceDefault, new NotificationCardState(), null, activeDuel.player(), activeDuel.rival(),scene);
  }

  public Screen createDuelResultScreen(TrackSession session) {
    session.finishOrAbandonDuel();
    return new DuelResultScreen(input, transitions, session.duelReport(),
        activeDuel.player(), activeDuel.rival(), activeDuel.circuit().descriptor().displayName());
  }

  /** Registered definitions paired with the injected product catalog. One registry, no hardcoded
   * Spa/Monza definitions in sessions or menus. Duels retain the existing Monza-only scope. */
  private List<PlayableCircuit> playableCircuits() {
    return PlayableCircuit.production().stream()
        .map(c -> circuitCatalog.findByTrackId(c.definition().id())
            .map(descriptor -> new PlayableCircuit(descriptor,c.definition())))
        .flatMap(java.util.Optional::stream).toList();
  }

  private List<PlayableCircuit> duelPlayableCircuits() {
    return playableCircuits().stream().filter(c->c.definition()==TrackDefinition.FIRST_CIRCUIT).toList();
  }

  /** Opening the menu freezes a session-local selector; the Garage selection is never written. */
  public PracticeSetup newPracticeSetup() {
    practiceSetup=new PracticeSetup(carCatalog.cars(),selectedCar().id(),playableCircuits());
    return practiceSetup;
  }

  public Screen createPracticeSetupScreen() {
    return new PracticeSetupScreen(input,transitions,newPracticeSetup());
  }

  public void cancelPracticeSetup() { practiceSetup=null; }

  /** Create the selected circuit and bind the chosen car to this specific entry. */
  public SessionPreparation preparePracticeSession() {
    var selected=practiceSetup==null
        ? new PracticeSetup.Selection(selectedCar(),new PlayableCircuit(CircuitCatalog.monza(),TrackDefinition.FIRST_CIRCUIT))
        : practiceSetup.selection();
    practiceSetup=null;
    var coverage=restoreLapCoverageRequirement();
    return new SessionPreparation(()->new TrackSession(selected.circuit().definition(),coverage),
        session->noteRaceEntryCar(session,selected.player().id()));
  }

  public TrackSession createPracticeSession() { return preparePracticeSession().createSynchronously(); }

  public SimpleRaceSetup newSimpleRaceSetup() {
    pendingRace = null;
    simpleRaceSetup = new SimpleRaceSetup(carCatalog.cars(),selectedCar().id(),playableCircuits(),RaceRivalCatalog.production());
    return simpleRaceSetup;
  }
  public Screen createSimpleRaceSetupScreen() {
    return new SimpleRaceSetupScreen(input,transitions,newSimpleRaceSetup());
  }
  public RaceBriefing prepareRaceBriefing() {
    pendingRace = java.util.Objects.requireNonNull(simpleRaceSetup, "Race configuration").selection();
    return RaceBriefing.from(pendingRace);
  }

  public Screen createRaceBriefingScreen() {
    return new RaceBriefingScreen(input, transitions, prepareRaceBriefing(),
        ScreenTransitionRequest.START_QUALIFYING, ScreenTransitionRequest.CANCEL_RACE_BRIEFING);
  }

  public void cancelRaceBriefing() { pendingRace = null; }
  public Screen resumeSimpleRaceSetupScreen() {
    cancelRaceBriefing();
    return new SimpleRaceSetupScreen(input, transitions, java.util.Objects.requireNonNull(simpleRaceSetup));
  }

  public SessionPreparation prepareQualifyingSession() {
    if (pendingRace == null) throw new IllegalStateException("Confirm race briefing first");
    activeRace = pendingRace;
    pendingRace = null;
    qualifyingResult=null;
    raceEventId=java.util.UUID.randomUUID().toString();
    return prepareRacePhase(RaceScore.Phase.QUALIFYING,activeRace.drivers().stream().map(RaceDriver::id).toList());
  }
  public TrackSession createQualifyingSession() { return prepareQualifyingSession().createSynchronously(); }

  public SessionPreparation prepareSimpleRaceSession() {
    if(qualifyingResult==null || qualifyingResult.abandoned())throw new IllegalStateException("Qualifying not completed");
    return prepareRacePhase(RaceScore.Phase.RACE,qualifyingResult.standings().stream().map(RaceScore.Standing::id).toList());
  }
  public TrackSession createSimpleRaceSession() { return prepareSimpleRaceSession().createSynchronously(); }

  private SessionPreparation prepareRacePhase(RaceScore.Phase phase,List<String> grid) {
    var selection=activeRace;
    var coverage=restoreLapCoverageRequirement();
    boolean infinite=restoreFuelSettings();
    return new SessionPreparation(()->{
      var session=new TrackSession(selection.circuit().definition(),coverage);
      session.configureRace(phase,selection.drivers(),grid,selection.laps(),selection.timeOfDay(),infinite);
      return session;
    },session->{});
  }
  public Screen createSimpleRaceTrackScreen(TrackSession session) { return createSimpleRaceTrackScreen(session,null); }

  public Screen createSimpleRaceTrackScreen(TrackSession session,TrackScenePlan scene) {
    prepareStage1CameraDistance();
    return new TrackScreen(input,transitions,cameraDistance,session,driving,sessionSuspended,
        this::saveCameraDistanceDefault,new NotificationCardState(),null,activeRace.player(),
        CarCatalog.trainingRival(),scene);
  }
  public Screen createSimpleRaceResultScreen(TrackSession session) {
    var result=session.raceResult();
    if(result==null)result=session.abandonRace();
    if(result.phase()==RaceScore.Phase.QUALIFYING)qualifyingResult=result;
    long prize=new RacePrizes().award(result,RaceDriver.PLAYER_ID);
    if(prize>0)savings.credit(raceEventId,prize);
    return new SimpleRaceResultsScreen(input,transitions,result,activeRace.drivers(),prize,savings.balance());
  }

  /** Startup and attract rest screen. */
  public Screen createWelcomeScreen() {
    return new WelcomeScreen(input, transitions);
  }

  /** Workshop; shows the confirmed selection and confirms new ones through this factory. */
  public Screen createWorkshopScreen() {
    return new WorkshopScreen(input, transitions, carCatalog, activeCar, this::saveCarSelection, savings::balance);
  }

  /** Production car catalog (Astra first, then Porsche 911 Carrera). */
  public CarCatalog carCatalog() { return carCatalog; }

  /** Confirmed active car; Astra until a valid persisted/confirmed selection says otherwise. */
  public CarDescriptor selectedCar() { return activeCar; }

  /** Loads the persisted selection at startup; missing/stale values safely use Astra. */
  public CarDescriptor restoreCarSelection() {
    try {
      activeCar = carSelectionStore.loadSelectedCarId()
          .flatMap(carCatalog::find)
          .orElse(carCatalog.defaultCar());
    } catch (RuntimeException unavailableOrCorrupt) {
      activeCar = carCatalog.defaultCar();
    }
    return activeCar;
  }

  /**
   * Persists a Workshop confirmation and only then makes it the in-memory active car. A store
   * failure propagates before the active car changes, so the previous selection stays in force
   * (the Workshop screen shows the failure and keeps exploring the unconfirmed tab).
   */
  public CarDescriptor saveCarSelection(String carId) {
    CarDescriptor car = carCatalog.find(carId)
        .orElseThrow(() -> new IllegalArgumentException("Unknown car id: " + carId));
    carSelectionStore.saveSelectedCarId(car.id());
    activeCar = car;
    return activeCar;
  }

  /**
   * Freezes the entry car for one Stage 1 session (OVE-177). Production calls this from {@link
   * #createTrackScreen} with the confirmed car handed to the screen; tests without a GL screen
   * use it to simulate that same entry moment.
   */
  void noteRaceEntryCar(TrackSession session, String carId) {
    raceEntrySession = session;
    raceEntryCarId = carId;
  }

  /** Stage 1; injects the per-entry session plus the shared camera state and driving step. */
  public Screen createTrackScreen(TrackSession session) { return createTrackScreen(session,null); }

  public Screen createTrackScreen(TrackSession session,TrackScenePlan scene) {
    CarDescriptor car=practiceEntryCar(session);
    prepareTrainingRival(session);
    prepareTrainingFuel(session);
    // Entry selection, rendering, fuel, ghost and ranking share the same frozen identity.
    noteRaceEntryCar(session,car.id());
    preparePracticeGhost(session,new LocalPracticeGhostStore());
    prepareStage1CameraDistance();
    // OVE-171: a new session starts with fresh lap references and no stale message, unless the
    // previous message was frozen by the initials modal — then it resumes on this entry instead
    // of being lost while the record was being saved. The track reference is the persisted best
    // of this session's circuit, captured before any classification update.
    if (trainerMessagePreservedForInitials) {
      trainerMessagePreservedForInitials = false;
    } else {
      trainerNotifications.clear();
    }
    TrainingNotificationCoordinator lapNotifications = new TrainingNotificationCoordinator(
        hallOfFame.bestDurationMillis(session.definition().id()), trainerNotifications::show);
    return new TrackScreen(input, transitions, cameraDistance, session, driving, sessionSuspended,
        this::saveCameraDistanceDefault, trainerNotifications, lapNotifications, car, CarCatalog.trainingRival(),scene);
  }

  void preparePracticeGhost(TrackSession session,PracticeGhost.Store store) {
    session.attachPracticeGhost(new PracticeGhost(session.definition().id(),practiceEntryCar(session).id(),store));
  }

  void prepareTrainingRival(TrackSession session) {
    restoreTrainingRivalSettings();
    session.setTrainingRivalEnabled(trainingRivalEnabled);
  }

  void prepareTrainingFuel(TrackSession session) {
    restoreFuelSettings();
    session.configureFuel(practiceEntryCar(session).fuelSpec(), CarCatalog.trainingRival().fuelSpec(), infiniteFuel);
  }

  private CarDescriptor practiceEntryCar(TrackSession session) {
    if(session==raceEntrySession && raceEntryCarId!=null) {
      var car=carCatalog.find(raceEntryCarId);
      if(car.isPresent()) return car.get();
    }
    return activeCar!=null?activeCar:carCatalog.defaultCar();
  }

  public boolean restoreFuelSettings() {
    try {
      infiniteFuel = fuelSettingsStore.loadInfinite().orElse(false);
    } catch (RuntimeException unavailableOrCorrupt) {
      infiniteFuel = false;
    }
    return infiniteFuel;
  }

  public void saveInfiniteFuel(boolean infinite) {
    fuelSettingsStore.saveInfinite(infinite);
    infiniteFuel = infinite;
  }

  public LapCoverageRequirement restoreLapCoverageRequirement() {
    return lapCoverageStore.load();
  }

  public void saveLapCoverageRequirement(LapCoverageRequirement requirement) {
    lapCoverageStore.save(requirement);
  }

  /** Shared generic trainer-card state (pure animation; owned here so it can survive a screen). */
  public NotificationCardState trainerNotifications() {
    return trainerNotifications;
  }

  /** Resets the shared session camera to the Settings default before a new Stage 1 entry. */
  void prepareStage1CameraDistance() {
    cameraDistance.resetTo(defaultCameraDistance);
  }

  public Screen createVideoSettingsScreen() {
    restoreTrainingRivalSettings();
    VideoDisplaySettings.ApplyResult startupRestore = consumeStartupRestore();
    VideoSettingsScreen screen = new VideoSettingsScreen(input, transitions, videoSettings, startupRestore,
        defaultCameraDistance, this::saveCameraDistanceDefault, this::saveControllerSettings,
        this::saveTrainingRivalEnabled);
    screen.setControllerSettings(controllerSettings);
    screen.setTrainingRivalEnabled(trainingRivalEnabled);
    screen.setFuelSettings(restoreFuelSettings(), this::saveInfiniteFuel);
    screen.setLapCoverageSettings(restoreLapCoverageRequirement(), this::saveLapCoverageRequirement);
    return screen;
  }

  /** Loads the persisted optional rival preference; missing/corrupt values keep it off. */
  public boolean restoreTrainingRivalSettings() {
    try {
      trainingRivalEnabled = trainingRivalSettingsStore.loadEnabled().orElse(false);
    } catch (RuntimeException unavailableOrCorrupt) {
      trainingRivalEnabled = false;
    }
    return trainingRivalEnabled;
  }

  public void saveTrainingRivalEnabled(boolean enabled) {
    trainingRivalSettingsStore.saveEnabled(enabled);
    trainingRivalEnabled = enabled;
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

  /** Loads and applies the saved Joy-Con profile/settings after the input backend is initialized. */
  public ControllerSettings restoreControllerSettings() {
    ControllerSettings settings;
    try {
      settings = controllerSettingsStore.load();
    } catch (RuntimeException unavailableOrCorrupt) {
      settings = ControllerSettings.DEFAULTS;
    }
    controllerSettings = settings;
    input.applyControllerSettings(settings);
    return settings;
  }

  /** Saves the selected Joy-Con side, button bindings, and stick preferences. */
  public void saveControllerSettings(ControllerSettings settings) {
    controllerSettingsStore.save(settings);
    controllerSettings = settings;
    input.applyControllerSettings(settings);
  }

  /**
   * Persists a valid camera selection and makes it the in-memory default. Called both from the
   * Settings screen and from Stage 1 itself on an effective Page Up/Page Down change (OVE-148),
   * which is what keeps Settings and gameplay synchronized. {@code null} is ignored; a store
   * failure propagates before the in-memory default changes (Settings shows its failure feedback;
   * Stage 1 catches it and keeps the session zoom for that visit only).
   */
  public void saveCameraDistanceDefault(CameraDistance distance) {
    if (distance == null) return;
    cameraDistanceSettings.save(distance);
    defaultCameraDistance = distance;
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

  /**
   * Current completed Stage 1 result; only a qualifying completed lap opens initials entry. The
   * persisted car is the one frozen at this session's entry (OVE-177); sessions captured without
   * a Stage 1 screen entry (direct/test harnesses) fall back to the currently confirmed car,
   * matching the historical behaviour of this overload.
   */
  public boolean captureTrainingResult(TrackSession session) {
    if (session == null) return false;
    String entryCarId = session == raceEntrySession && raceEntryCarId != null
        ? raceEntryCarId
        : activeCar != null ? activeCar.id() : null;
    return captureTrainingResult(session, entryCarId);
  }

  /** Explicit-entry overload: attributes the candidate to {@code entryCarId} (OVE-177). */
  public boolean captureTrainingResult(TrackSession session, String entryCarId) {
    if (session == null) return false;
    return hallOfFame.captureBestCompletedLap(session.definition().id(),
        session.lapTimer().completedLaps(), session.lapTimer().bestSeconds(), entryCarId);
  }

  /** Freeze only the player history before the active driving screen is disposed. */
  public Screen createTrainingSummaryScreen(TrackSession session) {
    String carLabel = practiceEntryCar(session).label();
    String circuit = circuitCatalog.circuits().stream()
        .filter(c -> c.trackId().equals(session.definition().id()))
        .map(c -> c.displayName()).findFirst().orElse(session.definition().id());
    return new TrainingSummaryScreen(input, transitions,
        new TrainingSessionSummary(circuit, carLabel, session.completedPlayerLaps()));
  }

  public boolean isEnteringTrainingInitials() {
    return hallOfFame.editingInitials();
  }

  /** Top-ten training records and optional initials editor. */
  public Screen createHallOfFameScreen() {
    // OVE-171: entering the initials modal freezes any visible trainer message (no Stage 1
    // screen updates it there); the next Stage 1 entry resumes it once driving continues.
    if (hallOfFame.editingInitials() && trainerNotifications.isVisible()) {
      trainerMessagePreservedForInitials = true;
    }
    hallOfFame.reloadAfterSave();
    return new HallOfFameScreen(input, transitions, hallOfFame, carCatalog);
  }

  /** Hall of Fame query coordinator shared by the rest screen and Stage 1 exit capture. */
  public HallOfFameQuery hallOfFameQuery() { return hallOfFame; }

  /** Production circuit catalog or the injected test catalog. */
  public CircuitCatalog circuitCatalog() { return circuitCatalog; }

  /** The single session camera-distance state injected into every Stage 1 entry. */
  public CameraDistanceState cameraDistanceState() {
    return cameraDistance;
  }
}
