package com.davidpe.overdriverally.application;

import com.badlogic.gdx.Game;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Screen;
import com.davidpe.overdriverally.application.track.PlayableCircuit;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.TrackScenePlan;
import com.davidpe.overdriverally.infrastructure.gdx.screen.LoadingScreen;
import java.util.function.Supplier;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import com.davidpe.overdriverally.infrastructure.gdx.ScreenFactory;
import com.davidpe.overdriverally.infrastructure.gdx.VideoDisplaySettings;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.screen.ScreenTransitionRequest;
import com.davidpe.overdriverally.infrastructure.gdx.screen.TrackScreen;

/**
 * LibGDX composition root; owns the active screen lifecycle.
 *
 * <p>Input is polled once per frame before rendering. Screens never replace themselves; they
 * request a {@link ScreenTransitionRequest}, which is applied <b>at the end of the frame</b> so a
 * screen is never disposed mid-render. Replacing a screen disposes the outgoing one exactly once
 * and resets shared input so no key held across the transition leaks into the new screen. On
 * shutdown the active screen is disposed exactly once. No race results or records are created.
 *
 * <p>OVE-7 arcade rest: an {@link AttractCycle} alternates Welcome ↔ Hall of Fame every
 * {@value AttractCycle#INTERVAL_SECONDS} seconds without interaction. Each entry to a rest screen
 * starts a complete interval, and any held/pressed menu key restarts it so navigation never rotates
 * under the player; Stage 1 never counts nor rotates and stays visible until Esc, which
 * shows the frozen Training summary, then Hall of Fame with a fresh interval. Per frame, a player transition (e.g. Y starting
 * Stage 1) is applied first and, if applied, the timeout is not applied that frame; a single
 * attraction change happens at most once per frame. No pause, no visible timer.
 */
public final class OverdriveRallyGame extends Game {

  private final GameInput input;
  private final ScreenFactory screenFactory;
  private final boolean asyncLoading;
  private boolean circuitsReady;
  private final AttractCycle attractCycle = new AttractCycle();
  private TrackSession session;
  private final SessionSuspension suspension;
  private ScreenTransitionRequest pendingTransition;
  private VideoDisplaySettings.ApplyResult startupVideoRestoreResult;
  /** Current rest page, or {@code null} while Stage 1 is shown; the timer only advances in rest. */
  private AttractCycle.Page restPage;

  public OverdriveRallyGame() {
    this(new GameInput());
  }

  /** Test seam with a supplied input source; no native library is touched by this class. */
  public OverdriveRallyGame(GameInput input) {
    this(input, null);
  }

  /** Test seam with a supplied input source and screen factory. */
  public OverdriveRallyGame(GameInput input, ScreenFactory screenFactory) {
    this.input = input;
    // Injected legacy headless factories deliberately retain their synchronous test seam.
    this.asyncLoading = screenFactory == null;
    this.screenFactory = screenFactory != null ? screenFactory
        : new ScreenFactory(input, this::requestTransition, this::advanceDriving, this::isSuspended);
    this.suspension = new SessionSuspension(() -> {
      input.suspend();
      if (session != null) {
        session.pause();
      }
    });
  }

  @Override
  public void create() {
    startupVideoRestoreResult = screenFactory.restoreVideoSettings();
    screenFactory.restoreCameraDistance();
    screenFactory.restoreCarSelection();
    // OVE-184: the gamepad backend needs the LibGDX context, so it is attached here, before the
    // first poll; a native failure only disables the controller side and keeps keyboard/mouse.
    input.initializeControllers();
    screenFactory.restoreControllerSettings();
    showWelcomeScreen();
  }

  /** Lifecycle pause (LWJGL3): suspends driving. Focus loss and pause are separate reasons. */
  @Override
  public void pause() {
    super.pause();
    suspension.pause();
    synchronizeStageAudioSuspension();
  }

  /** Lifecycle resume (LWJGL3): resumes only when not also focus-lost. */
  @Override
  public void resume() {
    super.resume();
    suspension.resume();
    synchronizeStageAudioSuspension();
  }

  /** Window focus lost (LWJGL3): suspends driving while navigation keys keep priority. */
  public void focusLost() {
    boolean wasSuspended = suspension.isSuspended();
    suspension.focusLost();
    synchronizeStageAudioSuspension();
    if (!wasSuspended && suspension.isSuspended() && getScreen() != null) {
      // LibGDX lifecycle pause is not guaranteed on desktop focus changes; notify the active
      // screen so screen-owned one-shot audio stops immediately while input is neutralized.
      getScreen().pause();
    }
  }

  /** Window focus gained (LWJGL3): resumes only when not also paused. */
  public void focusGained() {
    suspension.focusGained();
    synchronizeStageAudioSuspension();
  }

  /** True while the driving session is suspended (focus lost or paused). */
  public boolean isSuspended() {
    return suspension.isSuspended();
  }

