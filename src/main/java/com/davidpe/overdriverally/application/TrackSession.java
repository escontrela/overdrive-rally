package com.davidpe.overdriverally.application;

import com.davidpe.overdriverally.application.race.PracticeGhost;
import com.davidpe.overdriverally.application.race.RaceDriver;
import com.davidpe.overdriverally.domain.race.RaceScore;
import com.davidpe.overdriverally.domain.track.CircuitScenery;
import com.davidpe.overdriverally.domain.track.PitStall;
import com.davidpe.overdriverally.domain.ambient.AmbientBirdFlock;
import com.davidpe.overdriverally.domain.ambient.BirdConfig;
import com.davidpe.overdriverally.domain.ambient.BirdSnapshot;
import com.davidpe.overdriverally.domain.collision.CollisionSolver;
import com.davidpe.overdriverally.domain.collision.TrackObstacle;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.player.DrivingCommand;
import com.davidpe.overdriverally.domain.player.DrivingCommandSource;
import com.davidpe.overdriverally.domain.player.FuelTank;
import com.davidpe.overdriverally.domain.player.DrivingTuning;
import com.davidpe.overdriverally.domain.player.EngineTransmission;
import com.davidpe.overdriverally.domain.player.Heading;
import com.davidpe.overdriverally.domain.player.SurfaceSampler;
import com.davidpe.overdriverally.domain.player.Slipstream;
import com.davidpe.overdriverally.domain.race.CheckpointLapTracker;
import com.davidpe.overdriverally.domain.race.LapCoverageRequirement;
import com.davidpe.overdriverally.domain.race.CompletedLap;
import com.davidpe.overdriverally.domain.race.DuelScore;
import com.davidpe.overdriverally.domain.race.TimeOfDay;
import com.davidpe.overdriverally.domain.race.DuelReport;
import com.davidpe.overdriverally.domain.race.DuelGap;
import com.davidpe.overdriverally.domain.track.DuelConeLayout;
import com.davidpe.overdriverally.domain.track.ConePlacement;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import com.davidpe.overdriverally.domain.track.StartGridLayout;
import com.davidpe.overdriverally.domain.race.LapTimer;
import com.davidpe.overdriverally.domain.race.LapProgress;
import com.davidpe.overdriverally.domain.race.SectorTiming;
import com.davidpe.overdriverally.domain.race.StartLightSignal;
import com.davidpe.overdriverally.domain.race.TrainingStartLights;
import com.davidpe.overdriverally.domain.track.ConeBody;
import com.davidpe.overdriverally.domain.track.ConeSnapshot;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.PracticeTrackPitStalls;
import com.davidpe.overdriverally.domain.track.TrackSurface;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.Objects;
import java.util.SplittableRandom;
import java.util.random.RandomGenerator;

/**
 * Application-layer Stage 1 driving controller. Owns the authoritative {@link Astra} and a {@link
 * SurfaceSampler}; coordinates the fixed-step simulation and the shared interpolated visual
 * snapshot. It never renders and never reads a device: it consumes domain {@link DrivingActions}.
 *
 * <p><b>Fixed step.</b> Accumulator in {@code double}; step {@code h = 1/120}s. A frame delta larger
 * than {@link DrivingTuning#MAX_FRAME_DELTA_SECONDS} (0.10 s) is clamped, discarding the excess
 * completely — it is never recovered in later frames. At most {@link DrivingTuning#MAX_STEPS_PER_FRAME}
 * steps run per frame; the remainder ({@code < h}) is kept as the interpolation fraction. Zero,
 * negative and non-finite deltas do not advance. {@link #reset()} (and {@link #pause()}) empty the
 * accumulator and re-sync the interpolation state.
 *
 * <p><b>Interpolation.</b> Previous/current states are kept; {@link #visualSnapshot()} lerps
 * position, velocity and wheel angles and interpolates the heading along the short arc, so a
 * 359&deg;&rarr;0&deg; wrap never jumps the long way. Interpolation is a read-only view and never
 * mutates the physics state.
 */
public final class TrackSession {
  private PracticeGhost practiceGhost;
  private final TrainingStartLights startLights = new TrainingStartLights();

  /** Exact fixed step in double ({@code 1/120}s); the accumulator runs in double precision. */
  private static final double STEP_SECONDS = 1.0 / 120.0;
  public static final String TRAINING_RIVAL_ID = "training-rival";
  public static final String SECONDARY_ID = "secondary";
  private long nextCommandTick;

  private final TrackDefinition definition;
  private final RandomGenerator trainingRivalRandom;
  private CheckpointLapTracker laps;
  private DuelScore duel;
  private String duelRivalId = TRAINING_RIVAL_ID;
  private RaceScore race;
  private List<String> raceGrid = List.of();
  private List<RaceDriver> raceDrivers = List.of();
  private final List<RivalParticipant> raceRivals = new ArrayList<>();
  private List<PitStall> raceStalls = List.of();

  /** Real participants use identical handles, timing and pit state in every mode. */
  private static final class RivalParticipant {
    final String id;
    final SecondaryVehicle vehicle;
    final TrainingRivalStint pilot;
    final PitServiceSession pit;
    CheckpointLapTracker timing;
    RivalParticipant(String id, SecondaryVehicle vehicle, TrainingRivalStint pilot,
        PitServiceSession pit, CheckpointLapTracker timing) {
      this.id = id; this.vehicle = vehicle; this.pilot = pilot; this.pit = pit; this.timing = timing;
    }
  }

  private List<RivalParticipant> activeRivals() {
    if (race != null) return raceRivals;
    return rivalStint == null || secondaryVehicle == null ? List.of()
        : List.of(new RivalParticipant(duel != null ? duelRivalId : TRAINING_RIVAL_ID, secondaryVehicle, rivalStint, rivalPitService, rivalLaps));
  }

  private TimeOfDay timeOfDay = TimeOfDay.DAY;
  private DuelGap duelGap;
  private DuelReport duelReport;
  private StartGridLayout.Frame playerGrid;
  private Astra astra;
  private SurfaceSampler sampler;
  private final Slipstream playerSlipstream = new Slipstream();
  private SecondaryVehicle secondaryVehicle;
  private TrainingRivalStint rivalStint;
  private FuelTank.Spec rivalFuelSpec = FuelTank.TRAINING;
  private boolean infiniteFuel;
  private PitServiceSession playerPitService;
  private PitServiceSession rivalPitService;
  private CheckpointLapTracker rivalLaps;
  private long trainingRivalContactCount;
  private long trainingRivalImpulseCount;
  private long carPairImpulseCount;
  private long trainingRivalConeContactCount;
  private long trainingRivalConeImpulseCount;
  private long trainingRivalStaticContactCount;
  private float trainingRivalConeCarVelocityChange;
  private final List<TrackObstacle> obstacles;
  private TrackContactResolver contacts;
  private List<ConeBody> cones;
  private ConeSnapshot[] previousConeSnapshots;
  private ConeSnapshot[] currentConeSnapshots;
  private final ConeSnapshot[] visualConeSnapshots;
  private final List<ConeSnapshot> visualConeSnapshotView;
  /** OVE-110: presentation-only ambient flights; never read by physics, timing or the HUD. */
  private final AmbientBirdFlock birds;

  private double accumulator;
  private float alpha;
  private Astra.Snapshot previousState;
  private Astra.Snapshot currentState;
  private EngineTransmission.Snapshot previousEngineState;
  private EngineTransmission.Snapshot currentEngineState;

  /** Builds a session at the {@link TrackDefinition} spawn on its authoritative surface. */
  public TrackSession(TrackDefinition definition) {
    this(definition, BirdConfig.defaults(), new SplittableRandom());
  }

  /** Builds a fresh session with the selected lap-coverage policy. */
  public TrackSession(TrackDefinition definition, LapCoverageRequirement coverageRequirement) {
    this(definition, BirdConfig.defaults(), new SplittableRandom(), coverageRequirement);
  }

