package com.davidpe.overdriverally.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.Screen;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import com.davidpe.overdriverally.infrastructure.gdx.ScreenFactory;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.screen.ScreenTransitionRequest;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** OVE-24: fresh session per Y entry and production wiring, via a seam (no GL rendering). */
class Stage1DrivingIntegrationTest {

  private static final DrivingActions THROTTLE = new DrivingActions(1f, 0f, 0f, false);

  /** Stage 1 spawn, derived from the authoritative definition (scaled with the route). */
  private static final TrackPoint SPAWN = TrackDefinition.FIRST_CIRCUIT.spawn().position();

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

  @Test
  void newEntryCreatesFreshSessionAtSpawn() {
    Harness h = new Harness();
    h.startStage1();
    TrackSession first = h.game.session();
    assertNotNull(first);

    first.step(THROTTLE, 1.0 / 60.0); // the fresh session is drivable
    assertTrue(first.astra().x() < SPAWN.x(), "car moved west from spawn");

    h.exitStage1();
    h.startStage1();
    TrackSession second = h.game.session();
    assertNotSame(first, second, "a new Y creates a fresh session, not a reused one");

    assertEquals(SPAWN.x(), second.astra().x(), 1e-2f);
    assertEquals(SPAWN.y(), second.astra().y(), 1e-2f);
    assertEquals(0f, second.astra().velocityX(), 0f);
    assertEquals(0f, second.astra().velocityY(), 0f);
    assertEquals(0f, second.astra().wheelAngleDegrees(), 0f, "straight wheels");
    assertEquals(0f, second.alpha(), 0f, "no leftover accumulator");
  }

  @Test
  void threeCyclesEachCreateFreshSession() {
    Harness h = new Harness();
    List<TrackSession> sessions = new ArrayList<>();
    for (int i = 0; i < 3; i++) {
      h.startStage1();
      sessions.add(h.game.session());
      h.exitStage1();
    }
    assertEquals(3, sessions.size());
    for (TrackSession s : sessions) {
      assertEquals(SPAWN.x(), s.astra().x(), 1e-2f);
      assertEquals(SPAWN.y(), s.astra().y(), 1e-2f);
      assertEquals(0f, s.astra().velocityY(), 0f);
      assertEquals(0f, s.astra().wheelAngleDegrees(), 0f);
    }
    assertNotSame(sessions.get(0), sessions.get(1));
    assertNotSame(sessions.get(1), sessions.get(2));
  }

  private static final class Harness {
    final GameInput input;
    final OverdriveRallyGame game;

    Harness() {
      input = new GameInput(new GameInput.KeyState() {
        @Override public boolean pressed(int key) { return false; }
        @Override public boolean justPressed(int key) { return false; }
      });
      game = new OverdriveRallyGame(input, new FakeScreenFactory(input));
      game.create();
    }

    void startStage1() {
      game.requestTransition(ScreenTransitionRequest.START_STAGE_ONE);
      game.endFrame(0f);
    }

    void exitStage1() {
      game.requestTransition(ScreenTransitionRequest.EXIT_STAGE_ONE);
      game.endFrame(0f);
      game.requestTransition(ScreenTransitionRequest.EXIT_TRAINING_SUMMARY);
      game.endFrame(0f);
    }
  }

  private static final class FakeScreenFactory extends ScreenFactory {
    FakeScreenFactory(GameInput input) {
      super(input, request -> {});
    }
    @Override public Screen createWelcomeScreen() { return new FakeScreen(); }
    @Override public Screen createTrackScreen(TrackSession session) { return new FakeScreen(); }
    @Override public Screen createHallOfFameScreen() { return new FakeScreen(); }
    @Override public Screen createTrainingSummaryScreen(TrackSession session) { return new FakeScreen(); }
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
}