  private void synchronizeStageAudioSuspension() {
    if (getScreen() instanceof TrackScreen stage) {
      stage.setSessionAudioSuspended(suspension.isSuspended());
    }
  }

  /** The Stage 1 driving session (owned here so suspension can pause it; OVE-24 renders it). */
  public TrackSession session() {
    return session;
  }

  /** True once right after a resume; the render loop must discard that frame's delta. */
  public boolean discardNextDelta() {
    return suspension.discardNextDelta();
  }

  /** Consumes the discard flag (call after discarding the delta). */
  public void clearDiscardNextDelta() {
    suspension.clearDiscardNextDelta();
  }

  /**
   * Advances the driving session by one frame from the currently-sampled input. Does nothing while
   * suspended; discards the first delta after a resume (never simulating inactive time). OVE-24
   * calls this once per frame from TrackScreen — not from every screen, and never duplicating the
   * step.
   */
  public void advanceDriving(double deltaSeconds) {
    if (session == null || isSuspended()) {
      return;
    }
    if (discardNextDelta()) {
      clearDiscardNextDelta();
      return;
    }
    session.step(input.drivingActions(), deltaSeconds);
  }

  @Override
  public void render() {
    input.poll();
    super.render();
    endFrame(Gdx.graphics != null ? Gdx.graphics.getDeltaTime() : 0f);
  }

  /**
   * End of frame, in priority order: first apply a pending player transition, then advance the
   * attraction loop. A player transition applied this frame suppresses the timeout for this frame.
   */
  void endFrame(float deltaSeconds) {
    if(getScreen() instanceof LoadingScreen<?> loading){
      loading.finishAtFrameEnd();
      return;
    }
    if (restPage != null && input.hasMenuInteraction()) {
      // OVE-117: navigating a rest page is interaction; never rotate under the player's hands.
      attractCycle.enter(restPage);
    }
    if (applyPendingTransition()) {
      return;
    }
    applyAttractionTransition(deltaSeconds);
  }

  @Override
  public void dispose() {
    Screen activeScreen = getScreen();
    super.dispose();
    if (activeScreen != null) {
      activeScreen.dispose();
    }
  }

  /** Records at most one transition per frame; first request wins. */
  void requestTransition(ScreenTransitionRequest request) {
    if (pendingTransition == null) {
      pendingTransition = request;
    }
  }

  /**
   * Applies the single pending transition, if any.
   *
   * @return {@code true} when a screen was replaced, so attraction must not also rotate this frame
   */
  private boolean applyPendingTransition() {
    ScreenTransitionRequest request = pendingTransition;
    pendingTransition = null;
    if (request == null) {
      return false;
    }
    switch (request) {
      case OPEN_PRACTICE_SETUP -> {
        restPage = null;
        showCircuitSelector(screenFactory::createPracticeSetupScreen);
      }
      case EXIT_PRACTICE_SETUP -> { screenFactory.cancelPracticeSetup(); showWelcomeScreen(); }
      case START_STAGE_ONE -> showStage1Screen();
      case OPEN_DUEL_SETUP -> {
        restPage = null;
        showCircuitSelector(screenFactory::createDuelSetupScreen);
      }
      case OPEN_DUEL_BRIEFING -> showScreen(screenFactory.createDuelBriefingScreen());
      case CANCEL_DUEL_BRIEFING -> showScreen(screenFactory.resumeDuelSetupScreen());
      case START_DUEL -> {
        restPage = null;
        if(asyncLoading) loadTrack("PREPARING DUEL",screenFactory.prepareDuelSession(),screenFactory::createDuelTrackScreen);
        else {session = screenFactory.createDuelSession();showScreen(screenFactory.createDuelTrackScreen(session));}
      }
      case SHOW_DUEL_RESULT -> {
        restPage = null;
        showScreen(screenFactory.createDuelResultScreen(session));
      }
      case EXIT_DUEL -> showWelcomeScreen();
      case OPEN_SIMPLE_RACE_SETUP -> { restPage = null; showCircuitSelector(screenFactory::createSimpleRaceSetupScreen); }
      case OPEN_RACE_BRIEFING -> showScreen(screenFactory.createRaceBriefingScreen());
      case CANCEL_RACE_BRIEFING -> showScreen(screenFactory.resumeSimpleRaceSetupScreen());
      case START_QUALIFYING -> {
        restPage = null;
        if(asyncLoading) loadTrack("PREPARING QUALIFYING",screenFactory.prepareQualifyingSession(),screenFactory::createSimpleRaceTrackScreen);
        else {session = screenFactory.createQualifyingSession();showScreen(screenFactory.createSimpleRaceTrackScreen(session));}
      }
      case START_SIMPLE_RACE -> {
        restPage = null;
        if(asyncLoading) loadTrack("PREPARING RACE",screenFactory.prepareSimpleRaceSession(),screenFactory::createSimpleRaceTrackScreen);
        else {session = screenFactory.createSimpleRaceSession();showScreen(screenFactory.createSimpleRaceTrackScreen(session));}
      }
      case SHOW_SIMPLE_RACE_RESULT -> {
        restPage = null; showScreen(screenFactory.createSimpleRaceResultScreen(session));
      }
      case EXIT_SIMPLE_RACE -> showWelcomeScreen();
      case OPEN_SETTINGS -> showVideoSettingsScreen();
      case OPEN_WORKSHOP -> showWorkshopScreen();
      case OPEN_HALL_OF_FAME -> showHallOfFameScreen();
      case EXIT_WORKSHOP -> showWelcomeScreen();
      case EXIT_SETTINGS -> showWelcomeScreen();
      case EXIT_HALL_OF_FAME -> showWelcomeScreen();
      case HALL_OF_FAME_ENTRY_SAVED -> showHallOfFameScreen();
      // Leaving Training captures the best fully completed lap once, then shows the frozen summary.
      case EXIT_STAGE_ONE -> {
        screenFactory.captureTrainingResult(session);
        restPage = null;
        showScreen(screenFactory.createTrainingSummaryScreen(session));
      }
      case EXIT_TRAINING_SUMMARY -> showHallOfFameScreen();
    }
    return true;
  }

