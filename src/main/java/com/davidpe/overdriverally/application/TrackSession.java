package com.davidpe.overdriverally.application;

import com.davidpe.overdriverally.application.race.PracticeGhost;
import com.davidpe.overdriverally.domain.ambient.AmbientBirdFlock;
import com.davidpe.overdriverally.domain.ambient.BirdConfig;
import com.davidpe.overdriverally.domain.ambient.BirdSnapshot;
import com.davidpe.overdriverally.domain.collision.CollisionSolver;
import com.davidpe.overdriverally.domain.collision.DynamicBody;
import com.davidpe.overdriverally.domain.collision.ObstacleMaterial;
import com.davidpe.overdriverally.domain.collision.TrackObstacle;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.AstraSpriteLayout;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.player.FuelTank;
import com.davidpe.overdriverally.domain.player.DrivingTuning;
import com.davidpe.overdriverally.domain.player.EngineTransmission;
import com.davidpe.overdriverally.domain.player.Heading;
import com.davidpe.overdriverally.domain.player.SurfaceSampler;
import com.davidpe.overdriverally.domain.race.CheckpointLapTracker;
import com.davidpe.overdriverally.domain.race.LapCoverageRequirement;
import com.davidpe.overdriverally.domain.race.CompletedLap;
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

  /**
   * Physical footprint of the visible Astra sprite, not the transparent PNG cell: the straight
   * pose is 33.9 × 64 world units (see {@link AstraSpriteLayout}). A half-unit tolerance covers
   * anti-aliased edges without making a circle or a point collider.
   */
  private static final CollisionSolver.BodyShape ASTRA_FOOTPRINT = astraFootprint();

  /**
   * Effective car mass for the finite-mass impulse against a cone. It is intentionally much
   * larger than {@link ConeBody#MASS}, so the cone absorbs almost all of the momentum change while
   * Astra keeps its speed; grandstands remain infinite-mass static obstacles.
   */
  private static final float ASTRA_MASS = 1_150f;
  /** Low restitution, moderate tangential scrub for the car side of a cone contact. */
  private static final ObstacleMaterial ASTRA_CONE_MATERIAL = new ObstacleMaterial(0f, 0.1f);
  /** Equal-mass, low-restitution car contact; both vehicles receive the solver impulse. */
  private static final ObstacleMaterial ASTRA_RIVAL_MATERIAL = new ObstacleMaterial(0.04f, 0.28f);

  private final TrackDefinition definition;
  private final RandomGenerator trainingRivalRandom;
  private final CheckpointLapTracker laps;
  private final Astra astra;
  private final SurfaceSampler sampler;
  private SecondaryVehicle secondaryVehicle;
  private TrainingRivalStint rivalStint;
  private FuelTank.Spec rivalFuelSpec = FuelTank.TRAINING;
  private boolean infiniteFuel;
  private PitServiceSession playerPitService;
  private PitServiceSession rivalPitService;
  private CheckpointLapTracker rivalLaps;
  private DynamicBody rivalCollisionBody;
  private long trainingRivalContactCount;
  private long trainingRivalImpulseCount;
  private long trainingRivalConeContactCount;
  private long trainingRivalConeImpulseCount;
  private long trainingRivalStaticContactCount;
  private float trainingRivalConeCarVelocityChange;
  private final List<TrackObstacle> obstacles;
  private final CollisionSolver collisions = new CollisionSolver();
  private final List<ConeBody> cones;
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
    return LapProgress.training(laps.timer().completedLaps());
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

  /** Internal telemetry only; never supplied to the driver's HUD. */
  public FuelTank.Snapshot trainingRivalFuel() {
    return secondaryVehicle == null || rivalStint == null ? null : secondaryVehicle.fuelSnapshot();
  }

  /** Enables or disables the optional Practice Track training rival. */
  public void setTrainingRivalEnabled(boolean enabled) {
    if (enabled && rivalStint == null) {
      var track = definition.track();
      if (rivalPitService == null) throw new IllegalStateException("training rival requires pit stalls");
      rivalPitService.reset();
      rivalStint = new TrainingRivalStint(track, definition.pitLane(),
          rivalPitService.stall(), trainingRivalRandom);
      var point = rivalStint.initialPosition();
      var tangent = track.tangentAt(39_960f);
      float heading = (float) Math.toDegrees(Math.atan2(tangent.x(), tangent.y()));
      secondaryVehicle = addSecondaryVehicle(point.x(), point.y(), heading);
      rivalCollisionBody = new DynamicBody("training-rival", ASTRA_FOOTPRINT,
          ASTRA_RIVAL_MATERIAL, ASTRA_MASS, 750_000f, point.x(), point.y(), heading);
      rivalLaps = new CheckpointLapTracker(definition, laps.coverageRequirement());
    } else if (!enabled && rivalStint != null) {
      secondaryVehicle = null;
      rivalStint = null;
      rivalLaps = null;
      rivalCollisionBody = null;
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
    PitServiceRenderState player = playerPitService == null || !playerPitService.blocksDeparture()
        ? null : snapshot(playerPitService, astra.snapshot(), PitServiceRenderState.Owner.PLAYER);
    PitServiceRenderState rival = rivalPitService == null || secondaryVehicle == null
        || !rivalPitService.blocksDeparture() ? null : snapshot(rivalPitService,
            secondaryVehicle.snapshot(), PitServiceRenderState.Owner.RIVAL);
    if (player == null && rival == null) return new PitServiceRenderState[0];
    return player == null ? new PitServiceRenderState[] {rival}
        : rival == null ? new PitServiceRenderState[] {player}
        : new PitServiceRenderState[] {player, rival};
  }
  private static PitServiceRenderState snapshot(PitServiceSession service, Astra.Snapshot car,
      PitServiceRenderState.Owner owner) {
    var stall = service.stall();
    return new PitServiceRenderState(service.state(), car.x(), car.y(), car.headingDegrees(),
        stall.position().x(), stall.position().y(), stall.headingDegrees(), stall.apronSideSign(),
        service.phaseProgress(), owner);
  }
  public record PitServiceRenderState(PitServiceSession.State state,
      float x, float y, float headingDegrees, float stallX, float stallY,
      float stallHeadingDegrees, float apronSideSign, float phaseProgress, Owner owner) {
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
  public long trainingRivalContactCount() { return trainingRivalContactCount; }
  public long trainingRivalImpulseCount() { return trainingRivalImpulseCount; }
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

  public StartLightSignal startLightSignal() { return startLights.signal(); }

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

    private void applyCollisionState(float x, float y, float heading, float velocityX,
        float velocityY) {
      astra.setPosition(x, y);
      astra.applyCollisionVelocity(velocityX, velocityY);
      sampler.update(x, y, heading, 0f);
    }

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

    private void advance(float dt) { advanceVehicle(astra, sampler, actions, dt); }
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

  /**
   * Advances the session by one frame with the held input snapshot {@code actions}. The same actions
   * apply to every fixed step of this frame.
   */
  public void step(DrivingActions actions, double deltaSeconds) {
    Objects.requireNonNull(actions, "actions");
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
      Astra.Snapshot before = currentState;
      previousState = before;
      previousEngineState = currentEngineState;
      ConeSnapshot[] oldCurrentCones = currentConeSnapshots;
      currentConeSnapshots = previousConeSnapshots;
      previousConeSnapshots = oldCurrentCones;

      DrivingActions playerActions = playerPitService != null && playerPitService.blocksDeparture()
          ? new DrivingActions(0f, 0f, 0f, true, true) : actions;
      advanceVehicle(astra, sampler, playerActions, dt);
      Astra.Snapshot candidate = astra.snapshot();
      List<CollisionSolver.PathPoint> path;
      if (obstacles.isEmpty()) {
        currentState = candidate;
        path = List.of(
            new CollisionSolver.PathPoint(before.x(), before.y(), 0f),
            new CollisionSolver.PathPoint(candidate.x(), candidate.y(), 1f));
      } else {
        CollisionSolver.Result resolved = collisions.resolve(
            new CollisionSolver.Pose(before.x(), before.y(), before.headingDegrees()),
            new CollisionSolver.Pose(candidate.x(), candidate.y(), candidate.headingDegrees()),
            candidate.velocityX(), candidate.velocityY(), ASTRA_FOOTPRINT, obstacles, dt);
        if (resolved.collided()) {
          astra.setPosition(resolved.pose().x(), resolved.pose().y());
          astra.applyCollisionVelocity(resolved.velocityX(), resolved.velocityY());
          currentState = astra.snapshot();
          // Do not lerp from the pre-impact pose to the post-bounce pose: that would draw the car
          // through the solid for this tick. The resolved pose is authoritative immediately.
          previousState = currentState;
        } else {
          currentState = candidate;
        }
        path = resolved.path();
      }

      // OVE-104: finite-mass cone contacts run inside the same fixed step, before the snapshot.
      // The generic pair solver returns the car's tiny correction and mutates the cone body.
      if (!cones.isEmpty()) {
        CollisionSolver.Pose carStart = new CollisionSolver.Pose(before.x(), before.y(),
            before.headingDegrees());
        CollisionSolver.Pose carCandidate = new CollisionSolver.Pose(astra.x(), astra.y(),
            astra.headingDegrees());
        boolean carChanged = false;
        for (ConeBody cone : cones) {
          CollisionSolver.PairResult pair = resolveCarConeContact(carStart, carCandidate,
              astra.velocityX(), astra.velocityY(), cone, dt);
          if (pair == null || !pair.collided()) continue;
          astra.setPosition(pair.pose().x(), pair.pose().y());
          astra.applyCollisionVelocity(pair.velocityX(), pair.velocityY());
          carCandidate = new CollisionSolver.Pose(astra.x(), astra.y(),
              astra.headingDegrees());
          carChanged = true;
        }
        if (carChanged) {
          currentState = astra.snapshot();
          previousState = currentState;
        }
      }

      // OVE-110: ambient presentation advances on the same fixed step, after the car and cones.
      // It reads the current car position only to choose the crossing focus; no gameplay state is
      // read back from the bird.
      birds.step(dt, astra.x(), astra.y());
      startLights.step(STEP_SECONDS);

      // Feed the actual resolved polyline, split by its own time fractions, so a bounce inside one
      // step cannot manufacture a false chord across the finish line or a checkpoint gate.
      for (int segment = 1; segment < path.size(); segment++) {
        CollisionSolver.PathPoint from = path.get(segment - 1);
        CollisionSolver.PathPoint to = path.get(segment);
        double seconds = STEP_SECONDS * (to.timeFraction() - from.timeFraction());
        if (seconds > 0.0) {
          if (practiceGhost == null) {
            laps.step(from.x(), from.y(), to.x(), to.y(), seconds);
          } else {
            var timer = laps.timer();
            double elapsed = timer.currentSeconds();
            int completed = timer.completedLaps();
            boolean running = timer.running();
            laps.step(from.x(), from.y(), to.x(), to.y(), seconds);
            double turn = Math.IEEEremainder(
                (double) currentState.headingDegrees() - before.headingDegrees(), 360);
            practiceGhost.segment(running, elapsed, completed, timer, seconds,
                from.x(), from.y(), (float) (before.headingDegrees() + turn * from.timeFraction()),
                to.x(), to.y(), (float) (before.headingDegrees() + turn * to.timeFraction()));
          }
        }
      }
      currentEngineState = astra.engineSnapshot();
      // Secondary telemetry never feeds cones, timing, the ghost, or player interpolation.
      if (secondaryVehicle != null) {
        if (rivalStint != null) {
          Astra.Snapshot rivalBefore = secondaryVehicle.snapshot();
          boolean rivalParkedInMarkedStall = rivalPitService != null
              && rivalBefore.speed() <= 2f
              && rivalPitService.isParkedInBay(rivalBefore.x(), rivalBefore.y(),
                  rivalBefore.headingDegrees());
          secondaryVehicle.setActions(rivalStint.actions(rivalBefore,
              rivalLaps.timer().completedLaps(),
              rivalPitService.state() == PitServiceSession.State.RELEASED,
              rivalParkedInMarkedStall, secondaryVehicle.fuelSnapshot(),
              List.of(TrainingTrafficDecision.VehicleView.from(astra.snapshot())), obstacles));
          secondaryVehicle.advance(dt);
          Astra.Snapshot rivalAfter = secondaryVehicle.snapshot();
          CollisionSolver.Pose rivalStart = new CollisionSolver.Pose(rivalBefore.x(),
              rivalBefore.y(), rivalBefore.headingDegrees());
          CollisionSolver.Pose rivalCandidate = new CollisionSolver.Pose(rivalAfter.x(),
              rivalAfter.y(), rivalAfter.headingDegrees());
          List<CollisionSolver.PathPoint> rivalPath = List.of(
              new CollisionSolver.PathPoint(rivalBefore.x(), rivalBefore.y(), 0f),
              new CollisionSolver.PathPoint(rivalAfter.x(), rivalAfter.y(), 1f));
          if (!obstacles.isEmpty()) {
            CollisionSolver.Result staticResult = collisions.resolve(rivalStart, rivalCandidate,
                rivalAfter.velocityX(), rivalAfter.velocityY(), ASTRA_FOOTPRINT, obstacles, dt);
            rivalPath = staticResult.path();
            if (staticResult.collided()) {
              trainingRivalStaticContactCount += staticResult.contacts().size();
              secondaryVehicle.applyCollisionState(staticResult.pose().x(), staticResult.pose().y(),
                  staticResult.pose().headingDegrees(), staticResult.velocityX(),
                  staticResult.velocityY());
              rivalAfter = secondaryVehicle.snapshot();
            }
          }
          boolean rivalPairContact = false;
          if (rivalCollisionBody != null) {
            // Solve against the pair's actual fixed-step movement. With the rival disabled this
            // path is never entered, preserving the player's existing simulation bit for bit.
            rivalCollisionBody.setPose(rivalBefore.x(), rivalBefore.y(), rivalBefore.headingDegrees());
            rivalCollisionBody.setVelocity(rivalAfter.velocityX(), rivalAfter.velocityY());
            CollisionSolver.Pose playerStart = new CollisionSolver.Pose(
                before.x(), before.y(), before.headingDegrees());
            CollisionSolver.Pose playerCandidate = new CollisionSolver.Pose(
                currentState.x(), currentState.y(), currentState.headingDegrees());
            if (collisions.couldPairCollide(playerStart, playerCandidate, ASTRA_FOOTPRINT,
                rivalCollisionBody, dt)) {
              CollisionSolver.PairResult contact = collisions.resolvePair(playerStart,
                  playerCandidate, astra.velocityX(), astra.velocityY(), ASTRA_FOOTPRINT,
                  ASTRA_MASS, ASTRA_RIVAL_MATERIAL, rivalCollisionBody, dt);
              if (contact.collided()) {
                rivalPairContact = true;
                trainingRivalContactCount++;
                if (contact.impulseApplied()) trainingRivalImpulseCount++;
                float fraction = Math.max(0f, Math.min(1f, contact.timeFraction()));
                float remaining = dt * (1f - fraction);
                // resolvePair's body B is intentionally kept at its start pose plus the
                // penetration correction. Advance it to impact, then integrate its remaining
                // fixed-step travel with the post-contact velocity returned by the solver.
                float rivalContactX = rivalCollisionBody.x() + rivalAfter.velocityX() * dt * fraction;
                float rivalContactY = rivalCollisionBody.y() + rivalAfter.velocityY() * dt * fraction;
                float rivalEndX = rivalContactX + rivalCollisionBody.velocityX() * remaining;
                float rivalEndY = rivalContactY + rivalCollisionBody.velocityY() * remaining;
                float playerEndX = contact.pose().x() + contact.velocityX() * remaining;
                float playerEndY = contact.pose().y() + contact.velocityY() * remaining;
                astra.setPosition(playerEndX, playerEndY);
                astra.applyCollisionVelocity(contact.velocityX(), contact.velocityY());
                sampler.update(astra.x(), astra.y(), astra.headingDegrees(), dt);
                currentState = astra.snapshot();
                previousState = currentState;
                secondaryVehicle.applyCollisionState(rivalEndX, rivalEndY,
                    rivalCollisionBody.headingDegrees(), rivalCollisionBody.velocityX(),
                    rivalCollisionBody.velocityY());
                sampler.update(astra.x(), astra.y(), astra.headingDegrees(), dt);
                path = List.of(new CollisionSolver.PathPoint(before.x(), before.y(), 0f),
                    new CollisionSolver.PathPoint(contact.pose().x(), contact.pose().y(), fraction),
                    new CollisionSolver.PathPoint(currentState.x(), currentState.y(), 1f));
                rivalPath = List.of(new CollisionSolver.PathPoint(rivalBefore.x(),
                        rivalBefore.y(), 0f),
                    new CollisionSolver.PathPoint(rivalContactX, rivalContactY, fraction),
                    new CollisionSolver.PathPoint(rivalEndX, rivalEndY, 1f));
              }
            }
          }
          rivalAfter = secondaryVehicle.snapshot();
          CollisionSolver.Pose rivalEndPose = new CollisionSolver.Pose(rivalAfter.x(),
              rivalAfter.y(), rivalAfter.headingDegrees());
          for (ConeBody cone : cones) {
            CollisionSolver.PairResult pair = resolveCarConeContact(rivalStart, rivalEndPose,
                rivalAfter.velocityX(), rivalAfter.velocityY(), cone, dt);
            if (pair == null || !pair.collided()) continue;
            trainingRivalConeContactCount++;
            if (pair.impulseApplied()) {
              trainingRivalConeImpulseCount++;
              trainingRivalConeCarVelocityChange += (float) Math.hypot(
                  pair.velocityX() - rivalAfter.velocityX(),
                  pair.velocityY() - rivalAfter.velocityY());
            }
            float fraction = Math.max(0f, Math.min(1f, pair.timeFraction()));
            float endX = pair.pose().x() + pair.velocityX() * dt * (1f - fraction);
            float endY = pair.pose().y() + pair.velocityY() * dt * (1f - fraction);
            secondaryVehicle.applyCollisionState(endX, endY,
                rivalAfter.headingDegrees(), pair.velocityX(), pair.velocityY());
            rivalAfter = secondaryVehicle.snapshot();
            rivalEndPose = new CollisionSolver.Pose(rivalAfter.x(), rivalAfter.y(),
                rivalAfter.headingDegrees());
            rivalPath = List.of(new CollisionSolver.PathPoint(rivalBefore.x(),
                    rivalBefore.y(), 0f),
                new CollisionSolver.PathPoint(pair.pose().x(), pair.pose().y(), fraction),
                new CollisionSolver.PathPoint(endX, endY, 1f));
          }
          if (rivalCollisionBody != null) {
            rivalAfter = resolveFinalRivalContacts(rivalAfter, rivalPairContact);
            rivalPath = replacePathEndpoint(rivalPath, rivalAfter.x(), rivalAfter.y());
          }
          for (int segment = 1; segment < rivalPath.size(); segment++) {
            CollisionSolver.PathPoint from = rivalPath.get(segment - 1);
            CollisionSolver.PathPoint to = rivalPath.get(segment);
            double seconds = STEP_SECONDS * (to.timeFraction() - from.timeFraction());
            if (seconds > 0.0) rivalLaps.step(from.x(), from.y(), to.x(), to.y(), seconds);
          }
        } else {
          secondaryVehicle.advance(dt);
        }
      }
      // Each dynamic prop advances exactly once, after both cars have had their fixed-step
      // contacts resolved against it. This preserves player behaviour with the rival disabled.
      for (ConeBody cone : cones) {
        cone.advance(dt, collisions, obstacles);
      }
      stepPitService(playerPitService, astra, dt, playerActions.throttle() <= 0.02f);
      if (rivalPitService != null && secondaryVehicle != null && rivalStint != null) {
        stepPitService(rivalPitService, secondaryVehicle.astra, dt,
            rivalStint.state() == TrainingRivalStint.State.BOXED);
      }
      for (int index = 0; index < cones.size(); index++) {
        currentConeSnapshots[index].capture(cones.get(index));
      }
      accumulator -= STEP_SECONDS;
      steps++;
    }
    // Defensive: discard any leftover full step (cannot happen after clamp + cap, but keeps the
    // fraction strictly < h in every path).
    if (accumulator >= STEP_SECONDS) {
      accumulator = 0.0;
    }
    alpha = (float) (accumulator / STEP_SECONDS);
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
    synchroniseInterpolation();
  }

  /**
   * Freezes the session without restoring cone positions (OVE-23 focus loss / pause). The
   * accumulator is emptied and the visual state is re-synced, but a toppled or airborne cone stays
   * exactly where it was. The ambient flock is not stepped while paused, so an active bird freezes
   * in place and continues its flight after resuming.
   */
  public void pause() {
    astra.cancelTransientReverseRequests();
    if (secondaryVehicle != null) {
      secondaryVehicle.pause();
    }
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

  private static void advanceVehicle(
      Astra astra, SurfaceSampler sampler, DrivingActions actions, float dt) {
    sampler.update(astra.x(), astra.y(), astra.headingDegrees(), dt);
    astra.advance(actions, dt, sampler.lateralGrip(), sampler.coastResistance(),
        sampler.engineSpeedLimit());
  }

  /** Resolves an endpoint pair impact once, then jointly projects the two cars out of all solids. */
  private Astra.Snapshot resolveFinalRivalContacts(Astra.Snapshot rivalAfter,
      boolean pairImpactAlreadyResolved) {
    rivalCollisionBody.setPose(rivalAfter.x(), rivalAfter.y(), rivalAfter.headingDegrees());
    rivalCollisionBody.setVelocity(rivalAfter.velocityX(), rivalAfter.velocityY());
    CollisionSolver.Pose playerPose = new CollisionSolver.Pose(currentState.x(), currentState.y(),
        currentState.headingDegrees());
    boolean endpointImpact = false;
    if (!pairImpactAlreadyResolved && collisions.overlaps(playerPose, ASTRA_FOOTPRINT,
        rivalCollisionBody.pose(), rivalCollisionBody.shape())) {
      CollisionSolver.PairResult endpoint = collisions.resolvePair(playerPose, playerPose,
          astra.velocityX(), astra.velocityY(), ASTRA_FOOTPRINT, ASTRA_MASS,
          ASTRA_RIVAL_MATERIAL, rivalCollisionBody, (float) STEP_SECONDS);
      if (endpoint.collided()) {
        endpointImpact = true;
        trainingRivalContactCount++;
        if (endpoint.impulseApplied()) trainingRivalImpulseCount++;
        astra.setPosition(endpoint.pose().x(), endpoint.pose().y());
        astra.applyCollisionVelocity(endpoint.velocityX(), endpoint.velocityY());
        currentState = astra.snapshot();
        previousState = currentState;
      }
    }
    if (!pairImpactAlreadyResolved && !endpointImpact) return secondaryVehicle.snapshot();

    CollisionSolver.JointPositionResult joint = collisions.resolvePairAndStaticOverlaps(
        new CollisionSolver.Pose(currentState.x(), currentState.y(), currentState.headingDegrees()),
        ASTRA_FOOTPRINT, ASTRA_MASS, rivalCollisionBody, obstacles);
    astra.setPosition(joint.poseA().x(), joint.poseA().y());
    currentState = astra.snapshot();
    previousState = currentState;
    sampler.update(astra.x(), astra.y(), astra.headingDegrees(), (float) STEP_SECONDS);
    secondaryVehicle.applyCollisionState(joint.poseB().x(), joint.poseB().y(),
        joint.poseB().headingDegrees(), rivalCollisionBody.velocityX(),
        rivalCollisionBody.velocityY());
    return secondaryVehicle.snapshot();
  }

  private static List<CollisionSolver.PathPoint> replacePathEndpoint(
      List<CollisionSolver.PathPoint> path, float x, float y) {
    if (path.size() < 2) return path;
    List<CollisionSolver.PathPoint> resolved = new ArrayList<>(path);
    CollisionSolver.PathPoint last = resolved.get(resolved.size() - 1);
    resolved.set(resolved.size() - 1, new CollisionSolver.PathPoint(x, y, last.timeFraction()));
    return resolved;
  }

  /** One shared car-to-cone path for Astra and the optional rival. */
  private CollisionSolver.PairResult resolveCarConeContact(CollisionSolver.Pose start,
      CollisionSolver.Pose candidate, float velocityX, float velocityY, ConeBody cone, float dt) {
    if (!cone.collidableWithCar()
        || !collisions.couldPairCollide(start, candidate, ASTRA_FOOTPRINT, cone.body(), dt)) {
      return null;
    }
    CollisionSolver.PairResult result = collisions.resolvePair(start, candidate, velocityX,
        velocityY, ASTRA_FOOTPRINT, ASTRA_MASS, ASTRA_CONE_MATERIAL, cone.body(), dt);
    if (result.collided()) cone.applyCarImpulse(result);
    return result;
  }

  private static SurfaceState surfaceState(SurfaceSampler sampler) {
    return new SurfaceState(sampler.lateralGrip(), sampler.coastResistance(),
        sampler.engineSpeedLimit(), sampler.grassMask(), sampler.sandMask());
  }

  private static List<ConeBody> createCones(TrackDefinition definition) {
    List<ConeBody> bodies = new ArrayList<>(definition.cones().size());
    for (var placement : definition.cones()) {
      bodies.add(new ConeBody(placement));
    }
    return List.copyOf(bodies);
  }

  private static CollisionSolver.BodyShape astraFootprint() {
    AstraSpriteLayout layout = AstraSpriteLayout.measured();
    float length = layout.visibleLengthWorld(Astra.SteeringPose.STRAIGHT);
    float width = layout.visibleWidthWorld(Astra.SteeringPose.STRAIGHT);
    return new CollisionSolver.BodyShape(length / 2f + 0.5f, width / 2f + 0.5f);
  }

  private static float lerp(float a, float b, float alpha) {
    return a + (b - a) * alpha;
  }
}