  /** Builds a session with an explicit ambient-bird policy; gameplay is identical. */
  public TrackSession(TrackDefinition definition, BirdConfig birdConfig) {
    this(definition, birdConfig, new SplittableRandom());
  }

  /** Builds a session with an independent injectable RNG for deterministic rival stint tests. */
  public TrackSession(TrackDefinition definition, BirdConfig birdConfig,
      RandomGenerator trainingRivalRandom) {
    this(definition, birdConfig, trainingRivalRandom, LapCoverageRequirement.TRAINING_DEFAULT);
  }

  public TrackSession(TrackDefinition definition, BirdConfig birdConfig,
      RandomGenerator trainingRivalRandom, LapCoverageRequirement coverageRequirement) {
    Objects.requireNonNull(definition, "definition");
    Objects.requireNonNull(birdConfig, "birdConfig");
    this.trainingRivalRandom = Objects.requireNonNull(trainingRivalRandom, "trainingRivalRandom");
    this.definition = definition;
    var pitStalls = PracticeTrackPitStalls.create(definition.track(), definition.pitLane());
    if (!pitStalls.isEmpty()) {
      this.rivalPitService = new PitServiceSession(pitStalls.get(0));
      this.playerPitService = new PitServiceSession(pitStalls.get(1));
    }
    this.laps = new CheckpointLapTracker(definition, coverageRequirement);
    this.obstacles = List.copyOf(definition.obstacles());
    this.astra = new Astra(definition.spawn().position().x(), definition.spawn().position().y());
    this.astra.setHeadingDegrees(definition.spawn().orientationDegrees());
    this.sampler = new SurfaceSampler(new TrackSurface(definition.track(),
        definition.runoff().sand(), definition.pitLane()));
    this.sampler.update(astra.x(), astra.y(), astra.headingDegrees(), 0f);
    this.cones = createCones(definition);
    this.contacts = new TrackContactResolver(obstacles, cones);
    this.previousConeSnapshots = new ConeSnapshot[cones.size()];
    this.currentConeSnapshots = new ConeSnapshot[cones.size()];
    this.visualConeSnapshots = new ConeSnapshot[cones.size()];
    for (int index = 0; index < cones.size(); index++) {
      previousConeSnapshots[index] = new ConeSnapshot();
      currentConeSnapshots[index] = new ConeSnapshot();
      visualConeSnapshots[index] = new ConeSnapshot();
      previousConeSnapshots[index].capture(cones.get(index));
      currentConeSnapshots[index].capture(cones.get(index));
    }
    this.visualConeSnapshotView = Arrays.asList(visualConeSnapshots);
    this.birds = new AmbientBirdFlock(birdConfig);
    this.previousState = astra.snapshot();
    this.currentState = astra.snapshot();
    this.previousEngineState = astra.engineSnapshot();
    this.currentEngineState = astra.engineSnapshot();
  }

  /** Test/integration seam with explicit {@code astra} and {@code sampler}. */
  public TrackSession(Astra astra, SurfaceSampler sampler) {
    this(astra, sampler, BirdConfig.defaults(), new SplittableRandom());
  }

  /** Test/integration seam with explicit {@code astra}, {@code sampler} and bird policy. */
  public TrackSession(Astra astra, SurfaceSampler sampler, BirdConfig birdConfig) {
    this(astra, sampler, birdConfig, new SplittableRandom());
  }

  /** Test/integration seam with explicit player, surface, ambient policy and rival RNG. */
  public TrackSession(Astra astra, SurfaceSampler sampler, BirdConfig birdConfig,
      RandomGenerator trainingRivalRandom) {
    Objects.requireNonNull(birdConfig, "birdConfig");
    this.trainingRivalRandom = Objects.requireNonNull(trainingRivalRandom, "trainingRivalRandom");
    this.definition = TrackDefinition.FIRST_CIRCUIT;
    var pitStalls = PracticeTrackPitStalls.create(definition.track(), definition.pitLane());
    if (!pitStalls.isEmpty()) {
      this.rivalPitService = new PitServiceSession(pitStalls.get(0));
      this.playerPitService = new PitServiceSession(pitStalls.get(1));
    }
    this.laps = new CheckpointLapTracker(definition);
    this.obstacles = List.copyOf(definition.obstacles());
    this.astra = Objects.requireNonNull(astra, "astra");
    this.sampler = Objects.requireNonNull(sampler, "sampler");
    this.sampler.update(astra.x(), astra.y(), astra.headingDegrees(), 0f);
    this.cones = createCones(definition);
    this.contacts = new TrackContactResolver(obstacles, cones);
    this.previousConeSnapshots = new ConeSnapshot[cones.size()];
    this.currentConeSnapshots = new ConeSnapshot[cones.size()];
    this.visualConeSnapshots = new ConeSnapshot[cones.size()];
    for (int index = 0; index < cones.size(); index++) {
      previousConeSnapshots[index] = new ConeSnapshot();
      currentConeSnapshots[index] = new ConeSnapshot();
      visualConeSnapshots[index] = new ConeSnapshot();
      previousConeSnapshots[index].capture(cones.get(index));
      currentConeSnapshots[index].capture(cones.get(index));
    }
    this.visualConeSnapshotView = Arrays.asList(visualConeSnapshots);
    this.birds = new AmbientBirdFlock(birdConfig);
    this.previousState = astra.snapshot();
    this.currentState = astra.snapshot();
    this.previousEngineState = astra.engineSnapshot();
    this.currentEngineState = astra.engineSnapshot();
  }

  public LapCoverageRequirement lapCoverageRequirement() { return laps.coverageRequirement(); }

  public LapTimer lapTimer() { return laps.timer(); }

  /** Open-ended player Training; no HUD state or rival lap count participates. */
  public LapProgress playerLapProgress() {
    if (race != null) return LapProgress.race(Math.min(laps.timer().completedLaps(), race.target()), race.target());
    return duel == null ? LapProgress.training(laps.timer().completedLaps())
        : LapProgress.race(Math.min(laps.timer().completedLaps(), duel.target()), duel.target());
  }

  /** Completed player laps only; rival timing uses its own tracker. */
  public List<CompletedLap> completedPlayerLaps() {
    return laps.completedLaps();
  }

  /** Installs the practice-only presentation for this entry's confirmed car and circuit. */
  public void attachPracticeGhost(PracticeGhost ghost) {
    if (practiceGhost == null) practiceGhost = Objects.requireNonNull(ghost, "ghost");
  }

  public void togglePracticeGhost() {
    if (practiceGhost != null) practiceGhost.toggleVisibility();
  }

  public PracticeGhost.Pose practiceGhostPose() {
    return practiceGhost == null ? null : practiceGhost.visiblePose(laps.timer());
  }

  public boolean practiceGhostVisible() {
    return practiceGhost != null && practiceGhost.isVisible();
  }

  /** Configures fresh session tanks independently, with the shared infinite-fuel preference. */
  public void configureFuel(FuelTank.Spec player, FuelTank.Spec rival, boolean infinite) {
    Objects.requireNonNull(player);
    rivalFuelSpec = Objects.requireNonNull(rival);
    infiniteFuel = infinite;
    astra.configureFuel(player, infinite);
    if (secondaryVehicle != null) secondaryVehicle.configureFuel(rivalFuelSpec, infinite);
  }

  public FuelTank.Snapshot playerFuel() { return astra.fuelSnapshot(); }

  /** HUD reads only the player's aerodynamic state; rival telemetry is internal. */
  public Slipstream.Snapshot playerSlipstream() { return playerSlipstream.snapshot(); }
  public Slipstream.Snapshot trainingRivalSlipstream() {
    return secondaryVehicle == null ? Slipstream.Snapshot.NONE : secondaryVehicle.slipstream.snapshot();
  }