  /**
   * Advances the attraction loop once; only active while a rest page is visible. A rotation
   * materialises the other rest screen, which re-enters the cycle with a complete new interval.
   */
  private void applyAttractionTransition(float deltaSeconds) {
    if (restPage == null) {
      return; // Stage 1: no counting and no transitions.
    }
    attractCycle.tick(deltaSeconds).ifPresent(this::showRestPage);
  }

  private void showRestPage(AttractCycle.Page page) {
    if (page == AttractCycle.Page.WELCOME) {
      showWelcomeScreen();
    } else {
      showHallOfFameScreen();
    }
  }

  /** Shows Welcome and starts a complete rest interval. */
  private void showWelcomeScreen() {
    restPage = AttractCycle.Page.WELCOME;
    attractCycle.enter(AttractCycle.Page.WELCOME);
    showScreen(screenFactory.createWelcomeScreen());
  }

  /** Shows Hall of Fame and starts a complete rest interval. */
  private void showHallOfFameScreen() {
    boolean enteringInitials = screenFactory.isEnteringTrainingInitials();
    restPage = enteringInitials ? null : AttractCycle.Page.HALL_OF_FAME;
    if (!enteringInitials) attractCycle.enter(AttractCycle.Page.HALL_OF_FAME);
    showScreen(screenFactory.createHallOfFameScreen());
  }

  /** Shows Stage 1 with a fresh session; the rest timer neither counts nor rotates until Esc. */
  private void showStage1Screen() {
    restPage = null;
    if(asyncLoading) loadTrack("PREPARING CIRCUIT",screenFactory.preparePracticeSession(),screenFactory::createTrackScreen);
    else {session = screenFactory.createPracticeSession();showScreen(screenFactory.createTrackScreen(session));}
  }

  /** First selector entry also warms the immutable circuit registry away from the render thread. */
  private void showCircuitSelector(Supplier<Screen> selector){
    if(!asyncLoading||circuitsReady){showScreen(selector.get());return;}
    load("PREPARING CIRCUITS",PlayableCircuit::production,ready->{
      circuitsReady=true;showScreen(selector.get());
    });
  }

  private record LoadedTrack(TrackSession session,TrackScenePlan scene){}

  private void loadTrack(String detail,ScreenFactory.SessionPreparation preparation,
      BiFunction<TrackSession,TrackScenePlan,Screen> screen){
    session=null;
    load(detail,()->{
      var prepared=preparation.build().get();
      return new LoadedTrack(prepared,TrackScenePlan.prepare(prepared));
    },ready->{
      preparation.activate().accept(ready.session());
      Screen next=screen.apply(ready.session(),ready.scene());
      session=ready.session();
      showScreen(next);
    });
  }

  /** Reusable async transition; only the completion callback may create native screen resources. */
  private <T> void load(String detail,Supplier<T> preparation,Consumer<T> completion){
    restPage=null;
    showScreen(new LoadingScreen<>(input,detail,preparation,completion,this::showWelcomeScreen));
  }

  /** Shows the Workshop without entering a race and pauses the rest timer while it is open. */
  private void showWorkshopScreen() {
    restPage = null;
    showScreen(screenFactory.createWorkshopScreen());
  }

  /** Shows Settings without entering a race and pauses the rest timer while it is open. */
  private void showVideoSettingsScreen() {
    restPage = null;
    showScreen(screenFactory.createVideoSettingsScreen());
  }

  /** Sets the new screen, disposes the outgoing one exactly once, resets input. */
  private void showScreen(Screen nextScreen) {
    Screen previousScreen = getScreen();
    setScreen(nextScreen);
    if (previousScreen != null) {
      previousScreen.dispose();
    }
    input.reset();
  }
}
