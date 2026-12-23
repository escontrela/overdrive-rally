package com.davidpe.overdriverally.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNotSame;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.Screen;
import com.davidpe.overdriverally.infrastructure.gdx.ScreenFactory;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.screen.ScreenTransitionRequest;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Lightweight integration of the real {@link OverdriveRallyGame} ordering with fake screens and no
 * LibGDX backend. Verifies the OVE-7 rest loop end to end at the composition root: ten-second
 * alternation, Stage 1 never counting, Esc returning to Hall of Fame with a fresh interval, Y
 * winning over a timeout in the same frame, at most one rotation per long tick, and exactly-once
 * disposal. No gameplay rules are exercised.
 */
class AttractFlowTest {

  private static final float INTERVAL = (float) AttractCycle.INTERVAL_SECONDS;
  private static final String WELCOME = "Welcome";
  private static final String HALL_OF_FAME = "HallOfFame";
  private static final String STAGE_1 = "Stage1";
  private static final String SUMMARY = "TrainingSummary";

  private Graphics previousGraphics;

  @BeforeEach
  void installHeadlessGraphics() {
    previousGraphics = Gdx.graphics;
    // Game.setScreen queries width/height; a proxy returning defaults is enough, no GL needed.
    Gdx.graphics =
        (Graphics)
            Proxy.newProxyInstance(
                Graphics.class.getClassLoader(),
                new Class<?>[] {Graphics.class},
                (proxy, method, args) -> defaultValue(method.getReturnType()));
  }

  @AfterEach
  void restoreGraphics() {
    Gdx.graphics = previousGraphics;
  }

  // ---- Unattended alternation --------------------------------------------------------------

  @Test
  void welcomeAndHallOfFameAlternateEveryTenSecondsWithoutInteraction() {
    Harness h = new Harness();
    assertEquals(WELCOME, h.current());

    h.frame(INTERVAL - 0.001f);
    assertEquals(WELCOME, h.current(), "no change before ten full seconds");

    h.frame(0.001f);
    assertEquals(HALL_OF_FAME, h.current());

    h.frame(INTERVAL - 0.001f);
    assertEquals(HALL_OF_FAME, h.current());
    h.frame(0.001f);
    assertEquals(WELCOME, h.current());

    h.frame(INTERVAL);
    assertEquals(HALL_OF_FAME, h.current());
  }

  @Test
  void eachEntryStartsACompleteInterval() {
    Harness h = new Harness();

    h.frame(5.0f); // partially consume the Welcome interval
    h.frame(6.0f); // -> rotation at 11 s; the 1 s excess must not leak into Hall of Fame
    assertEquals(HALL_OF_FAME, h.current());

    h.frame(INTERVAL - 0.01f); // fresh full interval required on Hall of Fame
    assertEquals(HALL_OF_FAME, h.current());
    h.frame(0.01f);
    assertEquals(WELCOME, h.current());
  }

  // ---- Stage 1 never participates ----------------------------------------------------------

  @Test
  void stage1NeitherCountsNorRotatesAndStaysVisibleUntilEsc() {
    Harness h = new Harness();
    h.frame(INTERVAL - 1.0f); // consume most of the Welcome interval

    h.player(ScreenTransitionRequest.START_STAGE_ONE);
    assertEquals(STAGE_1, h.current());
    int screensAfterStage1 = h.factory.created.size();

    // Long frames and repeated ticks in Stage 1: no counting, no transitions.
    h.frame(INTERVAL * 5);
    h.frame(INTERVAL * 5);
    assertEquals(STAGE_1, h.current());
    assertEquals(screensAfterStage1, h.factory.created.size(), "Stage 1 must not create rest screens");

    // Time spent in Stage 1 does not count towards any later interval.
    h.player(ScreenTransitionRequest.EXIT_STAGE_ONE);
    assertEquals(SUMMARY, h.current());
    h.frame(INTERVAL * 10);
    assertEquals(SUMMARY, h.current(), "the report does not auto-rotate");
    h.player(ScreenTransitionRequest.EXIT_TRAINING_SUMMARY);
    assertEquals(HALL_OF_FAME, h.current());
    h.frame(INTERVAL - 0.001f);
    assertEquals(HALL_OF_FAME, h.current(), "fresh ten seconds start on entering Hall of Fame");
    h.frame(0.001f);
    assertEquals(WELCOME, h.current());
  }

