package com.davidpe.overdriverally.application;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.Screen;
import com.davidpe.overdriverally.infrastructure.gdx.ScreenFactory;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.screen.ScreenTransitionRequest;
import java.lang.reflect.Proxy;
import java.util.HashSet;
import java.util.Set;

/**
 * TEMPORARY OVE-25 driving-sequence harness (outside src; no permanent QA mode, no GL).
 * Drives the REAL OverdriveRallyGame / Stage1Session / GameInput through three Y -> drive -> Esc ->
 * Hall -> Y cycles with a scripted keyboard, and logs objective numeric results for the root matrix.
 * It does NOT substitute the physical focus smoke nor the PO feel evaluation.
 */
public final class Ove25DrivingSequenceHarness {

  static final class ScriptedKeys implements GameInput.KeyState {
    final Set<Integer> down = new HashSet<>();
    final Set<Integer> edge = new HashSet<>();
    void press(int... ks) { for (int k : ks) if (down.add(k)) edge.add(k); }
    void release(int... ks) { for (int k : ks) down.remove(k); }
    void clearEdges() { edge.clear(); }
    @Override public boolean pressed(int k) { return down.contains(k); }
    @Override public boolean justPressed(int k) { return edge.contains(k); }
  }

  static final class FakeFactory extends ScreenFactory {
    FakeFactory(GameInput input) { super(input, r -> {}); }
    @Override public Screen createWelcomeScreen() { return new FakeScreen(); }
    @Override public Screen createStage1Screen(Stage1Session s) { return new FakeScreen(); }
    @Override public Screen createHallOfFameScreen() { return new FakeScreen(); }
  }

  static final class FakeScreen implements Screen {
    @Override public void show() {}
    @Override public void render(float d) {}
    @Override public void resize(int w, int h) {}
    @Override public void pause() {}
    @Override public void resume() {}
    @Override public void hide() {}
    @Override public void dispose() {}
  }

  static OverdriveRallyGame game;
  static ScriptedKeys keys;
  static GameInput input;

  public static void main(String[] args) {
    Gdx.graphics = (Graphics) Proxy.newProxyInstance(Graphics.class.getClassLoader(),
        new Class<?>[] {Graphics.class}, (p, m, a) -> def(m.getReturnType()));

    keys = new ScriptedKeys();
    input = new GameInput(keys);
    game = new OverdriveRallyGame(input, new FakeFactory(input));
    game.create();

    System.out.println("OVE25_SEQUENCE_BEGIN");
    for (int cycle = 1; cycle <= 3; cycle++) {
      System.out.println("CYCLE " + cycle + " START");
      start();
      drive();
      exit();
      System.out.println("CYCLE " + cycle + " END");
    }
    determinism();
    System.out.println("OVE25_SEQUENCE_END");
  }

  static void start() {
    game.requestTransition(ScreenTransitionRequest.START_STAGE_ONE);
    game.endFrame(0f); // apply Y -> Stage 1, fresh session, input.reset()
    input.poll();      // neutral sample re-arms the driving controls
    Stage1Session s = game.session();
    System.out.println("START session=" + System.identityHashCode(s)
        + " pos=(" + f(s.astra().x()) + "," + f(s.astra().y()) + ")"
        + " v=(" + f(s.astra().velocityX()) + "," + f(s.astra().velocityY()) + ")"
        + " heading=" + f(s.astra().headingDegrees()) + " wheel=" + f(s.astra().wheelAngleDegrees()));
  }

  static void drive() {
    // 1) accelerate with W toward the engine ceiling
    keys.press(GameInput.KEY_ACCELERATE_W);
    for (int i = 0; i < 480; i++) frame(); // ~4 s at 120 Hz
    float vLong = game.session().astra().longitudinalSpeed();
    System.out.println("ACCEL maxVLong=" + f(vLong) + " (ceiling=650)");

    // 2) coast: release W
    keys.release(GameInput.KEY_ACCELERATE_W);
    float vBeforeCoast = game.session().astra().longitudinalSpeed();
    for (int i = 0; i < 60; i++) frame();
    float vAfterCoast = game.session().astra().longitudinalSpeed();
    System.out.println("COAST vLong " + f(vBeforeCoast) + " -> " + f(vAfterCoast));

    // 3) brake S to rest
    keys.press(GameInput.KEY_BRAKE_S);
    for (int i = 0; i < 240; i++) frame();
    float vRest = game.session().astra().longitudinalSpeed();
    keys.release(GameInput.KEY_BRAKE_S);
    System.out.println("BRAKE vLong=" + f(vRest) + " (must be 0, no reverse)");

    // 4) turn: W + right steering
    keys.press(GameInput.KEY_ACCELERATE_W, GameInput.KEY_STEER_RIGHT_D);
    float heading0 = game.session().astra().headingDegrees();
    for (int i = 0; i < 360; i++) frame();
    float heading1 = game.session().astra().headingDegrees();
    keys.release(GameInput.KEY_ACCELERATE_W, GameInput.KEY_STEER_RIGHT_D);
    System.out.println("TURN heading " + f(heading0) + " -> " + f(heading1)
        + " slip=" + f(game.session().astra().slipAngle())
        + " pos=(" + f(game.session().astra().x()) + "," + f(game.session().astra().y()) + ")");
  }

  static void exit() {
    input.poll();
    game.requestTransition(ScreenTransitionRequest.EXIT_STAGE_ONE);
    // No advanceDriving call -> the simulation is skipped on the Esc frame.
    game.endFrame(0f);
    System.out.println("EXIT -> Hall of Fame");
  }

  /** One driving frame: poll, then advance the production driving step, then endFrame. */
  static void frame() {
    input.poll();
    game.advanceDriving(1.0 / 120.0);
    game.endFrame(1f / 120f);
  }

  static void determinism() {
    float[] a = runConstantSequence();
    float[] b = runConstantSequence();
    boolean same = true;
    for (int i = 0; i < a.length; i++) {
      if (Math.abs(a[i] - b[i]) > 1e-3f) same = false;
    }
    System.out.println("DETERMINISM same=" + same
        + " finalHeading=" + f(a[0]) + " pos=(" + f(a[1]) + "," + f(a[2]) + ")");
  }

  static float[] runConstantSequence() {
    start();
    keys.press(GameInput.KEY_ACCELERATE_W, GameInput.KEY_STEER_RIGHT_D);
    for (int i = 0; i < 240; i++) frame();
    keys.release(GameInput.KEY_ACCELERATE_W, GameInput.KEY_STEER_RIGHT_D);
    float h = game.session().astra().headingDegrees();
    float x = game.session().astra().x();
    float y = game.session().astra().y();
    exit();
    return new float[] {h, x, y};
  }

  static String f(float v) { return String.format("%.3f", v); }

  static Object def(Class<?> t) {
    if (!t.isPrimitive()) return null;
    if (t == boolean.class) return false;
    if (t == void.class) return null;
    if (t == char.class) return '\0';
    if (t == byte.class) return (byte) 0;
    if (t == short.class) return (short) 0;
    if (t == int.class) return 0;
    if (t == long.class) return 0L;
    if (t == float.class) return 0f;
    return 0.0;
  }
}