  /** Internal telemetry only; never supplied to the driver's HUD. */
  public FuelTank.Snapshot trainingRivalFuel() {
    return secondaryVehicle == null || rivalStint == null ? null : secondaryVehicle.fuelSnapshot();
  }

  /** Configures the fresh session before it is rendered or stepped. */
  public void configureDuel(int targetLaps) {
    configureDuel(targetLaps, TimeOfDay.DAY);
  }

  public void configureDuel(int targetLaps, TimeOfDay timeOfDay) {
    configureDuel(targetLaps, timeOfDay, TRAINING_RIVAL_ID);
  }

  public void configureDuel(int targetLaps, TimeOfDay timeOfDay, RaceDriver rival) {
    Objects.requireNonNull(rival);
    if (rival.player()) throw new IllegalArgumentException("Duel rival cannot be the player");
    configureDuel(targetLaps, timeOfDay, rival.id());
  }

  private void configureDuel(int targetLaps, TimeOfDay timeOfDay, String rivalId) {
    if (duel != null || secondaryVehicle != null || laps.elapsedSessionSeconds() != 0) {
      throw new IllegalStateException("Duel requires a fresh session");
    }
    var grid = definition.startGrid().orElseThrow(() -> new IllegalArgumentException("Circuit needs a start grid"));
    if (grid.slots().size() < 2) throw new IllegalArgumentException("Two grid positions required");
    configureTimeOfDay(timeOfDay);
    duel = new DuelScore(targetLaps);
    duelRivalId = rivalId;
    cones = createCones(DuelConeLayout.placements(definition));
    contacts = new TrackContactResolver(obstacles, cones);
    playerGrid = grid.slots().get(0).frame();
    placeOnGrid(astra, playerGrid);
    sampler.update(astra.x(), astra.y(), astra.headingDegrees(), 0f);
    synchroniseInterpolation();
    setTrainingRivalEnabled(true);
    resetDuelGap();
  }

  /** Configure a fresh qualifying or race phase with the same physics as Training. Grid IDs
   * are ordered lane assignments, not driver identity or independently simulated clocks. */
  public void configureRace(RaceScore.Phase phase, List<RaceDriver> drivers, List<String> gridOrder,
      int targetLaps, TimeOfDay day, boolean infinite) {
    if (duel != null || race != null || secondaryVehicle != null || laps.elapsedSessionSeconds() != 0)
      throw new IllegalStateException("Race requires a fresh session");
    var grid = definition.startGrid().orElseThrow(() -> new IllegalArgumentException("No start grid"));
    raceDrivers = List.copyOf(drivers);
    raceGrid = List.copyOf(gridOrder);
    if (drivers.size() != gridOrder.size() || grid.slots().size() < drivers.size() ||
        drivers.stream().map(RaceDriver::id).distinct().count() != drivers.size() ||
        drivers.stream().filter(RaceDriver::player).count() != 1 ||
        !gridOrder.containsAll(drivers.stream().map(RaceDriver::id).toList()))
      throw new IllegalArgumentException("Invalid grid");
    configureTimeOfDay(day);
    race = new RaceScore(phase, raceGrid, targetLaps, RaceDriver.PLAYER_ID);
    raceStalls = PracticeTrackPitStalls.createRace(definition.track(), definition.pitLane(), drivers.size());
    var player = drivers.stream().filter(RaceDriver::player).findFirst().orElseThrow();
    configureFuel(player.car().fuelSpec(), FuelTank.TRAINING, infinite);
    playerPitService = new PitServiceSession(raceStalls.get(0));
    cones = createCones(DuelConeLayout.placements(definition));
    contacts = new TrackContactResolver(obstacles, cones);
    playerGrid = grid.slots().get(gridOrder.indexOf(player.id())).frame();
    placeOnGrid(astra, playerGrid);
    sampler.update(astra.x(), astra.y(), astra.headingDegrees(), 0f);
    int stallIndex = 1;
    for (var driver : drivers) {
      if (driver.player()) continue;
      var slot = grid.slots().get(gridOrder.indexOf(driver.id())).frame();
      var vehicle = new SecondaryVehicle(sampler.trackSurface(), slot.centre().x(), slot.centre().y(), gridHeading(slot));
      vehicle.configureFuel(driver.car().fuelSpec(), infinite);
      var pit = new PitServiceSession(raceStalls.get(stallIndex++));
      var pilot = new TrainingRivalStint(definition.track(), definition.pitLane(), pit.stall(), trainingRivalRandom, false);
      raceRivals.add(new RivalParticipant(driver.id(), vehicle, pilot, pit,
          new CheckpointLapTracker(definition, laps.coverageRequirement())));
    }
    synchroniseInterpolation();
  }
  public boolean isRace() { return race != null; }

  /** Qualifying and race belong to the same event; future championships use COMPETITION too. */
  public CircuitScenery.Mode sceneryMode() {
    return isRace() ? CircuitScenery.Mode.COMPETITION
        : isDuel() ? CircuitScenery.Mode.ONE_TO_ONE : CircuitScenery.Mode.FREE_TRAINING;
  }
  public boolean raceStarting() { return race != null && race.starting(); }
  public int raceCountdownNumber() { return race == null ? 0 : race.countdownNumber(); }
  public RaceScore.Phase racePhase() { return race == null ? null : race.phase(); }
  public RaceScore.Result raceResult() { return race == null ? null : race.result(); }
  public RaceScore.Result abandonRace() { return race == null ? null : race.abandon(); }
  public List<RaceScore.Standing> raceStandings() { return race == null ? List.of() : race.standings(); }
  public int playerRacePosition() {
    return raceStandings().stream().filter(r -> RaceDriver.PLAYER_ID.equals(r.id()))
        .mapToInt(RaceScore.Standing::position).findFirst().orElse(0);
  }
  public List<RaceDriver> raceDrivers() { return raceDrivers; }
  public List<PitStall> raceStalls() { return raceStalls; }
  public record RivalView(String id, Astra.Snapshot pose) {}
  public List<RivalView> raceRivalViews() {
    return raceRivals.stream().map(r -> new RivalView(r.id, r.vehicle.snapshot())).toList();
  }
  /** Read-only presentation snapshot of every active physical opponent, including Training.
   * Wheel masks are already sampled by the common physics; effects never sample or move cars. */
  public record RivalEffectView(String id, Astra.Snapshot pose, int grassMask, int sandMask) {}
  public List<RivalEffectView> rivalEffectViews() {
    return activeRivals().stream().map(r -> new RivalEffectView(r.id,r.vehicle.snapshot(),
        r.vehicle.sampler.grassMask(),r.vehicle.sampler.sandMask())).toList();
  }
  private RaceScore.Observation raceObservation(String id, CheckpointLapTracker tracker, Astra car) {
    var timer = tracker.timer();
    float progress = sampler.trackSurface().canonicalProgressAt(car.x(), car.y());
    if (!timer.running()) progress -= definition.track().centerlineLength();
    return new RaceScore.Observation(id, timer.completedLaps(), tracker.lastCompletionAt(), progress,
        timer.bestSeconds(), tracker.completedLaps());
  }
  private void updateRaceScore() {
    if (race == null) return;
    var observations = new ArrayList<RaceScore.Observation>();
    observations.add(raceObservation(RaceDriver.PLAYER_ID, laps, astra));
    for (var rival : raceRivals) observations.add(raceObservation(rival.id, rival.timing, rival.vehicle.astra));
    race.observe(observations, STEP_SECONDS);
  }

  /** A shared presentation option for any fresh driving session, not a race-rule dependency. */
  public void configureTimeOfDay(TimeOfDay value) {
    if (laps.elapsedSessionSeconds() != 0 || (duel != null && !duel.starting()))
      throw new IllegalStateException("Select time of day before the session starts");
    timeOfDay = Objects.requireNonNull(value);
  }