  @Test
  void escFromStage1ReturnsToHallOfFameWithFreshInterval() {
    Harness h = new Harness();
    h.player(ScreenTransitionRequest.START_STAGE_ONE);
    h.frame(INTERVAL * 10); // idle inside Stage 1 far beyond ten seconds
    h.player(ScreenTransitionRequest.EXIT_STAGE_ONE);
    assertEquals(SUMMARY, h.current());
    h.player(ScreenTransitionRequest.EXIT_TRAINING_SUMMARY);

    assertEquals(HALL_OF_FAME, h.current());
    h.frame(INTERVAL - 0.001f);
    assertEquals(HALL_OF_FAME, h.current());
    h.frame(0.001f);
    assertEquals(WELCOME, h.current());
  }

  @Test
  void exitingStage1CapturesTheCompletedSessionBeforeShowingHallOfFame() {
    Harness h = new Harness();
    h.player(ScreenTransitionRequest.START_STAGE_ONE);
    h.player(ScreenTransitionRequest.EXIT_STAGE_ONE);
    assertEquals(List.of("capture", "summary"), h.factory.lastExitEvents);
    h.player(ScreenTransitionRequest.EXIT_TRAINING_SUMMARY);
    assertEquals(List.of("capture", "summary", "hall"), h.factory.lastExitEvents,
        "the composition root captures the session before it creates the Hall of Fame view");
  }

  @Test
  void welcomeHallOfFameShortcutOpensTheRestScreenAndEscapeReturnsToWelcome() {
    Harness h = new Harness();
    h.player(ScreenTransitionRequest.OPEN_HALL_OF_FAME);
    assertEquals(HALL_OF_FAME, h.current());
    assertEquals(List.of("hall"), h.factory.lastExitEvents,
        "opening the rest screen does not capture Stage 1 results");

    h.player(ScreenTransitionRequest.EXIT_HALL_OF_FAME);
    assertEquals(WELCOME, h.current());
    assertEquals(2, h.factory.countCreated(WELCOME), "startup Welcome plus the returned screen");
  }

  @Test
  void menuInteractionRestartsTheCompleteRestInterval() {
    ToggleKeys keys = new ToggleKeys();
    Harness h = new Harness(new GameInput(keys));
    h.frame(INTERVAL - 1.0f);
    assertEquals(WELCOME, h.current());

    keys.hold(GameInput.KEY_DOWN);
    h.input.poll();
    h.frame(0.5f); // interaction restarts the interval instead of finishing it
    assertEquals(WELCOME, h.current());

    keys.release();
    h.input.poll();
    h.frame(INTERVAL - 0.6f);
    assertEquals(WELCOME, h.current(), "the restart discarded the earlier elapsed time");
    h.frame(0.2f);
    assertEquals(HALL_OF_FAME, h.current());
  }

  @Test
  void focusLossPausesCurrentScreenOnceToStopScreenOwnedAudio() {
    Harness h = new Harness();
    h.player(ScreenTransitionRequest.START_STAGE_ONE);
    FakeScreen stage = (FakeScreen) h.game.getScreen();

    h.game.focusLost();
    assertTrue(h.game.isSuspended());
    assertEquals(1, stage.pauseCount);
    h.game.focusLost();
    assertEquals(1, stage.pauseCount, "repeated focus-lost notifications must not pause twice");
  }

  // ---- Precedence: a player transition in the same frame wins over the timeout --------------

