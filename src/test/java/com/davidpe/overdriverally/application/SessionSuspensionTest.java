package com.davidpe.overdriverally.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.Screen;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.player.SurfaceSampler;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackSurface;
import com.davidpe.overdriverally.infrastructure.gdx.ScreenFactory;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.screen.ScreenTransitionRequest;
import java.lang.reflect.Proxy;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** OVE-23: suspension coordination (focus + pause reasons), neutral rearm and delta discard. */
class SessionSuspensionTest {

  private static final DrivingActions THROTTLE = new DrivingActions(1f, 0f, 0f, false);

  private Graphics previousGraphics;

  @BeforeEach
  void installHeadlessGraphics() {
    previousGraphics = Gdx.graphics;
    Gdx.graphics = (Graphics) Proxy.newProxyInstance(Graphics.class.getClassLoader(),
        new Class<?>[] {Graphics.class},
        (proxy, method, args) -> defaultValue(method.getReturnType()));
  }

  @AfterEach
  void restoreGraphics() {
    Gdx.graphics = previousGraphics;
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
    return 0.0;
  }

  /** Simulated keyboard; only held state is needed (driving keys are held-only). */
  private static final class FakeKeys implements GameInput.KeyState {
    final boolean[] down = new boolean[Input.Keys.MAX_KEYCODE + 1];
    void hold(int... keys) { for (int k : keys) down[k] = true; }
    void release(int... keys) { for (int k : keys) down[k] = false; }
    @Override public boolean pressed(int key) { return down[key]; }
    @Override public boolean justPressed(int key) { return false; }
  }

  private static final class Rig {
    final FakeKeys keys = new FakeKeys();
    final GameInput input = new GameInput(keys);
    final Astra astra = new Astra(TrackDefinition.FIRST_CIRCUIT.spawn().position().x(),
        TrackDefinition.FIRST_CIRCUIT.spawn().position().y());
    final Stage1Session session;
    final SessionSuspension suspension;

    Rig() {
      astra.setHeadingDegrees(TrackDefinition.FIRST_CIRCUIT.spawn().orientationDegrees());
      session = new Stage1Session(astra,
          new SurfaceSampler(new TrackSurface(PracticeTrack.FIRST_CIRCUIT)));
      suspension = new SessionSuspension(() -> { input.suspend(); session.pause(); });
    }
  }

  @Test
  void focusLostSuspendsAndNeutralizesDriving() {
    Rig rig = new Rig();
    rig.keys.hold(GameInput.KEY_ACCELERATE_W, GameInput.KEY_HANDBRAKE);
    rig.input.poll();
    assertEquals(1f, rig.input.drivingActions().throttle());
    assertTrue(rig.input.drivingActions().handbrake());

    rig.suspension.focusLost();
    assertTrue(rig.suspension.isSuspended());
    assertTrue(rig.suspension.isFocusLost());
    assertFalse(rig.suspension.isPaused());

    rig.input.poll();
    assertEquals(0f, rig.input.drivingActions().throttle(), "actions released");
    assertFalse(rig.input.drivingActions().handbrake());
    assertTrue(rig.input.neutralRequired());
  }

  @Test
  void suspendEmptiesSessionAccumulator() {
    Rig rig = new Rig();
    rig.session.step(THROTTLE, 1.0 / 240.0); // partial step -> leftover accumulator
    assertTrue(rig.session.alpha() > 0f);

    rig.suspension.focusLost();
    assertEquals(0f, rig.session.alpha(), 0f, "accumulator emptied on suspend");
  }

  @Test
  void regainWithHeldKeyDoesNotRearm() {
    Rig rig = new Rig();
    rig.keys.hold(GameInput.KEY_ACCELERATE_W);
    rig.input.poll();
    assertEquals(1f, rig.input.drivingActions().throttle());

    rig.suspension.focusLost();
    rig.suspension.focusGained();
    assertFalse(rig.suspension.isSuspended());

    rig.input.poll();
    assertEquals(0f, rig.input.drivingActions().throttle(), "still neutralized");
    assertTrue(rig.input.neutralRequired(), "W still held -> not neutral");
  }

  @Test
  void releasingOneAliasIsNotNeutralThenNeutralSampleRearms() {
    Rig rig = new Rig();
    rig.keys.hold(GameInput.KEY_ACCELERATE_W, GameInput.KEY_ACCELERATE_UP);
    rig.input.poll();
    assertEquals(1f, rig.input.drivingActions().throttle());

    rig.suspension.focusLost();

    // release W while UP is still held: NOT a neutral sample
    rig.keys.release(GameInput.KEY_ACCELERATE_W);
    rig.input.poll();
    assertTrue(rig.input.neutralRequired(), "UP still held -> not neutral");

    // release UP: neutral sample -> rearm
    rig.keys.release(GameInput.KEY_ACCELERATE_UP);
    rig.input.poll();
    assertFalse(rig.input.neutralRequired());

    // fresh press drives again
    rig.keys.hold(GameInput.KEY_ACCELERATE_W);
    rig.input.poll();
    assertEquals(1f, rig.input.drivingActions().throttle());
  }