  public TimeOfDay timeOfDay() { return timeOfDay; }

  private static float gridHeading(StartGridLayout.Frame frame) {
    return (float) Math.toDegrees(Math.atan2(frame.forward().x(), frame.forward().y()));
  }

  private static void placeOnGrid(Astra car, StartGridLayout.Frame frame) {
    car.setPosition(frame.centre().x(), frame.centre().y());
    car.setHeadingDegrees(gridHeading(frame));
  }

  public boolean isDuel() { return duel != null; }
  public boolean duelStarting() { return duel != null && duel.starting(); }
  public int duelCountdownNumber() { return duel == null ? 0 : duel.countdownNumber(); }

  /** One shared presentation number for competitive countdown text and audio. */
  public int competitiveCountdownNumber() { return isRace() ? raceCountdownNumber() : duelCountdownNumber(); }
  /** Elapsed competitive driving time; exactly zero while the grid is held. */
  public double competitiveElapsedSeconds() {
    return race != null ? race.elapsedSeconds() : duel != null ? laps.elapsedSessionSeconds() : 0;
  }

  private void resetDuelGap() {
    var other = secondaryVehicle.snapshot();
    duelGap = new DuelGap(definition, new TrackPoint(astra.x(), astra.y()),
        new TrackPoint(other.x(), other.y()));
  }
  public double duelGapSeconds() {
    if (duel != null && Double.isFinite(duel.rivalFinishSeconds()))
      return Math.max(0, laps.elapsedSessionSeconds() - duel.rivalFinishSeconds());
    return duelGap == null ? Double.NaN : duelGap.seconds();
  }
  public double duelElapsedSeconds() { return laps.elapsedSessionSeconds(); }
  public DuelScore.Result duelResult() { return duel == null ? null : duel.result(); }
  public DuelScore.Result finishOrAbandonDuel() {
    if (duel == null) throw new IllegalStateException("Not a duel");
    duel.abandon(laps, rivalLaps);
    freezeDuelReport();
    return duel.result();
  }

  /** The report is frozen on the same tick as the finish (or on ESC), never reconstructed by UI. */
  public DuelReport duelReport() { return duelReport; }
  private void freezeDuelReport() {
    if (duelReport == null && duelResult() != null) {
      var result = duelResult();
      duelReport = new DuelReport(result, laps.completedLaps().stream().limit(result.playerLaps()).toList(),
          rivalLaps.completedLaps().stream().limit(result.rivalLaps()).toList());
    }
  }

  /** Enables or disables the optional Practice Track training rival. */
  public void setTrainingRivalEnabled(boolean enabled) {
    if (race != null || (duel != null && !enabled)) return;
    if (enabled && rivalStint == null) {
      var track = definition.track();
      if (rivalPitService == null) throw new IllegalStateException("training rival requires pit stalls");
      rivalPitService.reset();
      rivalStint = new TrainingRivalStint(track, definition.pitLane(),
          rivalPitService.stall(), trainingRivalRandom, duel == null);
      var point = rivalStint.initialPosition();
      var tangent = track.tangentAt(39_960f);
      float heading = (float) Math.toDegrees(Math.atan2(tangent.x(), tangent.y()));
      if (duel != null) {
        var slot = definition.startGrid().orElseThrow().slots().get(1).frame();
        point = slot.centre();
        heading = gridHeading(slot);
      }
      secondaryVehicle = addSecondaryVehicle(point.x(), point.y(), heading);
      rivalLaps = new CheckpointLapTracker(definition, laps.coverageRequirement());
    } else if (!enabled && rivalStint != null) {
      playerSlipstream.reset();
      secondaryVehicle = null;
      rivalStint = null;
      rivalLaps = null;
      trainingRivalContactCount = 0;
      trainingRivalImpulseCount = 0;
      trainingRivalConeContactCount = 0;
      trainingRivalConeImpulseCount = 0;
      trainingRivalStaticContactCount = 0;
      trainingRivalConeCarVelocityChange = 0f;
    }
  }

  public boolean trainingRivalEnabled() { return rivalStint != null; }
  /** Current Training stint phase, or {@code null} while the optional rival is disabled. */
  public String trainingRivalStintState() {
    return rivalStint == null ? null : rivalStint.state().name();
  }
  public int trainingRivalStintLapsCompleted() {
    return rivalStint == null ? 0 : rivalStint.completedLaps(rivalLaps.timer().completedLaps());
  }
  public int trainingRivalStintLapsTarget() { return rivalStint == null ? 0 : rivalStint.targetLaps(); }
  public float trainingRivalBoxWaitSeconds() {
    return rivalStint == null || rivalPitService == null ? 0f : rivalPitService.state() == PitServiceSession.State.SERVICE
        ? Math.max(0f, PitServiceSession.SERVICE_SECONDS - rivalPitService.serviceElapsedSeconds()) : 0f;
  }
  public PitServiceSession.State playerPitServiceState() { return playerPitService == null ? null : playerPitService.state(); }
  public PitServiceSession.State trainingRivalPitServiceState() { return rivalPitService == null ? null : rivalPitService.state(); }
  public float trainingRivalPitServiceDistance() {
    if (rivalPitService == null || secondaryVehicle == null) return Float.NaN;
    var car = secondaryVehicle.snapshot();
    return rivalPitService.distanceToStall(car.x(), car.y());
  }
  public boolean trainingRivalParkedInMarkedStall() {
    if (rivalPitService == null || secondaryVehicle == null) return false;
    var car = secondaryVehicle.snapshot();
    return car.speed() <= 2f && rivalPitService.isParkedInBay(
        car.x(), car.y(), car.headingDegrees());
  }
  public PitServiceRenderState[] pitServiceRenderStates() {
    var states = new ArrayList<PitServiceRenderState>();
    if (playerPitService != null && playerPitService.blocksDeparture())
      states.add(snapshot(playerPitService, astra.snapshot(), PitServiceRenderState.Owner.PLAYER, RaceDriver.PLAYER_ID));
    for (var rival : activeRivals()) if (rival.pit.blocksDeparture())
      states.add(snapshot(rival.pit, rival.vehicle.snapshot(), PitServiceRenderState.Owner.RIVAL, rival.id));
    return states.toArray(PitServiceRenderState[]::new);
  }
  private static PitServiceRenderState snapshot(PitServiceSession service, Astra.Snapshot car,
      PitServiceRenderState.Owner owner, String driverId) {
    var stall = service.stall();
    return new PitServiceRenderState(service.state(), car.x(), car.y(), car.headingDegrees(),
        stall.position().x(), stall.position().y(), stall.headingDegrees(), stall.apronSideSign(),
        service.phaseProgress(), owner, driverId);
  }
  public record PitServiceRenderState(PitServiceSession.State state,
      float x, float y, float headingDegrees, float stallX, float stallY,
      float stallHeadingDegrees, float apronSideSign, float phaseProgress, Owner owner, String driverId) {
    public PitServiceRenderState(PitServiceSession.State state,float x,float y,float headingDegrees,
        float stallX,float stallY,float stallHeadingDegrees,float apronSideSign,float phaseProgress,Owner owner) {
      this(state,x,y,headingDegrees,stallX,stallY,stallHeadingDegrees,apronSideSign,phaseProgress,owner,
          owner == Owner.PLAYER ? RaceDriver.PLAYER_ID : TRAINING_RIVAL_ID);
    }
    public enum Owner { PLAYER, RIVAL }
  }
  /** Last read-only rival traffic choice, exposed for deterministic session diagnostics. */
  public String trainingRivalTrafficMode() {
    return rivalStint == null ? null : rivalStint.trafficMode();
  }
  TrainingRivalPilot.Observation trainingRivalPilotObservation() {
    return rivalStint == null ? null : rivalStint.pilotObservation();
  }
  public Astra.Snapshot trainingRivalSnapshot() {
    return secondaryVehicle == null ? null : secondaryVehicle.snapshot();
  }
  /** Number of continuous dynamic contacts during the current rival session. */
  /** Diagnostics only; recovery is never a separate HUD indicator. */
  public String trainingRivalRecoveryState() {
    return rivalStint == null ? null : rivalStint.recoveryPhase().name();
  }