  @Test
  void yWinsOverTimeoutOnSameFrameFromWelcome() {
    Harness h = new Harness();
    h.frame(INTERVAL - 0.5f); // one more half second would expire the interval
    int hallBefore = h.factory.countCreated(HALL_OF_FAME);

    // The single frame in which the timeout would fire also carries Y (queued before endFrame):
    h.playerFrame(ScreenTransitionRequest.START_STAGE_ONE, 1.0f); // would push elapsed past ten

    assertEquals(STAGE_1, h.current(), "Y must win; the rotated page must not appear");
    assertEquals(hallBefore, h.factory.countCreated(HALL_OF_FAME),
        "no Hall of Fame may be created by the timeout on the Y frame");
    // Stage 1 persists; nothing rotates afterwards either.
    h.frame(INTERVAL * 2);
    assertEquals(STAGE_1, h.current());
  }

  @Test
  void yWinsOverTimeoutOnSameFrameFromHallOfFame() {
    Harness h = new Harness();
    h.frame(INTERVAL); // -> Hall of Fame, fresh interval
    assertEquals(HALL_OF_FAME, h.current());
    h.frame(INTERVAL - 0.5f);
    int welcomeBefore = h.factory.countCreated(WELCOME);

    // The single frame in which the timeout would fire also carries Y:
    h.playerFrame(ScreenTransitionRequest.START_STAGE_ONE, 1.0f);

    assertEquals(STAGE_1, h.current(), "Y must win over rotation to Welcome");
    assertEquals(welcomeBefore, h.factory.countCreated(WELCOME),
        "no Welcome may be created by the timeout on the Y frame");
    h.frame(INTERVAL * 2);
    assertEquals(STAGE_1, h.current(), "no Welcome rotation afterwards");
  }

  @Test
  void exactlyOnTimeoutWithYStillGoesToStage1() {
    Harness h = new Harness();
    assertEquals(WELCOME, h.current());
    int hallBefore = h.factory.countCreated(HALL_OF_FAME);

    // A frame whose delta lands exactly on the threshold, but Y in the same frame wins:
    h.playerFrame(ScreenTransitionRequest.START_STAGE_ONE, INTERVAL);

    assertEquals(STAGE_1, h.current(), "Y in the exact timeout frame goes to Stage 1");
    assertEquals(hallBefore, h.factory.countCreated(HALL_OF_FAME),
        "the page the timer would have shown must not appear");
  }

  // ---- Long ticks --------------------------------------------------------------------------

  @Test
  void aSingleLongTickRotatesAtMostOnceAndRestartsTheInterval() {
    Harness h = new Harness();
    int createdBefore = h.factory.created.size();

    h.frame(INTERVAL * 100); // enormous stall
    assertEquals(HALL_OF_FAME, h.current());
    assertEquals(createdBefore + 1, h.factory.created.size(), "exactly one new screen, no cascade");

    h.frame(INTERVAL - 0.001f);
    assertEquals(HALL_OF_FAME, h.current(), "no leftover time from the long tick");
    h.frame(0.001f);
    assertEquals(WELCOME, h.current());
  }

  // ---- Full repeated flow + resources ------------------------------------------------------

  @Test
  void repeatedYEscCycleLeavesNoStaleStateAndDisposesEachScreenOnce() {
    Harness h = new Harness();

    for (int i = 0; i < 3; i++) {
      h.player(ScreenTransitionRequest.START_STAGE_ONE);
      assertEquals(STAGE_1, h.current());
      h.player(ScreenTransitionRequest.EXIT_STAGE_ONE);
      assertEquals(SUMMARY, h.current());
      h.player(ScreenTransitionRequest.EXIT_TRAINING_SUMMARY);
      assertEquals(HALL_OF_FAME, h.current());
    }

    // Every replaced screen disposed exactly once; current still alive.
    for (FakeScreen s : h.factory.created) {
      assertEquals(s == h.game.getScreen() ? 0 : 1, s.disposeCount, s.name + " disposal");
    }
    Screen current = h.game.getScreen();
    h.game.dispose();
    assertEquals(1, ((FakeScreen) current).disposeCount, "active screen disposed once on shutdown");
  }