  @Test
  void pauseAndFocusInterleaveWithoutPrematureResume() {
    Rig rig = new Rig();
    rig.suspension.pause();
    assertTrue(rig.suspension.isSuspended());

    rig.suspension.focusLost();
    assertTrue(rig.suspension.isSuspended());

    rig.suspension.focusGained();
    assertTrue(rig.suspension.isSuspended(), "still paused");

    rig.suspension.resume();
    assertFalse(rig.suspension.isSuspended());
    assertTrue(rig.suspension.discardNextDelta(), "resume flags delta discard");
  }

  @Test
  void firstLongDeltaAfterResumeIsDiscarded() {
    Rig rig = new Rig();
    rig.suspension.pause();
    rig.suspension.resume();
    assertTrue(rig.suspension.discardNextDelta());

    float before = rig.session.astra().y();
    // simulate the render loop consuming the discard flag
    rig.input.poll();
    double delta = 5.0;
    if (rig.suspension.discardNextDelta()) {
      rig.suspension.clearDiscardNextDelta();
      delta = 0.0;
    }
    if (!rig.suspension.isSuspended()) {
      rig.session.step(rig.input.drivingActions(), delta);
    }
    assertEquals(before, rig.session.astra().y(), 0f, "inactive time not simulated");
    assertFalse(rig.suspension.discardNextDelta());
  }

  @Test
  void escKeepsPriorityDuringSuspension() {
    Rig rig = new Rig();
    rig.keys.hold(GameInput.KEY_EXIT);
    rig.input.poll();
    assertTrue(rig.input.justPressed(GameInput.KEY_EXIT));

    rig.suspension.focusLost(); // suspend neutralizes driving, not edge keys
    assertTrue(rig.input.justPressed(GameInput.KEY_EXIT), "Esc edge survives suspension");
  }

  @Test
  void gameRoutesFocusAndPauseToSuspension() {
    OverdriveRallyGame game = new OverdriveRallyGame(new GameInput(new FakeKeys()));
    game.focusLost();
    assertTrue(game.isSuspended());
    game.focusGained();
    assertFalse(game.isSuspended());
    game.pause();
    assertTrue(game.isSuspended());
    game.resume();
    assertFalse(game.isSuspended());
  }

  /** Polls input then advances via the production {@link OverdriveRallyGame#advanceDriving}. */
  private static void frame(GameInput input, OverdriveRallyGame game, double delta) {
    input.poll();
    game.advanceDriving(delta);
  }

  /** Builds a game and starts Stage 1 (Y), so a fresh production session exists. */
  private static OverdriveRallyGame startedGame(GameInput input) {
    OverdriveRallyGame game = new OverdriveRallyGame(input, new FakeScreenFactory(input));
    game.requestTransition(ScreenTransitionRequest.START_STAGE_ONE);
    game.endFrame(0f);
    return game;
  }

  private static final class FakeScreenFactory extends ScreenFactory {
    FakeScreenFactory(GameInput input) {
      super(input, request -> {});
    }
    @Override public Screen createStage1Screen(Stage1Session session) {
      return new FakeScreen();
    }
  }

  private static final class FakeScreen implements Screen {
    @Override public void show() {}
    @Override public void render(float delta) {}
    @Override public void resize(int width, int height) {}
    @Override public void pause() {}
    @Override public void resume() {}
    @Override public void hide() {}
    @Override public void dispose() {}
  }

  @Test
  void productionPathNeutralizesAndEmptiesAccumulatorOnFocusLost() {
    GameInput input = new GameInput(new FakeKeys());
    OverdriveRallyGame game = startedGame(input);

    game.session().step(THROTTLE, 1.0 / 240.0); // partial step -> leftover accumulator
    assertTrue(game.session().alpha() > 0f);

    game.focusLost();
    assertTrue(game.isSuspended());
    assertTrue(input.neutralRequired(), "controls neutralized on focus loss");
    assertEquals(0f, game.session().alpha(), 0f, "accumulator emptied on focus loss");
  }

  @Test
  void productionPathDiscardsFirstDeltaAndSkipsStepsWhileSuspended() {
    FakeKeys keys = new FakeKeys();
    GameInput input = new GameInput(keys);
    OverdriveRallyGame game = startedGame(input);
    keys.hold(GameInput.KEY_ACCELERATE_W);

    game.focusLost();
    game.focusGained();
    assertTrue(game.discardNextDelta(), "resume flags delta discard");
    assertTrue(input.neutralRequired(), "W still held -> not neutral");

    // while suspended, the render loop must not simulate steps
    game.focusLost();
    float before = game.session().astra().y();
    frame(input, game, 1.0 / 60.0);
    assertEquals(before, game.session().astra().y(), 0f, "no steps while suspended");

    // resume: first long frame's delta is discarded, so no time jump
    game.focusGained();
    float beforeResume = game.session().astra().y();
    frame(input, game, 5.0);
    assertEquals(beforeResume, game.session().astra().y(), 0f, "inactive time not simulated");

    // neutral sample then a fresh press -> driving resumes
    keys.release(GameInput.KEY_ACCELERATE_W);
    frame(input, game, 1.0 / 60.0);
    assertFalse(input.neutralRequired());
    keys.hold(GameInput.KEY_ACCELERATE_W);
    float beforeDrive = game.session().astra().x();
    frame(input, game, 1.0 / 60.0);
    assertTrue(game.session().astra().x() < beforeDrive, "drives again after neutral rearm");
  }
}