  public long trainingRivalContactCount() { return trainingRivalContactCount; }
  public long trainingRivalImpulseCount() { return trainingRivalImpulseCount; }
  /** Physical car-pair impulses, independent of which participant is the player. */
  long carPairImpulseCount() { return carPairImpulseCount; }
  public long trainingRivalConeContactCount() { return trainingRivalConeContactCount; }
  public long trainingRivalConeImpulseCount() { return trainingRivalConeImpulseCount; }
  public long trainingRivalStaticContactCount() { return trainingRivalStaticContactCount; }
  public float trainingRivalConeCarVelocityChange() { return trainingRivalConeCarVelocityChange; }
  public TrainingRivalLapTelemetry trainingRivalLapTelemetry() {
    if (rivalLaps == null) return null;
    LapTimer timer = rivalLaps.timer();
    return new TrainingRivalLapTelemetry(timer.completedLaps(), timer.currentSeconds(),
        timer.lastSeconds(), timer.bestSeconds(), timer.running(), timer.lastLapInvalid());
  }

  /** Immutable view of rival lap progress, independent of the player's timer. */
  public record TrainingRivalLapTelemetry(int completedLaps, double currentSeconds,
      double lastSeconds, double bestSeconds, boolean running, boolean lastLapInvalid) {}

  /** Session-only S1/S2/S3 timing; the HUD reads it, the domain tracker owns it. */
  public SectorTiming sectorTiming() { return laps.sectorTiming(); }

  /** The single active track configuration this session was created from. */
  public TrackDefinition definition() { return definition; }

  public StartLightSignal startLightSignal() {
    if (race != null) return race.startLightSignal();
    if (duel == null) return startLights.signal();
    return duel.startLightSignal();
  }

  /** Authoritative mutable cone states for tests and diagnostics; never for rendering. */
  public List<ConeBody> cones() { return cones; }

  /**
   * The interpolated cone views read by the renderer. Objects are reused; the returned list is a
   * stable view and no allocation happens per frame.
   */
  public List<ConeSnapshot> coneRenderStates() {
    for (int index = 0; index < visualConeSnapshots.length; index++) {
      visualConeSnapshots[index].interpolate(previousConeSnapshots[index],
          currentConeSnapshots[index], alpha);
    }
    return visualConeSnapshotView;
  }

  /**
   * The single reusable ambient-bird view read by the renderer. It is presentation-only and never
   * feeds physics, lap timing, checkpoints, HUD, minimap, audio or the camera.
   */
  public BirdSnapshot birdRenderState() {
    return birds.snapshot();
  }

  /** Deterministic ambient flock for diagnostics and evidence; never drives gameplay. */
  public AmbientBirdFlock ambientBirds() {
    return birds;
  }

  /** The authoritative physics state (read-only access for tests and integration). */
  public Astra astra() {
    return astra;
  }

  /** Adds the optional second vehicle at its own spawn. No rendering, contacts or lap timing. */
  public SecondaryVehicle addSecondaryVehicle(float x, float y, float headingDegrees) {
    if (secondaryVehicle != null) {
      throw new IllegalStateException("session already has a secondary vehicle");
    }
    secondaryVehicle = new SecondaryVehicle(sampler.trackSurface(), x, y, headingDegrees);
    secondaryVehicle.configureFuel(rivalFuelSpec, infiniteFuel);
    return secondaryVehicle;
  }

  /** Fixed-step surface evidence independent of the renderer's interpolated view. */
  SurfaceState playerSurfaceState() { return surfaceState(sampler); }

  public record SurfaceState(float lateralGrip, float coastResistance, float engineSpeedLimit,
      int grassMask, int sandMask) {}

  /**
   * Handle for a second car on the session's clock. External callers supply held driving intent
   * and can read immutable telemetry; only the session can advance it. Call on the session thread.
   */
  public static final class SecondaryVehicle {
    private final TrackSurface surface;
    private final float spawnX;
    private final float spawnY;
    private final float spawnHeading;
    private Astra astra;
    private SurfaceSampler sampler;
    private final Slipstream slipstream = new Slipstream();
    private DrivingActions actions;
    private FuelTank.Spec fuelSpec = FuelTank.TRAINING;
    private boolean infiniteFuel;

    private SecondaryVehicle(TrackSurface surface, float x, float y, float headingDegrees) {
      this.surface = surface;
      this.spawnX = x;
      this.spawnY = y;
      this.spawnHeading = headingDegrees;
      reset();
    }

    public void setActions(DrivingActions actions) {
      this.actions = Objects.requireNonNull(actions, "actions");
    }

    public Astra.Snapshot snapshot() { return astra.snapshot(); }

    public EngineTransmission.Snapshot engineSnapshot() { return astra.engineSnapshot(); }

    public FuelTank.Snapshot fuelSnapshot() { return astra.fuelSnapshot(); }
    private void configureFuel(FuelTank.Spec spec, boolean infinite) {
      fuelSpec = Objects.requireNonNull(spec);
      infiniteFuel = infinite;
      astra.configureFuel(spec, infinite);
    }

    public SurfaceState surfaceState() { return TrackSession.surfaceState(sampler); }

    /** Restores only this car and discards its held actions and sampled surface history. */
    public void reset() {
      slipstream.reset();
      astra = new Astra(spawnX, spawnY);
      astra.configureFuel(fuelSpec, infiniteFuel);
      astra.setHeadingDegrees(spawnHeading);
      sampler = new SurfaceSampler(surface);
      sampler.update(astra.x(), astra.y(), astra.headingDegrees(), 0f);
      actions = DrivingActions.neutral();
    }

    private void pause() {
      astra.cancelTransientReverseRequests();
      astra.clearBrakingLights();
      actions = DrivingActions.neutral();
    }

    private void advance(DrivingActions command, float dt) {
      advanceVehicle(astra, sampler, command, dt, slipstream.charge());
    }
  }

  /** Last fixed-step wheel grass mask; bit 0 is front-left, bit 3 rear-right. */
  public int grassMask() {
    return sampler.grassMask();
  }

  /** Last fixed-step asphalt wheel fraction, used by diagnostics and surface effects. */
  public float asphaltFraction() {
    return sampler.asphaltFraction();
  }

  /** Last fixed-step sand wheel mask (OVE-132); grass effects subtract it from the off-asphalt mask. */
  public int sandMask() {
    return sampler.sandMask();
  }

  /** Last fixed-step sand wheel fraction, used by diagnostics and surface effects. */
  public float sandFraction() {
    return sampler.sandFraction();
  }