  @Test
  void playerTransitionReplacesScreenAndDisposesOutgoingOnce() {
    Harness h = new Harness();
    FakeScreen welcome = (FakeScreen) h.game.getScreen();
    h.player(ScreenTransitionRequest.START_STAGE_ONE);
    assertNotSame(welcome, h.game.getScreen());
    assertEquals(1, welcome.disposeCount);
    assertEquals(STAGE_1, h.current());
  }

  // ---- harness -----------------------------------------------------------------------------

  private static final class Harness {
    final GameInput input;
    final FakeScreenFactory factory;
    final OverdriveRallyGame game;

    Harness() {
      this(new GameInput(new GameInput.KeyState() {
        @Override public boolean pressed(int key) { return false; }
        @Override public boolean justPressed(int key) { return false; }
      }));
    }

    Harness(GameInput input) {
      this.input = input;
      factory = new FakeScreenFactory(input);
      game = new OverdriveRallyGame(input, factory);
      game.create();
    }

    String current() {
      return ((FakeScreen) game.getScreen()).name;
    }

    /** One frame carrying a player transition, applied before the timeout. */
    void player(ScreenTransitionRequest request) {
      game.requestTransition(request);
      game.endFrame(0f);
    }

    /** A single frame that both carries a player transition and has timeout delta. */
    void playerFrame(ScreenTransitionRequest request, float delta) {
      game.requestTransition(request);
      game.endFrame(delta);
    }

    void frame(float delta) {
      game.endFrame(delta);
    }
  }

  /** Creates fake screens; no LibGDX context. */
  private static final class FakeScreenFactory extends ScreenFactory {
    final List<FakeScreen> created = new ArrayList<>();
    final List<String> lastExitEvents = new ArrayList<>();

    FakeScreenFactory(GameInput input) {
      super(input, request -> {});
    }

    int countCreated(String name) {
      int n = 0;
      for (FakeScreen s : created) { if (s.name.equals(name)) n++; }
      return n;
    }

    @Override public Screen createWelcomeScreen() { return track(new FakeScreen(WELCOME)); }
    @Override public Screen createTrackScreen(TrackSession session) { return track(new FakeScreen(STAGE_1)); }
    @Override public boolean captureTrainingResult(TrackSession session) {
      lastExitEvents.add("capture");
      return false;
    }
    @Override public Screen createTrainingSummaryScreen(TrackSession session) {
      lastExitEvents.add("summary");
      return track(new FakeScreen(SUMMARY));
    }
    @Override public boolean isEnteringTrainingInitials() { return false; }
    @Override public Screen createHallOfFameScreen() {
      lastExitEvents.add("hall");
      return track(new FakeScreen(HALL_OF_FAME));
    }

    private Screen track(FakeScreen screen) {
      created.add(screen);
      return screen;
    }
  }

  private static final class ToggleKeys implements GameInput.KeyState {
    private final java.util.Set<Integer> held = new java.util.HashSet<>();
    void hold(int key) { held.add(key); }
    void release() { held.clear(); }
    @Override public boolean pressed(int key) { return held.contains(key); }
    @Override public boolean justPressed(int key) { return false; }
  }

  /** Trivial {@link Screen}; counts disposal. */
  private static final class FakeScreen implements Screen {
    final String name;
    int disposeCount;
    int pauseCount;

    FakeScreen(String name) {
      this.name = name;
    }

    @Override public void show() {}
    @Override public void render(float delta) {}
    @Override public void resize(int width, int height) {}
    @Override public void pause() { pauseCount++; }
    @Override public void resume() {}
    @Override public void hide() {}
    @Override public void dispose() { disposeCount++; }
  }

  private static Object defaultValue(Class<?> type) {
    if (!type.isPrimitive()) {
      return null;
    }
    if (type == boolean.class) {
      return false;
    }
    if (type == void.class) {
      return null;
    }
    if (type == char.class) {
      return '\0';
    }
    if (type == byte.class) {
      return (byte) 0;
    }
    if (type == short.class) {
      return (short) 0;
    }
    if (type == int.class) {
      return 0;
    }
    if (type == long.class) {
      return 0L;
    }
    if (type == float.class) {
      return 0f;
    }
    return 0.0; // double
  }
}