  /** The shared interpolated visual snapshot for the car and the camera. */
  public Astra.Snapshot visualSnapshot() {
    float x = lerp(previousState.x(), currentState.x(), alpha);
    float y = lerp(previousState.y(), currentState.y(), alpha);
    float vx = lerp(previousState.velocityX(), currentState.velocityX(), alpha);
    float vy = lerp(previousState.velocityY(), currentState.velocityY(), alpha);
    float wheel = lerp(previousState.wheelAngleDegrees(), currentState.wheelAngleDegrees(), alpha);
    float targetWheel = lerp(previousState.targetWheelAngleDegrees(),
        currentState.targetWheelAngleDegrees(), alpha);
    float heading = interpolateHeadingDegrees(previousState.headingDegrees(),
        currentState.headingDegrees(), alpha);
    Astra.SteeringPose pose = Astra.SteeringPose.fromWheelAngle(wheel,
        DrivingTuning.POSE_DEADZONE_DEGREES);
    // OVE-149: dynamic telemetry/presentation follows the same fixed-step alpha. Steering pose
    // still derives from the interpolated wheel angle, so counter-steer is the real wheel state.
    return new Astra.Snapshot(x, y, new Heading(heading), vx, vy, wheel, targetWheel, pose,
        currentState.brakingLights(), currentState.reverseEngaged(), currentState.handbrakeHeld(),
        lerp(previousState.yawRateRadPerSecond(), currentState.yawRateRadPerSecond(), alpha),
        lerp(previousState.pitchNorm(), currentState.pitchNorm(), alpha),
        lerp(previousState.rollNorm(), currentState.rollNorm(), alpha),
        lerp(previousState.frontSlipRad(), currentState.frontSlipRad(), alpha),
        lerp(previousState.rearSlipRad(), currentState.rearSlipRad(), alpha),
        lerp(previousState.rearSlipRatio(), currentState.rearSlipRatio(), alpha),
        lerp(previousState.wheelSpeed(), currentState.wheelSpeed(), alpha),
        lerp(previousState.loadFrontFraction(), currentState.loadFrontFraction(), alpha),
        lerp(previousState.loadLeftFraction(), currentState.loadLeftFraction(), alpha));
  }

  /**
   * The single interpolated engine/transmission snapshot shared by the HUD and audio adapters.
   * Continuous quantities follow the same fixed-step alpha as Astra. Gear and shift endpoints are
   * discrete; a render frame crossing a completed shift keeps its source gear until alpha reaches
   * one, while interpolating the RPM and shift progress to the completed target.
   */
  public EngineTransmission.Snapshot engineSnapshot() {
    EngineTransmission.Snapshot before = previousEngineState;
    EngineTransmission.Snapshot after = currentEngineState;
    float rpm = lerp(before.rpm(), after.rpm(), alpha);
    float throttle = lerp(before.throttle(), after.throttle(), alpha);
    float load = lerp(before.load(), after.load(), alpha);
    float cooldown = lerp(before.cooldownRemainingSeconds(), after.cooldownRemainingSeconds(), alpha);

    boolean shifting;
    int gear;
    int from;
    int to;
    float progress;
    if (before.shifting() && !after.shifting()) {
      shifting = alpha < 1f;
      from = before.shiftFromGear();
      to = before.shiftToGear();
      progress = lerp(before.shiftProgress(), 1f, alpha);
      gear = shifting ? from : after.gear();
    } else if (after.shifting()) {
      shifting = true;
      from = after.shiftFromGear();
      to = after.shiftToGear();
      progress = before.shifting()
          ? lerp(before.shiftProgress(), after.shiftProgress(), alpha)
          : lerp(0f, after.shiftProgress(), alpha);
      gear = from;
    } else {
      shifting = false;
      gear = after.gear();
      from = gear;
      to = gear;
      progress = 0f;
    }
    return new EngineTransmission.Snapshot(gear, rpm, throttle, load, shifting,
        from, to, progress, cooldown, after.limiterActive(), after.reverse());
  }

  /** Consume this frame's contact cues once; no presentation state feeds back to simulation. */
  public List<ImpactCue> drainImpactCues() { return contacts.drainImpactCues(); }

  /**
   * Advances the session by one frame with the held input snapshot {@code actions}. The same actions
   * apply to every fixed step of this frame.
   */
  public void step(DrivingActions actions, double deltaSeconds) {
    stepCommands(Map.of(RaceDriver.PLAYER_ID, DrivingCommandSource.held(actions)), deltaSeconds);
  }

  /** Next session-local fixed tick, including non-driving start-countdown ticks. */
  public long nextCommandTick() { return nextCommandTick; }

  /** Stable IDs, independent of grid order, display name, paint and device. */
  public List<String> participantIds() {
    var ids = new ArrayList<String>();
    ids.add(RaceDriver.PLAYER_ID);
    for (var rival : activeRivals()) ids.add(rival.id);
    if (secondaryVehicle != null && rivalStint == null) ids.add(SECONDARY_ID);
    return List.copyOf(ids);
  }

  /**
   * Advances the existing fixed-step simulation. Participants present in sources use only
   * their supplied commands; a missing/misaddressed command is neutral. Unassigned rivals
   * retain their existing AI; the unassigned player is neutral. The optional standalone
   * SecondaryVehicle retains its legacy held controls. Sources are sampled on the session
   * thread, once per driving tick, not at render cadence; no input is sampled during countdown.
   * Bindings live only for this invocation; neither reset nor a later frame retains a source.
   */
  public void stepCommands(Map<String, DrivingCommandSource> sources, double deltaSeconds) {
    sources = Map.copyOf(sources);
    if (!participantIds().containsAll(sources.keySet())) {
      throw new IllegalArgumentException("Unknown driving participant");
    }
    contacts.clearImpactCues();
    if (duelResult() != null || raceResult() != null) return;
    if (!Double.isFinite(deltaSeconds) || deltaSeconds <= 0.0) {
      return; // zero, negative and non-finite deltas do not advance
    }
    if (deltaSeconds > DrivingTuning.MAX_FRAME_DELTA_SECONDS) {
      deltaSeconds = DrivingTuning.MAX_FRAME_DELTA_SECONDS; // discard the excess completely
    }

    accumulator += deltaSeconds;
    float dt = (float) STEP_SECONDS; // float only at the physics boundary

    int steps = 0;
    while (accumulator >= STEP_SECONDS && steps < DrivingTuning.MAX_STEPS_PER_FRAME) {
      if (duelStarting() || raceStarting()) {
        if (raceStarting()) race.waitAtStart(STEP_SECONDS); else duel.waitAtStart(STEP_SECONDS);
        nextCommandTick++;
        accumulator -= STEP_SECONDS;
        steps++;
        continue;
      }
      Astra.Snapshot before = currentState;
      previousState = before;
      previousEngineState = currentEngineState;
      ConeSnapshot[] oldCurrentCones = currentConeSnapshots;
      currentConeSnapshots = previousConeSnapshots;
      previousConeSnapshots = oldCurrentCones;

      long tick = nextCommandTick++;
      DrivingActions playerIntent = commandActions(sources, RaceDriver.PLAYER_ID, tick,
          DrivingActions::neutral);
      DrivingActions playerActions = playerPitService != null && playerPitService.blocksDeparture()
          ? new DrivingActions(0f, 0f, 0f, true, true) : playerIntent;
      // Resolve both wakes from the same authoritative pre-step poses. Neither participant's
      // already-integrated pose may give the other an ordering advantage.
      stepSlipstreams(dt);
      advanceVehicle(astra, sampler, playerActions, dt, playerSlipstream.charge());
      var player = contacts.resolveStatics(astra, sampler, before, dt);
      contacts.resolveCones(player, dt);
      if (player.staticContacts > 0 || player.coneContacts > 0) playerSlipstream.reset();
      currentState = astra.snapshot();
      if (player.changed) previousState = currentState;

      // OVE-110: ambient presentation advances on the same fixed step, after the car and cones.
      // It reads the current car position only to choose the crossing focus; no gameplay state is
      // read back from the bird.
      birds.step(dt, astra.x(), astra.y());
      startLights.step(STEP_SECONDS);

      currentEngineState = astra.engineSnapshot();
      advanceRivals(player, dt, sources, tick);
      // Both participants' timing consumes their resolved trajectories exactly once, after
      // static, cone and inter-car contacts. The ghost observes the same player segments.
      advanceTiming(laps, player.path, before, currentState, practiceGhost);
      if (duel != null) {
        duel.evaluate(laps, rivalLaps);
        freezeDuelReport();
      }
      updateRaceScore();
      // Each dynamic prop advances exactly once, after both cars have had their fixed-step
      // contacts resolved against it. This preserves player behaviour with the rival disabled.
      contacts.advanceCones(dt);
      stepPitService(playerPitService, astra, dt, playerActions.throttle() <= 0.02f);
      for (var rival : activeRivals())
        stepPitService(rival.pit, rival.vehicle.astra, dt,
            sources.containsKey(rival.id) ? rival.vehicle.actions.throttle() <= 0.02f
                : rival.pilot.state() == TrainingRivalStint.State.BOXED);
      for (int index = 0; index < cones.size(); index++) {
        currentConeSnapshots[index].capture(cones.get(index));
      }
      accumulator -= STEP_SECONDS;
      steps++;
      if (duelResult() != null || raceResult() != null) { accumulator = 0; break; }
    }
    // Defensive: discard any leftover full step (cannot happen after clamp + cap, but keeps the
    // fraction strictly < h in every path).
    if (accumulator >= STEP_SECONDS) {
      accumulator = 0.0;
    }
    alpha = (float) (accumulator / STEP_SECONDS);
  }

  /** Exactly one addressed command is consumed for a participant at a driving tick. */
  private static DrivingActions commandActions(Map<String, DrivingCommandSource> sources,
      String participantId, long tick, Supplier<DrivingActions> fallback) {
    var source = sources.get(participantId);
    DrivingCommand command = source == null
        ? new DrivingCommand(participantId, tick, fallback.get())
        : Objects.requireNonNull(source.commandFor(participantId, tick), "command result")
            .orElseGet(() -> DrivingCommand.neutral(participantId, tick));
    return command.actionsFor(participantId, tick);
  }

  /** One path for every controlled rival. With a single rival, contact order is unchanged.
   * Each unordered pair has at most one swept impulse and one final overlap resolution. */
  private void advanceRivals(TrackContactResolver.Motion player, float dt,
      Map<String, DrivingCommandSource> sources, long tick) {
    var rivals = activeRivals();
    if (rivals.isEmpty()) {
      if (secondaryVehicle != null && rivalStint == null) {
        var actions = commandActions(sources, SECONDARY_ID, tick, () -> secondaryVehicle.actions);
        secondaryVehicle.advance(actions, dt);
      }
      return;
    }
    var poses = rivals.stream().map(r -> r.vehicle.snapshot()).toList();
    var motions = new ArrayList<TrackContactResolver.Motion>();
    motions.add(player);
    for (int i = 0; i < rivals.size(); i++) {
      var rival = rivals.get(i);
      var before = poses.get(i);
      var traffic = new ArrayList<TrainingTrafficDecision.VehicleView>();
      traffic.add(TrainingTrafficDecision.VehicleView.from(astra.snapshot()));
      for (int j = 0; j < poses.size(); j++) if (i != j)
        traffic.add(TrainingTrafficDecision.VehicleView.from(poses.get(j)));
      var intent = commandActions(sources, rival.id, tick,
          () -> rival.pilot.actions(before, rival.timing.timer().completedLaps(),
              rival.pit.state() == PitServiceSession.State.RELEASED,
              before.speed() <= 2f && rival.pit.isParkedInBay(before.x(), before.y(), before.headingDegrees()),
              rival.vehicle.fuelSnapshot(), traffic, obstacles, cones, dt, rival.vehicle.slipstream.snapshot()));
      // AI already holds its own BOXED state. An external driver must observe the same
      // physical service restriction as the player, irrespective of the selected source.
      var actions = sources.containsKey(rival.id) && rival.pit.blocksDeparture()
          ? new DrivingActions(0f, 0f, 0f, true, true) : intent;
      rival.vehicle.setActions(actions);
      rival.vehicle.advance(actions, dt);
      motions.add(contacts.resolveStatics(rival.id, rival.vehicle.astra, rival.vehicle.sampler, before, dt));
    }
    int n = motions.size();
    var pairs = new TrackContactResolver.PairContact[n][n];
    boolean[] contacted = new boolean[n];
    for (int a = 0; a < n; a++) for (int b = a + 1; b < n; b++)
      pairs[a][b] = contacts.resolvePair(motions.get(a), motions.get(b), dt);
    for (int i = 1; i < n; i++) contacts.resolveCones(motions.get(i), dt);
    for (int a = 0; a < n; a++) for (int b = a + 1; b < n; b++) {
      var pair = pairs[a][b];
      var finalPair = contacts.resolveFinalPair(motions.get(a), motions.get(b), dt, pair.contacted());
      if (pair.contacted() || finalPair.contacted()) {
        contacted[a] = contacted[b] = true;
        if (a == 0) playerSlipstream.reset(); else rivals.get(a-1).vehicle.slipstream.reset();
        rivals.get(b-1).vehicle.slipstream.reset();
        if (a == 0 && b == 1) trainingRivalContactCount++;
      }
      if (pair.impulse() || finalPair.impulse()) {
        carPairImpulseCount++;
        if (a == 0 && b == 1) trainingRivalImpulseCount++;
      }
    }
    for (int pass = 0; pass < 6; pass++) {
      boolean corrected = false;
      for (int a = 0; a < n; a++) for (int b = a + 1; b < n; b++) {
        if (contacts.pairOverlaps(motions.get(a), motions.get(b))) {
          corrected |= contacts.projectPair(motions.get(a), motions.get(b));
          contacted[a] = contacted[b] = true;
        }
      }
      if (!corrected) break;
    }
    currentState = astra.snapshot();
    if (player.changed) previousState = currentState;
    for (int i = 0; i < rivals.size(); i++) {
      var rival = rivals.get(i);
      var motion = motions.get(i + 1);
      if (i == 0) {
        trainingRivalStaticContactCount += motion.staticContacts;
        trainingRivalConeContactCount += motion.coneContacts;
        trainingRivalConeImpulseCount += motion.coneImpulses;
        trainingRivalConeCarVelocityChange += motion.coneVelocityChange;
      }
      boolean ownContact = motion.staticContacts > 0 || motion.coneContacts > 0;
      if (ownContact) rival.vehicle.slipstream.reset();
      rival.pilot.observeContact(contacted[i + 1] || ownContact);
      var after = rival.vehicle.snapshot();
      boolean credit = !motion.before.reverseEngaged() && !after.reverseEngaged();
      advanceTiming(rival.timing, motion.path, motion.before, after, null, credit);
      if (i == 0 && duelGap != null)
        duelGap.observe(player.path, motion.path, rival.timing.elapsedSessionSeconds(), STEP_SECONDS, credit);
    }
  }

  /** Shared per-participant timing pipeline. A ghost may observe, never supply, timing. */
  static void advanceTiming(CheckpointLapTracker tracker,
      List<CollisionSolver.PathPoint> path, Astra.Snapshot before, Astra.Snapshot after,
      PracticeGhost ghost) {
    advanceTiming(tracker, path, before, after, ghost, true);
  }

  static void advanceTiming(CheckpointLapTracker tracker,
      List<CollisionSolver.PathPoint> path, Astra.Snapshot before, Astra.Snapshot after,
      PracticeGhost ghost, boolean credit) {
    if (!credit) {
      tracker.advanceWithoutProgress(STEP_SECONDS);
      return;
    }
    for (int segment = 1; segment < path.size(); segment++) {
      var from = path.get(segment - 1);
      var to = path.get(segment);
      double seconds = STEP_SECONDS * ((double) to.timeFraction() - from.timeFraction());
      if (seconds <= 0.0) continue;
      var timer = tracker.timer();
      double elapsed = timer.currentSeconds();
      int completed = timer.completedLaps();
      boolean running = timer.running();
      tracker.step(from.x(), from.y(), to.x(), to.y(), seconds);
      if (ghost != null) {
        double turn = Math.IEEEremainder((double) after.headingDegrees() - before.headingDegrees(), 360);
        ghost.segment(running, elapsed, completed, timer, seconds,
            from.x(), from.y(), (float) (before.headingDegrees() + turn * from.timeFraction()),
            to.x(), to.y(), (float) (before.headingDegrees() + turn * to.timeFraction()));
      }
    }
  }

  /** One shared service transition refuels the actual parked car, and only once per cycle. */
  private static void stepPitService(PitServiceSession service, Astra car, float dt,
      boolean mayStart) {
    if (service == null) return;
    var pose = car.snapshot();
    var before = service.state();
    service.step(dt, pose.x(), pose.y(), pose.headingDegrees(), pose.speed(), mayStart);
    if (before == PitServiceSession.State.SERVICE
        && service.state() == PitServiceSession.State.RETIRING) car.refuel();
  }

  /**
   * Restores the original session configuration: empties the accumulator, re-syncs interpolation,
   * returns every cone to its immutable circuit placement and rewinds the ambient flock. Use this
   * for a real restart.
   */
  public void reset() {
    nextCommandTick = 0L;
    contacts.clearImpactCues();
    carPairImpulseCount = 0;
    playerSlipstream.reset();
    if (practiceGhost != null) practiceGhost.discardRecording();
    for (ConeBody cone : cones) {
      cone.reset();
    }
    birds.reset();
    startLights.reset();
    if (playerPitService != null) playerPitService.reset();
    if (rivalPitService != null) rivalPitService.reset();
    if (secondaryVehicle != null) {
      secondaryVehicle.reset();
      if (rivalLaps != null) {
        rivalLaps = new CheckpointLapTracker(definition, laps.coverageRequirement());
        rivalStint.reset();
      }
    }
    astra.resetReverseGear();
    astra.resetDynamics();
    if (race != null) {
      race = new RaceScore(race.phase(), raceGrid, race.target(), RaceDriver.PLAYER_ID);
      for (var rival : raceRivals) {
        rival.vehicle.reset(); rival.pit.reset(); rival.pilot.reset();
        rival.timing = new CheckpointLapTracker(definition, laps.coverageRequirement());
      }
      laps = new CheckpointLapTracker(definition, laps.coverageRequirement());
      var fuel = astra.fuelSnapshot(); var surface = sampler.trackSurface();
      astra = new Astra(playerGrid.centre().x(), playerGrid.centre().y());
      astra.configureFuel(fuel.spec(), fuel.infinite()); placeOnGrid(astra, playerGrid);
      sampler = new SurfaceSampler(surface); sampler.update(astra.x(), astra.y(), astra.headingDegrees(), 0f);
    }
    if (duel != null) {
      duel.reset();
      duelReport = null;
      laps = new CheckpointLapTracker(definition, laps.coverageRequirement());
      var fuel = astra.fuelSnapshot();
      var surface = sampler.trackSurface();
      astra = new Astra(playerGrid.centre().x(), playerGrid.centre().y());
      astra.configureFuel(fuel.spec(), fuel.infinite());
      placeOnGrid(astra, playerGrid);
      sampler = new SurfaceSampler(surface);
      sampler.update(astra.x(), astra.y(), astra.headingDegrees(), 0f);
      resetDuelGap();
    }
    synchroniseInterpolation();
  }

  /**
   * Freezes the session without restoring cone positions (OVE-23 focus loss / pause). The
   * accumulator is emptied and the visual state is re-synced, but a toppled or airborne cone stays
   * exactly where it was. The ambient flock is not stepped while paused, so an active bird freezes
   * in place and continues its flight after resuming.
   */
  public void pause() {
    contacts.clearImpactCues();
    astra.cancelTransientReverseRequests();
    if (secondaryVehicle != null) {
      secondaryVehicle.pause();
    }
    for (var rival : raceRivals) rival.vehicle.pause();
    synchroniseInterpolation();
  }

  private void synchroniseInterpolation() {
    accumulator = 0.0;
    alpha = 0f;
    astra.clearBrakingLights(); // pause/reset never leaves the brake-light sheet stuck on
    previousState = astra.snapshot();
    currentState = astra.snapshot();
    previousEngineState = astra.engineSnapshot();
    currentEngineState = astra.engineSnapshot();
    for (int index = 0; index < cones.size(); index++) {
      previousConeSnapshots[index].capture(cones.get(index));
      currentConeSnapshots[index].capture(cones.get(index));
    }
  }

  /** Interpolation fraction in {@code [0, 1)}; package-private for tests. */
  float alpha() {
    return alpha;
  }

  /** Interpolates a heading along the shortest arc so a wrap never jumps the long way. */
  static float interpolateHeadingDegrees(float from, float to, float alpha) {
    return Heading.normalize(from + shortestArcDegrees(from, to) * alpha);
  }

  /** Signed shortest angular difference {@code to - from} in {@code (-180, 180]}. */
  static float shortestArcDegrees(float from, float to) {
    float delta = (to - from) % 360f;
    if (delta > 180f) {
      delta -= 360f;
    }
    if (delta <= -180f) {
      delta += 360f;
    }
    return delta;
  }

  private void stepSlipstreams(float dt) {
    if (secondaryVehicle == null && raceRivals.isEmpty()) { playerSlipstream.reset(); return; }
    var cars = new ArrayList<SecondaryVehicle>();
    var services = new ArrayList<PitServiceSession>();
    if (race != null) {
      for (var rival : raceRivals) { cars.add(rival.vehicle); services.add(rival.pit); }
    } else if (secondaryVehicle != null) {
      cars.add(secondaryVehicle); services.add(rivalPitService);
    }
    if (cars.isEmpty()) { playerSlipstream.reset(); return; }
    var poses = new ArrayList<Slipstream.Vehicle>();
    poses.add(wakeVehicle(astra, sampler, playerPitService != null && playerPitService.blocksDeparture()));
    for (int i = 0; i < cars.size(); i++) {
      var car = cars.get(i); var pit = services.get(i);
      poses.add(wakeVehicle(car.astra, car.sampler, pit != null && pit.blocksDeparture()));
    }
    playerSlipstream.step(poses.getFirst(), poses, dt);
    for (int i = 0; i < cars.size(); i++) cars.get(i).slipstream.step(poses.get(i + 1), poses, dt);
  }

  private static Slipstream.Vehicle wakeVehicle(Astra car, SurfaceSampler sampler, boolean serviceBlocked) {
    var p = car.snapshot();
    var surface = sampler.trackSurface();
    boolean onRoad = !serviceBlocked && !car.fuelSnapshot().empty()
        && surface.isAsphaltLike(p.x(), p.y()) && !surface.isPitLane(p.x(), p.y())
        && sampler.asphaltFractionAt(p.x(), p.y(), p.headingDegrees()) == 1f;
    return new Slipstream.Vehicle(p, onRoad);
  }

  private static void advanceVehicle(
      Astra astra, SurfaceSampler sampler, DrivingActions actions, float dt, float wakeCharge) {
    sampler.update(astra.x(), astra.y(), astra.headingDegrees(), dt);
    astra.advance(actions, dt, sampler.lateralGrip(), sampler.coastResistance(),
        sampler.engineSpeedLimit(), sampler.asphaltFraction() == 1f ? wakeCharge : 0f);
  }

  private static SurfaceState surfaceState(SurfaceSampler sampler) {
    return new SurfaceState(sampler.lateralGrip(), sampler.coastResistance(),
        sampler.engineSpeedLimit(), sampler.grassMask(), sampler.sandMask());
  }

  private static List<ConeBody> createCones(TrackDefinition definition) {
    return createCones(definition.cones());
  }

  private static List<ConeBody> createCones(List<ConePlacement> placements) {
    List<ConeBody> bodies = new ArrayList<>(placements.size());
    for (var placement : placements) {
      bodies.add(new ConeBody(placement));
    }
    return List.copyOf(bodies);
  }

  private static float lerp(float a, float b, float alpha) {
    return a + (b - a) * alpha;
  }
}
